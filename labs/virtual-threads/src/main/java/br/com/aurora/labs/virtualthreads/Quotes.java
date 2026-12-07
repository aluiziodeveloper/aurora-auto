package br.com.aurora.labs.virtualthreads;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Asks every partner at the same time, one virtual thread each, and keeps the answers in the order asked. */
public final class Quotes {

    private Quotes() {}

    public static <T> List<T> askAll(List<? extends Callable<T>> partners) throws InterruptedException {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<T>> futures = executor.invokeAll(partners);
            List<T> answers = new ArrayList<>(futures.size());
            for (int i = 0; i < futures.size(); i++) {
                try {
                    answers.add(futures.get(i).get());
                } catch (ExecutionException e) {
                    // The JDK does not promise a cause: NullAway asks for the check.
                    Throwable cause = e.getCause() != null ? e.getCause() : e;
                    throw new IllegalStateException("partner " + (i + 1) + " failed: " + cause.getMessage(), cause);
                }
            }
            return answers;
        }
    }
}
