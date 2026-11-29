package br.com.aurora.claims.domain;

/** Where a repair estimate is (RN11): open for the shop, authorized by the adjustment, or superseded by a new one. */
public sealed interface EstimateStatus {

    record Open() implements EstimateStatus {}

    record Authorized() implements EstimateStatus {}

    record Superseded(RepairEstimateId by) implements EstimateStatus {}
}
