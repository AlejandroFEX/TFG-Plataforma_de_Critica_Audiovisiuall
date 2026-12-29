-- Temporadas de las series (ficha de una serie)
CREATE TABLE title_season (
    title_id      BIGINT       NOT NULL REFERENCES title (id) ON DELETE CASCADE,
    season_number INTEGER      NOT NULL,
    name          VARCHAR(300),
    episode_count INTEGER      NOT NULL DEFAULT 0,
    air_date      DATE,
    PRIMARY KEY (title_id, season_number),
    CONSTRAINT ck_title_season_episodes CHECK (episode_count >= 0)
);
