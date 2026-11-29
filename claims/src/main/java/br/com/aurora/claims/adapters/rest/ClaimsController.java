package br.com.aurora.claims.adapters.rest;

import static br.com.aurora.claims.adapters.rest.ReportClaimRequest.required;

import br.com.aurora.claims.application.ClaimNotFound;
import br.com.aurora.claims.application.ClaimRepository;
import br.com.aurora.claims.application.ReportClaim;
import br.com.aurora.claims.application.ReviseRepairEstimate;
import br.com.aurora.claims.application.StartInspection;
import br.com.aurora.claims.application.SubmitRepairEstimate;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.RepairEstimateId;
import br.com.aurora.shared.domain.Money;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** Input adapter: each route turns the request into a call to one use case. No rule of the business lives here. */
@RestController
class ClaimsController {

    private final ReportClaim reportClaim;
    private final StartInspection startInspection;
    private final SubmitRepairEstimate submitRepairEstimate;
    private final ReviseRepairEstimate reviseRepairEstimate;
    private final ClaimRepository claims;

    ClaimsController(
            ReportClaim reportClaim,
            StartInspection startInspection,
            SubmitRepairEstimate submitRepairEstimate,
            ReviseRepairEstimate reviseRepairEstimate,
            ClaimRepository claims) {
        this.reportClaim = reportClaim;
        this.startInspection = startInspection;
        this.submitRepairEstimate = submitRepairEstimate;
        this.reviseRepairEstimate = reviseRepairEstimate;
        this.claims = claims;
    }

    /**
     * RN10: the same key gets the same claim, so a client may repeat this request after a timeout. No transaction around
     * it: when two attempts race, the refused save is caught and the claim is looked up again (lesson 05-08), and in
     * PostgreSQL a refused statement aborts the whole transaction it is in.
     */
    @PostMapping("/claims")
    ResponseEntity<ClaimView> report(
            @RequestHeader("Idempotency-Key") String key, @RequestBody ReportClaimRequest request) {
        ClaimId id = reportClaim.report(request.toCommand(key));
        return ResponseEntity.created(URI.create("/claims/" + id.value())).body(view(id));
    }

    @GetMapping("/claims/{id}")
    ClaimView find(@PathVariable UUID id) {
        return view(new ClaimId(id));
    }

    @PostMapping("/claims/{id}/inspection")
    ResponseEntity<ClaimView> startInspection(@PathVariable UUID id) {
        startInspection.start(new ClaimId(id));
        return ResponseEntity.accepted().body(view(new ClaimId(id)));
    }

    @PostMapping("/claims/{id}/repair-estimates")
    ResponseEntity<Void> submitEstimate(@PathVariable UUID id, @RequestBody RepairEstimateRequest request) {
        RepairEstimateId estimate = submitRepairEstimate.submit(
                new ClaimId(id), required(request.shop(), "shop"), new Money(required(request.amount(), "amount")));
        return ResponseEntity.created(URI.create("/repair-estimates/" + estimate.value()))
                .build();
    }

    /**
     * A revision after the authorization saves two estimates, the old one superseded and the new one (lesson 05-06):
     * both or neither, so the edge opens one transaction around the use case.
     */
    @PostMapping("/repair-estimates/{id}/revisions")
    @Transactional
    ResponseEntity<Void> reviseEstimate(@PathVariable UUID id, @RequestBody RepairEstimateRequest request) {
        RepairEstimateId estimate =
                reviseRepairEstimate.revise(new RepairEstimateId(id), new Money(required(request.amount(), "amount")));
        return ResponseEntity.created(URI.create("/repair-estimates/" + estimate.value()))
                .build();
    }

    private ClaimView view(ClaimId id) {
        return ClaimView.of(claims.find(id).orElseThrow(() -> new ClaimNotFound(id)));
    }
}
