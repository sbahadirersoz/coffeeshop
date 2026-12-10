# kitchen-service + RabbitMQ: Design

Date: 2026-12-10. Status: approved by the owner on 2026-12-10. Step 4 of `2026-11-23-coffeeshop-design.md` (done before the gateway, by the owner's choice).

## Why
The project's microservice claim rests on this step: two services that never call each other and still agree on an order's state, through messages. It must be explainable in an interview: who decides the state, what happens when a message comes twice, comes late, or is lost.

## What it is
When a waiter places an order, the kitchen gets a ticket on its screen. Kitchen staff mark the ticket "preparing" and then "ready", and the order in order-service follows. When a waiter cancels an order, the ticket shows "cancelled".

## Goals
- order-service and kitchen-service talk only through RabbitMQ. No HTTP call between them.
- order-service alone decides an order's status. kitchen-service reports what the kitchen did; order-service accepts it or rejects it with its existing domain rules.
- A message delivered twice changes nothing the second time.
- Each service owns its database: kitchen-service gets `coffeeshop_kitchen` in the same Postgres container.
- `docker compose up` starts Postgres and RabbitMQ; `smoke.sh` (or a second script) shows the full flow.

## Non-goals
- Outbox (next step, see Known limits).
- `PAID` / payment. It has nothing to do with the kitchen; it is added to order-service later.
- Dead-letter queues, retries with back-off, message schema versioning.
- A real-time kitchen screen (WebSocket). Kitchen staff call `GET` to see tickets.

## Anti-goals
- Shared event classes in `common-shared`. It must not know the business; each service defines its own message records, and the JSON shape is the contract.
- kitchen-service changing an order's status itself or reading order-service's tables.

## Decisions (owner)
- **The first message to reach order-service wins.** Cancel stays allowed only from `PLACED`. If the kitchen's "preparing" arrives first, the waiter's cancel gets `409`. If the cancel arrives first, the late "preparing" is rejected by `startPreparing()` (no `CANCELLED -> PREPARING` transition) and logged.
- **Cancel is sent to the kitchen** as `OrderCancelled`; the ticket becomes `CANCELLED`.
- **Publish after commit** (approach A below).

## Approaches (how order-service publishes)
- **A. After commit, with `@TransactionalEventListener(AFTER_COMMIT)` (chosen).** Nothing is sent for a change that was rolled back. A crash or a RabbitMQ outage between commit and send loses the message; this is the known limit that motivates the outbox step.
- **B. Outbox now.** No lost messages, but 1-2 more days (table, scheduler, sent flag, tests). Rejected for now so the problem is seen before its fix.
- **C. Send from inside the use case.** Rejected: the message leaves before commit. Two waiters cancel the same order, the second commit fails with `409`, but its `OrderCancelled` was already sent.

kitchen-service publishes the same way (A).

## Flow
```
waiter  -> order-service   POST /orders            -> commit -> OrderPlaced    -> kitchen: create ticket (NEW)
kitchen -> kitchen-service POST /tickets/{id}/start -> commit -> OrderPreparing -> order: startPreparing()
kitchen -> kitchen-service POST /tickets/{id}/ready -> commit -> OrderReady     -> order: markReady()
waiter  -> order-service   POST /orders/{id}/cancel -> commit -> OrderCancelled -> kitchen: ticket CANCELLED
```

## Messages (Claude's proposal, accepted by the owner)
- `OrderPlaced { orderId, tableNo, lines: [{ name, quantity }] }`: enough to draw the ticket without asking order-service. No prices.
- `OrderCancelled { orderId }`, `OrderPreparing { orderId }`, `OrderReady { orderId }`.
- JSON. The existing `OrderPlacedEvent` (only `orderID` today) gains `tableNo` and lines; `cancel()` adds an `OrderCancelledEvent`.

## Duplicates and bad transitions (Claude's proposal, accepted)
- The ticket id **is** the order id (primary key). A second `OrderPlaced` for the same id does nothing.
- A message whose transition the domain rejects (duplicate `OrderPreparing`, `OrderPreparing` after cancel, `OrderCancelled` for a ticket already `READY`) is logged and acknowledged, never requeued, so it cannot loop forever.
- A message that cannot be read (bad JSON) is rejected without requeue. Without a dead-letter queue it is dropped and logged (known limit).

## kitchen-service
- Port 8082, same layout as order-service (domain / application / infrastructure), same JWT setup (JWKS from auth).
- Ticket statuses: `NEW -> PREPARING -> READY`, and `CANCELLED` from `NEW` or `PREPARING`. `start` on a cancelled ticket returns `409`.
- Endpoints:
  - `GET /api/v1/kitchen/tickets`: `kitchen:view`, open tickets (`NEW`, `PREPARING`), oldest first.
  - `POST /api/v1/kitchen/tickets/{id}/start`: `kitchen:update-status`, `204` / `404` / `409`.
  - `POST /api/v1/kitchen/tickets/{id}/ready`: `kitchen:update-status`, `204` / `404` / `409`.

## Changes to order-service
- Publish `OrderPlaced` and `OrderCancelled` after commit, from the aggregate's domain events.
- Listen for `OrderPreparing` / `OrderReady` and call `startPreparing()` / `markReady()` through use cases with `@Transactional` (the same lost-update protection as the REST API).

## Infrastructure (Claude's calls)
- RabbitMQ 4 (management image) in `docker-compose.yaml`, credentials from `.env`.
- One topic exchange `coffeeshop.events`. Routing keys `order.placed`, `order.cancelled`, `kitchen.preparing`, `kitchen.ready`. Queues: `kitchen.order-events` (binds `order.*`), `order.kitchen-events` (binds `kitchen.*`). Each service declares the queue it reads.
- One queue per direction on purpose: a queue with one consumer keeps publish order, so `OrderPlaced` is always handled before that order's `OrderCancelled`, and `OrderPreparing` before `OrderReady`. Separate queues per message type would lose that (a `OrderReady` handled before `OrderPreparing` would be rejected and the order would stay `PLACED`). The listener picks the message type from the routing key.
- `docker/postgres` init script also creates `coffeeshop_kitchen`.

## Tests
- Domain unit tests for the ticket (red first, as before).
- Use case tests with Mockito for both services' new use cases.
- One Testcontainers test per service with real RabbitMQ: a published message reaches the listener and changes the database.
- An end-to-end script: place -> ticket appears -> start -> order is `PREPARING` -> ready -> order is `READY`; and place -> cancel -> ticket is `CANCELLED`.

## Known limits (go into the README)
- A crash or broker outage between commit and publish loses the message; the order and the ticket disagree until fixed by hand. Fixed by the outbox step.
- Unreadable messages are dropped (no dead-letter queue).
- The two directions are not ordered against each other: the kitchen screen can show a ticket as "preparing" for a moment after the order was cancelled; the domain rules make the final state correct.
- Order within a queue holds only with one consumer per queue (the default). Scaling a listener to several consumers needs a different design.

## How we work
I write red tests, the owner writes the code. The owner runs the scripts. One review before the PR.

## Left to the builder
Table columns, Java package names inside the agreed layout, error codes, how the adapter hands domain events to Spring's publisher (`ApplicationEventPublisher` in the repository adapter or the use case), log format.
