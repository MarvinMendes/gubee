# gubee-stock-reconciliation

Serviço de reconciliação de estoque para integração com marketplaces.
Recebe eventos via REST, publica-os no Kafka e mantém uma visão atual confiável
do estoque por `accountId + sku`, com auditoria completa de cada movimento.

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
adapter.in.rest        -> POST /events, GET /stock/...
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
                              processed_event + stock_balance + stock_movement (1 transação)
```

Erros no consumer fazem retry (4 tentativas, 1s) e, se persistirem, vão para
`stock.events.v1.DLT`.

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

| Método | URL                                              | Descrição                            |
| ------ | ------------------------------------------------ | ------------------------------------ |
| POST   | `/events`                                        | Ingere evento (publica no Kafka)     |
| GET    | `/stock/{accountId}/{sku}`                       | Saldo atual                          |
| GET    | `/stock/{accountId}/{sku}/movements?page=&size=` | Trilha de auditoria paginada         |
| GET    | `/swagger-ui.html`                               | Documentação OpenAPI                 |
| GET    | `/actuator/health`                               | Health check                         |
| GET    | `/actuator/prometheus`                           | Métricas Prometheus                  |

### Exemplo de chamada

```bash
curl -X POST http://localhost:8080/events \
  -H "Content-Type: application/json" \
  -d '{
    "eventId": "evt-001",
    "type": "ORDER_CREATED",
    "occurredAt": "2026-05-28T10:00:00Z",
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

Consulta:

```bash
curl http://localhost:8080/stock/account-001/ABC-123
```

## Testes

```bash
mvn test
```

- **Unitários** (`StockReconciliationServiceTest`): regras puras, sem Spring.
- **WebMvc** (`EventsControllerTest`): validação de payload e contrato REST.
- **Integração** (`StockReconciliationFlowIT`): sobe Postgres e Kafka via
  Testcontainers e valida o fluxo POST -> consumer -> saldo + idempotência.

## Pontos cobertos do desafio

| Requisito                                  | Onde                                                          |
| ------------------------------------------ | ------------------------------------------------------------- |
| Endpoint `POST /events`                    | `adapter.in.rest.EventsController`                            |
| Visão atual do estoque                     | `adapter.in.rest.StockController#getBalance`                  |
| Auditoria das alterações                   | `stock_movement` + `StockController#getMovements`             |
| Idempotência (eventos duplicados)          | `processed_event` PK + `ProcessedEventRepositoryAdapter`      |
| Ordenação (eventos simultâneos)            | Partition key `accountId\|sku` + `@Version` otimista          |
| Arquitetura hexagonal                      | `domain.port.in/out` + adapters                               |
| Kafka real                                 | `docker-compose.yml` + `spring-kafka` + DLT                   |
| Testcontainers                             | `support.AbstractIntegrationTest`                             |
| Logs estruturados                          | `logback-spring.xml` (profile `json`)                         |
| OpenAPI/Swagger                            | `OpenApiConfig` + `/swagger-ui.html`                          |
| Docker Compose                             | `docker-compose.yml`                                          |

Decisões técnicas detalhadas em [`DECISIONS.md`](./DECISIONS.md).
