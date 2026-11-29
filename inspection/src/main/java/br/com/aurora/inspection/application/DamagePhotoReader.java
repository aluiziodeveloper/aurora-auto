package br.com.aurora.inspection.application;

import br.com.aurora.inspection.domain.PreliminaryDamageReport;
import java.util.Optional;

/** Port: a reader of damage photos. Empty when it could not turn the photo into a report: a person reads it then. */
public interface DamagePhotoReader {

    Optional<PreliminaryDamageReport> read(DamagePhoto photo);
}
