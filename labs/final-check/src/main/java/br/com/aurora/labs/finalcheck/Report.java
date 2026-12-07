package br.com.aurora.labs.finalcheck;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** The damage report of a car: its own copy of the damages, and a note the driver may leave out. */
public record Report(
        String plate, List<Damage> damages, @Nullable String note) {

    public Report {
        damages = List.copyOf(damages);
    }

    /** The most severe damage, if there is any. */
    public Optional<Damage> worst() {
        return damages.stream().max(Comparator.comparing(Triage::severity));
    }

    public String noteOrNone() {
        return note == null ? "no note" : note;
    }
}
