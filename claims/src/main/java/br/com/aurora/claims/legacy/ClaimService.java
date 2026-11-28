package br.com.aurora.claims.legacy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/**
 * The claims service of the legacy system, imported as it was. Every step of a claim goes through {@link #process},
 * with the action as text.
 */
public class ClaimService {

    private final ClaimDao dao;

    public ClaimService(ClaimDao dao) {
        this.dao = dao;
    }

    public long report(
            String policyNumber,
            String plate,
            LocalDate eventDate,
            LocalDate noticeDate,
            BigDecimal referenceValue,
            BigDecimal deductible) {
        ClaimRecord c = new ClaimRecord();
        c.setId(dao.nextId());
        c.setPolicyNumber(policyNumber);
        c.setPlate(plate);
        c.setEventDate(eventDate);
        c.setNoticeDate(noticeDate);
        c.setReferenceValue(referenceValue);
        c.setDeductible(deductible);
        c.setStatus("REPORTED");
        dao.save(c);
        return c.getId();
    }

    public ClaimRecord find(long id) {
        return dao.find(id);
    }

    public void process(long id, String action, BigDecimal amount) {
        ClaimRecord c = dao.find(id);
        if (c == null) {
            throw new IllegalArgumentException("claim not found: " + id);
        }
        switch (action) {
            case "INSPECT" -> c.setStatus("IN_INSPECTION");
            case "ESTIMATE" -> estimate(c, amount);
            case "DECIDE" -> decide(c);
            case "START_REPAIR" -> c.setStatus("IN_REPAIR");
            case "FINISH_REPAIR" -> c.setStatus("COMPLETED");
            case "PAY" -> pay(c);
            case "DENY" -> c.setStatus("DENIED");
            default -> throw new IllegalArgumentException("unknown action: " + action);
        }
        dao.save(c);
    }

    private static void estimate(ClaimRecord c, BigDecimal amount) {
        if (amount == null) {
            throw new IllegalArgumentException("estimate without amount");
        }
        c.setRepairEstimate(amount);
        c.setStatus("IN_ADJUSTMENT");
    }

    private void decide(ClaimRecord c) {
        c.setIndemnity(calculateIndemnity(c));
        if (c.getLossType().equals("TOTAL")) {
            c.setStatus("TOTAL_LOSS");
            return;
        }
        c.setStatus("REPAIR_AUTHORIZED");
    }

    private static void pay(ClaimRecord c) {
        c.getPayments().add(c.getIndemnity());
        c.setStatus("INDEMNIFIED");
    }

    public BigDecimal calculateIndemnity(ClaimRecord c) {
        if (!isIndemnifiable(c)) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (isTotalLoss(c)) {
            c.setLossType("TOTAL");
            return c.getReferenceValue().setScale(2, RoundingMode.HALF_UP);
        }
        c.setLossType("PARTIAL");
        return partialIndemnity(c).setScale(2, RoundingMode.HALF_UP);
    }

    private static boolean isIndemnifiable(ClaimRecord c) {
        return c.getStatus() != null
                && !c.getStatus().equals("DENIED")
                && c.getRepairEstimate() != null
                && c.getReferenceValue() != null;
    }

    private static boolean isTotalLoss(ClaimRecord c) {
        BigDecimal limit = c.getReferenceValue().multiply(new BigDecimal("0.75"));
        return c.getRepairEstimate().compareTo(limit) > 0;
    }

    private static BigDecimal partialIndemnity(ClaimRecord c) {
        if (c.getDeductible() == null) {
            return c.getRepairEstimate();
        }
        // Never below zero: an estimate under the deductible pays nothing.
        return c.getRepairEstimate().subtract(c.getDeductible()).max(BigDecimal.ZERO);
    }

    public BigDecimal totalPaid(long id) {
        BigDecimal total = BigDecimal.ZERO;
        for (BigDecimal p : dao.find(id).getPayments()) {
            total = total.add(p);
        }
        return total;
    }
}
