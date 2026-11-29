package br.com.aurora.claims.adapters.rest;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/** The body of a repair estimate: the shop, on a submission, and the amount. */
record RepairEstimateRequest(
        @Nullable String shop, @Nullable BigDecimal amount) {}
