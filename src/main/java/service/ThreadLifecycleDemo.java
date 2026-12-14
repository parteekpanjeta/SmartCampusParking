package service;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class ThreadLifecycleDemo {

    private static final long STATE_TIMEOUT_SECONDS = 3;

    private ThreadLifecycleDemo() {
    }

    public static void traceLifecycle() throws InterruptedException {
        System.out.println("\n========== THREAD LIFECYCLE TRACE ==========");

        AtomicBoolean keepRunnable = new AtomicBoolean(true);
        CountDownLatch runnableStarted = new CountDownLatch(1);
        // Keep this short-lived thread RUNNABLE long enough to inspect its state.
        Thread runnableThread = new Thread(() -> {
            runnableStarted.countDown();
            while (keepRunnable.get()) {
                Thread.yield();
            }
        }, "lifecycle-runnable");
        System.out.println("NEW: " + runnableThread.getState());
        runnableThread.start();
        Thread.State runnableState;
        try {
            awaitLatch(runnableStarted, "runnable thread startup");
            awaitState(runnableThread, Thread.State.RUNNABLE);
            runnableState = runnableThread.getState();
        } finally {
            keepRunnable.set(false);
            runnableThread.join();
        }
        System.out.println("RUNNABLE: " + runnableState);
        System.out.println("TERMINATED: " + runnableThread.getState());

        Object waitMonitor = new Object();
        CountDownLatch waitingStarted = new CountDownLatch(1);
        Thread waitingThread = new Thread(() -> {
            synchronized (waitMonitor) {
                waitingStarted.countDown();
                try {
                    // wait() releases the monitor and places this thread in WAITING.
                    waitMonitor.wait();
                } catch (InterruptedException e) {
                    System.out.println("WAITING thread received interrupt.");
                    Thread.currentThread().interrupt();
                }
            }
        }, "lifecycle-waiting");
        waitingThread.start();
        Thread.State waitingState;
        try {
            awaitLatch(waitingStarted, "waiting thread startup");
            awaitState(waitingThread, Thread.State.WAITING);
            waitingState = waitingThread.getState();
        } finally {
            waitingThread.interrupt();
            waitingThread.join();
        }
        System.out.println("WAITING: " + waitingState);
        System.out.println("TERMINATED after interrupt: " + waitingThread.getState());

        Object blockedMonitor = new Object();
        CountDownLatch attemptingLock = new CountDownLatch(1);
        Thread blockedThread = new Thread(() -> {
            attemptingLock.countDown();
            // Contending for this synchronized monitor produces BLOCKED state.
            synchronized (blockedMonitor) {
                System.out.println("BLOCKED thread acquired the monitor.");
            }
        }, "lifecycle-blocked");
        blockedThread.start();
        try {
            synchronized (blockedMonitor) {
                awaitLatch(attemptingLock, "blocked thread startup");
                awaitState(blockedThread, Thread.State.BLOCKED);
                System.out.println("BLOCKED: " + blockedThread.getState());
            }
        } finally {
            blockedThread.join();
        }
        System.out.println("TERMINATED after lock: " + blockedThread.getState());

        CountDownLatch sleepingStarted = new CountDownLatch(1);
        Thread sleepingThread = new Thread(() -> {
            sleepingStarted.countDown();
            try {
                // sleep() pauses this thread without holding an application lock.
                Thread.sleep(TimeUnit.SECONDS.toMillis(5));
            } catch (InterruptedException e) {
                System.out.println("TIMED_WAITING thread received interrupt.");
                Thread.currentThread().interrupt();
            }
        }, "lifecycle-timed-waiting");
        sleepingThread.start();
        Thread.State timedWaitingState;
        try {
            awaitLatch(sleepingStarted, "timed-waiting thread startup");
            awaitState(sleepingThread, Thread.State.TIMED_WAITING);
            timedWaitingState = sleepingThread.getState();
        } finally {
            sleepingThread.interrupt();
            sleepingThread.join();
        }
        System.out.println("TIMED_WAITING: " + timedWaitingState);
        System.out.println("TERMINATED after interrupt: " + sleepingThread.getState());
        System.out.println("=============================================");
    }

    private static void awaitLatch(CountDownLatch latch, String operation)
            throws InterruptedException {
        if (!latch.await(STATE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting for " + operation + ".");
        }
    }

    private static void awaitState(Thread thread, Thread.State expected)
            throws InterruptedException {
        long deadline = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(STATE_TIMEOUT_SECONDS);
        while (thread.getState() != expected && System.nanoTime() < deadline) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Lifecycle trace was interrupted.");
            }
            Thread.yield();
        }
        if (thread.getState() != expected) {
            throw new IllegalStateException("Expected thread state " + expected
                    + " but was " + thread.getState() + ".");
        }
    }
}
