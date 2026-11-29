-- Claims context (lesson 05-08). The unique key closes the race of lesson 05-04 (RN10).
CREATE TABLE claim (
    id                UUID          PRIMARY KEY,
    idempotency_key   VARCHAR(64)   NOT NULL,
    policy_number     VARCHAR(15)   NOT NULL,
    plate             VARCHAR(7)    NOT NULL,
    event_date        DATE          NOT NULL,
    vehicle_condition VARCHAR(20)   NOT NULL,
    reported_on       DATE          NOT NULL,
    status            VARCHAR(20)   NOT NULL,
    amount            NUMERIC(12, 2),
    CONSTRAINT uk_claim_idempotency_key UNIQUE (idempotency_key)
);

CREATE INDEX ix_claim_policy_number ON claim (policy_number);

CREATE TABLE claim_review_reason (
    claim_id UUID        NOT NULL REFERENCES claim (id),
    reason   VARCHAR(30) NOT NULL,
    PRIMARY KEY (claim_id, reason)
);
