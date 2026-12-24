-- V8: the link V4 announced but never created
ALTER TABLE show_seats
    ADD CONSTRAINT fk_show_seats_booking FOREIGN KEY (booking_id) REFERENCES bookings (id);
