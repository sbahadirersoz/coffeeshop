# kitchen-service + RabbitMQ Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A kitchen-service that turns placed orders into kitchen tickets and reports "preparing" / "ready" back to order-service, with RabbitMQ as the only link between the two.

**Architecture:** Both services keep the hexagonal layout of order-service. Aggregates collect domain events; the repository adapter hands them to Spring's `ApplicationEventPublisher` on save; a `@TransactionalEventListener(AFTER_COMMIT)` sends them to RabbitMQ. Each service reads one queue and picks the message type from the routing key.

**Tech Stack:** Java 25, Spring Boot 4.1, Spring AMQP (`spring-boot-starter-amqp`), RabbitMQ 4, PostgreSQL 17, Flyway, JUnit 5, Mockito, Testcontainers 2, Awaitility.

**Spec:** `docs/superpowers/specs/2026-12-10-kitchen-service-design.md`

## Global Constraints

- Exchange `coffeeshop.events` (topic, durable). Routing keys `order.placed`, `order.cancelled`, `kitchen.preparing`, `kitchen.ready`.
- Queues (durable): `kitchen.order-events` bound to `order.*` (declared by kitchen-service), `order.kitchen-events` bound to `kitchen.*` (declared by order-service). Both services declare the exchange.
- Message JSON: `{"orderId","tableNo","lines":[{"name","quantity"}]}` for `order.placed`; `{"orderId"}` for the other three. No shared Java classes: each service has its own records under `infrastructure/messaging/messages`.
- `spring.rabbitmq.listener.simple.default-requeue-rejected: false` in both services. A listener exception drops the message (logged), never loops.
- A message the domain rejects (bad transition, unknown id) is logged at WARN and acknowledged: the listener does not throw.
- Listener: one `@RabbitListener` method per queue, parameter `org.springframework.amqp.core.Message`; `switch` on `message.getMessageProperties().getReceivedRoutingKey()`; body read with Spring's Jackson `JsonMapper` bean into the local record. Unknown routing key: WARN and ack.
- Publisher: `RabbitTemplate.convertAndSend(exchange, routingKey, record)` with Spring AMQP's Jackson 3 JSON converter registered as a `MessageConverter` bean (Boot wires it into `RabbitTemplate`).
- kitchen-service: port 8082, package `com.portfolioproject.kitchenservice`, database `coffeeshop_kitchen` via `KITCHEN_DB_*` env vars, JWKS from `${AUTH_JWKS_URI:http://localhost:8080/.well-known/jwks.json}`.
- Error codes: `Kitchen.Ticket.NotFound` (404), `Kitchen.Ticket.Status.Invalid` (409), `Kitchen.ConcurrentUpdate` (409).
- Spring's `@Transactional` on every use case; `readOnly = true` on queries.
- No `Co-Authored-By` lines in commits. Commit body: one English sentence.

## Review Focus

1. **Same `OrderPlaced` delivered twice:** still one ticket, no error. Test in Task 4 (`createTicket_existingId_doesNothing`) and Task 3 (save twice keeps one row).
2. **Kitchen "start" and waiter "cancel" at the same time on the same order:** order-service listener hits `OptimisticLockingFailureException`; the message is dropped (logged), the order stays `CANCELLED`. Test in Task 8 (`startPreparing_onCancelledOrder_returnsInvalidTransition`) covers the rule; the drop comes from `default-requeue-rejected: false`, checked in Task 5's config test.
3. **Bad JSON on a queue:** dropped, listener keeps working for the next message. Test in Task 5 (`badJson_isDropped_nextMessageStillHandled`).
4. **`OrderCancelled` for a ticket that does not exist:** WARN, ack, nothing created. Test in Task 4 (`cancelTicket_unknownId_returnsNotFound`).
5. **Rolled-back transaction publishes nothing:** a place that fails validation sends no message. Test in Task 7 (`failedPlace_sendsNothing`).

---

### Task 1: Infrastructure and kitchen-service skeleton

**Files:**
- Modify: `docker-compose.yaml` (add `rabbitmq:4-management`, ports 5672 and 15672, user/password from `RABBITMQ_USER` / `RABBITMQ_PASSWORD`; pass `KITCHEN_DB_NAME` to postgres)
- Modify: `docker/postgres/create-order-db.sh` → also creates `$KITCHEN_DB_NAME` (rename to `create-service-dbs.sh`, update the compose mount)
- Modify: `.env` (owner, git-ignored), `README.md` `.env` block: `KITCHEN_DB_*`, `RABBITMQ_*`
- Modify: root `pom.xml` (`<module>kitchen-service</module>`)
- Create: `kitchen-service/pom.xml` (copy of order-service's dependencies + `spring-boot-starter-amqp`, `testcontainers-rabbitmq`, `org.awaitility:awaitility` test)
- Create: `kitchen-service/src/main/java/com/portfolioproject/kitchenservice/KitchenServiceApplication.java`
- Create: `kitchen-service/src/main/resources/application.yml` (port 8082, datasource `KITCHEN_DB_*`, rabbit `RABBITMQ_*` with `localhost`/`5672` defaults, JWKS, `default-requeue-rejected: false`)
- Test: `kitchen-service/src/test/java/com/portfolioproject/kitchenservice/TestcontainersConfig.java` (Postgres 17 + `RabbitMQContainer("rabbitmq:4-management")`, both `@ServiceConnection`)
- Test: `kitchen-service/src/test/java/com/portfolioproject/kitchenservice/KitchenServiceApplicationTests.java`

**Interfaces:**
- Produces: `TestcontainersConfig` used by every Testcontainers test in kitchen-service; Task 7 adds the same Rabbit bean to order-service's `TestcontainersConfig`.

- [x] **Step 1: Verify library names before writing code.** Verified 2026-12-11: Spring AMQP 4.1.0 has `JacksonJsonMessageConverter`; Testcontainers 2.0.5 has `org.testcontainers.rabbitmq.RabbitMQContainer` (the old `containers` package also exists, use the new one, like `org.testcontainers.postgresql`). Check in the resolved Spring AMQP jar: the Jackson 3 converter class name (expected `org.springframework.amqp.support.converter.JacksonJsonMessageConverter`) and the Testcontainers 2 Rabbit class package (expected `org.testcontainers.rabbitmq.RabbitMQContainer`). Write the real names into this plan if they differ.
- [ ] **Step 2: Write `contextLoads()`** with `@SpringBootTest @Import(TestcontainersConfig.class)`.
- [ ] **Step 3: Run** `./mvnw -q -pl kitchen-service -am test` → FAIL (module or classes missing).
- [ ] **Step 4: Add compose, init script, module, application class, yml.**
- [ ] **Step 5: Run** the test → PASS. Then `docker compose down -v && docker compose up -d` and check `docker exec <postgres> psql -U postgres -l` lists `coffeeshop_kitchen`, and http://localhost:15672 opens the RabbitMQ console.
- [ ] **Step 6: Commit** `chore(kitchen): service skeleton, RabbitMQ in compose`.

### Task 2: Ticket domain

**Files:**
- Create: `kitchen-service/.../domain/aggregates/TicketAggregate.java`
- Create: `kitchen-service/.../domain/valueobjects/TicketStatus.java` (`NEW, PREPARING, READY, CANCELLED`)
- Create: `kitchen-service/.../domain/valueobjects/TicketLine.java` (`record TicketLine(String name, int quantity)`)
- Create: `kitchen-service/.../domain/errors/KitchenErrors.java` (`TICKET_NOT_FOUND`, `INVALID_STATUS_TRANSITION`, codes from Global Constraints)
- Create: `kitchen-service/.../domain/events/TicketPreparingEvent.java`, `TicketReadyEvent.java` (each carries `UUID orderId`)
- Test: `kitchen-service/.../domain/TicketAggregateTest.java`

**Interfaces:**
- Produces:
  - `static TicketAggregate create(UUID orderId, int tableNo, List<TicketLine> lines, Instant receivedAt)` (status `NEW`, no events; input comes from order-service, already validated)
  - `static TicketAggregate reconstitute(UUID orderId, int tableNo, List<TicketLine> lines, TicketStatus status, Instant receivedAt)`
  - `Result<Void> start()` (`NEW → PREPARING`, adds `TicketPreparingEvent`), `Result<Void> markReady()` (`PREPARING → READY`, adds `TicketReadyEvent`), `Result<Void> cancel()` (`NEW|PREPARING → CANCELLED`, no event)
  - getters `getOrderId()`, `getTableNo()`, `getLines()`, `getStatus()`, `getReceivedAt()`, `getDomainEvents()` from `AggregateRoot`
- The id type: `TicketID extends AggregateID` wrapping the order's UUID, same shape as `OrderID`.

- [ ] **Step 1: Write failing tests:** `create_isNewWithoutEvents`, `start_fromNew_isPreparingWithEvent`, `start_twice_returnsInvalidTransition`, `markReady_fromNew_returnsInvalidTransition`, `markReady_fromPreparing_isReadyWithEvent`, `cancel_fromNew_isCancelled`, `cancel_fromPreparing_isCancelled`, `cancel_fromReady_returnsInvalidTransition`, `start_afterCancel_returnsInvalidTransition`. Failed transitions leave status and events unchanged.
- [ ] **Step 2: Run** `./mvnw -q -pl kitchen-service -am test -Dtest=TicketAggregateTest` → FAIL (classes missing).
- [ ] **Step 3: Implement** the types above.
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `feat(kitchen): ticket aggregate`.

### Task 3: Ticket persistence

**Files:**
- Create: `kitchen-service/src/main/resources/db/migration/V1__create_tickets.sql`: `kitchen_tickets(id UUID PK, table_no INT NOT NULL, status VARCHAR(16) NOT NULL, received_at TIMESTAMPTZ NOT NULL, version BIGINT NOT NULL)`, `ticket_lines(ticket_id UUID FK → kitchen_tickets ON DELETE CASCADE, line_no INT, name VARCHAR(100) NOT NULL, quantity INT NOT NULL CHECK (quantity > 0), PK(ticket_id, line_no))`
- Create: `kitchen-service/.../domain/repositories/TicketRepository.java`
- Create: `kitchen-service/.../infrastructure/entity/TicketEntity.java`, `TicketLineEmbeddable.java` (same pattern as order-service: `@ElementCollection(fetch = EAGER)`, `@OrderColumn(name = "line_no")`, `@Version`, `updateStatus(TicketStatus)`)
- Create: `kitchen-service/.../infrastructure/repositories/SpringDataTicketRepository.java`
- Create: `kitchen-service/.../infrastructure/adapters/TicketRepositoryAdapter.java`
- Test: `kitchen-service/.../infrastructure/TicketRepositoryAdapterTest.java` (`@DataJpaTest`, imports `TestcontainersConfig` and the adapter)

**Interfaces:**
- Produces (`TicketRepository`):
  - `Optional<TicketAggregate> findByID(UUID orderId)`
  - `boolean exists(UUID orderId)`
  - `List<TicketAggregate> findOpen()`: status `NEW` or `PREPARING`, `received_at` ascending
  - `void save(TicketAggregate ticket)`: insert if new, else update status on the loaded entity (keeps `@Version`); then `getDomainEvents().forEach(publisher::publishEvent)` with an injected `ApplicationEventPublisher`

- [ ] **Step 1: Write failing tests:** `save_thenFindByID_returnsSameTicketWithLinesInOrder`, `findByID_unknown_isEmpty`, `exists_afterSave_isTrue`, `save_afterStart_updatesStatusInsteadOfInserting` (one row, status `PREPARING`), `findOpen_returnsNewAndPreparingOldestFirst` (three tickets with different `receivedAt`, one `READY`, one `CANCELLED`), `save_publishesDomainEvents` (use `@RecordApplicationEvents` + `ApplicationEvents`: after `start()` and `save`, one `TicketPreparingEvent`).
- [ ] **Step 2: Run** `-Dtest=TicketRepositoryAdapterTest` → FAIL.
- [ ] **Step 3: Implement** migration, entities, adapter.
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `feat(kitchen): ticket persistence`.

### Task 4: Kitchen use cases

**Files:**
- Create: `kitchen-service/.../application/commands/createticket/CreateTicketCommand.java` (`record (UUID orderId, int tableNo, List<TicketLine> lines)`), `CreateTicketUseCase.java`
- Create: `.../application/commands/cancelticket/CancelTicketUseCase.java`
- Create: `.../application/commands/startticket/StartTicketUseCase.java`
- Create: `.../application/commands/markticketready/MarkTicketReadyUseCase.java`
- Create: `.../application/queries/opentickets/OpenTicketsQueryUseCase.java`, `OpenTicketResponse.java` (`record (UUID orderId, int tableNo, TicketStatus status, List<TicketLine> lines, Instant receivedAt)`)
- Test: `kitchen-service/.../application/*UseCaseTest.java` (Mockito, `TicketRepository` mocked, fixed `Clock`)

**Interfaces:**
- Consumes: `TicketRepository` (Task 3), `TicketAggregate` (Task 2)
- Produces:
  - `CreateTicketUseCase(TicketRepository, Clock)`: `Result<Void> execute(CreateTicketCommand)`; existing id → success, nothing saved
  - `CancelTicketUseCase`, `StartTicketUseCase`, `MarkTicketReadyUseCase`: `Result<Void> execute(UUID orderId)`; unknown → `TICKET_NOT_FOUND`; domain failure → that error, nothing saved
  - `OpenTicketsQueryUseCase`: `List<OpenTicketResponse> execute()`
  - A `Clock` bean (`Clock.systemUTC()`) in `infrastructure/config`

- [ ] **Step 1: Write failing tests:** `createTicket_new_savesNewTicketWithClockTime`, `createTicket_existingId_doesNothing`, `cancelTicket_unknownId_returnsNotFound`, `cancelTicket_ready_returnsInvalidTransition_savesNothing`, `startTicket_new_savesPreparing`, `markReady_new_returnsInvalidTransition_savesNothing`, `openTickets_mapsRepositoryResultInOrder`.
- [ ] **Step 2: Run** → FAIL. **Step 3: Implement.** **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `feat(kitchen): ticket use cases`.

### Task 5: Kitchen messaging

**Files:**
- Create: `kitchen-service/.../infrastructure/messaging/MessagingConfig.java` (exchange, `kitchen.order-events` queue, binding `order.*`, JSON `MessageConverter` bean)
- Create: `.../infrastructure/messaging/messages/OrderPlacedMessage.java` (`record (UUID orderId, int tableNo, List<Line> lines)`, nested `record Line(String name, int quantity)`), `OrderCancelledMessage.java`, `OrderPreparingMessage.java`, `OrderReadyMessage.java` (each `record (UUID orderId)`)
- Create: `.../infrastructure/messaging/OrderEventsListener.java` (reads `kitchen.order-events`)
- Create: `.../infrastructure/messaging/TicketEventsPublisher.java` (`@TransactionalEventListener(phase = AFTER_COMMIT)` for `TicketPreparingEvent` → `kitchen.preparing`, `TicketReadyEvent` → `kitchen.ready`)
- Test: `kitchen-service/.../infrastructure/messaging/KitchenMessagingTest.java` (`@SpringBootTest`, `TestcontainersConfig`, not `@Transactional`, Awaitility with 5 s timeout)

**Interfaces:**
- Consumes: `CreateTicketUseCase`, `CancelTicketUseCase` (Task 4); `TicketPreparingEvent`, `TicketReadyEvent` (Task 2)
- Produces: queue `kitchen.order-events`; messages on `kitchen.preparing` / `kitchen.ready` (Task 8 consumes them)

- [ ] **Step 1: Write failing tests.** Messages are sent as raw JSON bytes (`MessageProperties` content type `application/json`, no type header) so the test proves the cross-service contract, not shared classes:
  - `orderPlaced_createsTicket`: send placed JSON on `order.placed` → await `repository.exists(orderId)`; lines and table match.
  - `orderPlacedTwice_oneTicket`
  - `orderCancelled_cancelsTicket`
  - `badJson_isDropped_nextMessageStillHandled`: send `"{not json"` then a valid placed message → the valid one becomes a ticket.
  - `startTicket_publishesKitchenPreparing`: declare a test queue bound to `kitchen.#` with `RabbitAdmin`, run `StartTicketUseCase` on a saved ticket → `receive` on the test queue returns JSON with that `orderId` and routing key `kitchen.preparing`.
  - `requeueRejectedIsOff`: assert the `spring.rabbitmq.listener.simple.default-requeue-rejected` property is `false`.
- [ ] **Step 2: Run** `-Dtest=KitchenMessagingTest` → FAIL. **Step 3: Implement.** **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `feat(kitchen): RabbitMQ listener and publisher`.

### Task 6: Kitchen REST API and security

**Files:**
- Create: `kitchen-service/.../infrastructure/config/SecurityConfig.java` (same shape as order-service: stateless, `permissions` claim, prefix `""`, `/error` permitAll; `GET /api/v1/kitchen/tickets` → `kitchen:view`; `POST /api/v1/kitchen/tickets/*/start` and `/*/ready` → `kitchen:update-status`; rest authenticated)
- Create: `.../infrastructure/web/KitchenController.java` (`@RequestMapping("/api/v1/kitchen/tickets")`)
- Create: `.../infrastructure/web/ErrorMapping.java` (codes → status per Global Constraints; `OptimisticLockingFailureException` → 409 `Kitchen.ConcurrentUpdate`)
- Test: `kitchen-service/.../infrastructure/web/KitchenApiTest.java` (`@WebMvcTest(KitchenController.class)`, `@Import({SecurityConfig.class, ErrorMapping.class})`, use cases and `JwtDecoder` as `@MockitoBean`)

**Interfaces:**
- Consumes: `StartTicketUseCase`, `MarkTicketReadyUseCase`, `OpenTicketsQueryUseCase` (Task 4)
- Produces: `GET` → 200 list; `POST /{id}/start`, `/{id}/ready` → 204 / 404 / 409

- [ ] **Step 1: Write failing tests:** `list_kitchenToken_200WithTickets`, `list_noToken_401`, `list_tokenWithoutKitchenView_403`, `start_kitchenToken_204`, `start_waiterToken_403` (waiter has `kitchen:view` only), `start_unknown_404WithCode`, `start_invalidTransition_409WithCode`, `ready_concurrentUpdate_409WithCode`.
- [ ] **Step 2: Run** → FAIL. **Step 3: Implement.** **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `feat(kitchen): REST API with JWT security`.

### Task 7: order-service publishes OrderPlaced and OrderCancelled

**Files:**
- Modify: `order-service/pom.xml` (`spring-boot-starter-amqp`, test `testcontainers-rabbitmq`, `awaitility`)
- Modify: `order-service/src/main/resources/application.yml` (rabbit `RABBITMQ_*`, `default-requeue-rejected: false`)
- Modify: `order-service/.../domain/events/OrderPlacedEvent.java` (add `int tableNo`, `List<OrderLine> lines`; `create(OrderID, int, List<OrderLine>)`)
- Create: `order-service/.../domain/events/OrderCancelledEvent.java` (`OrderID`)
- Modify: `order-service/.../domain/aggregates/OrderAggregate.java` (`place` passes table and lines; `cancel()` adds `OrderCancelledEvent` on success)
- Modify: `order-service/.../infrastructure/adapters/OrderRepositoryAdapter.java` (inject `ApplicationEventPublisher`, publish domain events after save)
- Create: `order-service/.../infrastructure/messaging/MessagingConfig.java` (exchange, `order.kitchen-events` queue bound to `kitchen.*`, JSON converter)
- Create: `order-service/.../infrastructure/messaging/messages/` (same four records as Task 5, own copies)
- Create: `order-service/.../infrastructure/messaging/OrderEventsPublisher.java` (AFTER_COMMIT: `OrderPlacedEvent` → `order.placed`, `OrderCancelledEvent` → `order.cancelled`)
- Modify: `order-service/.../TestcontainersConfig.java` (add `RabbitMQContainer` bean)
- Test: `OrderAggregateTest` (new cases), `order-service/.../infrastructure/messaging/OrderMessagingTest.java`

**Interfaces:**
- Consumes: Global Constraints message shapes
- Produces: messages Task 5's listener reads

- [ ] **Step 1: Write failing tests:**
  - `OrderAggregateTest.place_eventCarriesTableAndLines`, `cancel_addsOrderCancelledEvent`, `cancel_invalid_addsNoEvent`
  - `OrderMessagingTest.placeOrder_publishesOrderPlaced` (test queue bound to `order.#`; JSON has `orderId`, `tableNo`, `lines[].name`, `lines[].quantity`, no `unitPrice`)
  - `OrderMessagingTest.cancelOrder_publishesOrderCancelled`
  - `OrderMessagingTest.failedPlace_sendsNothing` (table 0 → failure → test queue stays empty for 1 s)
- [ ] **Step 2: Run** `./mvnw -q -pl order-service -am test` → new tests FAIL, old ones still pass (the existing `findById_loadedOrder_hasNoEvents` must stay green).
- [ ] **Step 3: Implement.** **Step 4: Run** the whole order-service suite → PASS.
- [ ] **Step 5: Commit** `feat(order): publish order events to RabbitMQ`.

### Task 8: order-service follows the kitchen

**Files:**
- Create: `order-service/.../application/commands/startpreparing/StartPreparingUseCase.java`
- Create: `order-service/.../application/commands/markready/MarkReadyUseCase.java`
- Create: `order-service/.../infrastructure/messaging/KitchenEventsListener.java` (reads `order.kitchen-events`: `kitchen.preparing` → `StartPreparingUseCase`, `kitchen.ready` → `MarkReadyUseCase`; failure Result → WARN, ack)
- Test: `order-service/.../application/StartPreparingUseCaseTest.java`, `MarkReadyUseCaseTest.java`, and two cases added to `OrderMessagingTest`

**Interfaces:**
- Consumes: `OrderRepository`, `OrderAggregate.startPreparing()`, `markReady()`; messages from Task 5
- Produces: `Result<Void> execute(UUID orderId)` on both use cases, `@Transactional`, `ORDER_NOT_FOUND` for unknown ids

- [ ] **Step 1: Write failing tests:** `startPreparing_placed_savesPreparing`, `startPreparing_onCancelledOrder_returnsInvalidTransition` (nothing saved), `startPreparing_unknown_returnsNotFound`, `markReady_preparing_savesReady`, `markReady_placed_returnsInvalidTransition`; `OrderMessagingTest.kitchenPreparing_movesOrderToPreparing`, `kitchenReady_afterPreparing_movesOrderToReady` (raw JSON on the routing keys, await status via `OrderRepository`).
- [ ] **Step 2: Run** → FAIL. **Step 3: Implement.** **Step 4: Run** order-service suite → PASS.
- [ ] **Step 5: Commit** `feat(order): follow kitchen status from RabbitMQ`.

### Task 9: Run it for real, docs, PR

**Files:**
- Create: `kitchen-service/smoke.sh` (same helpers as `order-service/smoke.sh`; logs in as `waiter01` and `kitchen01`; checks below)
- Modify: `README.md` (services table, kitchen-service section with endpoints, message flow diagram, decisions, known limits from the spec; running locally step for kitchen; `.env` keys)

- [ ] **Step 1: Write `kitchen-smoke`** checks: place order → within 5 s `GET /kitchen/tickets` contains it (poll) → `start` 204 → within 5 s order `GET` shows `PREPARING` → `ready` 204 → order `READY` → second `start` 409. Second order: place → cancel → ticket no longer in open list. `kitchen` token on `POST /orders` 403.
- [ ] **Step 2: Run** with auth, order, kitchen running and `docker compose up -d`: `bash kitchen-service/smoke.sh` → `all checks passed`.
- [ ] **Step 3: Owner writes the README decisions**; I review.
- [ ] **Step 4:** `./mvnw verify` green locally; one review of the branch; PR `feat/kitchen-service` → `master`; CI green.
