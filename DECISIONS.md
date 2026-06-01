# Decisões Técnicas

Este documento justifica as decisões arquiteturais do `gubee-stock-reconciliation`,
conforme exigido pelo enunciado do desafio.

## 1. Linguagem & Framework: Java 17 + Spring Boot 3.3

- **Java 17** atende ao requisito e habilita Records, Sealed Classes e
  `instanceof` pattern matching, usados ao longo do domínio (`StockEvent` é
  uma sealed interface com `OrderCreated` como subtipo permitido).
- **Spring Boot 3.3** traz integração nativa com Kafka, Actuator/Micrometer,
  Validation, OpenAPI e Testcontainers. A versão LTS escolhida (3.3.5) está
  estável e amplamente adotada em produção.

## 2. Arquitetura Hexagonal (Ports & Adapters)

O domínio (`com.gubee.stock.domain`) é isolado de framework e infraestrutura:
- `port.in.*` define casos de uso (`ProcessStockEventUseCase`, `QueryStockUseCase`,
  `GetAuditTrailUseCase`).
- `port.out.*` define contratos para persistência e mensageria.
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
  evento como processado, a atualização do saldo e o registro do movimento de
  auditoria precisam ocorrer atomicamente. Postgres oferece isso nativamente.
- **Controle de concorrência otimista** via `@Version` em `StockBalance`
  protege contra escritas simultâneas (segundo escritor recebe
  `OptimisticLockingException` e o Spring Kafka faz retry).
- Flyway gerencia o schema (`V1__init_schema.sql`) versionado em código.

## 4. Kafka real (não fila simulada)

O enunciado descreve eventos **duplicados, fora de ordem e simultâneos** -
exatamente o cenário em que Kafka brilha:
- **Particionamento por `accountId|sku`** garante ordenação por chave lógica
  (mesma SKU/conta sempre na mesma partição).
- **Producer idempotente** (`enable.idempotence=true`, `acks=all`) evita
  duplicação no broker.
- **Retry + DLT** (`DefaultErrorHandler` + `DeadLetterPublishingRecoverer`)
  isola "envenenamento" de mensagens (`stock.events.v1.DLT`).
- Modo **KRaft** (sem ZooKeeper) simplifica o `docker-compose`.

## 5. Idempotência de eventos

Implementada em duas camadas:
1. Tabela `processed_event` com `event_id` como PRIMARY KEY.
2. `ProcessedEventRepositoryAdapter#markIfAbsent` insere a chave dentro da
   transação do consumer. Um evento duplicado falha o `INSERT` por violação de
   PK e a transação inteira (incluindo o saldo) é revertida.

Assim, ainda que um evento seja reentregue pelo Kafka (rebalance, retry), o
estoque nunca é alterado mais de uma vez.

## 6. Auditoria (`stock_movement` append-only)

Cada evento aplicado gera **uma linha** em `stock_movement` registrando:
`type`, `quantity_change`, `balance_after`, `source`, `occurred_at`,
`processed_at`. Isso atende ao requisito de **explicar como o saldo atual foi
formado** sem reprocessar nada.

## 7. REST publica, Consumer processa

`POST /events` apenas valida o payload e publica no tópico. A regra de negócio
roda no consumer. Razões:
- **Latência baixa e estável** da API (não depende de I/O de banco).
- **Tolerância a picos** - o tópico absorve burst, o consumer drena no seu
  ritmo.
- **Reprocessamento e escala** - basta subir mais instâncias ou consumir um
  topic histórico, sem mudar a API.

## 8. Saldo negativo permitido

Em reconciliação, eventos chegam de fontes assíncronas (marketplace,
plataforma do cliente, ajustes). A venda pode chegar antes do sync de
estoque. Optamos por **registrar saldo negativo** como sinal de
inconsistência detectada, em vez de rejeitar o evento (o que mascararia o
problema). Por isso a CHECK constraint `available_quantity >= 0` foi
removida e o domínio não lança `InsufficientStockException`.

Esta decisão pode ser invertida facilmente para um cenário transacional puro:
basta reintroduzir a verificação em `StockBalance#apply`.

## 9. Observabilidade

- **Logs JSON** via `logstash-logback-encoder` (profile `json`) com MDC
  (`eventId`, `correlationId`) propagado por `CorrelationIdFilter`.
- **Métricas** via Actuator + Micrometer Prometheus (`/actuator/prometheus`).
- **Tracing** preparado (`observationEnabled=true` no listener container).

## 10. Testes

- **Unitário** do `StockReconciliationService` cobre aplicação de evento,
  duplicata e criação de saldo inexistente, com mocks - sem Spring.
- **WebMvc** valida contrato REST e tratamento de payload inválido.
- **Integração** sobe Postgres e Kafka via Testcontainers e exercita o fluxo
  end-to-end (POST → publish → consumer → estado em banco), incluindo
  idempotência sob múltiplas chamadas do mesmo `eventId`.

## 11. Documentação

- **OpenAPI/Swagger** via springdoc em `/swagger-ui.html`.
- **README.md** com instruções de execução, endpoints e cobertura do desafio.
- Este `DECISIONS.md`.

## 12. Extensibilidade para novos eventos

Adicionar `ORDER_CANCELLED`, `STOCK_ADJUSTED` ou `STOCK_SYNCED`:
1. Adicionar valor no enum `StockEventMessage.EventType` e mapear em
   `toDomain()`.
2. Adicionar novo subtipo permitido em `StockEvent` (sealed) e o branch
   correspondente em `StockReconciliationService#process` e em
   `KafkaStockEventPublisher#toMessage`.
3. Eventualmente adicionar um valor em `MovementType`.

O compilador exige tratamento exaustivo, dando segurança em tempo de build.
