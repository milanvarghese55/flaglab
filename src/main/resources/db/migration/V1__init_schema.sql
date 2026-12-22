CREATE TABLE experiments (
    id                      UUID PRIMARY KEY,
    experiment_key          VARCHAR(128) NOT NULL UNIQUE,
    name                    VARCHAR(256) NOT NULL,
    description             TEXT,
    experiment_type         VARCHAR(32)  NOT NULL,
    status                  VARCHAR(32)  NOT NULL,
    rollout_bps             INTEGER      NOT NULL CHECK (rollout_bps BETWEEN 0 AND 10000),
    salt                    VARCHAR(128) NOT NULL,
    default_variant_key     VARCHAR(64)  NOT NULL,
    version                 BIGINT       NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ  NOT NULL,
    updated_at              TIMESTAMPTZ  NOT NULL
);

CREATE TABLE variants (
    id              UUID PRIMARY KEY,
    experiment_id   UUID         NOT NULL REFERENCES experiments (id) ON DELETE CASCADE,
    variant_key     VARCHAR(64)  NOT NULL,
    name            VARCHAR(256) NOT NULL,
    weight_bps      INTEGER      NOT NULL CHECK (weight_bps BETWEEN 0 AND 10000),
    is_control      BOOLEAN      NOT NULL,
    payload_json    JSONB,
    UNIQUE (experiment_id, variant_key)
);

CREATE TABLE targeting_rules (
    id              UUID PRIMARY KEY,
    experiment_id   UUID         NOT NULL REFERENCES experiments (id) ON DELETE CASCADE,
    attribute       VARCHAR(128) NOT NULL,
    operator        VARCHAR(32)  NOT NULL,
    values_json     JSONB        NOT NULL,
    priority        INTEGER      NOT NULL DEFAULT 0
);

CREATE TABLE user_overrides (
    id              UUID PRIMARY KEY,
    experiment_id   UUID         NOT NULL REFERENCES experiments (id) ON DELETE CASCADE,
    user_id         VARCHAR(256) NOT NULL,
    variant_key     VARCHAR(64)  NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL,
    UNIQUE (experiment_id, user_id)
);

CREATE TABLE audit_log (
    id              UUID PRIMARY KEY,
    experiment_id   UUID,
    experiment_key  VARCHAR(128) NOT NULL,
    action          VARCHAR(64)  NOT NULL,
    actor           VARCHAR(128) NOT NULL,
    before_state    JSONB,
    after_state     JSONB,
    created_at      TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_audit_log_experiment_key_created
    ON audit_log (experiment_key, created_at DESC);

CREATE TABLE exposure_events (
    id              UUID PRIMARY KEY,
    event_id        VARCHAR(128) NOT NULL UNIQUE,
    experiment_key  VARCHAR(128) NOT NULL,
    user_id         VARCHAR(256) NOT NULL,
    variant_key     VARCHAR(64)  NOT NULL,
    occurred_at     TIMESTAMPTZ  NOT NULL,
    ingested_at     TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_exposure_experiment_variant
    ON exposure_events (experiment_key, variant_key);
CREATE INDEX idx_exposure_experiment_user
    ON exposure_events (experiment_key, user_id);

CREATE TABLE conversion_events (
    id              UUID PRIMARY KEY,
    event_id        VARCHAR(128) NOT NULL UNIQUE,
    experiment_key  VARCHAR(128) NOT NULL,
    user_id         VARCHAR(256) NOT NULL,
    metric_key      VARCHAR(128) NOT NULL,
    occurred_at     TIMESTAMPTZ  NOT NULL,
    ingested_at     TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_conversion_experiment_metric_user
    ON conversion_events (experiment_key, metric_key, user_id);
