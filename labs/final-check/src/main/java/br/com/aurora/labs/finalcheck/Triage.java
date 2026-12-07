package br.com.aurora.labs.finalcheck;

/** How severe a damage is. */
public final class Triage {

    private Triage() {}

    public static Severity severity(Damage damage) {
        return switch (damage) {
            case Damage.Glass _ -> Severity.LOW;
            case Damage.Collision(int estimate) when estimate < 5_000 -> Severity.MEDIUM;
            case Damage.Collision _ -> Severity.HIGH;
            case Damage.Theft _ -> Severity.HIGH;
        };
    }
}
