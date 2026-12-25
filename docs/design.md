# Ticket Booking System — Architecture & Database Design

## 1. Entities, Table Naming & Fields

### Global Conventions
- **Table Naming Convention:** All PostgreSQL tables and columns use **snake_case**, and tables are named in the **plural** (`users`, `cities`, `venues`, `screens`, `seats`, `movies`, `shows`, `show_seats`, `bookings`, `booking_seats`, `payments`, `tickets`). The one deliberate exception is `show_pricing`, which names a show's price list as a whole. Using `users` avoids a collision with the PostgreSQL reserved keyword `user`.
- **Schema Management:** The schema is owned by **Flyway** SQL migrations (`src/main/resources/db/migration`), and Hibernate runs with `spring.jpa.hibernate.ddl-auto=validate`. Hibernate's auto-DDL cannot create the extension, exclusion constraint, partial and functional indexes, `CHECK` constraints or `INCREMENT BY 50` sequences this design relies on. An applied migration is never edited; every change goes in a new versioned file.
- **Primary Key Strategy:**
  - **Catalog & Inventory (`Long` / `BIGINT`):** `cities`, `venues`, `screens`, `seats`, `movies`, `shows`, `show_pricing`, `show_seats`, `booking_seats` use `Long` for compact foreign keys, fast B-tree joins, and clean URLs (`/api/movies/42`).
  - **ID Generation & Batching (`GenerationType.SEQUENCE` vs `IDENTITY`):** Every scheduled show inserts 200–500 `show_seats` rows. Using `GenerationType.IDENTITY` disables JDBC batching in Hibernate because Hibernate must fetch each generated ID immediately upon insert. All `Long` entities—especially `show_seats`—use **`GenerationType.SEQUENCE` with `allocationSize = 50`** (`hibernate.jdbc.batch_size = 50`, `hibernate.order_inserts = true`), allowing Hibernate to insert 500 `show_seats` in ~10 round-trips instead of 500.
    - Each database sequence **must** be created with a matching increment in the migration, e.g. `CREATE SEQUENCE show_seats_seq INCREMENT BY 50;`. If the DB increment and `allocationSize` disagree, Hibernate's in-memory ID blocks overlap and inserts fail with duplicate-key errors.
    - Every `Long` entity declares an **explicit `@SequenceGenerator`** whose `sequenceName` matches the migration exactly (`<table>_seq`, e.g. `show_seats_seq`) and whose `allocationSize = 50`. Without it, Hibernate derives the sequence name from the entity name (e.g. `show_seat_seq`), which does not exist, and startup fails under `ddl-auto=validate`.
  - **External / Publicly Referenced Entities (`UUID`):** `users`, `bookings`, `payments`, `tickets` use **`UUIDv7`** so public resource IDs cannot be enumerated. v7 is chosen over random v4 because it is time-ordered: new rows append to the right edge of the B-tree primary-key index instead of landing on random pages, avoiding page splits and index bloat as `bookings`/`payments` grow.
- **Timezone-Safe Timestamps (`Instant` / `TIMESTAMPTZ`):** All timestamps (`start_time`, `end_time`, `created_at`, `updated_at`, `expires_at`, `issued_at`, `checked_in_at`) use `java.time.Instant` mapped to PostgreSQL `TIMESTAMPTZ`, and show overlap checks use `tstzrange`.
- **Enum Persistence:** All Java enums are stored with `@Enumerated(EnumType.STRING)` (never `ORDINAL`) so reordering enum constants never corrupts existing database rows.

---

User (`@Table(name = "users")`)
- id (UUID, Primary Key)
- name (String, NOT NULL)
- email (String, NOT NULL)
- passwordHash (String, NOT NULL)
- phone (String, UNIQUE, nullable — optional at registration; stored in E.164 format, e.g. `+919876543210`)
- role (Enum: UserRole, NOT NULL)
- createdAt (Instant / TIMESTAMPTZ, NOT NULL)
- unique constraints: `CREATE UNIQUE INDEX idx_users_email_lower ON users (LOWER(email));` (case-insensitive email uniqueness)
- check constraints: `CHECK (phone <> '')`. PostgreSQL `UNIQUE` allows any number of `NULL`s but treats `''` as a real value, so a second user sending an empty string would hit a unique violation. The service normalises blank or whitespace-only phone input to `NULL` (§3.7), and this check rejects any `''` that slips through.
- relationships: one User → many Bookings

City (`@Table(name = "cities")`)
- id (Long, Primary Key)
- name (String, NOT NULL — e.g., "Aurangabad")
- state (String, NOT NULL — e.g., "Maharashtra", "Bihar")
- unique constraints: `CREATE UNIQUE INDEX idx_cities_name_state_lower ON cities (LOWER(name), LOWER(state));` (case-insensitive, so "Pune" and "pune" in one state clash; allows the same city name in different states, e.g. Aurangabad in Maharashtra and in Bihar. Added in V5, replacing V2's case-sensitive `uq_cities_name_state`)
- relationships: one City → many Venues

Venue (`@Table(name = "venues")`)
- id (Long, Primary Key)
- name (String, NOT NULL)
- address (String, NOT NULL)
- city_id (FK → `cities.id`, NOT NULL)
- unique constraints: `CREATE UNIQUE INDEX idx_venues_city_name_lower ON venues (city_id, LOWER(name));` (case-insensitive within a city; `city_id` leads so the index also serves "venues in this city" lookups. Added in V5, replacing V2's `uq_venues_city_name`)
- a venue cannot be moved to another city: its screens and shows belong to it, so an update with a different `city_id` is rejected with `409`
- relationships: many Venues → one City, one Venue → many Screens

Screen (`@Table(name = "screens")`)
- id (Long, Primary Key)
- name (String, NOT NULL — e.g., "Screen 1", "Audi 2")
- cleaningBufferMinutes (Integer, NOT NULL, default `15` — turn-around time between shows for this screen; stored on `Screen` because large IMAX/recliner auditoriums take longer to clean than small screens)
- venue_id (FK → `venues.id`, NOT NULL)
- unique constraints: `CREATE UNIQUE INDEX idx_screens_venue_name_lower ON screens (venue_id, LOWER(name));` (case-insensitive within a venue. Added in V5, replacing V2's `uq_screens_venue_name`)
- a screen cannot be moved to another venue (update with a different `venue_id` → `409`). Changing `cleaningBufferMinutes` affects only shows scheduled afterwards, because each show's `endTime` is calculated once at creation
- check constraints: `CHECK (cleaning_buffer_minutes >= 0)`
- relationships: many Screens → one Venue, one Screen → many Seats, one Screen → many Shows
*(Note: `totalSeats` is not stored as a column to prevent drift from actual `seats` rows; derive via `COUNT(*)`.)*

Seat (`@Table(name = "seats")`)
- id (Long, Primary Key)
- rowLabel (String, NOT NULL — e.g., "A", "C")
- seatNumber (Integer, NOT NULL — e.g., 1, 7)
- seatType (Enum: SeatType, NOT NULL)
- screen_id (FK → `screens.id`, NOT NULL)
- unique constraints: `UNIQUE(screen_id, row_label, seat_number)`
- check constraints: `CHECK (seat_number > 0)`
- relationships: many Seats → one Screen, one Seat → many ShowSeats
- layout creation (`POST /api/admin/screens/{screenId}/seats`):
  - The admin sends every row explicitly: `rowLabel` (1–5 letters, stored upper-case), `seatCount` (1–100) and `seatType`. Seats in a row are numbered from 1. At most 50 rows per request.
  - A screen gets its layout **once**; a second request is rejected with `409`. Shows will reference these seats, so changing the layout of a screen in use needs its own design and is out of scope for now. A row label repeated within one request is a client error (`400`).
  - Concurrency: the service locks the screen row (`SELECT ... FOR UPDATE`) before checking whether seats exist, so two parallel requests for the same screen run one after the other and the second gets `409`. `UNIQUE(screen_id, row_label, seat_number)` is the database backstop.
  - All seats are inserted in one transaction with JDBC batching (`allocationSize = 50`, `batch_size = 50`): about 3 sequence calls and 3 insert batches for 150 seats.

Movie (`@Table(name = "movies")`)
- id (Long, Primary Key)
- title (String, NOT NULL)
- durationMinutes (Integer, NOT NULL)
- language (String, NOT NULL)
- genre (String, NOT NULL)
- certificate (String, NOT NULL — a CBFC rating: `U`, `UA`, `UA 7+`, `UA 13+`, `UA 16+`, `A`, `S`. The column has no `CHECK`; the request DTO validates the list)
- posterUrl (String, nullable — must be an http(s) URL; blank input is stored as `NULL`)
- releaseDate (LocalDate, NOT NULL — may be in the past, for re-releases)
- unique constraints: `CREATE UNIQUE INDEX idx_movies_title_lang_date_lower ON movies (LOWER(title), LOWER(language), release_date);` (title alone is not unique: remakes such as *Drishyam* (Malayalam 2013, Hindi 2015) and dubbed releases such as *RRR* (several languages, same day) are separate rows, because shows are language-specific. Case-insensitive; added in V6, replacing V2's `uq_movies_title_lang_date`)
- check constraints: `CHECK (duration_minutes > 0)`, `CHECK (poster_url <> '')`
- changing `durationMinutes` affects only shows scheduled afterwards; existing shows keep their stored `endTime`
- relationships: one Movie → many Shows

Show (`@Table(name = "shows")`)
- id (Long, Primary Key)
- startTime (Instant / TIMESTAMPTZ, NOT NULL)
- endTime (Instant / TIMESTAMPTZ, NOT NULL — calculated once at creation as `startTime + movie.durationMinutes + screen.cleaningBufferMinutes`)
- movie_id (FK → `movies.id`, NOT NULL)
- screen_id (FK → `screens.id`, NOT NULL)
- check constraints: `CHECK (end_time > start_time)`
- exclusion constraint: `EXCLUDE USING gist (screen_id WITH =, tstzrange(start_time, end_time, '[)') WITH &&)`
- indexes: `CREATE INDEX idx_shows_movie_start ON shows(movie_id, start_time);` (serves `GET /api/movies/{movieId}/shows`; lookups by screen are already covered by the exclusion constraint's GiST index)
- relationships: many Shows → one Movie, many Shows → one Screen, one Show → many ShowPricings, one Show → many ShowSeats, one Show → many Bookings

ShowPricing (`@Table(name = "show_pricing")`)
- id (Long, Primary Key)
- seatType (Enum: SeatType, NOT NULL)
- price (BigDecimal, NOT NULL)
- show_id (FK → `shows.id`, NOT NULL)
- unique constraints: `UNIQUE(show_id, seat_type)`
- check constraints: `CHECK (price >= 0)`. The API is stricter: `ShowRequest` requires at least `0.01`, because `payments.amount` must be above 0 and a booking of only free seats could never be paid or confirmed (§3.7)
- relationships: many ShowPricings → one Show
*(Why: `SeatType` is an enum and cannot hold rates. `ShowPricing` defines the per-show price for each seat tier—allowing morning shows to cost less than weekend evening shows—and serves as the source copied into `ShowSeat.price` when generating show inventory.)*

ShowSeat (`@Table(name = "show_seats")`)
- id (Long, Primary Key — `GenerationType.SEQUENCE`, `allocationSize = 50`)
- status (Enum: ShowSeatStatus, NOT NULL)
- price (BigDecimal, NOT NULL — snapshot copied from `ShowPricing.price` for `seat.seatType` when show is created)
- *(No `@Version` column: seat holds use an atomic conditional `UPDATE ... WHERE status = 'AVAILABLE'` — see §3.2 — so per-row optimistic versioning adds nothing.)*
- show_id (FK → `shows.id`, NOT NULL)
- seat_id (FK → `seats.id`, NOT NULL)
- booking_id (FK → `bookings.id`, nullable — non-null if and only if `status` is `HELD` or `BOOKED`; the foreign key `fk_show_seats_booking` was added in V8, because V4 announced it but never created it)
- unique constraints: `UNIQUE(show_id, seat_id)`
- check constraints:
  - `CHECK (price >= 0)`
  - `CHECK ((status = 'AVAILABLE') = (booking_id IS NULL))` (enforces invariant: an `AVAILABLE` seat never points to a booking, and a `HELD`/`BOOKED` seat always points to one)
- indexes:
  - `CREATE INDEX idx_show_seats_show_status ON show_seats(show_id, status);` (seat map and "seats left" counts)
  - `CREATE INDEX idx_show_seats_booking ON show_seats(booking_id) WHERE booking_id IS NOT NULL;` (the expiry job and cancellation run `WHERE booking_id = :id`; partial because most rows are `AVAILABLE` with no booking)
- relationships: many ShowSeats → one Show, many ShowSeats → one Seat, many ShowSeats → one Booking (nullable)

Booking (`@Table(name = "bookings")`)
- id (UUID, Primary Key)
- status (Enum: BookingStatus, NOT NULL)
- totalAmount (BigDecimal, NOT NULL)
- createdAt (Instant / TIMESTAMPTZ, NOT NULL)
- expiresAt (Instant / TIMESTAMPTZ, NOT NULL — set to `createdAt + 10 minutes` at hold creation and **never cleared**; drives the expiry job in §3.3 and stays as an audit record of when the hold lapsed, useful for support disputes about late payments)
- version (Long, `@Version` — safety net for ordinary JPA entity updates. The critical status transitions in §3.3–§3.5 do **not** rely on it; they use compare-and-set `UPDATE ... WHERE status = '<expected>'` statements so the expiry job, payment webhook, and user cancellation can never both win.)
- user_id (FK → `users.id`, NOT NULL)
- show_id (FK → `shows.id`, NOT NULL)
- check constraints:
  - `CHECK (total_amount >= 0)`
  - `CHECK (expires_at > created_at)`
- indexes:
  - `CREATE INDEX idx_bookings_pending_expires_at ON bookings(expires_at) WHERE status = 'PENDING';` (partial index keeps the expiry-job scan tiny; `status` is not repeated as a column because every indexed row is already `PENDING`)
  - `CREATE INDEX idx_bookings_user_created ON bookings(user_id, created_at DESC);` (`GET /api/bookings` history and the per-user hold cap in §3.2)
- relationships: many Bookings → one User, many Bookings → one Show, one Booking → many BookingSeats, one Booking → many ShowSeats (active holds/bookings only), one Booking → many Payments, one Booking → one Ticket (nullable until `CONFIRMED`)

BookingSeat (`@Table(name = "booking_seats")`)
- id (Long, Primary Key — `GenerationType.SEQUENCE`, `allocationSize = 50`)
- pricePaid (BigDecimal, NOT NULL — snapshot of `ShowSeat.price` at hold creation)
- booking_id (FK → `bookings.id`, NOT NULL)
- seat_id (FK → `seats.id`, NOT NULL)
- unique constraints: `UNIQUE(booking_id, seat_id)`
- check constraints: `CHECK (price_paid >= 0)`
- relationships: many BookingSeats → one Booking, many BookingSeats → one Seat
*(Why both `ShowSeat` and `BookingSeat`? `ShowSeat` is live mutable inventory whose `booking_id` is reset to `null` on expiry or cancellation so seats can be resold. `BookingSeat` is an immutable historical ledger preserving which seats were booked and at what price for receipts, refunds, and audits.)*

Payment (`@Table(name = "payments")`)
- id (UUID, Primary Key)
- amount (BigDecimal, NOT NULL)
- status (Enum: PaymentStatus, NOT NULL)
- method (Enum: PaymentMethod, nullable until gateway confirms method)
- gatewayOrderId (String, UNIQUE NOT NULL)
- gatewayPaymentId (String, UNIQUE, nullable until webhook/callback)
- reviewReason (Enum: PaymentReviewReason, nullable — set when a payment needs a human to look at it, e.g. `AMOUNT_MISMATCH`; `NULL` means nothing to review)
- refundRequestedAt (Instant, nullable — when the refund worker last asked the gateway to refund this payment; its lease, §3.4)
- createdAt (Instant / TIMESTAMPTZ, NOT NULL)
- updatedAt (Instant / TIMESTAMPTZ, NOT NULL)
- booking_id (FK → `bookings.id`, NOT NULL)
- unique constraints:
  - `CREATE UNIQUE INDEX idx_payments_one_success_per_booking ON payments(booking_id) WHERE status = 'SUCCESS';` (partial unique index prevents a booking from ever recording two successful payments)
- check constraints: `CHECK (amount > 0)`
- indexes:
  - `CREATE INDEX idx_payments_booking ON payments(booking_id);` (all payments of a booking; the partial unique index only covers `SUCCESS` rows)
  - `CREATE INDEX idx_payments_refund_pending ON payments(updated_at) WHERE status = 'REFUND_PENDING';` (refund worker in §3.4 picks the oldest pending refunds first)
- relationships: many Payments → one Booking

Ticket (`@Table(name = "tickets")`)
- id (UUID, Primary Key)
- uniqueCode (String, UNIQUE NOT NULL — 192-bit cryptographically random URL-safe token (24 bytes) from `SecureRandom`, Base64URL-encoded; never sequential. Validated at the gate by DB lookup. An HMAC-signed payload was rejected for now because it only pays off for offline scanning, which is out of scope.)
- status (Enum: TicketStatus, NOT NULL)
- issuedAt (Instant / TIMESTAMPTZ, NOT NULL)
- checkedInAt (Instant / TIMESTAMPTZ, nullable — set upon venue entry scan)
- booking_id (FK → `bookings.id`, UNIQUE NOT NULL)
- check constraints: `CHECK ((status = 'USED') = (checked_in_at IS NOT NULL))` (a ticket is `USED` if and only if it has a check-in time)
- relationships: one Ticket → one Booking

---

## 2. Enums (Fixed Values)

All enums are mapped with `@Enumerated(EnumType.STRING)`.

- **UserRole:** `CUSTOMER`, `STAFF`, `ADMIN`
- **SeatType:** `SILVER`, `GOLD`, `RECLINER`
- **ShowSeatStatus** (*"Is this seat free or occupied?"*): `AVAILABLE`, `HELD`, `BOOKED`
- **BookingStatus** (*"Do I hold/own these seats?"*): `PENDING`, `CONFIRMED`, `EXPIRED`, `CANCELLED`
- **PaymentStatus** (*"Where is the money?"*): `INITIATED`, `SUCCESS`, `FAILED`, `REFUND_PENDING`, `REFUNDED`
- **PaymentMethod:** `UPI`, `CARD`, `NET_BANKING`, `WALLET`
- **PaymentReviewReason** (*"Why does a human need to look at this payment?"*): `AMOUNT_MISMATCH`
- **TicketStatus** (*"Is this pass valid at the gate?"*): `ACTIVE`, `USED`, `VOID`

---

## 3. Core Design Decisions & Concurrency Guarantees

### 3.1 Preventing Overlapping Shows on the Same Screen (Single Buffer Source)
- `Show.endTime` already includes `screen.cleaningBufferMinutes` (`startTime + movie.durationMinutes + screen.cleaningBufferMinutes`). The overlap check compares `[newStart, newEnd)` directly against existing shows without adding a second buffer.
- Enforced at the database level via a PostgreSQL exclusion constraint (requires `CREATE EXTENSION IF NOT EXISTS btree_gist;`):
  ```sql
  CREATE EXTENSION IF NOT EXISTS btree_gist;

  ALTER TABLE shows
  ADD CONSTRAINT no_overlapping_shows_per_screen
  EXCLUDE USING gist (
      screen_id WITH =,
      tstzrange(start_time, end_time, '[)') WITH &&
  );
  ```
- The application catches the resulting `exclusion_violation` (SQLState `23P01`) and returns `409 Conflict` to the admin. An application-side pre-check is fine for a friendly error message, but the constraint is the guarantee: two admins scheduling at the same moment cannot both pass.

### 3.2 Seat Holds — Atomic Conditional UPDATE (Chosen Locking Strategy)
**Goal:** two users selecting overlapping seats for the same show must never both get them, and a multi-seat hold must be all-or-nothing.

**Flow** — one transaction, `POST /api/shows/{showId}/holds` with a list of `show_seats.id`:
1. Validate: show exists and `start_time > now()`; 1–10 seats requested; no duplicate IDs; the user has fewer than **3** `PENDING` bookings with `expires_at > now()` (configurable). The cap stops a single account from holding a whole show's seats. It is a soft limit: two simultaneous requests from the same user may both pass the count, which is acceptable.
2. `INSERT` a `bookings` row: `status = 'PENDING'`, `expires_at = now() + interval '10 minutes'`, `total_amount = 0` (filled in at step 5).
3. Claim the seats in one statement:
   ```sql
   UPDATE show_seats
   SET    status = 'HELD', booking_id = :bookingId
   WHERE  show_id = :showId
     AND  id = ANY(:showSeatIds)
     AND  status = 'AVAILABLE'
   RETURNING id, seat_id, price;
   ```
4. If the number of returned rows ≠ number requested → throw → the whole transaction rolls back (including the booking insert) → `409 Conflict` ("one or more seats were just taken"). The client refreshes the seat map.
5. Insert one `booking_seats` row per returned seat (`price_paid = price`), set `bookings.total_amount = SUM(price)`, commit, return the booking ID and `expires_at`.

**Why this is race-safe:** `UPDATE` takes a row lock on each matched row. If transaction B targets a seat that A has already updated, B waits. When A commits, PostgreSQL (under the default `READ COMMITTED`) re-evaluates B's `WHERE` against the new row version, sees `status = 'HELD'`, skips the row, and B's returned count comes up short → B rolls back. No seat can be held twice and no partial hold survives.

**Deadlocks:** two holds on overlapping seat sets can, rarely, lock rows in different orders. PostgreSQL detects this and aborts one transaction (SQLState `40P01`); the application maps that to the same `409 Conflict`. Seat sets are small and transactions are short, so this is rare and harmless.

**Alternatives considered and rejected:**
| Option | Why rejected |
|---|---|
| Optimistic locking (`@Version` on `ShowSeat`) | Load N entities, modify, flush; any conflict throws `OptimisticLockException` after the work is done. Multi-seat holds need awkward retry loops, and it costs N+1 round-trips instead of one. |
| Pessimistic `SELECT ... FOR UPDATE` then update | Correct, but two round-trips and needs a fixed lock order (`ORDER BY id`) to avoid deadlocks. The conditional `UPDATE` gives the same guarantee in one statement. |
| Distributed lock (Redis) | Extra infrastructure and a second source of truth; the database already provides the guarantee. |

### 3.3 Hold Expiry Job
A Spring `@Scheduled(fixedDelay = 30s)` job releases holds whose 10 minutes have passed:
```sql
-- 1. Claim a batch (safe to run on several app instances at once)
SELECT id FROM bookings
WHERE  status = 'PENDING' AND expires_at < now()
ORDER  BY expires_at
LIMIT  200
FOR UPDATE SKIP LOCKED;

-- 2. For each claimed booking, in the same transaction:
UPDATE bookings   SET status = 'EXPIRED'
WHERE  id = :id AND status = 'PENDING';

-- 3. Only if step 2 updated exactly 1 row:
UPDATE show_seats SET status = 'AVAILABLE', booking_id = NULL
WHERE  booking_id = :id AND status = 'HELD';
```
- Seats are released **only when the booking's compare-and-set succeeded**. The row lock from step 1 already makes a 0-row result unlikely, but conditioning on the count keeps every status change in the system following the same rule: whoever wins the `WHERE status = ...` update owns the follow-up changes.
- Uses the partial index `idx_bookings_pending_expires_at`, so the scan only touches pending rows.
- `SKIP LOCKED` lets multiple instances share the work without blocking each other or double-processing.
- Booking status and seat release happen in **one transaction**: a booking is never `EXPIRED` while its seats are still `HELD`.
- `INITIATED` payments are left alone: if the gateway later reports success, §3.4 refunds it.
- Up to ~30 s lag after `expires_at` is acceptable; the seat simply stays held a little longer.
- Implementation notes:
  - The `@Scheduled` job (`HoldExpiryJob`) and the transactional work (`HoldExpiryService.expireBatch`) are separate beans. `@Transactional` works through Spring's proxy, so a call from inside the same class would silently run without a transaction, and `FOR UPDATE` would release its locks immediately.
  - The job uses `fixedDelay` (interval `app.booking.expiry-interval`, default 30 s), so a slow run never overlaps the next one. Batches of 200; anything left over is taken on the next run.
  - The raw `UPDATE bookings` also sets `version = version + 1`, so JPA's `@Version` check still notices the change if a stale `Booking` entity is saved later.
  - Scheduling is switched off in tests (`app.scheduling.enabled=false`); tests call `expireBatch` directly, including a two-thread test that simulates two app instances.

### 3.4 Payments & Idempotent Webhooks
**Initiating payment** (`POST /api/bookings/{bookingId}/payments`): allowed only if the booking is `PENDING`, `expires_at > now()`, and belongs to the caller. Create a gateway order for `bookings.total_amount`, insert a `payments` row (`INITIATED`, `gateway_order_id`), and return the order details to the frontend. A user may retry (several `INITIATED` rows per booking is fine); the partial unique index still allows only one `SUCCESS`.
- Response (`201`): `paymentId`, `gatewayOrderId`, `amount`, `currency` (`INR`), and `payBefore` (the booking's `expires_at`, so checkout can show a countdown).
- The amount always comes from `bookings.total_amount`, never from the request body (§3.7).
- Someone else's or an unknown booking → `404` (owner check inside the lookup, as in §3.5); not `PENDING` or `expires_at` already passed (even before the expiry job runs) → `409`.
- No lock or compare-and-set here, on purpose: starting a payment changes no booking or seat state. If the hold expires right after the check, the webhook's compare-and-set below decides, and the payment takes the refund path. The check only stops payments that obviously cannot succeed.
- Implementation notes:
  - The gateway sits behind a `PaymentGateway` interface (`createOrder(amount, receipt)` → order id, amount, currency); the booking id is passed as the receipt. For now `FakePaymentGateway` makes up `order_…` ids; a real gateway (Razorpay, Stripe) replaces it without touching `PaymentService`.
  - The fake gateway runs in memory, so it is called inside the `@Transactional` method. A real gateway is a slow network call: then read the booking, call the gateway **outside** any transaction, and insert the `payments` row afterwards, so no database connection is held during the HTTP call. The order must exist first because `gateway_order_id` is `NOT NULL`.
  - **Simulated checkout:** `POST /api/dev/pay` (`FakeCheckoutController`) plays the customer paying, by passing a `payment.success` event straight to `PaymentWebhookService`. It skips the signature check, so it is `@Profile("local")` and does not exist in any other profile. It never sends `refund.processed`, so locally a refunded payment stays `REFUND_PENDING`.

**Webhook handling** (`POST /api/webhooks/payment`) — gateways retry and may deliver the same event more than once, so the handler must be idempotent:
1. Verify the gateway signature, otherwise `401`.
2. In one transaction, `SELECT ... FROM payments WHERE gateway_order_id = :orderId FOR UPDATE`. Unknown order → log and return `200`.
3. Idempotency check, by event type:
   - **Failure event:** act only if the payment is `INITIATED`. Otherwise (already `FAILED`, or already `SUCCESS` because the events arrived out of order) → return `200` and do nothing.
   - **Success event:** act if the payment is `INITIATED` **or `FAILED`**. A `FAILED` payment can still succeed: UPI and net-banking often time out first, and then the bank settles and the gateway sends a late success for the same `gateway_order_id`. Ignoring that would keep the customer's money without confirming or refunding. If the payment is already `SUCCESS`, `REFUND_PENDING` or `REFUNDED` → duplicate delivery → return `200` and do nothing. The `UNIQUE(gateway_payment_id)` and the one-`SUCCESS`-per-booking partial unique index are the database backstop if this check is ever bypassed.
4. Failure event → `payments.status = 'FAILED'`, return `200`. The booking stays `PENDING` until it expires or the user retries.
5. Success event (payment was `INITIATED` or `FAILED`) → store `gateway_payment_id` and `method`, then check that the reported amount equals `payments.amount`:
   - **Mismatch:** do **not** confirm the booking. Set `payments.status = 'REFUND_PENDING'` and `payments.review_reason = 'AMOUNT_MISMATCH'`, commit, return `200`. The refund worker returns the amount the gateway actually captured, and the booking stays `PENDING` until the user pays correctly or it expires. An admin endpoint to list these rows is planned but not built (§4.4).
   - **Match:** attempt the compare-and-set:
     ```sql
     UPDATE bookings SET status = 'CONFIRMED'
     WHERE  id = :bookingId AND status = 'PENDING';
     ```
     - **1 row updated:** `show_seats` `HELD → BOOKED` for this booking; `payments.status = 'SUCCESS'`; insert a `tickets` row (`ACTIVE`, random `unique_code`). Commit.
     - **0 rows updated** (booking already `EXPIRED`, `CANCELLED`, or `CONFIRMED` by an earlier payment): the money arrived but the seats are not ours → `payments.status = 'REFUND_PENDING'` and the refund worker picks it up. Commit.
6. Refund event (same signature check and `FOR UPDATE` lock as above) → act only if the payment is `REFUND_PENDING`: set `payments.status = 'REFUNDED'`. If it is already `REFUNDED`, it is a duplicate delivery → do nothing. Any other status is unexpected → log it for investigation and do nothing.
7. Return `200` so the gateway stops retrying.

**Race with the expiry job:** if the job has locked the booking row, the webhook's `UPDATE` waits, then re-checks `status = 'PENDING'`, finds `EXPIRED`, updates 0 rows, and takes the refund path. If the webhook commits first, the job's `WHERE status = 'PENDING'` matches nothing. Exactly one wins.

**Webhook implementation notes:**
- **Signature:** header `X-Gateway-Signature` = hex `HMAC-SHA256(secret, raw request body)`. The secret is `app.payment.webhook-secret` (at least 32 bytes; the app refuses to start without it, like `app.jwt.secret`). Kept out of git: `application-local.properties` locally, a fixed test-only value in `application-test.properties`.
- The controller takes the body as `byte[]` and verifies **before** parsing: parsing and re-serialising would change the bytes (`250.00` → `250.0`, key order, whitespace) and break the HMAC. Signatures are compared with `MessageDigest.isEqual` (constant time), so response timing leaks nothing about a guessed signature. A new `Mac` instance per call, because `Mac` is not thread-safe.
- Responses: wrong or missing signature → `401`; signed but unreadable JSON → `400`; everything else, including an unknown order or event type → `200`, so the gateway stops retrying.
- Payload (the fake gateway's format): `{"event": "payment.success" | "payment.failed" | "refund.processed", "orderId", "paymentId", "amount", "method"}`. Amounts are compared with `BigDecimal.compareTo` (`250.0` equals `250.00`).
- **Why duplicates are harmless**, layer by layer: the `FOR UPDATE` lock on the payment row makes a parallel duplicate wait for the first delivery to commit; the status check then makes it a no-op; the booking compare-and-set lets at most one transaction confirm; and `UNIQUE(gateway_payment_id)`, the one-`SUCCESS`-per-booking index and `uq_tickets_booking` stop anything that slips past the code.
- Status changes use `JdbcTemplate` like the expiry job and cancellation, and set `updated_at = now()` explicitly: `@UpdateTimestamp` only fires on JPA saves, and the refund worker's index orders by `updated_at`. The ticket is saved through JPA in the same transaction so Hibernate assigns its UUIDv7.
- Ticket `unique_code` (the QR payload): 24 bytes from `SecureRandom`, Base64url without padding (32 characters), so codes cannot be guessed.
- **Lock order:** the webhook locks **payment → booking**. Any other transaction that touches both (cancelling a `CONFIRMED` booking, §3.5) must lock them in the same order, or the two can deadlock.
- Tested: bad signature, confirm, sequential and parallel duplicate deliveries (one ticket), success after cancel → refund, amount mismatch, late success after failure, failure after success ignored, refund event and its duplicate, unknown order, and a real race between the webhook and the expiry job (exactly one wins, never a mixed state).

A payment that succeeds while the booking is still `PENDING` (even a few seconds past `expires_at`, before the job runs) is confirmed: the seats are still held for this booking, so honouring the payment is safe and better for the customer.

**Refund worker:** a scheduled job picks up `REFUND_PENDING` payments and calls the gateway refund API, using `payments.id` as the gateway idempotency key so retries never refund twice. The gateway's refund webhook moves the payment to `REFUNDED`.

**Refund worker implementation notes:**
- **No lock during the gateway call.** A slow gateway would otherwise hold a DB connection and the payment row lock, blocking webhooks and cancellations on that payment. The work is split into a short claim transaction and an HTTP call made outside any transaction.
- **The claim is a lease** (`payments.refund_requested_at`, V7), taken in one statement:
  ```sql
  UPDATE payments SET refund_requested_at = now()
  WHERE  id IN (SELECT id FROM payments
                WHERE  status = 'REFUND_PENDING'
                  AND  (refund_requested_at IS NULL OR refund_requested_at < now() - :retryAfter)
                ORDER  BY updated_at LIMIT :batch
                FOR UPDATE SKIP LOCKED)
  RETURNING id, gateway_payment_id;
  ```
  `SKIP LOCKED` keeps two worker instances from claiming the same rows and skips a payment the webhook is processing right now. The row lock ends at commit; the lease is what stops anyone asking again before `app.payment.refund-retry-after` (`PT15M`). It also stops the worker from calling again on every run while it waits for `refund.processed`. The order uses `idx_payments_refund_pending`.
- **Crashes are safe.** A crash after the claim, or after the gateway accepted the refund, leaves the payment `REFUND_PENDING`; the lease runs out and the next run asks again with the same idempotency key, so the gateway returns the refund it already made. A failed call is logged and retried the same way.
- **Full refund, no amount.** The worker refunds by `gateway_payment_id` with no amount ("everything captured"), which is also correct for `AMOUNT_MISMATCH`, where the captured amount differs from `payments.amount`.
- The worker never sets `REFUNDED` itself: only the signed `refund.processed` webhook does.
- Three beans, as with hold expiry: `RefundJob` (`@Scheduled`, every `app.payment.refund-interval`, `PT1M`), `RefundWorker` (not transactional, calls `PaymentGateway.refund(gatewayPaymentId, idempotencyKey)`), `RefundClaimService` (`@Transactional` claim). `FakePaymentGateway` remembers idempotency keys like a real gateway.
- Tested: one refund requested and the lease recorded, no second call while the lease is fresh, a retry after the lease expires still makes exactly one refund, the refund webhook ends it, `INITIATED` payments untouched, and two workers in parallel claim each payment once.

### 3.5 User Cancellation
- **`PENDING` booking** (user leaves checkout). In one transaction, using the same compare-and-set as the expiry job:
  ```sql
  UPDATE bookings SET status = 'CANCELLED'
  WHERE  id = :id AND user_id = :userId AND status = 'PENDING';
  -- 0 rows → 409 (already confirmed, expired or cancelled)

  UPDATE show_seats SET status = 'AVAILABLE', booking_id = NULL
  WHERE  booking_id = :id AND status = 'HELD';
  ```
  If the user clicks Cancel at the same moment a success webhook arrives, the two `UPDATE ... WHERE status = 'PENDING'` statements race on the same booking row and exactly one changes it. If the cancellation commits first, the webhook updates 0 rows and takes the `REFUND_PENDING` path in §3.4. If the webhook commits first, the cancellation updates 0 rows and returns `409`, because the booking is now `CONFIRMED`. The user can still cancel it under the confirmed-booking rule below.
- **`CONFIRMED` booking**, allowed until a cutoff before `shows.start_time` (`app.booking.cancellation-cutoff`, default `PT2H`). In one transaction:
  1. Lock the booking's `SUCCESS` payment first (owner check in the join):
     ```sql
     SELECT p.id FROM payments p JOIN bookings b ON b.id = p.booking_id
     WHERE  p.booking_id = :id AND b.user_id = :userId AND p.status = 'SUCCESS'
     FOR UPDATE OF p;            -- no row → not confirmed, not the caller's, or already cancelled
     ```
  2. Compare-and-set with the cutoff in the same statement (0 rows → past the cutoff → `409`):
     ```sql
     UPDATE bookings b SET status = 'CANCELLED'
     FROM   shows s
     WHERE  b.id = :id AND b.status = 'CONFIRMED'
       AND  s.id = b.show_id AND s.start_time > now() + :cutoff;
     ```
  3. `show_seats` `BOOKED → AVAILABLE`, `booking_id = NULL`. The seats can be sold again.
  4. `tickets` `ACTIVE → VOID`. If no `ACTIVE` ticket is found (already `USED`), throw `409`: the exception rolls back steps 2–3, so a used ticket is never refunded.
  5. The `SUCCESS` payment → `REFUND_PENDING`, `updated_at = now()` (the refund worker in §3.4 takes over).
- **Lock order: payment → booking, everywhere.** The webhook (§3.4) can only find the payment first (it receives an `orderId`), so every transaction that touches both rows locks the payment first. Opposite orders would let the webhook and a cancellation deadlock (each holding one row and waiting for the other); Postgres would abort one with `40P01`. `FOR UPDATE OF p` locks only the payment row (a plain `FOR UPDATE` on the join would lock the booking too). The `PENDING` path runs first and, when it matches 0 rows, keeps no lock, so the `CONFIRMED` path starts holding nothing. A late success webhook for a *second* payment of the same booking locks its own payment and then the booking: neither side holds the booking while waiting, so there is no cycle, and that webhook takes the refund path. Retries are only a safety net: deadlock aborts become `409` through the `PessimisticLockingFailureException` handler, and a failed webhook returns `500`, so the gateway re-sends it.
- **Cutoff vs check-in:** the cutoff must be at least as long as the check-in window before the show (§3.6, 1 hour), so a ticket that can be cancelled can never have been scanned. Step 4's `USED` check enforces this if the settings ever drift.
- Two cancellations at once both wait on the payment lock; the loser re-reads `p.status`, finds `REFUND_PENDING`, and gets `409` "already cancelled".
- `booking_seats` rows are untouched: they keep the record of what was bought and at what price.
- Endpoint: `POST /api/bookings/{bookingId}/cancel`, not `DELETE`: the booking is never deleted, it stays as `CANCELLED` with its seat ledger. The response is the updated booking.
- The owner check is part of the compare-and-set (`AND user_id = :userId`). When it updates 0 rows, a follow-up read explains why: someone else's or an unknown booking → `404` (never `403`, which would confirm the booking exists); otherwise `409` naming the current status (already cancelled, expired, or a confirmed booking past the cutoff).
- A `PENDING` booking past `expires_at` that the expiry job has not reached yet can still be cancelled; the seats are released either way.
- Tested as a real race: cancellation and the expiry job run in parallel on the same expired hold, and exactly one of them changes the booking.
- Confirmed cancellation is tested for: seats released and sellable again, ticket `VOID` (still returned by the ticket endpoint), payment `REFUND_PENDING`, cutoff `409` with nothing changed, a `USED` ticket rolling back everything, second cancel `409`, someone else's booking `404`, two parallel cancels (exactly one wins), and a cancel racing a late success of a second payment (no deadlock; both payments end `REFUND_PENDING`).

### 3.6 Gate Check-In (QR Scan)
Requires the `STAFF` or `ADMIN` role. One atomic statement decides, so the same QR cannot be used twice even if two gates scan it at once. The time window (from `app.checkin.opens-before`, `PT1H`, before `start_time` until `end_time`) is part of the same statement:
```sql
UPDATE tickets t SET status = 'USED', checked_in_at = now()
FROM   bookings b
JOIN   shows   s  ON s.id  = b.show_id
JOIN   movies  m  ON m.id  = s.movie_id
JOIN   screens sc ON sc.id = s.screen_id
WHERE  t.booking_id  = b.id
  AND  t.unique_code = :code
  AND  t.status      = 'ACTIVE'
  AND  now() >= s.start_time - :opensBefore
  AND  now() <  s.end_time
RETURNING t.id, t.booking_id, m.title, sc.name, s.start_time, t.checked_in_at;
```
- **Two gates at once:** the second `UPDATE` waits for the first one's row lock. After the first commits, Postgres re-checks the `WHERE` against the committed row, finds `USED`, and updates 0 rows. A `SELECT` followed by an `UPDATE` would let both gates read `ACTIVE`.
- **0 rows → explain** with a follow-up read of the ticket and its show. In READ COMMITTED it sees what a winning gate just committed. Postgres `now()` is fixed for the transaction, so the explanation uses the same instant as the decision and can't contradict it.
- **Responses:**
  - `200`: `ticketId`, `bookingId`, `movieTitle`, `screenName`, `startTime`, `checkedInAt` and `seats` (e.g. `["A1"]`), which is what the gate screen shows.
  - `409` ProblemDetail with a machine-readable `reason`:
    - `ALREADY_USED`, plus `checkedInAt`, so staff can tell a forwarded screenshot from a second scan
    - `CANCELLED`, so staff can send the customer to the box office
    - `TOO_EARLY`, plus `opensAt`
    - `SHOW_ENDED`
  - `404` for an unknown code. Codes are 192 random bits, so a 404 reveals nothing that could be guessed.
  - `400` for a blank code.
- The code is `strip()`ped (scanners may add a newline) and looked up through `uq_tickets_unique_code`.
- Not done: tying staff to a venue. Any staff account can scan any ticket, and the response shows the movie and screen so a wrong-venue ticket is obvious.
- Tested: admitted once and then `ALREADY_USED`, 8 gates scanning in parallel (exactly one admitted, 7 `ALREADY_USED`), cancelled, too early (ticket stays `ACTIVE`), show ended, unknown code, blank code, and customers get `403`.

### 3.7 Invariants Enforced in Application Code
Some rules span tables or need business logic, so the database cannot enforce them alone. Services must check them, and integration tests should cover each one:
- `show_seats.show_id` equals `bookings.show_id` for the booking it points to (guaranteed by the `WHERE show_id = :showId` in §3.2).
- `booking_seats.seat_id` belongs to the screen of `bookings.show_id`.
- At show creation, a `show_pricing` row exists for **every** `seat_type` present on that screen; otherwise reject the show. Show creation inserts the show, its pricing, and all its `show_seats` in **one transaction**.
- `payments.amount` equals `bookings.total_amount` when the payment is created.
- Every seat price is at least `0.01`, so every booking total can be paid (`CHECK (amount > 0)` on `payments`).
- `tickets` are created only when a booking moves to `CONFIRMED` (§3.4).
- Optional string fields (`users.phone`, `movies.poster_url`) are trimmed, and blank values are converted to `NULL` before saving. Emails are trimmed before saving; uniqueness is case-insensitive through `LOWER(email)`.
- Every status change follows the allowed transitions:
  - Booking: `PENDING → CONFIRMED | EXPIRED | CANCELLED`, `CONFIRMED → CANCELLED`
  - ShowSeat: `AVAILABLE → HELD → BOOKED`, `HELD → AVAILABLE`, `BOOKED → AVAILABLE`
  - Payment: `INITIATED → SUCCESS | FAILED | REFUND_PENDING`, `FAILED → SUCCESS | REFUND_PENDING` (late success webhook, §3.4), `SUCCESS → REFUND_PENDING → REFUNDED`
  - Ticket: `ACTIVE → USED | VOID`

---

## 4. API Endpoint List

Conventions: JSON over HTTPS, JWT bearer auth, path variables named after their entity (`{showId}`, `{bookingId}`), and `409 Conflict` for every lost race in §3. The paths below are the same ones used in §3.2–§3.6.

**Dates and times:** timestamps in requests and responses are ISO-8601 instants in UTC (e.g. `2026-12-08T13:30:00Z`); the frontend converts them for display. A calendar-date parameter such as `?date=2026-12-08` is interpreted in **`Asia/Kolkata`** (all venues are in India, which has a single timezone): it selects shows with `start_time` in `[date 00:00 IST, date+1 00:00 IST)`. If venues outside India are ever added, store a `time_zone` column on `cities` and use the city's zone instead. The zone is configured once as `app.catalog.time-zone`. Shows that have already started are never listed, and `date` defaults to today.

**Browsing responses:**
- `GET /api/shows/{showId}` returns `movieEndsAt` (start + movie duration) instead of the stored `end_time`, which includes the cleaning buffer and is a scheduling detail. It loads show, movie, screen, venue and city in one query (`join fetch`).
- `GET /api/shows/{showId}/seats` is a DTO projection (one query, no entities), sorted like a cinema: by row-label length, then label, then seat number (`A … Z, AA, AB …`). Each entry carries the `showSeatId` used when holding seats.
- `GET /api/movies/{movieId}/shows` groups shows by venue (ordered by venue name, then start time) and uses `idx_shows_movie_start`.
- Integration tests assert the number of SQL statements for these endpoints, so an N+1 regression fails the build.

**Errors:** every error the API raises has the same `application/problem+json` body (`title`, `status`, `detail`), except the payment webhook, whose `400` and `401` are empty because only the gateway reads them.
- `GlobalExceptionHandler` covers errors raised in controllers and services. Failed validation of a request body also carries `errors`, a map of field name to message.
- `401` and `403` are decided in the security filters, before a request reaches the controllers, so that handler never sees them. `ProblemDetailSecurityHandler` writes their body instead. It calls Spring's bearer-token handlers first, which set the status and the `WWW-Authenticate` header.
- The `401` text is the same for a missing, forged and expired token.

**Paging:** `GET /api/bookings?page=0` returns 20 bookings per page, newest first (`page` 0–1000, otherwise `400`). The response is a plain list: a page with fewer than 20 entries is the last one. The order is `created_at DESC, id DESC`, so bookings with the same time cannot swap places between pages. The admin lists are not paged, because a catalog stays small.

**Ticket response** (`GET /api/bookings/{bookingId}/ticket`):
- Returns `ticketId`, `code` (the QR payload, §3.6), `status`, `issuedAt`, `checkedInAt` (null until scanned) and the same `booking` object as `GET /api/bookings/{bookingId}` (summary + seats), so the ticket screen needs one call.
- Someone else's or an unknown booking → `404` (the owner check runs first, by reusing `BookingQueryService.myBooking`). A booking without a ticket (`PENDING`, `EXPIRED`, or cancelled before payment) → `404` naming the booking's status.
- A ticket is returned in **every** status: `VOID` after a confirmed booking is cancelled, `USED` after check-in. The customer sees why it no longer works instead of a "not found".
- Three queries: booking summary, its seats, the ticket (`findByBookingId`; `uq_tickets_booking` guarantees at most one).

**Naming note:** a hold is created under the show (`POST /api/shows/{showId}/holds`) because the user picks seats for a show. The hold creates a `PENDING` booking, and every later action addresses that booking (`/api/bookings/{bookingId}/...`).

### 4.1 Public (no auth)
| Method | Path | Purpose | Ref |
|---|---|---|---|
| POST | `/api/auth/register` | Create a `CUSTOMER` account | — |
| POST | `/api/auth/login` | Returns a JWT | — |
| GET | `/api/cities` | List cities | — |
| GET | `/api/cities/{cityId}/movies` | Movies with upcoming shows in a city | — |
| GET | `/api/movies/{movieId}` | Movie details | — |
| GET | `/api/movies/{movieId}/shows?cityId=&date=` | Shows for a movie, grouped by venue | — |
| GET | `/api/shows/{showId}` | Show details (movie, screen, venue, times) | — |
| GET | `/api/shows/{showId}/seats` | Seat map: `show_seats` with row, number, type, price, status | — |
| POST | `/api/webhooks/payment` | Payment gateway callbacks (success, failure, refund). Authenticated by gateway signature, not JWT | §3.4 |
| GET | `/actuator/health` | `UP` when the app and its database work | — |
| GET | `/swagger-ui.html`, `/v3/api-docs` | API docs, as a page and as OpenAPI JSON | — |

### 4.2 Customer (`CUSTOMER` role, own resources only)
| Method | Path | Purpose | Ref |
|---|---|---|---|
| GET | `/api/users/me` | Own profile | — |
| POST | `/api/shows/{showId}/holds` | Hold seats and create a `PENDING` booking. Body: `{ "showSeatIds": [..] }` | §3.2 |
| GET | `/api/bookings?page=` | Own booking history, 20 per page | §4 |
| GET | `/api/bookings/{bookingId}` | Booking details, seats, status, `expires_at` | — |
| POST | `/api/bookings/{bookingId}/payments` | Create a gateway order for a `PENDING` booking | §3.4 |
| POST | `/api/bookings/{bookingId}/cancel` | Cancel a `PENDING` or `CONFIRMED` booking | §3.5 |
| GET | `/api/bookings/{bookingId}/ticket` | Ticket with QR payload (`unique_code`) and booking details; exists once `CONFIRMED`, also shown when `USED` or `VOID` | §3.4, §4 |

### 4.3 Staff (`STAFF` or `ADMIN` role)
| Method | Path | Purpose | Ref |
|---|---|---|---|
| POST | `/api/check-ins` | Scan a QR code. Body: `{ "code": "..." }`. Marks the ticket `USED` or returns the rejection reason | §3.6 |

### 4.4 Admin (`ADMIN` role)
| Method | Path | Purpose | Ref |
|---|---|---|---|
| POST / PUT | `/api/admin/cities`, `/api/admin/cities/{cityId}` | Manage cities | — |
| GET / POST / PUT | `/api/admin/venues`, `/api/admin/venues/{venueId}` | List and manage venues | — |
| GET / POST / PUT | `/api/admin/screens`, `/api/admin/screens/{screenId}` | List and manage screens (including `cleaning_buffer_minutes`). The list adds venue, city and `seatTypes`, which tells the show form which prices to ask for; empty means no seat layout yet. Two queries, however many screens | — |
| POST | `/api/admin/screens/{screenId}/seats` | Bulk-create a screen's seat layout | — |
| GET / POST / PUT | `/api/admin/movies`, `/api/admin/movies/{movieId}` | List and manage movies | — |
| POST | `/api/admin/shows` | Schedule a show with its `show_pricing`. Generates `show_seats` in one transaction; overlap → `409` | §3.1, §3.7 |

`GET` lists every row; `PUT` needs the id.

**Planned, not built:** `GET /api/admin/payments?status=REFUND_PENDING&reviewReason=AMOUNT_MISMATCH` to monitor stuck refunds and payments flagged for review (both filters optional, §3.4). Until then these rows are only visible in the database.

### 4.5 Local development only (`local` profile)
| Method | Path | Purpose | Ref |
|---|---|---|---|
| POST | `/api/dev/pay` | Simulates a successful payment. Needs a login. Body: `{ "orderId": "...", "amount": 250.00 }` | §3.4 |

---

## 5. Frontend

React with Vite and React Router, in `frontend/`. In development, Vite forwards `/api` to `localhost:8080`, so the browser sees one origin and the backend needs no CORS setup.

| Path | Page | Who |
|---|---|---|
| `/` | Choose a city, see its movies | Everyone |
| `/movies/:movieId?city=` | Show times by date | Everyone |
| `/shows/:showId` | Seat map; holding seats needs a login | Everyone |
| `/login`, `/register` | Log in, create an account | Everyone |
| `/bookings`, `/bookings/:bookingId` | Own bookings; countdown, pay, QR ticket, cancel | Logged in |
| `/check-in` | Check tickets at the entrance | Staff, admin |
| `/admin` | Add movies, schedule shows | Admin |
| `/admin/cinemas` | Add cities, venues, screens and seat layouts | Admin |

- **All requests go through `src/api.js`.** It adds the token and turns error bodies into messages. On a `401` it drops the stored token and tries once more without it, so public pages keep working after the token expires; if the request really needs a login, it opens the login page.
- **The role is read from the token only to choose which links to show.** Permission is always decided by the backend.
- The token is kept in `localStorage`, so a login survives a page reload. The trade-off is that any script running on the page could read it. Tokens last 1 hour (`app.jwt.ttl`), which limits the damage.
- **Times** are always shown in `Asia/Kolkata`, and the show form sends times with `+05:30`, whatever the computer's own time zone is.
- **Seat map:** a seat held by someone else and one held by you look the same, because the seat map is public and does not say whose seat it is. The page therefore looks up the user's own bookings and links to any active hold for that show.
- **Expired holds:** the server marks them up to about 30 seconds late (§3.3), so the pages also compare `expiresAt` with the current time.
- The admin pages only add things. Editing works through the API.

---

## 6. Tests

- Integration tests run the whole app against a real PostgreSQL, because the guarantees in §3 come from its locks and constraints.
- PostgreSQL starts in Docker (Testcontainers) unless `app.test.docker=false`, set in the git-ignored `application-test-local.properties`, points the tests at a local database. That database must be used for nothing else: the tests empty it.
- All integration tests share one `@IntegrationTest` setup, so Spring can reuse a started app across test classes.
- GitHub Actions (`.github/workflows/tests.yml`) runs the backend tests, and the frontend lint and build, on every push to `main` and every pull request.
