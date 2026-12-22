-- Preferencias de género del usuario (onboarding tipo Netflix) y marca de onboarding hecho.
CREATE TABLE user_genre_preference (
    user_id       BIGINT  NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    tmdb_genre_id INTEGER NOT NULL,
    weight        INTEGER NOT NULL CHECK (weight > 0),
    PRIMARY KEY (user_id, tmdb_genre_id)
);

CREATE TABLE user_onboarding (
    user_id      BIGINT      PRIMARY KEY REFERENCES app_user (id) ON DELETE CASCADE,
    completed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Apoyan el catálogo por defecto (títulos de los críticos con más CP) y el filtro por género.
CREATE INDEX IF NOT EXISTS ix_title_genre_genre ON title_genre (genre_id);
CREATE INDEX IF NOT EXISTS ix_app_user_cp ON app_user (critic_points DESC) WHERE NOT simulated;
