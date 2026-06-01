# gubee-stock-reconciliation

Serviço de reconciliação de estoque para integração com marketplaces.
Recebe eventos via REST, publica-os no Kafka e mantém uma visão atual confiável
do estoque por `accountId + sku` (saldo mestre) e por
`accountId + sku + marketplace` (projeção por marketplace), com auditoria
completa de cada movimento e estado por ordem.

## Stack

- Java 17 + Spring Boot 3.3
- PostgreSQL 16 + Flyway
- Apache Kafka (modo KRaft)
- Spring Kafka (producer + consumer + DLT)
- OpenAPI / Swagger UI (springdoc)
- Logs JSON estruturados (logstash-logback-encoder)
- Testcontainers (Postgres + Kafka) para testes de integração

## Arquitetura

Arquitetura **hexagonal (ports & adapters)**:

```
adapter.in.rest        -> POST /events, GET /stock/..., GET /orders/...
adapter.in.messaging   -> StockEventKafkaConsumer
adapter.out.persistence-> JPA + Postgres
adapter.out.messaging  -> KafkaStockEventPublisher
domain.port.in/out     -> contratos do domínio
domain.service         -> StockReconciliationService (regra pura)
infrastructure.config  -> beans Spring (Kafka, OpenAPI, DomainBeansConfig)
```

Fluxo:

```
Cliente --POST /events--> EventsController --publish--> Kafka topic stock.events.v1
                                                              |
                                                              v
                              StockEventKafkaConsumer --process--> StockReconciliationService
                                                              |
                                                              v
            processed_event + stock_balance + stock_movement + order_state +
            marketplace_stock_projection (1 transação)
```

Erros no consumer fazem retry (4 tentativas, 1s) e, se persistirem, vão para
`stock.events.v1.DLT`.

### Modelo de dados (fonte da verdade)

- **`stock_balance(account_id, sku)`** — fonte da verdade do estoque real do
  vendedor. Atualizado por `ORDER_CREATED`, `ORDER_CANCELLED` e
  `STOCK_ADJUSTED`.
- **`marketplace_stock_projection(account_id, sku, marketplace)`** — espelho
  do que cada marketplace deveria ter. Atualizado por `STOCK_SYNC_SENT`
  (`quantity_synced` é set absoluto). `MARKETPLACE_STOCK_RESTORED` é gravado
  como auditoria (não altera `quantity_synced` — a próxima sync reconcilia).
- **`order_state(marketplace, account_id, external_order_id)`** — máquina de
  estado por ordem: `CREATED → CANCELLED`, mais o estado intermediário
  `PENDING_CANCEL` para eventos fora de ordem.
- **`stock_movement`** — append-only, registra cada efeito (incluindo
  `LOGICAL_DUPLICATE`, `PENDING_CANCEL_DEFERRED`, `DEFERRED_COMPENSATION`)
  com flags como `NEGATIVE_BALANCE`, `OUT_OF_ORDER`, `DEFERRED`.
- **`processed_event(event_id)`** — barreira de idempotência por evento.

Detalhes e justificativas em [`DECISIONS.md`](./DECISIONS.md).

## Como rodar

### Requisitos

- Docker Desktop (para `docker compose` e Testcontainers)
- JDK 17
- Maven 3.9+

### Subir infraestrutura local

```bash
docker compose up -d
```

Serviços expostos:

- Postgres: `localhost:5432` (db `gubee_stock`, user `gubee` / senha `gubee`)
- Kafka: `localhost:9092`
- Kafka UI: http://localhost:8081

### Rodar a aplicação

```bash
mvn spring-boot:run
```

Ou via Docker:

```bash
docker build -t gubee/stock-reconciliation:latest .
docker run --rm -p 8080:8080 --network gubee-stock-reconciliation_gubee-net \
  -e DB_URL=jdbc:postgresql://postgres:5432/gubee_stock \
  -e KAFKA_BOOTSTRAP_SERVERS=kafka:29092 \
  gubee/stock-reconciliation:latest
```

### Endpoints

| Método | URL                                                           | Descrição                                |
| ------ | ------------------------------------------------------------- | ---------------------------------------- |
| POST   | `/events`                                                     | Ingere evento (publica no Kafka)         |
| GET    | `/stock/{accountId}/{sku}`                                    | Saldo mestre atual                       |
| GET    | `/stock/{accountId}/{sku}/movements?page=&size=`              | Trilha de auditoria paginada             |
| GET    | `/stock/{accountId}/{sku}/marketplaces`                       | Projeção por marketplace + divergência   |
| GET    | `/orders/{marketplace}/{accountId}/{externalOrderId}`         | Estado atual da ordem                    |
| GET    | `/inconsistencies?accountId=&sku=&type=&page=&size=`          | Movimentos com `flags` + ordens pendentes |
| GET    | `/swagger-ui.html`                                            | Documentação OpenAPI                     |
| GET    | `/actuator/health`                                            | Health check                             |
| GET    | `/actuator/prometheus`                                        | Métricas Prometheus                      |

### Exemplos dos 5 eventos

```bash
# 1. Pedido criado (debita saldo mestre)
curl -X POST http://localhost:8080/events -H "Content-Type: application/json" -d '{
  "eventId": "evt-001",
  "type": "ORDER_CREATED",
  "occurredAt": "2026-05-28T10:00:00Z",
  "marketplace": "MERCADO_LIVRE",
  "accountId": "account-001",
  "externalOrderId": "ML-123456",
  "sku": "ABC-123",
  "quantity": 2
}'

# 2. Pedido cancelado (credita saldo mestre se houve CREATE; senão fica PENDING_CANCEL)
curl -X POST http://localhost:8080/events -H "Content-Type: application/json" -d '{
  "eventId": "evt-002",
  "type": "ORDER_CANCELLED",
  "occurredAt": "2026-05-28T10:05:00Z",
  "marketplace": "MERCADO_LIVRE",
  "accountId": "account-001",
  "externalOrderId": "ML-123456",
  "sku": "ABC-123",
  "quantity": 2
}'

# 3. Ajuste manual (set absoluto do saldo mestre)
curl -X POST http://localhost:8080/events -H "Content-Type: application/json" -d '{
  "eventId": "evt-003",
  "type": "STOCK_ADJUSTED",
  "occurredAt": "2026-05-28T10:10:00Z",
  "accountId": "account-001",
  "sku": "ABC-123",
  "available": 10,
  "reason": "manual_adjustment"
}'

# 4. Sincronismo enviado (atualiza projeção do marketplace)
curl -X POST http://localhost:8080/events -H "Content-Type: application/json" -d '{
  "eventId": "evt-004",
  "type": "STOCK_SYNC_SENT",
  "occurredAt": "2026-05-28T10:15:00Z",
  "marketplace": "MERCADO_LIVRE",
  "accountId": "account-001",
  "sku": "ABC-123",
  "quantitySent": 8
}'

# 5. Recomposição do marketplace (auditoria; não altera quantity_synced)
curl -X POST http://localhost:8080/events -H "Content-Type: application/json" -d '{
  "eventId": "evt-005",
  "type": "MARKETPLACE_STOCK_RESTORED",
  "occurredAt": "2026-05-28T10:20:00Z",
  "marketplace": "MERCADO_LIVRE",
  "accountId": "account-001",
  "externalOrderId": "ML-123456",
  "sku": "ABC-123",
  "quantity": 2
}'
```

Resposta:

```json
{ "eventId": "evt-001", "status": "ACCEPTED" }
```

Consultas:

```bash
curl http://localhost:8080/stock/account-001/ABC-123
curl http://localhost:8080/stock/account-001/ABC-123/marketplaces
curl http://localhost:8080/orders/MERCADO_LIVRE/account-001/ML-123456
curl "http://localhost:8080/inconsistencies?accountId=account-001&sku=ABC-123"
curl "http://localhost:8080/inconsistencies?type=PENDING_ORDER"
```

## Testes

```bash
mvn test
```

- **Unitários** (`StockReconciliationServiceTest`): cobrem os 5 tipos de
  evento, idempotência, duplicidade lógica, cancelamento fora de ordem
  (`PENDING_CANCEL`), compensação diferida e o cenário completo do enunciado.
- **WebMvc** (`EventsControllerTest`): valida o contrato REST polimórfico e o
  tratamento de payload inválido.
- **Integração** (`StockReconciliationFlowIT`): sobe Postgres e Kafka via
  Testcontainers, valida o fluxo POST → consumer → saldo, idempotência e o
  cenário com `ORDER_CANCELLED` chegando antes de `ORDER_CREATED`.

## Pontos cobertos do desafio

| Requisito                                  | Onde                                                              |
| ------------------------------------------ | ----------------------------------------------------------------- |
| `POST /events` com 5 tipos de evento       | `adapter.in.rest.EventsController` + sealed `StockEventMessage`   |
| Visão atual do estoque (mestre)            | `adapter.in.rest.StockController#getBalance`                      |
| Auditoria das alterações                   | `stock_movement` + `StockController#getMovements`                 |
| 5.1 Idempotência (eventos duplicados)      | `processed_event` PK + `ProcessedEventRepositoryAdapter`          |
| 5.2 Duplicidade lógica                     | `order_state` + `LOGICAL_DUPLICATE` em `stock_movement`           |
| 5.3 Eventos fora de ordem                  | `PENDING_CANCEL` + `DEFERRED_COMPENSATION`                        |
| 5.4 Concorrência (sem negativo acidental)  | Partition key `accountId\|sku` + `@Version` + lock pessimista     |
| 5.5 Rastreabilidade                        | `stock_movement` + `/movements`, `/marketplaces`, `/orders/...`, `/inconsistencies` |
| 5.6 Fonte da verdade (modelo dual)         | `stock_balance` (mestre) + `marketplace_stock_projection`         |
| 5.7 Multi-account                          | PK composta `(account_id, sku)`                                   |
| 5.8 Marketplace                            | Projeção por marketplace; saldo mestre por conta+SKU              |
| Arquitetura hexagonal                      | `domain.port.in/out` + adapters                                   |
| Kafka real                                 | `docker-compose.yml` + `spring-kafka` + DLT                       |
| Testcontainers                             | `support.AbstractIntegrationTest`                                 |
| Logs estruturados                          | `logback-spring.xml` (profile `json`)                             |
| OpenAPI/Swagger                            | `OpenApiConfig` + `/swagger-ui.html`                              |
| Docker Compose                             | `docker-compose.yml`                                              |

Decisões técnicas detalhadas em [`DECISIONS.md`](./DECISIONS.md).
