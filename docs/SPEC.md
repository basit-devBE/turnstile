# Turnstile: ticket inventory engine

Turnstile is the backend that decides who gets a ticket. Hosts list experiences with ticket types and a
fixed number of seats. Buyers hold seats for a few minutes, pay, and the hold becomes a ticket. When a
popular drop opens and ten thousand people ask for five hundred seats at once, Turnstile must sell
exactly five hundred, never five hundred and one, and must survive being killed in the middle.

It is written in Java 21 with only the JDK. It builds and runs on Linux with no internet, no Docker and
no GPU.

## 1. Rules that must always hold

| # | Rule |
|---|---|
| I1 | For every ticket type: `sold + held + available = capacity`, and none of the three is ever negative |
| I2 | A seat is never in two live holds or two tickets at once |
| I3 | A hold that has expired never becomes a ticket |
| I4 | The same idempotency key with the same request gives the same answer; with a different request it is refused with `409` |
| I5 | A buyer never holds or owns more tickets of one experience than its per-buyer limit |
| I6 | After a crash, the state on restart equals the state after the last write that was acknowledged |
| I7 | Money is a `long` of pesewas; refunds never exceed what was paid |

Every milestone adds tests for the rules it touches. A rule without a failing test when broken isn't done.

## 2. Domain

- **User**: id, email (unique, lower-cased), name, role `BUYER` or `HOST`, salted password hash. Hosts create and run experiences; buyers hold and buy.
- **Experience**: id, host id, title, starts at, ends at, status `DRAFT` → `ON_SALE` → `CLOSED` or `CANCELLED`, per-buyer limit.
- **Ticket type**: id, name (`Regular`, `VIP`), price in pesewas, capacity, sale window. Either *general admission* (a count) or *seated* (named seats such as `A-12`).
- **Hold**: id, buyer id, ticket type, quantity or seat list, created at, expires at (default 10 minutes), status `ACTIVE` → `CONFIRMED`, `RELEASED` or `EXPIRED`.
- **Order**: id, buyer id, the hold it came from, amount, payment reference, status `PAID` → `REFUNDED` (whole or partial).
- **Ticket**: id, order id, ticket type, seat if any, a check-in code, status `VALID` → `CHECKED_IN` or `VOID`.
- **Waitlist entry**: buyer id, ticket type, quantity, joined at.

## 3. Flows

### 3.1 Hold
`POST /holds` with an idempotency key. Checks: experience on sale, inside the sale window, enough
available, buyer under their limit (counting live holds and tickets). Seated holds name exact seats or
ask for the best `n` adjacent seats in one row. Seats move from available to held.

### 3.2 Confirm
`POST /holds/{id}/confirm` with a payment reference. Only an `ACTIVE`, unexpired hold confirms. The
payment step goes through a `PaymentGateway` interface with a simulated implementation that can
succeed, decline, time out or succeed with the reply lost. A lost reply leaves the hold `CONFIRMING`
until the gateway is asked again; it is never guessed.

### 3.3 Expiry
A sweeper releases holds whose time has passed. Expiry is decided by the engine's clock, which tests
control. Releasing a hold returns its seats and wakes the waitlist.

### 3.4 Waitlist
When seats come back, the oldest waitlist entries that fit are offered a hold of their own, in order.
An entry that doesn't fit is skipped, not dropped.

### 3.5 Refunds and cancellation
A refund voids tickets and returns their seats to sale unless the experience has started. Cancelling an
experience refunds every order in full and voids every ticket.

### 3.6 Check-in
`POST /checkin` with a ticket's code marks it `CHECKED_IN` once. A second scan answers `409` with the
time of the first.

## 4. Concurrency

All changes go through one writer thread that owns the state; HTTP handlers send it commands and wait
for the result. Reads may go through the writer or read a published immutable view. Payment calls
happen outside the writer thread so a slow gateway never blocks other buyers.

## 5. Storage

- A write-ahead log of events: length, CRC32C, sequence number, payload. Segment files.
- A change is in the log and synced before the client hears about it. Many commands share one sync.
- Snapshots of the whole state, written to a temporary file, synced and renamed. Keep the previous one.
- On start: newest good snapshot, then replay the log after it. A torn record at the very end is cut
  off; a bad record anywhere else stops startup.

## 6. HTTP API

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/health` | Liveness and the log position |
| `POST` | `/auth/register` | Create an account |
| `POST` | `/auth/login` | Get a bearer token |
| `POST` | `/auth/refresh` | Rotate the refresh token, get a new access token |
| `POST` | `/auth/logout` | Revoke the session |
| `GET` | `/me` | The signed-in user |
| `POST` | `/experiences` | Create a draft experience with ticket types |
| `POST` | `/experiences/{id}/publish` | Put it on sale |
| `GET` | `/experiences/{id}/availability` | Available, held and sold per ticket type; free seats for seated types |
| `POST` | `/holds` | Hold seats (idempotency key required) |
| `POST` | `/holds/{id}/confirm` | Pay and turn the hold into an order and tickets |
| `DELETE` | `/holds/{id}` | Release a hold early |
| `POST` | `/waitlist` | Join a waitlist |
| `POST` | `/orders/{id}/refund` | Refund whole or part of an order |
| `POST` | `/experiences/{id}/cancel` | Cancel and refund everyone |
| `POST` | `/checkin` | Scan a ticket |

Errors are JSON: `{"error": "code", "message": "..."}` with `400`, `401`, `403`, `404`, `409`, `422` or `429`. Every route except `/health`, `/auth/register` and `/auth/login` needs a bearer token.

## 7. Milestones

Each milestone is done when `./build.sh` passes with its tests.

| # | Builds | Done when |
|---|---|---|
| 1 | Domain model, in-memory inventory for general admission, holds, confirm with an always-succeeding gateway | I1, I2, I5 tests pass; a hold beyond capacity is refused |
| 2 | Engine clock, expiry sweeper, early release | I3 test: a hold confirmed one millisecond after expiry is refused; released seats are sellable again |
| 3 | Idempotency keys | I4 tests for hold and confirm |
| 4 | Seated ticket types, exact seats and best adjacent seats | Two holds can never share a seat; best-adjacent picks one row when it can |
| 5 | Writer thread with group commit, HTTP endpoints for milestones 1 to 4 | Handler tests for every endpoint; 50 threads racing for 100 seats sell exactly 100 |
| 6 | Write-ahead log, snapshots, recovery | I6: restart after every operation in a scripted run gives equal state; torn tail and corruption tests |
| 7 | Simulated payment gateway with faults, `CONFIRMING` and the resolver | With declines, timeouts and lost replies, no hold is both paid and released |
| 8 | Waitlist | Released seats go to the oldest fitting entry; skipped entries keep their place |
| 9 | Refunds, cancellation, check-in | I7 tests; double check-in answers `409` |
| 10 | Crash test and load test | `kill -9` at random points in 100 rounds with I1 to I7 checked after each restart; a load run writes its numbers to `docs/results.md` |

## 8. Out of scope

Real payment providers, email delivery, password reset by email, a frontend, multiple nodes.
