package service;

public class ParkingBackgroundService {

    private static final long STATUS_INTERVAL_MILLIS = 5000;

    private final ParkingService parkingService;
    private ParkingRequestProcessor requestProcessor;
    private Thread statusMonitorThread;

    public ParkingBackgroundService(ParkingService parkingService) {
        this.parkingService = parkingService;
    }

    public synchronized void startBackgroundTasks() {
        if ((requestProcessor != null && requestProcessor.isAlive())
                || (statusMonitorThread != null && statusMonitorThread.isAlive())) {
            System.out.println("Parking background tasks are already running.");
            return;
        }

        requestProcessor = new ParkingRequestProcessor(parkingService);
        requestProcessor.setPriority(Thread.NORM_PRIORITY);
        // A stuck worker must never keep the JVM alive after the menu has exited.
        requestProcessor.setDaemon(true);

        ParkingStatusMonitor statusMonitor =
                new ParkingStatusMonitor(parkingService, STATUS_INTERVAL_MILLIS);
        statusMonitorThread = new Thread(statusMonitor, "parking-status-monitor");
        // A monitor is background-only; the JVM need not stay alive just for it.
        statusMonitorThread.setDaemon(true);
        // Priority is a scheduling hint, not a guarantee of execution order.
        statusMonitorThread.setPriority(Thread.MIN_PRIORITY);

        // start() creates concurrent execution; the JVM invokes each run() method.
        requestProcessor.start();
        statusMonitorThread.start();
        System.out.println("Background request processor started (priority "
                + requestProcessor.getPriority() + ").");
        System.out.println("Daemon status monitor started (priority "
                + statusMonitorThread.getPriority() + ").");
    }

    public synchronized boolean isRunning() {
        return requestProcessor != null || statusMonitorThread != null;
    }

    public synchronized String getRequestProcessorState() {
        return requestProcessor == null
                ? "NOT_STARTED" : requestProcessor.getState().name();
    }

    public synchronized String getStatusMonitorState() {
        return statusMonitorThread == null
                ? "NOT_STARTED" : statusMonitorThread.getState().name();
    }

    public synchronized boolean isStatusMonitorDaemon() {
        return statusMonitorThread != null && statusMonitorThread.isDaemon();
    }

    public synchronized int getRequestProcessorPriority() {
        return requestProcessor == null ? -1 : requestProcessor.getPriority();
    }

    public synchronized int getStatusMonitorPriority() {
        return statusMonitorThread == null ? -1 : statusMonitorThread.getPriority();
    }

    public synchronized void stopBackgroundTasks() throws InterruptedException {
        if (requestProcessor == null && statusMonitorThread == null) {
            System.out.println("Parking background tasks are not running.");
            return;
        }

        if (requestProcessor != null) {
            requestProcessor.interrupt();
        }
        if (statusMonitorThread != null) {
            statusMonitorThread.interrupt();
        }

        // join() waits for both tasks to finish before application shutdown continues.
        if (requestProcessor != null) {
            requestProcessor.join();
        }
        if (statusMonitorThread != null) {
            statusMonitorThread.join();
        }

        requestProcessor = null;
        statusMonitorThread = null;
        System.out.println("Parking background tasks stopped.");
    }
}
