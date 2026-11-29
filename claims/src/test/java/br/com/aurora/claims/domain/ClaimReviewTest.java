package br.com.aurora.claims.domain;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.claims.domain.ClaimEvent.MarkedForReview;
import br.com.aurora.claims.domain.ClaimStatus.Reported;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ClaimReviewTest {

    @Test
    void rn16_aSignalMarksTheClaimAndLeavesItWhereItWas() {
        Claim claim = TestClaims.reported();
        claim.pullEvents();

        claim.markForReview(Set.of(ReviewReason.EARLY_NOTICE, ReviewReason.REPEATED_CLAIMS));

        assertThat(claim.status()).isEqualTo(new Reported());
        assertThat(claim.reviewReasons())
                .containsExactlyInAnyOrder(ReviewReason.EARLY_NOTICE, ReviewReason.REPEATED_CLAIMS);
        assertThat(claim.pullEvents())
                .containsExactly(new MarkedForReview(Set.of(ReviewReason.EARLY_NOTICE, ReviewReason.REPEATED_CLAIMS)));
    }

    @Test
    void rn16_screeningAgainRecordsOnlyTheNewReasons() {
        Claim claim = TestClaims.reported();
        claim.markForReview(Set.of(ReviewReason.EARLY_NOTICE));
        claim.pullEvents();

        claim.markForReview(Set.of(ReviewReason.EARLY_NOTICE, ReviewReason.ESTIMATE_ABOVE_INSPECTION));
        claim.markForReview(Set.of(ReviewReason.EARLY_NOTICE));

        assertThat(claim.pullEvents())
                .containsExactly(new MarkedForReview(Set.of(ReviewReason.ESTIMATE_ABOVE_INSPECTION)));
    }
}
