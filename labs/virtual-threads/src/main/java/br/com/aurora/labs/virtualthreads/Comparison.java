package br.com.aurora.labs.virtualthreads;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

/**
 * Runs the same waits on the executors given and prints how long each took.
 *
 * <p>Arguments: the number of tasks, then any of {@code pool}, {@code platform} and {@code virtual}.
 */
public final class Comparison {

    private Comparison() {}

    public static void main(String[] args) throws InterruptedException {
        int tasks = Integer.parseInt(args[0]);
        System.out.printf(
                "%d tasks, each waits 1 s, on %d CPUs%n",
                tasks, Runtime.getRuntime().availableProcessors());
        for (String kind : List.of(args).subList(1, args.length)) {
            run(tasks, kind);
        }
    }

    private static void run(int count, String kind) throws InterruptedException {
        List<Callable<Integer>> tasks = IntStream.range(0, count)
                .<Callable<Integer>>mapToObj(i -> () -> {
                    Thread.sleep(1_000);
                    return i;
                })
                .toList();
        long start = System.nanoTime();
        try (ExecutorService executor = executor(kind)) {
            executor.invokeAll(tasks);
        }
        Duration took = Duration.ofNanos(System.nanoTime() - start);
        System.out.printf("%-32s %6.1f s%n", kind, took.toMillis() / 1_000.0);
    }

    private static ExecutorService executor(String kind) {
        return switch (kind) {
            case "pool" -> Executors.newFixedThreadPool(100);
            case "platform" ->
                Executors.newThreadPerTaskExecutor(Thread.ofPlatform().factory());
            case "virtual" -> Executors.newVirtualThreadPerTaskExecutor();
            default -> throw new IllegalArgumentException("unknown executor: " + kind);
        };
    }
}
