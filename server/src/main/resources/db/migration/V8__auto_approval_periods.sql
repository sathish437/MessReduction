CREATE TABLE IF NOT EXISTS mr_auto_approval_period (
    id BIGSERIAL PRIMARY KEY, version BIGINT NOT NULL DEFAULT 0,
    username VARCHAR(255) NOT NULL, from_date DATE NOT NULL, to_date DATE NOT NULL,
    department VARCHAR(255), year_filter VARCHAR(255), updated_by VARCHAR(255),
    started_at TIMESTAMP NOT NULL, closed_at TIMESTAMP
);
CREATE INDEX IF NOT EXISTS mr_auto_period_position ON mr_auto_approval_period(username, id);
CREATE TABLE IF NOT EXISTS mr_auto_approval_item (
    period_id BIGINT REFERENCES mr_auto_approval_period(id),
    form_id BIGINT NOT NULL, decision VARCHAR(20) NOT NULL,
    PRIMARY KEY(period_id, form_id)
);

ALTER TABLE mr_auto_accept_settings ADD COLUMN IF NOT EXISTS period_id BIGINT REFERENCES mr_auto_approval_period(id);
