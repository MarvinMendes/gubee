# Decisões Técnicas

Este documento justifica as decisões arquiteturais do `gubee-stock-reconciliation`,
conforme exigido pelo enunciado do desafio.

## 1. Linguagem & Framework: Java 17 + Spring Boot 3.3

- **Java 17** atende ao requisito e habilita Records, Sealed Classes e
  `instanceof` pattern matching, usados ao longo do domínio (`StockEvent` é
  uma sealed interface com cinco subtipos permitidos, um por evento do enunciado).
- **Spring Boot 3.3** traz integração nativa com Kafka, Actuator/Micrometer,
  Validation, OpenAPI e Testcontainers. A versão LTS escolhida (3.3.5) está
  estável e amplamente adotada em produção.

## 2. Arquitetura Hexagonal (Ports & Adapters)

O domínio (`com.gubee.stock.domain`) é isolado de framework e infraestrutura:

- `port.in.*` define casos de uso (`ProcessStockEventUseCase`,
  `QueryStockUseCase`, `GetAuditTrailUseCase`,
  `GetMarketplaceProjectionUseCase`, `GetOrderStateUseCase`).
- `port.out.*` define contratos para persistência e mensageria
  (`StockBalanceRepository`, `StockMovementRepository`,
  `ProcessedEventRepository`, `OrderStateRepository`,
  `MarketplaceStockProjectionRepository`).
- `StockReconciliationService` é uma classe Java pura, instanciada como bean
  via `infrastructure.config.DomainBeansConfig`.
- Adapters (`adapter.in.rest`, `adapter.in.messaging`,
  `adapter.out.persistence.jpa`, `adapter.out.messaging.kafka`) implementam ou
  invocam as portas.

**Benefício:** trocar JPA por outro ORM ou Kafka por SQS exige tocar apenas
no adapter correspondente, sem alterar a regra de negócio. Testes unitários do
domínio rodam sem Spring nem banco.

## 3. PostgreSQL como banco

- Eventos de estoque exigem **consistência transacional ACID**: a marcação do
  evento como processado, a atualização do saldo, o registro do movimento de
  auditoria e a transição da máquina de estado da ordem precisam ocorrer
  atomicamente. Postgres oferece isso nativamente.
- **Controle de concorrência otimista** via `@Version` em `StockBalance` e
  `MarketplaceStockProjection`, e **pessimista** (`SELECT ... FOR UPDATE`) em
  `OrderState` durante transições da máquina de estado.
- Flyway gerencia o schema versionado em código
  (`V1__init_schema.sql`, `V2__events_and_order_state.sql`).

## 4. Kafka real (não fila simulada)

O enunciado descreve eventos **duplicados, fora de ordem e simultâneos** -
exatamente o cenário em que Kafka brilha:

- **Particionamento por `accountId|sku`** (inclusive para `STOCK_ADJUSTED`,
  que não traz marketplace) garante ordenação por chave lógica - todos os
  eventos que tocam o mesmo estoque caem na mesma partição e são processados
  serialmente pelo mesmo consumer.
- **Producer idempotente** (`enable.idempotence=true`, `acks=all`) evita
  duplicação no broker.
- **Retry + DLT** (`DefaultErrorHandler` + `DeadLetterPublishingRecoverer`)
  isola "envenenamento" de mensagens (`stock.events.v1.DLT`).
- Modo **KRaft** (sem ZooKeeper) simplifica o `docker-compose`.

## 5. Regras de negócio (Sec. 5 do enunciado)

### 5.1 Idempotência por `eventId`

Implementada em duas camadas:

1. Tabela `processed_event` com `event_id` como PRIMARY KEY.
2. `ProcessedEventRepositoryAdapter#markIfAbsent` insere a chave dentro da
   transação do consumer. Um evento duplicado falha o `INSERT` por violação de
   PK e a transação inteira (saldo + movimento + estado de ordem) é revertida.

### 5.2 Duplicidade lógica

Dois eventos com `eventId` diferente, mas que descrevem a mesma operação
(ex.: dois `ORDER_CANCELLED` para o mesmo `externalOrderId`) são detectados pela
máquina de estado da ordem (tabela `order_state`, PK
`(marketplace, accountId, externalOrderId)`):

- Estado válido para `ORDER_CREATED`: `NONE` ou `PENDING_CANCEL`.
- Estado válido para `ORDER_CANCELLED`: `CREATED`.
- Qualquer transição inválida não move saldo e é registrada como
  `LOGICAL_DUPLICATE` em `stock_movement` (com `flags=LOGICAL_DUPLICATE,<tipo>`).

### 5.3 Eventos fora de ordem (compensação pendente)

Quando `ORDER_CANCELLED` chega antes do `ORDER_CREATED`:

1. Inserimos `order_state` com `status=PENDING_CANCEL` e
   `pending_quantity=N`, **sem alterar o saldo mestre**, e gravamos um
   movimento `PENDING_CANCEL_DEFERRED` (flag `OUT_OF_ORDER`).
2. Quando o `ORDER_CREATED` correspondente chega depois, aplicamos as duas
   pernas atomicamente:
   - debita `-quantity` (movimento `ORDER_CREATED`),
   - credita `+pending_quantity` (movimento `DEFERRED_COMPENSATION`, flag
     `DEFERRED`).
   - transita o estado para `CANCELLED`.

O resultado líquido no saldo é zero, igual ao que seria obtido se os eventos
tivessem chegado na ordem natural. O sistema é determinístico
independentemente da ordem física de chegada.

### 5.4 Concorrência e saldo negativo

- Particionamento Kafka + `@Version` em `stock_balance` evitam corrida não
  controlada.
- Transições da máquina de estado da ordem são serializadas via
  `SELECT ... FOR UPDATE` em `order_state`.
- **Saldo negativo é permitido** (cenário real em reconciliação assíncrona),
  mas **sinalizado** em `stock_movement.flags='NEGATIVE_BALANCE'` para
  observabilidade. Rejeitar mascararia inconsistências legítimas.

### 5.5 Rastreabilidade

Cada evento processado gera uma linha em `stock_movement` registrando
`type`, `quantity_change`, `balance_after`, `marketplace`, `source`, `flags`,
`occurred_at`, `processed_at`. A trilha paginada é exposta por
`GET /stock/{acc}/{sku}/movements`; para ordens,
`GET /orders/{mp}/{acc}/{ext}` mostra o estado atual.

Anomalias operacionais são consultáveis em `GET /inconsistencies`, que
agrega:

- **`flaggedMovements`** — entradas em `stock_movement` cuja coluna `flags`
  é não-nula (`NEGATIVE_BALANCE`, `OUT_OF_ORDER`, `LOGICAL_DUPLICATE`,
  `DEFERRED`);
- **`pendingOrders`** — ordens em `order_state.status = PENDING_CANCEL`
  (cancelamento aguardando o `ORDER_CREATED` correspondente).

Filtros opcionais: `accountId`, `sku`, `type` (`FLAGGED_MOVEMENT` |
`PENDING_ORDER`). A consulta é barata mesmo em volume porque o schema
mantém **partial indexes** (`idx_stock_movement_flagged` e
`idx_order_state_pending`, migration `V3__inconsistencies_indexes.sql`)
cobrindo apenas as linhas que efetivamente representam anomalias.

### 5.6 Fonte da verdade

Adotamos um **modelo dual**:

- **Saldo mestre** `(accountId, sku)` em `stock_balance` é a fonte da verdade
  para o estoque real do vendedor. É a referência consultada quando precisamos
  responder "quanto há disponível?".
- **Projeção por marketplace** `(accountId, sku, marketplace)` em
  `marketplace_stock_projection` espelha o que o marketplace deveria ter,
  permitindo calcular divergências (`master - quantitySynced`).

Eventos que mexem no saldo mestre: `ORDER_CREATED`, `ORDER_CANCELLED`,
`STOCK_ADJUSTED`. Eventos que mexem na projeção: `STOCK_SYNC_SENT` (set
absoluto), `MARKETPLACE_STOCK_RESTORED` (registro de auditoria, não altera o
valor sincronizado - a próxima `STOCK_SYNC_SENT` reconcilia).

### 5.7 Multi-account

`stock_balance.PK = (account_id, sku)`. `account-001/ABC-123` e
`account-002/ABC-123` são linhas independentes - não há vazamento.

### 5.8 Chave por marketplace

O saldo mestre é por `(accountId, sku)` (sem marketplace) porque
`STOCK_ADJUSTED` representa um ajuste no estoque real do vendedor e não tem
marketplace associado. Já a projeção é por
`(accountId, sku, marketplace)` porque `STOCK_SYNC_SENT` e
`MARKETPLACE_STOCK_RESTORED` são intrinsecamente por marketplace.

Alternativa descartada: tratar o saldo principal por marketplace forçaria
inventar regra arbitrária para `STOCK_ADJUSTED` (replicar em todos os
marketplaces? escolher um?). O modelo dual mantém a semântica de negócio
limpa.

## 6. REST publica, Consumer processa

`POST /events` apenas valida o payload e publica no tópico. A regra de negócio
roda no consumer. Razões:

- **Latência baixa e estável** da API (não depende de I/O de banco).
- **Tolerância a picos** - o tópico absorve burst, o consumer drena no seu
  ritmo.
- **Reprocessamento e escala** - basta subir mais instâncias ou consumir um
  topic histórico, sem mudar a API.

## 7. Observabilidade

- **Logs JSON** via `logstash-logback-encoder` (profile `json`) com MDC
  (`eventId`, `correlationId`) propagado por `CorrelationIdFilter`.
- **Métricas** via Actuator + Micrometer Prometheus (`/actuator/prometheus`).
- **Tracing** preparado (`observationEnabled=true` no listener container).

## 8. Testes

- **Unitário** do `StockReconciliationService` cobre todos os 5 tipos de
  evento, idempotência, duplicidade lógica, cancelamento fora de ordem,
  compensação diferida e o cenário completo do enunciado (saldo final 10,
  projeção 8).
- **WebMvc** valida o contrato REST polimórfico (`ORDER_CREATED`,
  `STOCK_ADJUSTED`, `STOCK_SYNC_SENT`) e o tratamento de payload inválido.
- **Integração** sobe Postgres e Kafka via Testcontainers e exercita o fluxo
  end-to-end (POST → publish → consumer → estado em banco), incluindo
  idempotência sob múltiplas chamadas do mesmo `eventId` e o cenário
  embaralhado dos 5 eventos do enunciado.

## 9. Documentação

- **OpenAPI/Swagger** via springdoc em `/swagger-ui.html`.
- **README.md** com instruções de execução, endpoints e cobertura do desafio.
- Este `DECISIONS.md`.

## 10. Extensibilidade para novos eventos

Adicionar um novo evento exige:

1. Adicionar valor no enum `StockEventMessage.EventType` e novo subtipo do
   sealed `StockEventMessage` com `@JsonSubTypes.Type` correspondente.
2. Adicionar novo subtipo permitido em `StockEvent` (sealed) e o branch
   correspondente em `StockReconciliationService#process` e em
   `KafkaStockEventPublisher#toMessage`.
3. Eventualmente adicionar um valor em `MovementType`.

O compilador exige tratamento exaustivo (sealed types), dando segurança em
tempo de build.
