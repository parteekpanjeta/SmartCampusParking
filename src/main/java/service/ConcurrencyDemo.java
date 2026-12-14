package service;

public final class ConcurrencyDemo {

    private static final long SIMULATED_WORK_MILLIS = 250;

    private ConcurrencyDemo() {
    }

    public static void compareSequentialAndConcurrentExecution()
            throws InterruptedException {
        System.out.println("\n========== SEQUENTIAL VS CONCURRENT ==========");
        Runnable firstTask = new SimulatedTask("Task A");
        Runnable secondTask = new SimulatedTask("Task B");

        long sequentialStart = System.nanoTime();
        // run() called directly executes on this thread: work is sequential.
        firstTask.run();
        secondTask.run();
        long sequentialMillis = elapsedMillis(sequentialStart);

        Thread firstThread = new Thread(firstTask, "concurrent-task-a");
        Thread secondThread = new Thread(secondTask, "concurrent-task-b");
        long concurrentStart = System.nanoTime();
        firstThread.start();
        secondThread.start();
        try {
            firstThread.join();
            secondThread.join();
        } catch (InterruptedException e) {
            firstThread.interrupt();
            secondThread.interrupt();
            throw e;
        }
        long concurrentMillis = elapsedMillis(concurrentStart);

        System.out.println("Sequential elapsed: " + sequentialMillis + " ms");
        System.out.println("Concurrent elapsed: " + concurrentMillis + " ms");
        System.out.println("Available processors: "
                + Runtime.getRuntime().availableProcessors());
        System.out.println("Concurrency is overlapping progress; parallelism is "
                + "simultaneous execution on multiple CPU cores. The JVM/OS scheduler "
                + "and available hardware determine whether these concurrent tasks "
                + "actually run in parallel.");
        System.out.println("================================================");
    }

    private static long elapsedMillis(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    private static final class SimulatedTask implements Runnable {
        private final String name;

        private SimulatedTask(String name) {
            this.name = name;
        }

        @Override
        public void run() {
            System.out.println(name + " running on "
                    + Thread.currentThread().getName());
            try {
                // Simulates waiting on an I/O operation rather than busy-spinning.
                Thread.sleep(SIMULATED_WORK_MILLIS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                System.out.println(name + " was interrupted.");
            }
        }
    }
}
