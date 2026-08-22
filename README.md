# Food Delivery System

![Java](https://img.shields.io/badge/Java-21-orange?style=flat-square)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2.5-brightgreen?style=flat-square)
![Apache Kafka](https://img.shields.io/badge/Apache%20Kafka-7.6.0-black?style=flat-square)
![Docker](https://img.shields.io/badge/Docker-Compose-blue?style=flat-square)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-blue?style=flat-square)

A production-grade, event-driven food delivery platform built with 9 independent Spring Boot microservices that communicate exclusively through Apache Kafka — no direct HTTP calls between services. Modelled on the architecture of platforms like Swiggy and Zomato, it demonstrates the full spectrum of distributed systems patterns: choreography-based sagas, idempotent event processing, exponential backoff with dead-letter queues, JWT-secured API gateway routing, and end-to-end observability with Prometheus, Grafana, and Jaeger. Every design decision prioritises what a real production system needs: fault tolerance, horizontal scalability, and operational visibility.

---

## Key Features

**Event-driven architecture**
- All inter-service communication flows through Kafka — zero direct HTTP calls between microservices
- 10 Kafka topics + 2 Dead Letter Queues covering the full order lifecycle
- Orders partitioned by `orderId` to guarantee event ordering per order
- Independent consumer groups — each service gets its own copy of every message

**Reliability & fault tolerance**
- Retry with exponential backoff (2s → 4s → 8s) before giving up on payment
- Dead Letter Queue for unrecoverable failures with replay support
- Idempotent event processing via `processed_events` table — no double charges on Kafka redelivery
- Choreography-based saga with compensating transactions on payment failure

**Observability**
- Prometheus scrapes all 9 services via `/actuator/prometheus`
- Grafana dashboards for JVM metrics, Kafka consumer lag, and service health
- Jaeger distributed tracing across the full order chain
- Kafka UI for real-time topic and message inspection

**Payment**
- Mock gateway (~80% success) for demos — no keys needed
- Full Razorpay integration with server-side order creation and HMAC-SHA256 webhook verification
- Switchable via a single config flag

---

## Architecture

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                          React Frontend  :3000                              │
└─────────────────────────────┬───────────────────────────────────────────────┘
                              │  REST + JWT
                              ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│              API Gateway  :8080  (Spring Cloud Gateway)                     │
│         JWT validation · route matching · X-User-Id injection               │
│                  /api/payments/webhook → public route                       │
└───┬─────────────┬──────────────┬──────────────────────────────────┬─────────┘
    │             │              │                                  │
    ▼             ▼              ▼                                  ▼
┌────────┐  ┌──────────┐  ┌──────────┐                      ┌──────────┐
│  User  │  │Restaurant│  │  Order   │  · · · · · · · ·     │Delivery  │
│  :8081 │  │  :8082   │  │  :8083   │                      │  :8087   │
└────────┘  └──────────┘  └────┬─────┘                      └──────────┘
                               │ publish
                               ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│                        Apache Kafka Cluster (KRaft)                         │
│                                                                             │
│  orders.created · inventory.checked · inventory.failed                      │
│  payment.completed · payment.failed · orders.cancelled                      │
│  delivery.assigned · delivery.started · delivery.completed                  │
│  notifications · audit.logs · orders.dlq · payment.dlq                     │
└──────┬────────────────┬────────────────┬──────────────┬─────────────────────┘
       │                │                │              │
       ▼                ▼                ▼              ▼
┌───────────┐   ┌──────────┐   ┌──────────────┐  ┌───────────┐
│Inventory  │   │ Payment  │   │ Notification │  │ Analytics │
│  :8084    │   │  :8085   │   │   :8088      │  │  :8089    │
└───────────┘   └──────────┘   └──────────────┘  └───────────┘
       │                │
       │  (also produce │ back to Kafka)
       └────────────────┘

┌─────────────────────────────────────────────────────────────────────────────┐
│                          Shared Infrastructure                              │
│  PostgreSQL :5432 · Redis :6379 · Prometheus :9090 · Grafana :3001          │
│  Jaeger :16686 · Kafka UI :8090                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

---

## Microservices

| Service              | Port | Responsibility                              | Kafka Role       | Key Topics                                              |
|----------------------|------|---------------------------------------------|------------------|---------------------------------------------------------|
| API Gateway          | 8080 | JWT auth, routing, header injection         | —                | —                                                       |
| User Service         | 8081 | Registration, login, JWT issuance, addresses| —                | —                                                       |
| Restaurant Service   | 8082 | Restaurant CRUD, menu management, categories| —                | —                                                       |
| Order Service        | 8083 | Order lifecycle, price validation           | Producer + Consumer | orders.created, orders.cancelled + all status topics |
| Inventory Service    | 8084 | Stock reservation, release, deduction       | Producer + Consumer | orders.created → inventory.checked / inventory.failed  |
| Payment Service      | 8085 | Charge gateway, retry, DLQ, webhook         | Producer + Consumer | inventory.checked → payment.completed / payment.failed |
| Delivery Service     | 8087 | Driver assignment, pickup, delivery         | Producer + Consumer | payment.completed → delivery.assigned/started/completed|
| Notification Service | 8088 | Email, SMS, push on every lifecycle event   | Consumer only    | All topics                                              |
| Analytics Service    | 8089 | Revenue reports, event aggregation          | Consumer only    | All topics                                              |

---

## Kafka Event-Driven Architecture

### Event Lifecycle

```
Customer
  │
  │  POST /api/orders
  ▼
Order Service ──────────────────────────────► orders.created
                                                    │
                                         ┌──────────┘
                                         │
                                         ▼
                                  Inventory Service
                                  (check & reserve stock)
                                         │
                          ┌──────────────┴──────────────┐
                          │ OK                          │ FAIL
                          ▼                             ▼
                  inventory.checked            inventory.failed
                          │                             │
                          ▼                             ▼
                  Payment Service              Order CANCELLED
                  (charge gateway)             + Notify user
                  retry × 3 (2s→4s→8s)
                          │
              ┌───────────┴──────────────┐
              │ SUCCESS                  │ ALL FAIL
              ▼                          ▼
      payment.completed          payment.failed + payment.dlq
              │                          │
              ▼                          ▼
      Delivery Service           Inventory rollback
      (assign driver)            + Order CANCELLED
              │                  + Notify user
              ▼
      delivery.assigned
              │
       [Driver picks up]
       PUT /deliveries/{id}/pickup
              │
              ▼
      delivery.started
              │
       [Driver delivers]
       PUT /deliveries/{id}/complete
              │
              ▼
      delivery.completed
              │
              ▼
         DELIVERED ✓
```

Notification Service and Analytics Service consume **every topic** in parallel via their own consumer groups — they are omitted from the diagram above for clarity but receive a copy of each message at every step.

### Kafka Topics

| Topic                | Partitions | Partition Key | Producer         | Consumers                              | Purpose                              |
|----------------------|------------|---------------|------------------|----------------------------------------|--------------------------------------|
| orders.created       | 4          | orderId       | Order Service    | Inventory, Notification, Analytics     | New order placed                     |
| orders.cancelled     | 4          | orderId       | Order Service    | Notification, Analytics                | Order cancelled by user              |
| inventory.checked    | 4          | orderId       | Inventory Service| Payment, Order                         | Stock reserved — proceed to payment  |
| inventory.failed     | 4          | orderId       | Inventory Service| Order, Notification, Analytics         | Stock unavailable — cancel order     |
| payment.completed    | 4          | orderId       | Payment Service  | Delivery, Inventory, Order, Notification, Analytics | Payment captured       |
| payment.failed       | 4          | orderId       | Payment Service  | Inventory, Order, Notification, Analytics | All retries exhausted              |
| delivery.assigned    | 4          | orderId       | Delivery Service | Order, Notification                    | Driver found and assigned            |
| delivery.started     | 4          | orderId       | Delivery Service | Order, Notification                    | Driver picked up the order           |
| delivery.completed   | 4          | orderId       | Delivery Service | Order, Notification, Analytics         | Order delivered to customer          |
| notifications        | 2          | userId        | —                | —                                      | Internal channel (reserved)          |
| audit.logs           | 2          | —             | —                | —                                      | Audit trail (reserved)               |
| orders.dlq           | 2          | orderId       | Order Service    | Manual review                          | Unprocessable order events           |
| payment.dlq          | 2          | orderId       | Payment Service  | Manual review / replay                 | Failed payment events for replay     |

---

## Order Processing

### Happy path

```
 1.  Customer submits order via React frontend
 2.  Gateway validates JWT → injects X-User-Id header
 3.  Order Service fetches real prices from Restaurant Service
 4.  Order saved with status=PENDING, eventId (UUID) assigned
 5.  orders.created published to Kafka (key=orderId)
 6.  Order status → INVENTORY_CHECKING
 7.  Inventory Service consumes → reserves stock with pessimistic lock
 8.  inventory.checked published
 9.  Order status → PAYMENT_PENDING
10.  Payment Service consumes → charges gateway (retry if needed)
11.  payment.completed published
12.  Order status → CONFIRMED
13.  Delivery Service consumes → finds nearest available driver
14.  delivery.assigned published
15.  Order status → DRIVER_ASSIGNED
16.  Driver calls PUT /deliveries/{id}/pickup
17.  delivery.started published → Order status → OUT_FOR_DELIVERY
18.  Driver calls PUT /deliveries/{id}/complete
19.  delivery.completed published → Order status → DELIVERED ✓
20.  Notification Service sends push/email/SMS at steps 5,11,14,17,19
21.  Analytics Service records revenue at step 11
```

### Cancellation paths

**User cancels** (only allowed while status is PENDING or INVENTORY_CHECKING)
```
DELETE /api/orders/{id}
  → Order status → CANCELLED
  → orders.cancelled published
  → Notification Service notifies user
```

**Inventory fails**
```
inventory.failed consumed by:
  → Order Service    → status CANCELLED
  → Notification     → "item unavailable" push
  → Analytics        → records failed order
```

**Payment fails** (all retries exhausted)
```
payment.failed consumed by:
  → Inventory Service → releases reserved stock
  → Order Service     → status CANCELLED
  → Notification      → "payment failed" push + SMS
  → Analytics         → records failed payment
  Raw event also → payment.dlq for manual replay
```

---

## Reliability & Fault Tolerance

### Retry with exponential backoff

The Payment Service retries a failed gateway charge up to 3 times with exponentially increasing delays before giving up.

```
Attempt 1  t = 0s    ──► charge gateway
Attempt 2  t = 2s    ──► charge gateway   (sleep 2s after attempt 1)
Attempt 3  t = 6s    ──► charge gateway   (sleep 4s after attempt 2)
Attempt 4  t = 14s   ──► charge gateway   (sleep 8s after attempt 3)
                                │
                    ┌───────────┴───────────┐
                    │ any attempt succeeds  │ all fail
                    ▼                       ▼
            payment.completed          payment.failed
                                     + payment.dlq
```

The `@Transactional` annotation was deliberately removed from the retry method. Holding a database connection open for 14 seconds (the total retry window) would exhaust the connection pool under any real load.

```java
// PaymentConsumer.java — retry formula
long delay = retryDelayMs * (1L << attempt); // 2000 * 1, 2, 4
Thread.sleep(delay);
```

### Dead Letter Queue

When all retries are exhausted, the raw `InventoryCheckedEvent` is parked in `payment.dlq` intact. This means the full context needed to retry the payment is preserved — you don't need to reconstruct anything.

**Inspecting the DLQ:**
```bash
docker exec -it kafka kafka-console-consumer \
  --bootstrap-server localhost:9092 \
  --topic payment.dlq \
  --from-beginning \
  --max-messages 10
```

**Replaying a DLQ message** (re-routes it back into `inventory.checked` so the payment flow restarts):
```bash
docker exec -it kafka kafka-console-consumer \
  --bootstrap-server localhost:9092 \
  --topic payment.dlq \
  --from-beginning | \
docker exec -i kafka kafka-console-producer \
  --bootstrap-server localhost:9092 \
  --topic inventory.checked
```

### Idempotency

Every Kafka event carries a UUID `eventId`. Before processing any event, each consumer checks the `processed_events` table:

```
Event arrives
      │
      ▼
┌─────────────────────────────────┐
│ SELECT FROM processed_events    │
│ WHERE event_id = ?              │
│   AND consumer_group = ?        │
└────────────┬────────────────────┘
             │
      ┌──────┴──────┐
      │ EXISTS      │ NOT EXISTS
      ▼             ▼
   SKIP IT       Process event
   (return)           │
                      ▼
                  INSERT INTO processed_events
                  (event_id, consumer_group)
```

The unique constraint is on `(event_id, consumer_group)` — not `event_id` alone. This means the same event can be independently processed by the Inventory Service, Payment Service, and Analytics Service without conflict, because each uses its own consumer group name.

---

## Saga / Compensation

This system uses a **choreography-based saga** — there is no central orchestrator. Each service listens for events and reacts independently. When payment fails, the system "undoes" the previous steps through compensating transactions published to Kafka.

```
Payment Service
  │  (all 4 attempts failed)
  ├──► payment.failed ──────────────────────────────────────────┐
  │                                                             │
  └──► payment.dlq (raw event for replay)                      │
                                                               │
                        Consumed by:                           │
                              │                                │
              ┌───────────────┼──────────────────┐            │
              ▼               ▼                  ▼            │
     Inventory Service   Order Service    Notification Svc    │
     releases reserved   status →         sends "payment      │
     stock (rollback)    CANCELLED        failed" push + SMS  │
```

**Tradeoff vs orchestration:** Choreography is simpler — no orchestrator service to build or maintain, and it fits naturally with Kafka's pub/sub model. The cost is that the saga's overall state is distributed across multiple services, making it harder to answer "where is this saga right now?" without querying multiple databases. For a system at this scale, choreography is the right call. A saga orchestrator (like Temporal or Conductor) would add value at significantly higher complexity.

---

## Authentication

```
Client                Gateway              Downstream Service
  │                      │                        │
  │  POST /api/users/login                        │
  │─────────────────────►│                        │
  │                      │── forward ─────────────►
  │◄── JWT token ────────│◄────────────────────────
  │                      │                        │
  │  GET /api/orders      │                        │
  │  Authorization: Bearer <token>                │
  │─────────────────────►│                        │
  │                 validate JWT                  │
  │                 extract userId, role          │
  │                      │── X-User-Id: 42 ───────►
  │                      │── X-User-Email: ... ───►
  │                      │── X-User-Role: ... ────►
  │                      │                        │
  │                      │         process request│
  │◄─────────────────────│◄────────────────────────
```

Downstream services trust the `X-User-Id` header injected by the gateway — they do not re-validate the JWT. This means the gateway is the single authentication boundary.

**Public routes** (no JWT required):
- `POST /api/users/register`
- `POST /api/users/login`
- `GET /api/restaurants/**` (read-only, public menus)
- `POST /api/payments/webhook` (Razorpay webhook — external caller)

**Token details:** Subject = email · Claims = `userId`, `role` · Algorithm = HS256 · Expiry = 24 hours

---

## Observability

### Prometheus

Prometheus scrapes all 9 services every 15 seconds via `/actuator/prometheus`. Access at **http://localhost:9090**.

Key metrics to watch:

| Metric | What it tells you |
|--------|-------------------|
| `kafka_consumer_fetch_manager_records_lag` | Consumer falling behind — messages processing slower than they arrive |
| `spring_kafka_listener_seconds` | Time spent processing each Kafka message |
| `http_server_requests_seconds_count` | Request throughput per service per endpoint |
| `http_server_requests_seconds_max` | Worst-case latency — spikes indicate gateway or DB pressure |
| `jvm_memory_used_bytes` | Heap per service — rising trend signals a memory leak |
| `hikaricp_connections_active` | Active DB connections — near the pool max means retry/backoff is holding connections too long |

### Grafana

Access at **http://localhost:3001** — credentials: `admin / admin`.

Import these dashboards by ID (Dashboards → Import → enter ID):

| Dashboard | ID | Purpose |
|-----------|----|---------|
| JVM Micrometer | `4701` | Heap, GC, threads, CPU per service |
| Kafka Overview | `7589` | Topic throughput, consumer lag, partition offsets |
| Spring Boot Statistics | `6756` | HTTP request rates, error rates, response times |

### Jaeger

Access at **http://localhost:16686**.

To trace a specific order end-to-end:
1. Place an order and note the order ID
2. In Jaeger, select service `order-service` and search by tag `orderId=<id>`
3. The trace shows the full chain: order creation → Kafka publish → inventory check → payment → delivery assignment, with timing for each span

### Kafka UI

Access at **http://localhost:8090**. Shows:
- All topics and their partition offsets
- Consumer groups and per-partition lag
- Individual messages with their keys, values, and headers
- Topic creation and configuration

---

## Technology Stack

| Layer                | Technology                    | Version   | Purpose                                      |
|----------------------|-------------------------------|-----------|----------------------------------------------|
| Frontend             | React + TypeScript            | 18 / 5    | Customer-facing UI                           |
| Build tool           | Vite                          | 5.x       | Fast dev server, no peer dependency issues   |
| API Gateway          | Spring Cloud Gateway          | 2023.0.1  | JWT validation, routing, CORS                |
| Backend              | Spring Boot                   | 3.2.5     | All 8 microservices                          |
| Language             | Java                          | 21        | Records, pattern matching, virtual threads   |
| Message broker       | Apache Kafka                  | 7.6.0     | All inter-service communication              |
| Kafka mode           | KRaft                         | —         | No Zookeeper required                        |
| Database             | PostgreSQL                    | 16        | All persistent data (shared instance)        |
| Cache                | Redis                         | 7          | Session storage, caching                    |
| ORM                  | Spring Data JPA + Hibernate   | —         | Database access layer                        |
| Authentication       | JWT (jjwt 0.12.5)             | HS256     | Stateless auth                               |
| Payment gateway      | Razorpay Java SDK             | 1.4.3     | Real payment integration (switchable)        |
| Monitoring           | Prometheus + Grafana          | latest    | Metrics collection and dashboards            |
| Tracing              | OpenTelemetry + Jaeger        | latest    | Distributed request tracing                  |
| Containerisation     | Docker + Docker Compose       | v2        | Full stack deployment                        |
| Kafka UI             | provectuslabs/kafka-ui        | latest    | Topic and message inspection                 |

---

## Project Structure

```
food-delivery-system/
│
├── docker-compose.yml          # Full 15-container stack
├── .env                        # Secrets and config (copy from .env.example)
├── pom.xml                     # Parent Maven POM
│
├── common-lib/                 # Shared across all services
│   └── src/main/java/com/fooddelivery/common/
│       ├── events/             # All Kafka event classes + KafkaTopics constants
│       └── dto/                # ApiResponse<T> wrapper
│
├── gateway/                    # API Gateway (Spring Cloud Gateway)
│   └── src/main/java/.../gateway/
│       └── filter/AuthFilter.java   # JWT validation + header injection
│
├── services/
│   ├── user-service/           # Port 8081
│   ├── restaurant-service/     # Port 8082
│   ├── order-service/          # Port 8083
│   ├── inventory-service/      # Port 8084
│   ├── payment-service/        # Port 8085
│   ├── delivery-service/       # Port 8087
│   ├── notification-service/   # Port 8088
│   └── analytics-service/      # Port 8089
│
│   Each service follows this internal layout:
│   └── src/main/java/com/fooddelivery/{service}/
│       ├── controller/         # REST endpoints
│       ├── service/            # Business logic
│       ├── repository/         # Spring Data JPA repos
│       ├── entity/             # JPA entities
│       ├── dto/                # Request/response objects
│       ├── kafka/
│       │   ├── producer/       # Kafka publishers
│       │   └── consumer/       # @KafkaListener handlers
│       ├── config/             # KafkaConfig, AppConfig, SecurityConfig
│       └── exception/          # GlobalExceptionHandler
│
├── frontend/                   # React + TypeScript (Vite)
│   └── src/
│       ├── pages/              # LoginPage, RegisterPage, HomePage,
│       │                       # RestaurantPage, OrdersPage, OrderDetailPage
│       ├── hooks/              # useAuth (JWT state management)
│       └── services/           # api.ts (Axios client for all services)
│
├── monitoring/
│   ├── prometheus/
│   │   └── prometheus.yml      # Scrape config for all 9 services
│   └── grafana/
│       └── provisioning/       # Auto-provisioned datasource + dashboards
│
├── scripts/
│   └── init-db.sql             # All table schemas + seed data (restaurants, menu, inventory)
│
└── docs/
    ├── architecture.md         # Detailed architecture notes
    └── razorpay-setup.md       # Step-by-step Razorpay integration guide
```

---

## Setup

### Prerequisites

| Requirement | Minimum |
|-------------|---------|
| Docker Desktop | 4.0+ |
| RAM allocated to Docker | 4 GB |
| Free disk space | 5 GB (images + volumes) |

Ports that must be free before starting:

```
3000  Frontend
8080  API Gateway
8081-8089  Microservices
8090  Kafka UI
9090  Prometheus
3001  Grafana
16686 Jaeger
5432  PostgreSQL
6379  Redis
```

### 1. Clone the repository

```bash
git clone [https://github.com/your-username/food-delivery-system.git](https://github.com/Ironfist007/Food_Deivery_system.git)
cd food-delivery-system
```

### 2. Configure environment variables

```bash
cp .env.example .env
```

Open `.env` and fill in the required values:

```env
# Required
JWT_SECRET=mySecretKey12345678901234567890123456789012

# Optional — only needed if switching from mock to real Razorpay
RAZORPAY_KEY_ID=rzp_test_xxxxxxxxxxxxxxxx
RAZORPAY_KEY_SECRET=xxxxxxxxxxxxxxxxxxxxxxxx
RAZORPAY_WEBHOOK_SECRET=your_webhook_secret_here

# Optional — only needed if you want real email notifications
SMTP_HOST=smtp.gmail.com
SMTP_PORT=587
SMTP_USER=noreply@yourapp.com
SMTP_PASS=your-app-password
```

### 3. Start the stack

```bash
docker compose up -d
```

The first run downloads all images and builds all service JARs inside Docker — this takes 10–15 minutes depending on your connection. Subsequent starts use the build cache and take under 2 minutes.

### 4. Verify everything is running

```bash
docker compose ps
```

All containers should show `running` or `Up`. Check that Kafka topics were created:

```bash
docker exec kafka kafka-topics --bootstrap-server localhost:9092 --list
```

You should see all 13 topics listed.

### 5. Smoke test

```bash
# Register a user — should return 201 with a JWT token
curl -s -X POST http://localhost:8080/api/users/register \
  -H "Content-Type: application/json" \
  -d '{"name":"Test User","email":"test@example.com","password":"password123"}' | jq .

# Get restaurants — should return the 3 seeded restaurants
curl -s http://localhost:8080/api/restaurants | jq .data
```

### 6. Access the application

| URL | What |
|-----|------|
| http://localhost:3000 | React frontend |
| http://localhost:8090 | Kafka UI (topics, messages, consumer lag) |
| http://localhost:3001 | Grafana (admin / admin) |
| http://localhost:9090 | Prometheus |
| http://localhost:16686 | Jaeger tracing |

### Stopping

```bash
docker compose down          # stop containers, keep volumes
docker compose down -v       # stop containers and delete all data
```

---

## API Documentation

### Authentication

All protected endpoints require a `Bearer` token in the `Authorization` header. The token is returned by `/register` and `/login`.

### User Service — port 8081

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| POST | `/api/users/register` | No | Register new user (optional address in body) |
| POST | `/api/users/login` | No | Login, returns JWT |
| GET | `/api/users/profile/{userId}` | Yes | Get user profile with addresses |
| PUT | `/api/users/profile/{userId}` | Yes | Update name / phone |
| POST | `/api/users/{userId}/addresses` | Yes | Add delivery address |
| GET | `/api/users/{userId}/addresses` | Yes | List all addresses |

### Restaurant Service — port 8082

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| GET | `/api/restaurants` | No | List all active restaurants (filter by `?city=` or `?cuisine=`) |
| GET | `/api/restaurants/{id}` | No | Get restaurant by ID |
| GET | `/api/restaurants/{id}/menu` | No | Get available menu items |
| GET | `/api/restaurants/menu-item/{menuItemId}` | No | Get single menu item (used internally by Order Service) |
| POST | `/api/restaurants` | Yes | Create restaurant |
| PUT | `/api/restaurants/{id}` | Yes | Update restaurant |
| POST | `/api/restaurants/{restaurantId}/menu` | Yes | Add menu item |

### Order Service — port 8083

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| POST | `/api/orders` | Yes | Place a new order (triggers Kafka chain) |
| GET | `/api/orders/{orderId}` | Yes | Get order by ID |
| GET | `/api/orders/user/{userId}` | Yes | Get all orders for a user |
| DELETE | `/api/orders/{orderId}` | Yes | Cancel order (only while PENDING or INVENTORY_CHECKING) |

### Payment Service — port 8085

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| GET | `/api/payments/order/{orderId}` | Yes | Get payment status for an order |
| GET | `/api/payments/{paymentId}` | Yes | Get payment by ID |
| POST | `/api/payments/webhook` | No | Razorpay webhook (HMAC-SHA256 verified) |

### Delivery Service — port 8087

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| GET | `/api/deliveries/order/{orderId}` | Yes | Get delivery status for an order |
| PUT | `/api/deliveries/{deliveryId}/pickup` | Yes | Mark order picked up (publishes delivery.started) |
| PUT | `/api/deliveries/{deliveryId}/complete` | Yes | Mark order delivered (publishes delivery.completed) |

### Analytics Service — port 8089

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| GET | `/api/analytics/summary` | Yes | Total counts by event type |
| GET | `/api/analytics/revenue?from=&to=` | Yes | Revenue report for date range |
| GET | `/api/analytics/top-restaurants` | Yes | Restaurants ranked by completed orders |
| GET | `/api/analytics/today` | Yes | Today's revenue per restaurant |

---

## Testing

### End-to-end walkthrough (PowerShell)

Run this sequence to drive a complete order through the system:

```powershell
$BASE = "http://localhost:8080"

# 1. Register
$reg = Invoke-RestMethod -Uri "$BASE/api/users/register" `
  -Method POST -ContentType "application/json" `
  -Body '{"name":"Arjun Kumar","email":"arjun@example.com","password":"password123",
          "phone":"9876543210",
          "address":{"street":"12 MG Road","city":"Hyderabad","pincode":"500001","label":"HOME"}}'
$token   = $reg.data.token
$userId  = $reg.data.user.id
$headers = @{ Authorization = "Bearer $token" }
Write-Host "Registered userId=$userId"

# 2. Browse restaurants
$restaurants = Invoke-RestMethod -Uri "$BASE/api/restaurants" -Headers $headers
$restaurantId = $restaurants.data[0].id
Write-Host "Using restaurant id=$restaurantId"

# 3. Get menu
$menu       = Invoke-RestMethod -Uri "$BASE/api/restaurants/$restaurantId/menu" -Headers $headers
$menuItemId = $menu.data[0].id
Write-Host "Ordering menu item id=$menuItemId"

# 4. Get address
$addrs     = Invoke-RestMethod -Uri "$BASE/api/users/$userId/addresses" -Headers $headers
$addressId = $addrs.data[0].id
Write-Host "Delivering to address id=$addressId"

# 5. Place order
$order = Invoke-RestMethod -Uri "$BASE/api/orders" -Method POST -Headers $headers `
  -ContentType "application/json" `
  -Body "{`"restaurantId`":$restaurantId,`"deliveryAddressId`":$addressId,
          `"items`":[{`"menuItemId`":$menuItemId,`"quantity`":2}]}"
$orderId = $order.data.id
Write-Host "Order placed id=$orderId — watch Kafka UI at http://localhost:8090"

# 6. Poll order status (Kafka chain runs async — wait a few seconds)
Start-Sleep -Seconds 5
$status = Invoke-RestMethod -Uri "$BASE/api/orders/$orderId" -Headers $headers
Write-Host "Order status: $($status.data.status)"

# 7. Check payment
$payment = Invoke-RestMethod -Uri "$BASE/api/payments/order/$orderId" -Headers $headers
Write-Host "Payment status: $($payment.data.status)"

# 8. Advance delivery (get delivery ID first)
$delivery   = Invoke-RestMethod -Uri "$BASE/api/deliveries/order/$orderId" -Headers $headers
$deliveryId = $delivery.data.id

Start-Sleep -Seconds 2
Invoke-RestMethod -Uri "$BASE/api/deliveries/$deliveryId/pickup" -Method PUT -Headers $headers
Write-Host "Order picked up"

Start-Sleep -Seconds 3
Invoke-RestMethod -Uri "$BASE/api/deliveries/$deliveryId/complete" -Method PUT -Headers $headers
Write-Host "Order delivered"

# 9. Confirm final status
$final = Invoke-RestMethod -Uri "$BASE/api/orders/$orderId" -Headers $headers
Write-Host "Final order status: $($final.data.status)"
```

### Testing failure paths

**Force payment failure** (set mock success threshold to 0% so all charges fail):

In `services/payment-service/src/main/java/com/fooddelivery/paymentservice/service/PaymentGateway.java`, change:
```java
boolean success = Math.random() > 0.2;   // original — 80% success
boolean success = Math.random() > 1.1;   // always fails
```
Rebuild and restart: `docker compose up -d --build payment-service`

Place an order and watch:
- `payment.failed` appear in Kafka UI after ~14 seconds (4 attempts × backoff)
- `payment.dlq` receive the raw event
- Order status move to `CANCELLED`
- Inventory stock released back

**Inspect the DLQ:**
```powershell
docker exec -it kafka kafka-console-consumer `
  --bootstrap-server localhost:9092 `
  --topic payment.dlq `
  --from-beginning `
  --max-messages 5
```

---

## Scalability

**Horizontal scaling of consumers** — Kafka distributes partitions across all instances in the same consumer group automatically. To run two instances of the Inventory Service:

```yaml
# docker-compose.yml
inventory-service:
  deploy:
    replicas: 2
```

With 4 partitions per topic and 2 consumer instances, each instance handles 2 partitions — halving processing time under load. Adding more instances beyond the partition count gives no benefit (idle consumers), so partition count is the ceiling for parallelism.

**OrderId partitioning guarantees ordering.** All events for a given order always land in the same partition, and a single consumer always processes that partition. This means events for order #42 are always processed in the sequence they were published — no race condition between inventory check and payment.

**Stateless services scale freely.** Each Spring Boot service holds no in-memory state between requests. Redis handles sessions and caching. All state is in PostgreSQL. Any number of replicas can run simultaneously.

**Consumer lag is the leading indicator.** When lag grows on any consumer group, add replicas of that service. Prometheus metric: `kafka_consumer_fetch_manager_records_lag`.

---

## Design Decisions

### Choreography over orchestration

Services react to events independently with no central coordinator. This fits naturally with Kafka and keeps each service deployable and testable in isolation. The tradeoff is that the saga's overall state is not visible in one place — you need to query multiple services to answer "where is order #42 right now?" The Order Service partially solves this by consuming status events from all downstream topics and maintaining a single `status` field, giving the frontend a consistent view.

### Shared database, separate logical schemas

All services share one PostgreSQL instance. In a production system at scale, each service would own a private database — this prevents one service's slow query from degrading another's, and allows independent scaling of storage. For a portfolio project, a shared instance reduces operational overhead dramatically without changing the code patterns that matter (no cross-service joins, no shared tables, each service owns its tables exclusively).

### Mock gateway with real Razorpay switchover

The `payment.mock-gateway` flag in `application.yml` lets the system run end-to-end without any external dependencies. Switching to real Razorpay requires one config change and a webhook URL — no code changes. The mock uses `Math.random() > 0.2` to simulate realistic failure rates, making it possible to test the retry and DLQ paths without needing a real payment failure.

### KRaft over Zookeeper

Kafka runs in KRaft mode (no Zookeeper). Zookeeper was deprecated in Kafka 3.x and removed in 4.x. KRaft reduces the container count by one, eliminates Zookeeper-specific configuration, and simplifies the startup dependency chain. The `CLUSTER_ID` environment variable seeds the KRaft metadata quorum.

### No type headers initially — switched to enabled

Kafka's `JsonDeserializer` needs to know which Java class to deserialize a message into. The initial design used `spring.json.add.type.headers: false`, which required each consumer to have a hardcoded default type — causing deserialization failures when the same topic was consumed by services expecting different event types. Switching to `spring.json.add.type.headers: true` embeds the class name in the Kafka message header, letting the deserializer resolve the correct type automatically regardless of which service is consuming.

---

## Future Improvements

- **WebSocket live tracking** — push driver location updates to the frontend in real time using Spring WebSocket + STOMP, eliminating the current polling approach in `OrderDetailPage`
- **Confluent Schema Registry** — enforce Avro schemas for all Kafka events, preventing producers from publishing events that break consumers on schema changes
- **Kubernetes Helm charts** — migrate from Docker Compose to a Helm chart for production deployment, with horizontal pod autoscaling keyed on Kafka consumer lag
- **Driver mobile app** — a React Native or Flutter app with GPS location sharing, replacing the current manual `PUT /deliveries/{id}/pickup` REST calls
- **Coupon service** — dedicated service managing discount codes with usage limits, integrated into the Order Service price calculation
- **Recommendation engine** — consume the analytics event stream to build per-user order history and serve personalised restaurant recommendations
- **Stripe as a second gateway** — add Stripe alongside Razorpay with a strategy pattern in `PaymentGateway`, enabling gateway failover if one provider has an outage
- **Event sourcing for order history** — store every state transition as an immutable event rather than overwriting the `status` column, enabling full audit trail and time-travel debugging
- **OpenTelemetry propagation** — inject trace context into Kafka message headers so a single Jaeger trace spans the full order chain across all services, rather than producing separate traces per service
