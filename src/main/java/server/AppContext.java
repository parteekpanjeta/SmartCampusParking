package server;

import java.sql.SQLException;

import model.Admin;
import service.DatabaseSync;
import service.ParkingService;
import service.VehicleManagementService;
import service.VehicleService;

/** The shared, long-lived objects of the web application (the existing services plus login state). */
public final class AppContext {

    public final VehicleService vehicleService = new VehicleService();
    public final ParkingService parkingService = new ParkingService();
    public final VehicleManagementService vehicles =
            new VehicleManagementService(vehicleService, parkingService);
    public final Admin admin = Admin.fromEnvironment("A101");
    public final Sessions sessions = new Sessions();

    private boolean databaseReady;

    /** Loads database state on first use; retries on later requests if MySQL was not up yet. */
    public synchronized void requireDatabase() {
        if (databaseReady) {
            return;
        }
        try {
            DatabaseSync.Result result = DatabaseSync.load(vehicleService, parkingService);
            databaseReady = true;
            System.out.println("Database connected: " + result.getVehicles()
                    + " vehicle(s) loaded, " + result.getRestoredParkings() + " active parking(s) restored.");
        } catch (SQLException e) {
            System.err.println("Database not available: " + e.getMessage());
            throw new ApiException(503, "The database is not available. Check that MySQL is running "
                    + "and that DB_PASSWORD (and DB_USER / DB_URL) are set correctly.");
        }
    }

    /** Wraps a handler so it only runs once the database is available. */
    public Router.Handler db(final Router.Handler handler) {
        return new Router.Handler() {
            @Override
            public Object handle(Request request) throws Exception {
                requireDatabase();
                return handler.handle(request);
            }
        };
    }
}
