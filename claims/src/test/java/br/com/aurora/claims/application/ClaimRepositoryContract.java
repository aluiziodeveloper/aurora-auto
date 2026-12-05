package br.com.aurora.claims.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.ClaimNotice;
import br.com.aurora.claims.domain.ClaimStatus;
import br.com.aurora.claims.domain.ClaimStatus.InInspection;
import br.com.aurora.claims.domain.ClaimStatus.Reported;
import br.com.aurora.claims.domain.ClaimStatus.TotalLoss;
import br.com.aurora.claims.domain.IdempotencyKey;
import br.com.aurora.claims.domain.NoticeDeadline;
import br.com.aurora.claims.domain.PolicyCover;
import br.com.aurora.claims.domain.ReviewReason;
import br.com.aurora.claims.domain.VehicleCondition;
import br.com.aurora.shared.domain.Money;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * What every {@link ClaimRepository} promises, in one suite: the in-memory fake and the JPA adapter run the same tests.
 * If both pass, the fake tells the truth about the database.
 */
public abstract class ClaimRepositoryContract {

    private ClaimRepository claims;

    protected abstract ClaimRepository repository();

    @BeforeEach
    void aRepository() {
        claims = repository();
    }

    private Claim aClaim(String key, String policy, LocalDate eventDate) {
        ClaimNotice notice = new ClaimNotice(
                new IdempotencyKey(key),
                policy,
                "BRA2E19",
                eventDate,
                VehicleCondition.NEEDS_TOW,
                eventDate.plusDays(40));
        return Claim.report(claims.nextId(), notice, PolicyCover.COVERED, NoticeDeadline.GENERAL_CONDITIONS);
    }

    private Claim aClaim(String key) {
        return aClaim(key, "AUR-2026-000123", LocalDate.of(2026, 11, 2));
    }

    @Test
    void findsASavedClaimWithItsNoticeAndReasons() {
        Claim claim = aClaim("key-1");
        claims.save(claim);

        Claim found = claims.find(claim.id()).orElseThrow();

        assertThat(found.notice()).isEqualTo(claim.notice());
        assertThat(found.status()).isEqualTo(new Reported());
        assertThat(found.reviewReasons()).containsExactly(ReviewReason.LATE_NOTICE);
    }

    // RN02 (lesson 15-10): the proposed total loss waits for the adjuster across restarts, with its indemnity.
    @Test
    void keepsAProposedTotalLossWithItsIndemnity() {
        Claim claim = aClaim("key-1");
        claim.inspect();
        claim.estimate(Money.of("47300.00"));
        claim.proposeTotalLoss(Money.of("58400.00"));
        claims.save(claim);

        assertThat(claims.find(claim.id()).orElseThrow().status())
                .isEqualTo(new ClaimStatus.TotalLossProposed(Money.of("58400.00")));
    }

    @Test
    void keepsTheStatusWithItsAmount() {
        Claim claim = aClaim("key-1");
        claim.inspect();
        claim.estimate(Money.of("47300.00"));
        claim.proposeTotalLoss(Money.of("58400.00"));
        claim.declareTotalLoss();
        claims.save(claim);

        assertThat(claims.find(claim.id()).orElseThrow().status()).isEqualTo(new TotalLoss(Money.of("58400.00")));
    }

    @Test
    void aChangeIsKeptOnlyWhenSaved() {
        Claim claim = aClaim("key-1");
        claims.save(claim);

        claims.find(claim.id()).orElseThrow().inspect();
        assertThat(claims.find(claim.id()).orElseThrow().status()).isEqualTo(new Reported());

        Claim found = claims.find(claim.id()).orElseThrow();
        found.inspect();
        claims.save(found);
        assertThat(claims.find(claim.id()).orElseThrow().status()).isEqualTo(new InInspection());
    }

    @Test
    void anUnknownClaimIsNotFound() {
        assertThat(claims.find(claims.nextId())).isEmpty();
    }

    @Test
    void rn10_findsAClaimByItsIdempotencyKey() {
        Claim claim = aClaim("key-1");
        claims.save(claim);

        assertThat(claims.findByIdempotencyKey(new IdempotencyKey("key-1")).map(Claim::id))
                .contains(claim.id());
        assertThat(claims.findByIdempotencyKey(new IdempotencyKey("key-2"))).isEmpty();
    }

    @Test
    void rn10_aSecondClaimWithTheSameKeyIsRefused() {
        Claim first = aClaim("key-1");
        Claim second = aClaim("key-1");
        claims.save(first);

        assertThatThrownBy(() -> claims.save(second))
                .isInstanceOf(DuplicateIdempotencyKey.class)
                .hasMessage("Another claim already has the idempotency key key-1");
        assertThat(claims.find(second.id())).isEmpty();
    }

    @Test
    void rn16_findsTheClaimsOfAPolicy() {
        Claim one = aClaim("key-1", "AUR-2026-000123", LocalDate.of(2026, 3, 1));
        Claim two = aClaim("key-2", "AUR-2026-000123", LocalDate.of(2026, 7, 15));
        Claim other = aClaim("key-3", "AUR-2026-000456", LocalDate.of(2026, 7, 15));
        claims.save(one);
        claims.save(two);
        claims.save(other);

        assertThat(claims.findByPolicy("AUR-2026-000123"))
                .extracting(Claim::id)
                .containsExactlyInAnyOrder(one.id(), two.id());
    }

    @Test
    void theIdsAreNotRepeated() {
        ClaimId one = claims.nextId();

        assertThat(claims.nextId()).isNotEqualTo(one);
    }
}
