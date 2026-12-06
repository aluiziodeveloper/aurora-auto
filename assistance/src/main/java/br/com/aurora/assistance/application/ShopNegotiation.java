package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.ShopEstimate;
import java.math.BigDecimal;
import java.util.Optional;

/**
 * Port: the agent of a partner shop, asked to revise the estimate of a vehicle up to a ceiling (lesson 15-13). The shop
 * decides what it gives; empty when it refuses or does not answer in time.
 */
public interface ShopNegotiation {

    Optional<ShopEstimate> revise(String claimNumber, String plate, BigDecimal ceiling);
}
