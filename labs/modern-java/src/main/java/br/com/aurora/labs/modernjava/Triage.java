package br.com.aurora.labs.modernjava;

import br.com.aurora.labs.modernjava.Notice.Collision;
import br.com.aurora.labs.modernjava.Notice.Flood;
import br.com.aurora.labs.modernjava.Notice.GlassDamage;
import br.com.aurora.labs.modernjava.Notice.Theft;

/** Decides how soon a notice is answered. */
public final class Triage {

    private Triage() {}

    /** No default: when a new kind of notice appears, this switch stops compiling until it is decided here. */
    public static Priority priorityOf(Notice notice) {
        return switch (notice) {
            case Collision(int vehicles, boolean injured) when injured || vehicles > 2 -> Priority.HIGH;
            case Collision _ -> Priority.MEDIUM;
            case Theft(boolean recovered) -> recovered ? Priority.LOW : Priority.HIGH;
            case GlassDamage _ -> Priority.LOW;
            case Flood(int waterCm) -> waterCm > 30 ? Priority.HIGH : Priority.MEDIUM;
        };
    }
}
