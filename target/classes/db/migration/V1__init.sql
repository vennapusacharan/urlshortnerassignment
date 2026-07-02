CREATE TABLE short_urls (
    id          BIGSERIAL PRIMARY KEY,
    short_code  VARCHAR(10)  NOT NULL UNIQUE,
    long_url    TEXT         NOT NULL,
    custom_alias BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMP    NOT NULL DEFAULT now(),
    expires_at  TIMESTAMP,
    is_active   BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by  VARCHAR(100),
    click_count BIGINT       NOT NULL DEFAULT 0
);

CREATE INDEX idx_short_code ON short_urls(short_code);
CREATE INDEX idx_expires_at ON short_urls(expires_at) WHERE is_active = TRUE;

CREATE TABLE click_events (
    id           BIGSERIAL PRIMARY KEY,
    short_url_id BIGINT NOT NULL REFERENCES short_urls(id),
    clicked_at   TIMESTAMP NOT NULL DEFAULT now(),
    referrer     VARCHAR(500),
    user_agent   VARCHAR(500),
    ip_hash      VARCHAR(64)
);

CREATE INDEX idx_click_short_url_id ON click_events(short_url_id);

CREATE TABLE agent_executions (
    id                 BIGSERIAL PRIMARY KEY,
    workflow_id        VARCHAR(64)  NOT NULL,
    node_name          VARCHAR(50)  NOT NULL,
    status             VARCHAR(20)  NOT NULL,
    attempt            INT          NOT NULL DEFAULT 1,
    started_at         TIMESTAMP,
    completed_at       TIMESTAMP,
    input_context      TEXT,
    output_context     TEXT,
    decision_rationale TEXT,
    error_detail       TEXT
);

CREATE INDEX idx_workflow_id ON agent_executions(workflow_id);

CREATE TABLE approval_checkpoints (
    id           BIGSERIAL PRIMARY KEY,
    workflow_id  VARCHAR(64)  NOT NULL,
    gate_name    VARCHAR(50)  NOT NULL,
    status       VARCHAR(20)  NOT NULL,
    requested_at TIMESTAMP    NOT NULL DEFAULT now(),
    resolved_at  TIMESTAMP,
    resolved_by  VARCHAR(100),
    comments     TEXT
);
