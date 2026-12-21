package dev.jitain.examples;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A bounded executor: fixed threads, bounded queue, named threads, and an
 * explicit rejection policy. Unbounded queues turn overload into an
 * out-of-memory error; rejection turns it into a visible, handleable signal
 * (return 503, shed load, alert).
 */
public final class BoundedExecutorExample {

    private BoundedExecutorExample() {
    }

    public static ThreadPoolExecutor newBoundedExecutor(
            String name, int threads, int queueCapacity) {
        AtomicInteger counter = new AtomicInteger();
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable, name + "-" + counter.incrementAndGet());
            thread.setDaemon(false);
            return thread;
        };
        return new ThreadPoolExecutor(
                threads,
                threads,
                0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                factory,
                new ThreadPoolExecutor.AbortPolicy());
    }

    public static void main(String[] args) throws InterruptedException {
        ThreadPoolExecutor executor = newBoundedExecutor("worker", 1, 1);
        try {
            // Occupy the single thread, fill the single queue slot.
            executor.execute(() -> sleep(300));
            executor.execute(() -> sleep(10));

            boolean rejected = false;
            try {
                executor.execute(() -> sleep(10));
            } catch (RejectedExecutionException expected) {
                rejected = true;
            }
            if (!rejected) {
                throw new AssertionError("third task should have been rejected");
            }
            System.out.println("BoundedExecutorExample: all checks passed");
        } finally {
            executor.shutdown();
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
