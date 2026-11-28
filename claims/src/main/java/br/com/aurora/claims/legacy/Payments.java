package br.com.aurora.claims.legacy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** The payments of one claim. The list is not handed out: payments are only added and summed. */
public final class Payments {

    private final List<BigDecimal> items = new ArrayList<>();

    public void add(BigDecimal amount) {
        items.add(amount);
    }

    public BigDecimal total() {
        return items.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Override
    public String toString() {
        return items.toString();
    }
}
