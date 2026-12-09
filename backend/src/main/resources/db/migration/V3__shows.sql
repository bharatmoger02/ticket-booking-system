
-- V3: shows, show_pricing, show_seats


CREATE SEQUENCE shows_seq        START WITH 1 INCREMENT BY 50;
CREATE SEQUENCE show_pricing_seq START WITH 1 INCREMENT BY 50;
CREATE SEQUENCE show_seats_seq   START WITH 1 INCREMENT BY 50;

-- ---------- shows ----------
CREATE TABLE shows (
    id          BIGINT       PRIMARY KEY,
    start_time  TIMESTAMPTZ  NOT NULL,
    end_time    TIMESTAMPTZ  NOT NULL,   -- start + movie duration + screen cleaning buffer
    movie_id    BIGINT       NOT NULL,
    screen_id   BIGINT       NOT NULL,

    CONSTRAINT fk_shows_movie   FOREIGN KEY (movie_id)  REFERENCES movies (id),
    CONSTRAINT fk_shows_screen  FOREIGN KEY (screen_id) REFERENCES screens (id),
    CONSTRAINT chk_shows_time_order CHECK (end_time > start_time),

    -- Design doc §3.1: no two shows on the same screen may overlap in time
    CONSTRAINT no_overlapping_shows_per_screen EXCLUDE USING gist (
        screen_id WITH =,
        tstzrange(start_time, end_time, '[)') WITH &&
    )
);

-- "Shows for this movie, from this time on" (GET /api/movies/{id}/shows)
CREATE INDEX idx_shows_movie_start ON shows (movie_id, start_time);

-- ---------- show_pricing ----------
CREATE TABLE show_pricing (
    id         BIGINT         PRIMARY KEY,
    seat_type  VARCHAR(20)    NOT NULL,
    price      NUMERIC(10, 2) NOT NULL,
    show_id    BIGINT         NOT NULL,

    CONSTRAINT fk_show_pricing_show       FOREIGN KEY (show_id) REFERENCES shows (id),
    CONSTRAINT uq_show_pricing_show_type  UNIQUE (show_id, seat_type),
    CONSTRAINT chk_show_pricing_price     CHECK (price >= 0),
    CONSTRAINT chk_show_pricing_seat_type CHECK (seat_type IN ('SILVER', 'GOLD', 'RECLINER'))
);

-- ---------- show_seats ----------
CREATE TABLE show_seats (
    id          BIGINT         PRIMARY KEY,
    status      VARCHAR(20)    NOT NULL,
    price       NUMERIC(10, 2) NOT NULL,
    show_id     BIGINT         NOT NULL,
    seat_id     BIGINT         NOT NULL,
    booking_id  UUID,                     -- FK to bookings is added in V4

    CONSTRAINT fk_show_seats_show       FOREIGN KEY (show_id) REFERENCES shows (id),
    CONSTRAINT fk_show_seats_seat       FOREIGN KEY (seat_id) REFERENCES seats (id),
    CONSTRAINT uq_show_seats_show_seat  UNIQUE (show_id, seat_id),
    CONSTRAINT chk_show_seats_price     CHECK (price >= 0),
    CONSTRAINT chk_show_seats_status    CHECK (status IN ('AVAILABLE', 'HELD', 'BOOKED')),
    -- AVAILABLE <=> no booking; HELD/BOOKED <=> always a booking
    CONSTRAINT chk_show_seats_booking_matches_status
        CHECK ((status = 'AVAILABLE') = (booking_id IS NULL))
);

-- Seat map and "seats left" counts for a show
CREATE INDEX idx_show_seats_show_status ON show_seats (show_id, status);

-- Expiry job and cancellation: UPDATE show_seats ... WHERE booking_id = :id
CREATE INDEX idx_show_seats_booking ON show_seats (booking_id) WHERE booking_id IS NOT NULL;