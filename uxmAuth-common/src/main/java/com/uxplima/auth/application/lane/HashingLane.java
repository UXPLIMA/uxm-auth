package com.uxplima.auth.application.lane;

import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

public final class HashingLane implements AutoCloseable {

    private static final long IDLE_SECONDS = 30;

    private final ThreadPoolExecutor pool;

    public HashingLane(int coreThreads, int maxThreads, int queueCapacity) {
        if (coreThreads < 1 || maxThreads < coreThreads || queueCapacity < 1) {
            throw new IllegalArgumentException("a lane needs at least one thread, a maximum no lower than the core"
                    + " and room for one waiting task; got " + coreThreads + ", " + maxThreads + ", "
                    + queueCapacity);
        }
        this.pool = new ThreadPoolExecutor(
                coreThreads,
                maxThreads,
                IDLE_SECONDS,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                Thread.ofPlatform().name("uxmauth-hash-", 1).daemon(true).factory(),
                new ThreadPoolExecutor.AbortPolicy());
    }

    public <T> CompletableFuture<T> submit(Supplier<T> work) {
        Objects.requireNonNull(work, "work");
        try {
            return CompletableFuture.supplyAsync(work, pool);
        } catch (RejectedExecutionException full) {
            return CompletableFuture.failedFuture(new LaneFullException());
        }
    }

    public int waiting() {
        return pool.getQueue().size();
    }

    public int running() {
        return pool.getActiveCount();
    }

    @Override
    public void close() {
        pool.shutdown();
    }
}
