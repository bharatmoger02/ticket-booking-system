-- V6: movie uniqueness ignores case, like the other catalog names (V5)
ALTER TABLE movies DROP CONSTRAINT uq_movies_title_lang_date;
CREATE UNIQUE INDEX idx_movies_title_lang_date_lower
    ON movies (LOWER(title), LOWER(language), release_date);