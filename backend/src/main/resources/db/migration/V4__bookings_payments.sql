-- V4: bookings, booking_seats, payments, tickets

CREATE SEQUENCE booking_seats_seq START WITH 1 INCREMENT BY 50;

-- ---------- bookings ----------
CREATE TABLE bookings (
                          id            UUID           PRIMARY KEY,
                          status        VARCHAR(20)    NOT NULL,
                          total_amount  NUMERIC(10, 2) NOT NULL,
                          created_at    TIMESTAMPTZ    NOT NULL,
                          expires_at    TIMESTAMPTZ    NOT NULL,
                          version       BIGINT         NOT NULL DEFAULT 0,
                          user_id       UUID           NOT NULL,
                          show_id       BIGINT         NOT NULL,

                          CONSTRAINT fk_bookings_user          FOREIGN KEY (user_id) REFERENCES users (id),
                          CONSTRAINT fk_bookings_show          FOREIGN KEY (show_id) REFERENCES shows (id),
                          CONSTRAINT chk_bookings_status       CHECK (status IN ('PENDING', 'CONFIRMED', 'EXPIRED', 'CANCELLED')),
                          CONSTRAINT chk_bookings_total        CHECK (total_amount >= 0),
                          CONSTRAINT chk_bookings_expiry_order CHECK (expires_at > created_at)
);

-- Expiry job (§3.3): only PENDING rows are in this index, so it stays tiny
CREATE INDEX idx_bookings_pending_expires_at ON bookings (expires_at) WHERE status = 'PENDING';

-- "My bookings" history and the per-user hold cap (§3.2)
CREATE INDEX idx_bookings_user_created ON bookings (user_id, created_at DESC);

-- ---------- booking_seats ----------
CREATE TABLE booking_seats (
                               id          BIGINT         PRIMARY KEY,
                               price_paid  NUMERIC(10, 2) NOT NULL,
                               booking_id  UUID           NOT NULL,
                               seat_id     BIGINT         NOT NULL,

                               CONSTRAINT fk_booking_seats_booking   FOREIGN KEY (booking_id) REFERENCES bookings (id),
                               CONSTRAINT fk_booking_seats_seat      FOREIGN KEY (seat_id)    REFERENCES seats (id),
                               CONSTRAINT uq_booking_seats_booking_seat UNIQUE (booking_id, seat_id),
                               CONSTRAINT chk_booking_seats_price    CHECK (price_paid >= 0)
);

-- ---------- payments ----------
CREATE TABLE payments (
                          id                  UUID           PRIMARY KEY,
                          amount              NUMERIC(10, 2) NOT NULL,
                          status              VARCHAR(20)    NOT NULL,
                          method              VARCHAR(20),
                          gateway_order_id    VARCHAR(100)   NOT NULL,
                          gateway_payment_id  VARCHAR(100),
                          review_reason       VARCHAR(30),
                          created_at          TIMESTAMPTZ    NOT NULL,
                          updated_at          TIMESTAMPTZ    NOT NULL,
                          booking_id          UUID           NOT NULL,

                          CONSTRAINT fk_payments_booking            FOREIGN KEY (booking_id) REFERENCES bookings (id),
                          CONSTRAINT uq_payments_gateway_order_id   UNIQUE (gateway_order_id),
                          CONSTRAINT uq_payments_gateway_payment_id UNIQUE (gateway_payment_id),
                          CONSTRAINT chk_payments_amount            CHECK (amount > 0),
                          CONSTRAINT chk_payments_status  CHECK (status IN ('INITIATED', 'SUCCESS', 'FAILED', 'REFUND_PENDING', 'REFUNDED')),
                          CONSTRAINT chk_payments_method  CHECK (method IN ('UPI', 'CARD', 'NET_BANKING', 'WALLET')),
                          CONSTRAINT chk_payments_review  CHECK (review_reason IN ('AMOUNT_MISMATCH'))
);

-- A booking can never have two successful payments (§3.4)
CREATE UNIQUE INDEX idx_payments_one_success_per_booking ON payments (booking_id) WHERE status = 'SUCCESS';

-- All payments of one booking (the partial index above only covers SUCCESS rows)
CREATE INDEX idx_payments_booking ON payments (booking_id);

-- Refund worker (§3.4): finds REFUND_PENDING rows, oldest first
CREATE INDEX idx_payments_refund_pending ON payments (updated_at) WHERE status = 'REFUND_PENDING';

-- ---------- tickets ----------
CREATE TABLE tickets (
                         id             UUID         PRIMARY KEY,
                         unique_code    VARCHAR(64)  NOT NULL,
                         status         VARCHAR(20)  NOT NULL,
                         issued_at      TIMESTAMPTZ  NOT NULL,
                         checked_in_at  TIMESTAMPTZ,
                         booking_id     UUID         NOT NULL,

                         CONSTRAINT fk_tickets_booking     FOREIGN KEY (booking_id) REFERENCES bookings (id),
                         CONSTRAINT uq_tickets_unique_code UNIQUE (unique_code),
                         CONSTRAINT uq_tickets_booking     UNIQUE (booking_id),
                         CONSTRAINT chk_tickets_status     CHECK (status IN ('ACTIVE', 'USED', 'VOID')),
    -- USED <=> has a check-in time
                         CONSTRAINT chk_tickets_checked_in CHECK ((status = 'USED') = (checked_in_at IS NOT NULL))
);

-- ---------- link show_seats to bookings (column was created in V3) ----------