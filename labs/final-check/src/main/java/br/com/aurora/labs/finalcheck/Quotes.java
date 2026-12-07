package br.com.aurora.labs.finalcheck;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Asks every partner at the same time, one virtual thread each. */
public final class Quotes {

    private Quotes() {}

    public static List<Integer> collect(List<Callable<Integer>> partners) throws InterruptedException {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            // invokeAll waits for all of them, and keeps the order of the list.
            return executor.invokeAll(partners).stream().map(Future::resultNow).toList();
        }
    }
}
