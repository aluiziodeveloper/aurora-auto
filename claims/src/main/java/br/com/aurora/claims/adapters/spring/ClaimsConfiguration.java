package br.com.aurora.claims.adapters.spring;

import br.com.aurora.claims.adapters.inspection.InspectionContextGateway;
import br.com.aurora.claims.adapters.policy.PolicyContextGateway;
import br.com.aurora.claims.adapters.roadside.LoggingRoadsideAssistance;
import br.com.aurora.claims.application.AdjustClaim;
import br.com.aurora.claims.application.AuthorizeRepairEstimate;
import br.com.aurora.claims.application.AwaitAdjuster;
import br.com.aurora.claims.application.ClaimEventPublisher;
import br.com.aurora.claims.application.ClaimRepository;
import br.com.aurora.claims.application.DeclareTotalLoss;
import br.com.aurora.claims.application.PayIndemnity;
import br.com.aurora.claims.application.RepairEstimateRepository;
import br.com.aurora.claims.application.ReportClaim;
import br.com.aurora.claims.application.ReviseRepairEstimate;
import br.com.aurora.claims.application.ScreenClaim;
import br.com.aurora.claims.application.StartInspection;
import br.com.aurora.claims.application.SubmitRepairEstimate;
import br.com.aurora.inspection.application.InspectionQueries;
import br.com.aurora.inspection.application.ScheduleInspection;
import br.com.aurora.policy.application.PolicyQueries;
import java.time.Clock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The claims context as beans: each use case with the adapters of its ports. The claims repository is the JPA one
 * ({@code adapters.jpa}); the repair estimates stay in memory for now.
 */
@Configuration(proxyBeanMethods = false)
class ClaimsConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    ClaimEventPublisher claimEventPublisher(ApplicationEventPublisher publisher) {
        return new SpringClaimEventPublisher(publisher);
    }

    @Bean
    PolicyContextGateway policyContextGateway(PolicyQueries policies) {
        return new PolicyContextGateway(policies);
    }

    @Bean
    InspectionContextGateway inspectionContextGateway(ScheduleInspection schedule, InspectionQueries queries) {
        return new InspectionContextGateway(schedule, queries);
    }

    @Bean
    ReportClaim reportClaim(
            ClaimRepository claims, PolicyContextGateway policies, ClaimEventPublisher publisher, Clock clock) {
        return new ReportClaim(claims, policies, new LoggingRoadsideAssistance(), publisher, clock);
    }

    @Bean
    StartInspection startInspection(ClaimRepository claims, InspectionContextGateway inspections) {
        return new StartInspection(claims, inspections);
    }

    @Bean
    AdjustClaim adjustClaim(
            ClaimRepository claims,
            ScreenClaim screenClaim,
            PolicyContextGateway policies,
            ClaimEventPublisher publisher,
            Clock clock) {
        return new AdjustClaim(claims, screenClaim, policies, publisher, clock);
    }

    @Bean
    PayIndemnity payIndemnity(ClaimRepository claims, ClaimEventPublisher publisher, Clock clock) {
        return new PayIndemnity(claims, publisher, clock);
    }

    @Bean
    DeclareTotalLoss declareTotalLoss(ClaimRepository claims, ClaimEventPublisher publisher, Clock clock) {
        return new DeclareTotalLoss(claims, publisher, clock);
    }

    @Bean
    SubmitRepairEstimate submitRepairEstimate(ClaimRepository claims, RepairEstimateRepository estimates) {
        return new SubmitRepairEstimate(claims, estimates);
    }

    @Bean
    ReviseRepairEstimate reviseRepairEstimate(
            RepairEstimateRepository estimates, ClaimEventPublisher publisher, Clock clock) {
        return new ReviseRepairEstimate(estimates, publisher, clock);
    }

    @Bean
    AuthorizeRepairEstimate authorizeRepairEstimate(RepairEstimateRepository estimates) {
        return new AuthorizeRepairEstimate(estimates);
    }

    @Bean
    AwaitAdjuster awaitAdjuster(RepairEstimateRepository estimates) {
        return new AwaitAdjuster(estimates);
    }

    @Bean
    ScreenClaim screenClaim(
            ClaimRepository claims,
            PolicyContextGateway policies,
            InspectionContextGateway inspections,
            RepairEstimateRepository estimates,
            ClaimEventPublisher publisher,
            Clock clock) {
        return new ScreenClaim(claims, policies, inspections, estimates, publisher, clock);
    }

    @Bean
    InspectionCompletedListener inspectionCompletedListener(AdjustClaim adjustClaim) {
        return new InspectionCompletedListener(adjustClaim);
    }
}
