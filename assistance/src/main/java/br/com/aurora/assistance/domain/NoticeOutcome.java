package br.com.aurora.assistance.domain;

import java.util.UUID;

/** What the claims context answered to a notice the assistant sent: the claim it reported, or why it refused. */
public sealed interface NoticeOutcome {

    /** The claim, and whether the claims context asked for a tow: it does for a car that does not run (lesson 05-04). */
    record Reported(UUID claim, boolean towRequested) implements NoticeOutcome {

        /** What the policyholder reads, in the words of the Aurora (lesson 12-06). */
        public String receipt() {
            return "Aviso registrado. Número do sinistro: " + claim + "."
                    + (towRequested ? " A Aurora pediu o guincho." : "");
        }
    }

    record Refused(Reason reason) implements NoticeOutcome {}

    enum Reason {
        // RN01, in the words of the claims context.
        POLICY_NOT_FOUND,
        NOT_IN_FORCE,
        OTHER_VEHICLE,
        // RN10: the key of this conversation already reported a notice that says something else.
        ANOTHER_NOTICE_IN_THIS_CONVERSATION
    }
}
