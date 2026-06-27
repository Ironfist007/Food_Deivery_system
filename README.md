# Food Delivery System — Apache Kafka

A production-grade, event-driven food delivery platform demonstrating:
- Apache Kafka producers, consumers, consumer groups, partitions
- Retry with exponential backoff and Dead Letter Queues
- Idempotent event processing
- Compensating transactions (saga pattern)
- Spring Cloud Gateway with JWT authentication
- Dockerized microservices with Prometheus + Grafana monitoring

## Quick Start

### Prerequisites
- Docker Desktop (4 GB RAM minimum)
- Docker Compose v2

### 1. Clone and configure
```bash
git clone <repo-url>
cd food-delivery-system
cp .env .env.local   # edit if needed
```

### 2. Start everything
```bash
docker compose up -d
```

This starts all 15 containers. Wait ~60 seconds for services to be ready.

### 3. Access the apps

| URL                          | What                          |
|------------------------------|-------------------------------|
| http://localhost:3000        | React frontend                |
| http://localhost:8090        | Kafka UI (topics, messages)   |
| http://localhost:3001        | Grafana (admin/admin)         |
| http://localhost:9090        | Prometheus                    |
| http://localhost:16686       | Jaeger tracing                |
| http://localhost:8080/api/.. | API Gateway (direct REST)     |

## Manual API Testing

### Register
```bash
curl -X POST http://localhost:8080/api/users/register \
  -H "Content-Type: application/json" \
  -d '{"name":"Arjun Kumar","email":"arjun@example.com","password":"password123","phone":"9876543210"}'
```

### Login
```bash
curl -X POST http://localhost:8080/api/users/login \
  -H "Content-Type: application/json" \
  -d '{"email":"arjun@example.com","password":"password123"}'
# → copy the token from the response
```

### Get Restaurants
```bash
curl http://localhost:8080/api/restaurants \
  -H "Authorization: Bearer <token>"
```

### Place an Order
```bash
curl -X POST http://localhost:8080/api/orders \
  -H "Authorization: Bearer <token>" \
  -H "Content-Type: application/json" \
  -d '{
    "restaurantId": 1,
    "deliveryAddressId": 1,
    "items": [{"menuItemId": 1, "quantity": 2}]
  }'
```

After placing the order, watch it flow through Kafka topics in the Kafka UI
at http://localhost:8090.

### Check Order Status
```bash
curl http://localhost:8080/api/orders/<orderId> \
  -H "Authorization: Bearer <token>"
```

### Analytics Dashboard
```bash
curl http://localhost:8080/api/analytics/summary \
  -H "Authorization: Bearer <token>"

curl "http://localhost:8080/api/analytics/revenue?from=2024-01-01&to=2024-12-31" \
  -H "Authorization: Bearer <token>"
```

## Project Structure

```
food-delivery-system/
├── docker-compose.yml
├── .env
├── common-lib/           # Shared Kafka events, DTOs, ApiResponse
├── gateway/              # Spring Cloud Gateway + JWT filter
├── services/
│   ├── user-service/     # Auth, registration
│   ├── restaurant-service/
│   ├── order-service/    # Core producer + status consumer
│   ├── inventory-service/ # Stock check + reservation + rollback
│   ├── payment-service/  # Retry + exponential backoff + DLQ
│   ├── delivery-service/ # Driver assignment
│   ├── notification-service/ # Email + SMS + push
│   └── analytics-service/   # Revenue + event aggregation
├── frontend/             # React + TypeScript
├── monitoring/
│   ├── prometheus/
│   └── grafana/
├── scripts/
│   └── init-db.sql       # All DB schemas + seed data
└── docs/
    └── architecture.md
```

## Observing Kafka in Action

1. Open Kafka UI at http://localhost:8090
2. Place an order through the frontend or API
3. Watch messages appear in these topics in sequence:
   - `orders.created`
   - `inventory.checked`
   - `payment.completed` (or `payment.failed` ~20% of the time)
   - `delivery.assigned`
4. Each service logs what it consumed and produced

## Monitoring

### Grafana
- URL: http://localhost:3001 (admin/admin)
- Add dashboards: JVM Micrometer (ID: 4701), Kafka Overview (ID: 7589)

### Key metrics to watch
- `kafka_consumer_fetch_manager_records_lag` — consumer lag
- `http_server_requests_seconds` — API latency per service
- `jvm_memory_used_bytes` — heap per service

## Stopping

```bash
docker compose down          # stop containers
docker compose down -v       # also delete volumes (wipes DB)
```

## Resume Highlights

This project demonstrates:
- **Apache Kafka**: Topics, partitions (by orderId), consumer groups, offsets
- **Retry + DLQ**: Exponential backoff (2s → 4s → 8s), dead-letter queue
- **Idempotency**: UUID-based event deduplication via `processed_events` table
- **Saga pattern**: Compensating transactions (inventory rollback on payment failure)
- **Spring Cloud Gateway**: JWT validation, header injection, route filtering
- **Dockerized deployment**: 15-container stack via Docker Compose
- **Observability**: Prometheus metrics + Grafana dashboards + Jaeger tracing
- **Schema consistency**: Single `common-lib` shared across all services (fixes topic name drift)
