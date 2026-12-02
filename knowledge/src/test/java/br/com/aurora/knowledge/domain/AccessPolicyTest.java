package br.com.aurora.knowledge.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class AccessPolicyTest {

    @Test
    void someoneNotIdentifiedReadsOnlyWhatIsPublic() {
        assertThat(AccessPolicy.readableBy(Reader.anonymous())).containsExactly("public");
    }

    @Test
    void aPolicyholderReadsWhatIsPublicAndWhatIsOfTheirPolicy() {
        assertThat(AccessPolicy.readableBy(Reader.policyholder("AUR-2026-000123")))
                .containsExactly("public", "policy:AUR-2026-000123");
    }

    @Test
    void aPolicyholderHasAPolicyNumber() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Reader.policyholder(" "))
                .withMessage("a policyholder has a policy number");
    }
}
