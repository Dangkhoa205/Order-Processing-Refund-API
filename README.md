# Order Processing and Refund API

A backend REST API for e-commerce order processing, built with **Spring Boot 3.4 / Java 21**.
It implements the complete order lifecycle: creation with safe stock reservation,
listing, detail, mock payment, cancellation with stock restoration, mock refund, and
administrative status management — all protected by JWT authentication, role-based
authorization, and ownership checks.

> This project was implemented from scratch for the *Order Processing and Refund API*
> final assessment, including the authentication and product scope that the assessment
> assumed was pre-provided.

---

## 1. Tech stack

| Concern | Choice |
|---|---|
| Language / runtime | Java 21 (bytecode); runs on JDK 17+ |
| Framework | Spring Boot 3.4.2 (Web, Data JPA, Security, Validation) |
| Database | PostgreSQL |
| Migrations | Flyway |
| Auth | JWT (jjwt) — stateless bearer tokens |
| Docs | springdoc-openapi (Swagger UI) |
| Build | Maven |
| Boilerplate | Lombok (`@Getter/@Setter/@RequiredArgsConstructor/@Slf4j`) |
| Tests | JUnit 5, Spring Boot Test, MockMvc, Testcontainers (PostgreSQL) |

Monetary values use `BigDecimal` throughout. Dependencies are injected via constructors
(Lombok `@RequiredArgsConstructor` — no field injection). Business logic lives in the
service layer; controllers never touch persistence or return JPA entities.

---

## 2. Prerequisites

- **JDK 21+** (developed/verified on JDK 25).
- **Maven 3.9+** (or use the bundled `mvnw` if present).
- **PostgreSQL 14+** running locally (or reachable), *or* **Docker** (for the
  Testcontainers-based test suite).

---

## 3. Database setup

The application connects to a database named `order_api` by default. Create it once:

```sql
CREATE DATABASE order_api;
```

Flyway automatically creates all tables, indexes, and the order-code sequence on startup
(`src/main/resources/db/migration`). You do **not** need to create tables manually.

The datasource is configured in `src/main/resources/application.properties`
(`jdbc:postgresql://localhost:5432/order_api`, user/password `postgres`/`postgres`) —
edit that file if your PostgreSQL differs. A few settings are also env-overridable:

| Variable | Default |
|---|---|
| `JWT_SECRET` | a demo Base64 secret (override in production) |
| `JWT_EXPIRATION_MS` | `86400000` (24h) |
| `SERVER_PORT` | `8080` |

---

## 4. Running the application

```bash
# from the project root
mvn spring-boot:run
```

Or build and run the jar:

```bash
mvn clean package -DskipTests
java -jar target/order-processing-refund-api-1.0.0.jar
```

On first start, a `DataInitializer` seeds two demo users and a few demo products
(only when they do not already exist, and never under the `test` profile):

| Username | Password | Role |
|---|---|---|
| `admin` | `password123` | `ADMIN` |
| `user`  | `password123` | `USER` |

### Swagger / OpenAPI

Once running:

- Swagger UI: <http://localhost:8080/swagger-ui.html>
- OpenAPI JSON: <http://localhost:8080/v3/api-docs>

Click **Authorize** in Swagger UI and paste a JWT (see below) to call secured endpoints.

---

## 5. Quick API walkthrough

```bash
BASE=http://localhost:8080

# 1) Log in (USER)
TOKEN=$(curl -s -X POST $BASE/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"user","password":"password123"}' | jq -r .accessToken)

# 2) Create an order
curl -X POST $BASE/api/v1/orders \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"shippingAddress":"123 Nguyen Tat Thanh","note":"Call first",
       "items":[{"productId":1,"quantity":2}]}'

# 3) List my orders
curl "$BASE/api/v1/orders?page=0&size=10" -H "Authorization: Bearer $TOKEN"

# 4) Pay, then cancel (triggers mock refund)
curl -X PUT $BASE/api/v1/orders/1/pay    -H "Authorization: Bearer $TOKEN"
curl -X PUT $BASE/api/v1/orders/1/cancel -H "Authorization: Bearer $TOKEN"
```

A ready-to-import **Postman collection** is provided at
[`postman/Order-API.postman_collection.json`](postman/Order-API.postman_collection.json).
It auto-captures tokens and ids between requests.

---

## 6. API summary

| Method | Path | Role | Description |
|---|---|---|---|
| POST | `/api/v1/auth/login` | public | Obtain a JWT |
| GET | `/api/v1/products?active&page&size` | USER/ADMIN | List products (optional `active` filter) |
| GET | `/api/v1/products/{id}` | USER/ADMIN | Get a product by id (404 if missing) |
| POST | `/api/v1/products` | ADMIN | Create a product |
| POST | `/api/v1/orders` | USER | Create an order |
| GET | `/api/v1/orders?page&size` | USER | List my orders (newest first, size ≤ 50) |
| GET | `/api/v1/orders/{id}` | USER | My order detail (404 if not mine) |
| PUT | `/api/v1/orders/{id}/pay` | USER | Mock payment |
| PUT | `/api/v1/orders/{id}/cancel` | USER | Cancel + restore stock (+ refund if paid) |
| PUT | `/api/v1/admin/orders/{id}/status` | ADMIN | Update status (validated transition) |

Error responses follow a consistent shape with a stable `code` (see `ErrorCode`):

```json
{
  "timestamp": "2026-08-11T10:15:30",
  "status": 409,
  "error": "Conflict",
  "code": "INSUFFICIENT_STOCK",
  "message": "Product 1 has only 2 items remaining",
  "path": "/api/v1/orders",
  "fieldErrors": []
}
```

---

## 7. Running the tests

The suite has **20 tests**: all mandatory assessment cases, authentication tests, and the
concurrency bonus (10 simultaneous orders against stock 5 → at most 5 succeed, stock never
negative).

### Option A — Testcontainers (default, recommended for CI / Linux / macOS)

Requires a working Docker daemon reachable by the JVM Docker client:

```bash
mvn test
```

An ephemeral PostgreSQL container is started automatically; no local DB needed.

> **Windows note:** some Docker Desktop builds expose a named pipe that the bundled
> in-JVM Docker client cannot use (it always targets `//./pipe/docker_engine`, which
> may return an empty stub). If `mvn test` reports *"Could not find a valid Docker
> environment"*, use Option B below (or enable *Settings → General → Expose daemon on
> tcp://localhost:2375* and set `DOCKER_HOST=tcp://localhost:2375`).

### Option B — Existing local PostgreSQL (no Docker)

Create a throwaway test database once, then point the tests at it:

```sql
CREATE DATABASE order_api_test;
```

```bash
mvn test \
  -Dtest.db.url=jdbc:postgresql://localhost:5432/order_api_test \
  -Dtest.db.username=postgres \
  -Dtest.db.password=postgres
```

Both options exercise **real** PostgreSQL pessimistic locking, so the concurrency
guarantees are genuinely verified.

---

## 8. Project structure

```
src/main/java/com/example/app
├── order/                     # assessment focus — layered by responsibility
│   ├── controller/            # OrderController, AdminOrderController
│   ├── dto/
│   │   ├── request/           # CreateOrderRequest, OrderItemRequest, UpdateOrderStatusRequest
│   │   └── response/          # OrderResponse, OrderItemResponse
│   ├── entity/                # Order, OrderItem
│   ├── enums/                 # OrderStatus, PaymentStatus
│   ├── mapper/                # OrderMapper
│   ├── repository/            # OrderRepository (JOIN FETCH for detail)
│   └── service/               # OrderService, OrderCodeGenerator
├── common/
│   ├── exception/             # ErrorCode, BusinessException, GlobalExceptionHandler
│   └── dto/                   # ErrorResponse (with nested FieldErrorDetail)
├── auth/                      # login endpoint + DTOs
├── security/                  # JWT service, filter, SecurityConfig, principal, REST error handlers
├── user/                      # User entity, Role, repository
├── product/                   # Product entity (+ pessimistic-lock query), create API
└── config/                    # OpenAPI config, DataInitializer (seed data)

src/main/resources/db/migration
├── V1__create_users_and_products.sql
└── V2__create_orders.sql
```

> The `order` and `common` modules follow the requested layered package layout. The
> supporting scope (`auth`, `user`, `product`, `security`, `config`) is organized as
> feature packages.

See [`FINAL_REPORT.md`](FINAL_REPORT.md) for the transaction/locking/refund design and a
requirements completion summary.

Link video: https://fptsoftware362-my.sharepoint.com/:f:/g/personal/khoahd19_fpt_com/IgCtXNR9mYFASLslYP3_zNPgAY2B7NatAoZjcxZk9DSJvrA?e=Wnhbky