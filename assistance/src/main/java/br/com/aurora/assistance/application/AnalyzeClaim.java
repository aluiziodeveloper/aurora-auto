package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.ClaimAnalysis;
import br.com.aurora.assistance.domain.ClaimAnalysis.NextStep;
import br.com.aurora.assistance.domain.ClaimCase;
import br.com.aurora.assistance.domain.ClaimPart;
import br.com.aurora.assistance.domain.Finding;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Use case: the coordinator of the analysis of a claim. The steps are code: each part asked of its specialist, each
 * specialist given what the parts it needs found, and the next step decided by a rule. No model chooses what comes
 * next (lesson 15-03; D110).
 *
 * <p>Lesson 15-06 (D114): the parts that need nothing are asked at the same time, each on a virtual thread (fan-out),
 * then the ones that need them; the findings come back in the order of the flow (fan-in). The whole analysis has a
 * time: past it, the specialists still running are interrupted, and the analysis stops. A specialist that fails stops
 * it too, as before.
 */
public final class AnalyzeClaim {

    private final ClaimCases claims;
    // One specialist per part, in the order of the flow: the order of ClaimPart, which an EnumMap keeps.
    private final List<Specialist> specialists;
    private final Duration timeout;
    private final Supplier<ExecutorService> executors;

    public AnalyzeClaim(ClaimCases claims, List<Specialist> specialists, Duration timeout) {
        this(claims, specialists, timeout, Executors::newVirtualThreadPerTaskExecutor);
    }

    /** With the threads of the analysis given: one thread asks one part after the other, as before (lesson 15-06). */
    public AnalyzeClaim(
            ClaimCases claims, List<Specialist> specialists, Duration timeout, Supplier<ExecutorService> executors) {
        this.claims = claims;
        Map<ClaimPart, Specialist> byPart = new EnumMap<>(ClaimPart.class);
        for (Specialist specialist : specialists) {
            if (byPart.put(specialist.part(), specialist) != null) {
                throw new IllegalArgumentException("two specialists of " + specialist.part());
            }
        }
        for (ClaimPart part : ClaimPart.values()) {
            if (!byPart.containsKey(part)) {
                throw new IllegalArgumentException("no specialist of " + part);
            }
        }
        this.specialists = List.copyOf(byPart.values());
        this.timeout = timeout;
        this.executors = executors;
    }

    public ClaimAnalysis analyze(UUID id) {
        ClaimCase claim = claims.find(id).orElseThrow(() -> new UnknownClaim(id));
        Map<ClaimPart, Finding> found = new EnumMap<>(ClaimPart.class);
        long deadline = System.nanoTime() + timeout.toNanos();
        ExecutorService executor = executors.get();
        try {
            List<Specialist> waiting = new ArrayList<>(specialists);
            while (!waiting.isEmpty()) {
                // A wave: every part whose needs were found.
                List<Specialist> wave = waiting.stream()
                        .filter(specialist ->
                                found.keySet().containsAll(specialist.part().needs()))
                        .toList();
                List<Callable<Finding>> asks = wave.stream()
                        .map(specialist -> (Callable<Finding>) () -> ask(specialist, claim, before(specialist, found)))
                        .toList();
                List<Future<Finding>> answers =
                        executor.invokeAll(asks, deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
                for (int i = 0; i < wave.size(); i++) {
                    found.put(wave.get(i).part(), answer(wave.get(i), answers.get(i)));
                }
                waiting.removeAll(wave);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("the analysis of " + id + " was interrupted", interrupted);
        } finally {
            // Not close(): it would wait for a specialist past the time, on a call that does not stop.
            executor.shutdownNow();
        }
        return new ClaimAnalysis(claim, List.copyOf(found.values()), NextStep.of(claim));
    }

    // What the parts this one needs found, in the order of the flow.
    private static List<Finding> before(Specialist specialist, Map<ClaimPart, Finding> found) {
        return found.entrySet().stream()
                .filter(entry -> specialist.part().needs().contains(entry.getKey()))
                .map(Map.Entry::getValue)
                .toList();
    }

    private static Finding ask(Specialist specialist, ClaimCase claim, List<Finding> before) {
        Finding finding = specialist.analyze(claim, before);
        if (finding.part() != specialist.part()) {
            throw new IllegalStateException(
                    "the specialist of " + specialist.part() + " answered for " + finding.part());
        }
        return finding;
    }

    private Finding answer(Specialist specialist, Future<Finding> answer) throws InterruptedException {
        try {
            return answer.get();
        } catch (CancellationException late) {
            throw new SpecialistTimedOut(specialist.part(), timeout);
        } catch (ExecutionException failed) {
            if (failed.getCause() instanceof RuntimeException cause) {
                throw cause;
            }
            throw new IllegalStateException("the specialist of " + specialist.part() + " failed", failed.getCause());
        }
    }
}
