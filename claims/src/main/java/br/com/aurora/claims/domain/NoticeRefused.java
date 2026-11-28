package br.com.aurora.claims.domain;

/** RN01: the notice does not become a claim, because the policy does not cover the event. */
public final class NoticeRefused extends RuntimeException {

    private final PolicyCover cover;

    public NoticeRefused(PolicyCover cover) {
        super("The notice was refused: " + cover);
        this.cover = cover;
    }

    public PolicyCover cover() {
        return cover;
    }
}
