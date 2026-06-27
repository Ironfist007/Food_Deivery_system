# Food Delivery System — Architecture

## Overview

Event-driven microservices platform where each service owns its domain and
communicates exclusively through Apache Kafka topics. No service calls another
service's database directly.

## Event Flow

### Happy Path
```
Customer
  → POST /api/orders
  → Order Service (persists order, publishes orders.created)
  → Inventory Service (reserves stock, publishes inventory.checked)
  → Payment Service (charges gateway with retry, publishes payment.completed)
  → Delivery Service (assigns driver, publishes delivery.assigned)
  → Notification Service (push/email/SMS at every step)
  → Analytics Service (records revenue)
```

### Payment Failure + Compensating Transaction
```
Payment Service (all retries exhausted)
  → publishes payment.failed + sends raw event to payment.dlq
  → Inventory Service consumes payment.failed → releases reserved stock
  → Order Service consumes payment.failed → marks order CANCELLED
  → Notification Service consumes payment.failed → alerts user
```

### Inventory Failure
```
Inventory Service (item out of stock)
  → publishes inventory.failed
  → Order Service → CANCELLED
  → Notification Service → alerts user
```

## Services

| Service             | Port | Role                                        |
|---------------------|------|---------------------------------------------|
| API Gateway         | 8080 | JWT validation, routing, header injection   |
| User Service        | 8081 | Auth, registration, JWT issuance            |
| Restaurant Service  | 8082 | Restaurant CRUD, menu management            |
| Order Service       | 8083 | Order lifecycle, Kafka producer + consumer  |
| Inventory Service   | 8084 | Stock management, reservation, rollback     |
| Payment Service     | 8085 | Gateway charge, retry (3×), DLQ            |
| Delivery Service    | 8087 | Driver assignment, delivery status tracking |
| Notification Service| 8088 | Email + SMS + push on every event           |
| Analytics Service   | 8089 | Revenue reporting, event aggregation        |

## Kafka Topics

| Topic               | Producer           | Consumers                                      |
|---------------------|--------------------|------------------------------------------------|
| orders.created      | Order Service      | Inventory, Notification, Analytics            |
| orders.cancelled    | Order Service      | Notification, Analytics                        |
| inventory.checked   | Inventory Service  | Payment, Order (status update)                 |
| inventory.failed    | Inventory Service  | Order, Notification, Analytics                 |
| payment.completed   | Payment Service    | Delivery, Inventory (deduct), Order, Notification, Analytics |
| payment.failed      | Payment Service    | Inventory (rollback), Order, Notification, Analytics |
| delivery.assigned   | Delivery Service   | Order (status), Notification                   |
| delivery.started    | Delivery Service   | Order (status), Notification                   |
| delivery.completed  | Delivery Service   | Order (status), Notification, Analytics        |
| notifications       | —                  | (internal channel, not used currently)        |
| audit.logs          | —                  | (reserved for audit trail)                    |
| orders.dlq          | Order Service      | Manual review                                  |
| payment.dlq         | Payment Service    | Manual review                                  |

## Key Kafka Patterns Implemented

### Idempotency
Every consumer checks `processed_events` table before acting on a message.
The `eventId` (UUID) on each event is the idempotency key.

### Retry + Exponential Backoff (Payment Service)
- Attempt 1 → immediate
- Attempt 2 → wait 2 s
- Attempt 3 → wait 4 s
- Attempt 4 → wait 8 s
- All fail → publish `payment.failed` + send original event to `payment.dlq`

### Dead Letter Queue
- `orders.dlq`  — unprocessable order events
- `payment.dlq` — raw `inventory.checked` events where all payment retries failed
- DLQ messages can be replayed once the underlying issue is fixed

### Partitioning
- All order-lifecycle topics use `orderId` as the Kafka key
- This guarantees all events for a given order land in the same partition,
  preserving ordering within an order's lifecycle

### Consumer Groups
- Each service has its own consumer group (e.g. `payment-service-group`)
- Services that consume the same topic independently (e.g. Order Service + Analytics
  both consume `payment.completed`) use different group IDs — each gets its own copy

## Infrastructure

| Component         | Technology                  |
|-------------------|-----------------------------|
| Message Broker    | Apache Kafka 3.6 (KRaft)    |
| Database          | PostgreSQL 16               |
| Cache             | Redis 7                     |
| Monitoring        | Prometheus + Grafana        |
| Tracing           | OpenTelemetry + Jaeger      |
| Containerization  | Docker + Docker Compose     |
| API Gateway       | Spring Cloud Gateway        |
| Auth              | JWT (HS256, 24h expiry)     |

## Ports Quick Reference

| Service         | Port  |
|-----------------|-------|
| Frontend        | 3000  |
| API Gateway     | 8080  |
| User Service    | 8081  |
| Restaurant      | 8082  |
| Order Service   | 8083  |
| Inventory       | 8084  |
| Payment         | 8085  |
| Delivery        | 8087  |
| Notification    | 8088  |
| Analytics       | 8089  |
| Kafka UI        | 8090  |
| Prometheus      | 9090  |
| Grafana         | 3001  |
| Jaeger UI       | 16686 |
| PostgreSQL      | 5432  |
| Redis           | 6379  |
