package br.com.aurora.claims.adapters.rest;

import br.com.aurora.claims.application.ClaimNotFound;
import br.com.aurora.claims.application.IdempotencyKeyReused;
import br.com.aurora.claims.application.RepairEstimateNotFound;
import br.com.aurora.claims.domain.ClaimStepRefused;
import br.com.aurora.claims.domain.NoticeRefused;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Each refusal of the claims context as a ProblemDetail (RFC 9457): the status, a title that does not change, and the
 * message of the refusal as the detail. What is not here is a bug, and stays a 500.
 */
@RestControllerAdvice(assignableTypes = ClaimsController.class)
class ClaimsProblems {

    /** The value objects refuse what they cannot be (a key with 65 characters, an event after the notice). */
    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalid(IllegalArgumentException refusal) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid request", refusal);
    }

    @ExceptionHandler({ClaimNotFound.class, RepairEstimateNotFound.class})
    ProblemDetail notFound(RuntimeException refusal) {
        return problem(
                HttpStatus.NOT_FOUND,
                refusal instanceof ClaimNotFound ? "Claim not found" : "Repair estimate not found",
                refusal);
    }

    /** RN01: the request is valid, and the business says no. The cover tells the client why. */
    @ExceptionHandler(NoticeRefused.class)
    ProblemDetail noticeRefused(NoticeRefused refusal) {
        ProblemDetail problem = problem(HttpStatus.UNPROCESSABLE_CONTENT, "Notice refused", refusal);
        problem.setProperty("cover", refusal.cover().name());
        return problem;
    }

    /** RN10: the key was used for another notice; repeating will not help, the client needs a new key. */
    @ExceptionHandler(IdempotencyKeyReused.class)
    ProblemDetail keyReused(IdempotencyKeyReused refusal) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "Idempotency key reused", refusal);
    }

    /** The claim exists, and its status does not allow the step: the request conflicts with the current state. */
    @ExceptionHandler(ClaimStepRefused.class)
    ProblemDetail stepRefused(ClaimStepRefused refusal) {
        return problem(HttpStatus.CONFLICT, "Step refused", refusal);
    }

    private static ProblemDetail problem(HttpStatus status, String title, RuntimeException refusal) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, String.valueOf(refusal.getMessage()));
        problem.setTitle(title);
        return problem;
    }
}
