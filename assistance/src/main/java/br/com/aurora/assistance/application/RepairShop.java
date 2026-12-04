package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.ShopEstimate;
import java.util.Optional;

/** Port: a partner shop, asked for the estimate of a vehicle of a claim. Empty when the shop refuses to send it. */
public interface RepairShop {

    Optional<ShopEstimate> estimate(String claimNumber, String plate);
}
