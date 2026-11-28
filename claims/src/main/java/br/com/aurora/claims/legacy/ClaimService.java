package br.com.aurora.claims.legacy;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The claims service of the legacy system. The night batch still sends every step of a claim through
 * {@link #process}, with the action as text, and the service tells the claim what happened.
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
        ClaimRecord claim = new ClaimRecord(
                dao.nextId(),
                new ClaimNotice(policyNumber, plate, eventDate, noticeDate),
                new IndemnityTerms(referenceValue, deductible));
        dao.save(claim);
        return claim.getId();
    }

    public ClaimRecord find(long id) {
        return dao.find(id);
    }

    public void process(long id, String action, BigDecimal amount) {
        ClaimRecord claim = dao.find(id);
        if (claim == null) {
            throw new IllegalArgumentException("claim not found: " + id);
        }
        switch (Action.of(action)) {
            case INSPECT -> claim.inspect();
            case ESTIMATE -> claim.estimate(amount);
            case DECIDE -> claim.decide();
            case START_REPAIR -> claim.startRepair();
            case FINISH_REPAIR -> claim.finishRepair();
            case PAY -> claim.pay();
            case DENY -> claim.deny();
        }
        dao.save(claim);
    }

    public BigDecimal calculateIndemnity(ClaimRecord claim) {
        return claim.assessIndemnity();
    }

    public BigDecimal totalPaid(long id) {
        return dao.find(id).totalPaid();
    }
}
