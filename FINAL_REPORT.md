# Final Report — Order Processing and Refund API

## 1. Overview

The complete order processing and refund flow specified in the assessment has been
implemented and verified end-to-end (automated tests + a live smoke run against
PostgreSQL). Because the referenced *starter repository* was not present, the
authentication (JWT, `USER`/`ADMIN`) and product scope were also implemented from
scratch so the application is fully runnable.

- **Language / build:** Java 21, Maven, Spring Boot 3.4.2
- **Database:** PostgreSQL + Flyway
- **Tests:** 20 automated tests, all passing (all 13 mandatory cases covered + auth/extras + concurrency bonus)

---

## 2. Completed requirements

### Domain & database
- ✅ Flyway migrations for `orders`, `order_items`, all required indexes, and an
  `order_code_seq` sequence (plus `users`/`products` baseline).
- ✅ `Order` and `OrderItem` entities with a `@OneToMany` (cascade + orphan removal) relationship.
- ✅ `OrderStatus` and `PaymentStatus` enums; `OrderStatus` encodes the allowed transitions.
- ✅ `BigDecimal` for every monetary value (columns `DECIMAL(12,2)`).

### Order APIs
- ✅ Create Order (`POST /api/v1/orders`)
- ✅ List My Orders (`GET /api/v1/orders?page&size`) — newest first, size capped at 50.
- ✅ Get My Order Detail (`GET /api/v1/orders/{id}`) — 404 for missing **or** other users' orders.
- ✅ Mock Payment (`PUT /api/v1/orders/{id}/pay`)
- ✅ Cancel Order (`PUT /api/v1/orders/{id}/cancel`) — restores stock, refunds if paid.
- ✅ Admin Update Status (`PUT /api/v1/admin/orders/{id}/status`) — validated transitions.
- ✅ Request/response DTOs everywhere; entities are never returned from controllers.
- ✅ Current user id always taken from the authentication context; never from the client.

### Stock, refund & transactions
- ✅ `@Transactional` on create, pay, cancel, and admin-status flows (service layer).
- ✅ Product IDs sorted ascending before locking.
- ✅ `PESSIMISTIC_WRITE` lock via `ProductRepository.findAllByIdForUpdate`.
- ✅ All items validated before any stock is mutated.
- ✅ Whole order rolls back when a single item fails (single transaction).
- ✅ Stock restored exactly once on cancellation (guarded by the status check).
- ✅ Refund only for `PAID` orders; repeated pay/cancel/refund rejected with business errors.

### Security
- ✅ USER can view/cancel/pay only their own orders.
- ✅ USER cannot access Admin APIs (403 `ACCESS_DENIED`).
- ✅ ADMIN role required for status updates and product creation.
- ✅ Inaccessible order returns `404` (`ORDER_NOT_FOUND`) — never leaks ownership.

### Error handling & documentation
- ✅ Bean Validation on request DTOs.
- ✅ Global exception handling (`@RestControllerAdvice`) with the required response shape
  and all specified `ErrorCode`s; stack traces never exposed.
- ✅ Swagger/OpenAPI with a bearer-JWT scheme.
- ✅ README with run/test instructions; Postman collection included.

---

## 3. Partially completed / deviations

- **`EMPTY_ORDER_ITEMS` vs `VALIDATION_ERROR`.** The `items` field is validated for
  *presence* (`@NotNull`) by Bean Validation, while an *empty list* is rejected in the
  service with the dedicated `EMPTY_ORDER_ITEMS` code, so both codes are reachable and
  distinct, as the spec's error table implies.
- **Product creation** is exposed as an ADMIN-only endpoint (the assessment assumed it
  already existed). It is intentionally minimal.

## 4. Unfinished requirements

- None of the in-scope requirements are unfinished. Out-of-scope items (cart, Redis,
  RabbitMQ, real payment gateway, email, shipping, registration) were intentionally not
  implemented, per the specification.

---

## 5. Transaction design

Each state-changing use case is a single service-layer transaction; controllers contain
no business logic and open no transactions.

**Create order** (`OrderService.createOrder`, `@Transactional`):
1. Structural validation (non-empty items, no duplicate product IDs, positive quantities).
2. Sort product IDs ascending.
3. Lock those products `FOR UPDATE`.
4. Validate **all** items (existence, active, sufficient stock) *before* any mutation.
5. Reduce stock, snapshot `productName`/`unitPrice` into `order_items`, compute totals.
6. Persist the order; commit. Any failure at any step rolls back the entire operation,
   so partial stock reduction is impossible.

**Cancel / admin-cancel** (`@Transactional`): load (with ownership check for the user
flow) → verify cancellation is allowed → lock products ascending → restore stock → mark
`CANCELLED` → refund if `PAID` → commit.

Read endpoints use `@Transactional(readOnly = true)`, and `open-in-view` is disabled so
lazy associations are resolved deliberately inside the transaction.

---

## 6. Locking design

Overselling is prevented with **database pessimistic write locks**, not application locks:

```java
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("SELECT p FROM Product p WHERE p.id IN :ids ORDER BY p.id ASC")
List<Product> findAllByIdForUpdate(Collection<Long> ids);
```

- Concurrent transactions touching the same product **serialize** on that row: the
  second waits until the first commits, then re-reads the committed stock, so the
  stock check and decrement are effectively atomic. Stock can never go negative because
  every item is validated (`stock >= quantity`) while the row is locked, before any
  decrement.
- Product IDs are always **sorted ascending before locking** in every flow (create and
  cancel). Acquiring locks in a single global order removes the circular-wait condition
  and thus prevents deadlocks when two orders share an overlapping product set.
- `synchronized` is deliberately **not** used: it only guards a single JVM and would fail
  across multiple application instances, whereas the row lock is enforced by the database
  for all instances.

---

## 7. Refund behavior (mock)

The refund is an internal, mock process — no external gateway.

- Refund happens only as part of cancelling a `PAID` order (user cancel of a paid pending
  order, or admin transition to `CANCELLED`).
- On refund: `paymentStatus` → `REFUNDED` and `refundedAt` is stamped, in the same
  transaction that restores stock and sets `status = CANCELLED`.
- **Idempotency / no double refund or double restore:** cancellation is only allowed from
  a non-terminal state. Once an order is `CANCELLED`, any repeated cancel is rejected
  (`ORDER_CANNOT_BE_CANCELLED` for users, `INVALID_STATUS_TRANSITION` for admin), so stock
  is never restored twice and the refund never runs twice. An `UNPAID` order that is
  cancelled is **not** refunded (stays `UNPAID`).

---

## 8. Test summary

Run with `mvn test` (Testcontainers) or against a local DB via
`-Dtest.db.url=...` (see README §7). **20 tests, all green.**

| # | Test | Verifies |
|---|---|---|
| 1 | `createOrderReducesStock` | successful creation + stock decremented + totals |
| 2 | `rejectEmptyItemList` | `EMPTY_ORDER_ITEMS` (400) |
| 3 | `rejectDuplicateProductIds` | `DUPLICATE_PRODUCT` (400) |
| 4a | `rejectMissingProduct` | `PRODUCT_NOT_FOUND` (404) |
| 4b | `rejectInactiveProduct` | `PRODUCT_NOT_ACTIVE` (409) |
| 5 | `rejectInsufficientStock` | `INSUFFICIENT_STOCK` (409), stock unchanged |
| 6 | `rollbackAllWhenOneItemFails` | full rollback; no order; both stocks unchanged |
| 7 | `useDatabasePrice` | DB price/name used; client-supplied price/name ignored |
| 8 | `rejectAccessToOtherUsersOrder` | other user's order → 404 |
| 9 | `cancelUnpaidOrderRestoresStock` | `CANCELLED`, stock restored, stays `UNPAID` |
| 10 | `cancelPaidOrderRefunds` | `CANCELLED` + `REFUNDED` + `refundedAt`, stock restored |
| 11 | `rejectRepeatedCancellation` | second cancel → 409, stock not restored again |
| 12 | `rejectInvalidStatusTransition` | skipped transition → `INVALID_STATUS_TRANSITION` |
| 12b | `adminValidTransition` | `PENDING → CONFIRMED` succeeds |
| 13 | `rejectUserAccessToAdminApi` | USER → admin API → 403 `ACCESS_DENIED` |
| Bonus | `concurrentOrdersNeverOversell` | 10 concurrent orders, stock 5 → exactly 5 succeed, final stock 0, never negative |

Plus 4 authentication tests (`AuthIntegrationTest`): login success, wrong-password → 401,
anonymous access → 401, and a valid token authorizing a protected call.

All mandatory cases from spec §11 are covered.

---

## 9. Known issues / notes

- **Windows + Docker Desktop:** the bundled in-JVM Docker client used by Testcontainers
  cannot connect to some Docker Desktop named-pipe builds (it always targets
  `//./pipe/docker_engine`, which can return an empty stub with HTTP 400). The suite was
  therefore verified against a local PostgreSQL via the `-Dtest.db.url` override; on
  Linux/macOS/CI the default Testcontainers path works unchanged. See README §7.
- **JDK 25 runtime:** although bytecode targets Java 21, the machine runs JDK 25. Hibernate's
  ByteBuddy is enabled for newer JDKs via `net.bytebuddy.experimental=true` (set in
  `main()` and in the Surefire `argLine`). Running on JDK 21 needs neither.
- **Lombok on JDK 25:** the version Spring Boot manages (1.18.36) does not run its annotation
  processor on JDK 25, so Lombok is pinned to **1.18.46** and registered explicitly via the
  compiler plugin's `annotationProcessorPaths` (since JDK 21+, javac no longer auto-runs
  classpath-only processors).
- The JWT secret in `application.properties` is a demo value and must be overridden
  (`JWT_SECRET`) in any real deployment.

---

## 10. Review questions — short answers

1. **Why `@Transactional` on create?** Validation, stock decrement, and order/item
   persistence must be atomic; any failure must roll back all stock changes.
2. **Why load price from the DB?** Prevents client price tampering and keeps the charged
   amount authoritative; the client only sends product id + quantity.
3. **How does pessimistic locking prevent overselling?** Concurrent transactions serialize
   on the locked product rows, so each sees committed stock before decrementing.
4. **Why sort product IDs before locking?** A consistent global lock order eliminates
   circular waits and thus deadlocks.
5. **Why isn't `synchronized` enough?** It only guards one JVM; multiple instances would
   still oversell. The database lock is authoritative across all instances.
6. **How is full rollback guaranteed?** All work runs in one transaction; validating every
   item before mutating, plus rollback on exception, means one bad item voids everything.
7. **How are repeated cancel/refund prevented?** Cancellation is only valid from a
   non-terminal status; a `CANCELLED` order rejects further cancels, so stock/refund run once.
8. **Why snapshot name/price in `OrderItem`?** Orders must reflect the price/name at
   purchase time, independent of later product edits.
9. **How is ownership validated?** Reads/mutations use `findByIdAndUserId(id, currentUserId)`.
10. **Why 404 for an inaccessible order?** Returning 403 would reveal that the order exists;
    404 avoids leaking existence/ownership.
11. **Why `BigDecimal`?** `double`/`float` introduce rounding errors unacceptable for money.
12. **Where are transaction boundaries and why?** In the service layer, keeping controllers
    thin and ensuring the whole business operation commits or rolls back as a unit.
