-- Repair estimates (lesson 15-09). Until then they lived in memory, and a restart of the back office took with it the
-- estimates waiting for the adjuster (RN02). The claim is another aggregate: the estimate keeps only its id.
CREATE TABLE repair_estimate (
    id            UUID           PRIMARY KEY,
    claim_id      UUID           NOT NULL,
    shop          VARCHAR(120)   NOT NULL,
    amount        NUMERIC(12, 2) NOT NULL,
    status        VARCHAR(20)    NOT NULL,
    replaces      UUID,
    superseded_by UUID
);

CREATE INDEX ix_repair_estimate_claim ON repair_estimate (claim_id);
