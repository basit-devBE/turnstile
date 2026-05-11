# Turnstile: ticket inventory engine

Turnstile is the backend that decides who gets a ticket. Hosts list experiences with ticket types and a
fixed number of seats. Buyers hold seats for a few minutes, pay, and the hold becomes a ticket. A drop
with five hundred seats sells exactly five hundred, even when thousands of people ask at once or the
process is killed half-way.

## 1. Rules that must always hold

- For every ticket type, `sold + held + available = capacity`, and none of them goes negative.
- A seat is never in two holds or two tickets at once.
- An expired hold never becomes a ticket.
- The same idempotency key with the same request gives the same answer; with a different request it is `409`.
- A buyer never holds or owns more tickets for one experience than its per-buyer limit.
- After a crash, the state on restart matches the last write that was acknowledged.
- Money is a `long` of pesewas, and refunds never exceed what was paid.

## 2. Domain

- **User**: email, name, role `BUYER` or `HOST`, password hash.
- **Experience**: host, title, start and end, per-buyer limit, status `DRAFT` → `ON_SALE` → `CLOSED` or `CANCELLED`.
- **Ticket type**: name, price, capacity, sale window. Either general admission (a count) or seated (named seats like `A-12`).
- **Hold**: buyer, ticket type, quantity or seats, expiry, status `ACTIVE` → `CONFIRMED`, `RELEASED` or `EXPIRED`.
- **Order**: buyer, hold, amount, payment reference, status `PAID` → `REFUNDED`.
- **Ticket**: order, seat if any, check-in code, status `VALID` → `CHECKED_IN` or `VOID`.
- **Waitlist entry**: buyer, ticket type, quantity, joined at.

## 3. Flows

- **Hold**: the experience is on sale, seats are available and the buyer is under their limit. Seated holds
  name exact seats or ask for the best adjacent seats in one row.
- **Confirm**: payment goes through a `PaymentGateway`. A simulated gateway can succeed, decline, time out or
  lose its reply. A lost reply leaves the hold `CONFIRMING` until the gateway is asked again.
- **Expiry**: a sweeper releases expired holds and hands their seats to the waitlist.
- **Waitlist**: returned seats go to the oldest entry that fits.
- **Refunds and cancellation**: a refund voids tickets and returns their seats. Cancelling an experience
  refunds everyone.
- **Check-in**: a ticket scans once. A second scan is `409`.

## 4. Design

- One writer thread owns all state. Handlers send it commands and wait for the result. Payment calls run
  outside it.
- Every change goes into a write-ahead log and is synced before the client gets a reply.
- Snapshots of the state are written now and then. On start, load the latest snapshot and replay the log.

## 5. HTTP API

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/health` | Liveness |
| `POST` | `/auth/register` | Create an account |
| `POST` | `/auth/login` | Get a token |
| `POST` | `/auth/refresh` | Get a new token |
| `POST` | `/auth/logout` | End the session |
| `GET` | `/me` | The signed-in user |
| `POST` | `/experiences` | Create an experience with ticket types |
| `POST` | `/experiences/{id}/publish` | Put it on sale |
| `GET` | `/experiences/{id}/availability` | Available, held and sold per ticket type |
| `POST` | `/holds` | Hold seats |
| `POST` | `/holds/{id}/confirm` | Pay and get tickets |
| `DELETE` | `/holds/{id}` | Release a hold |
| `POST` | `/waitlist` | Join a waitlist |
| `POST` | `/orders/{id}/refund` | Refund an order |
| `POST` | `/experiences/{id}/cancel` | Cancel and refund everyone |
| `POST` | `/checkin` | Scan a ticket |

Errors are JSON: `{"error": "code", "message": "..."}`.
