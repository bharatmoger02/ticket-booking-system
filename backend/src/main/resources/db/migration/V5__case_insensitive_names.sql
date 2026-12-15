-- V5: catalog names are unique regardless of case ("Karwar" = "karwar")
-- Replaces the case-sensitive UNIQUE constraints from V2 with functional unique indexes.

ALTER TABLE cities DROP CONSTRAINT uq_cities_name_state;
CREATE UNIQUE INDEX idx_cities_name_state_lower ON cities (LOWER(name), LOWER(state));

ALTER TABLE venues DROP CONSTRAINT uq_venues_city_name;
CREATE UNIQUE INDEX idx_venues_city_name_lower ON venues (city_id, LOWER(name));

ALTER TABLE screens DROP CONSTRAINT uq_screens_venue_name;
CREATE UNIQUE INDEX idx_screens_venue_name_lower ON screens (venue_id, LOWER(name));