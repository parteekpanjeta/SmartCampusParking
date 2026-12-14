# Smart Campus Parking System

Java 17 / Maven / MySQL parking system with a console menu **and** a web admin dashboard (plain HTML, CSS and JavaScript on top of the JDK's built-in HTTP server: no Spring, no Node.js, no frameworks).

## Setup

1. **Create the database** (MySQL 8):
   ```
   mysql -u root -p < database/schema.sql
   ```
   This creates the tables and seeds 120 slots (20 per owner type x vehicle type).
2. **Set environment variables**

   | Variable | Meaning | Default |
   |---|---|---|
   | `DB_PASSWORD` | MySQL password (required for database mode) | – |
   | `DB_USER` | MySQL user | `root` |
   | `DB_URL` | JDBC URL | `jdbc:mysql://localhost:3306/smart_campus_parking` |
   | `ADMIN_USERNAME` / `ADMIN_PASSWORD` | Console admin login | `admin` / `admin123` (a warning is shown) |

3. **Build**
   ```
   mvn package
   ```
4. **Run** either interface (they share the same database and rules):
   ```
   java -jar target/smart-campus-parking-2.2.0.jar                      # console menu
   java -cp target/smart-campus-parking-2.2.0.jar server.WebServer      # web app
   ```
   The web app listens on http://localhost:8080/ (see "Web application" below).

If the database cannot be reached the app starts in **memory-only mode** (a warning is printed,
nothing is saved, and the database menu items are disabled).

## What the database mode does

* Registered vehicles are loaded from MySQL at startup.
* Vehicles that are still parked according to the database are restored into memory, so they can be released after a restart.
* Park (menu 7, waiting list 15, priority requests 17 and the background worker) and Release (8) are written to MySQL, so the dashboard (34) and history (35, 36) always match.
* If saving to MySQL fails, the in-memory change is rolled back.
* Slot labels: the in-memory lot uses zones A/B/C by vehicle type, while the database lot is split by owner type (students A-C, staff D-F). The slot printed after "Database slot recorded:" is the authoritative DB slot.

## Web application

```
export DB_PASSWORD=...            # plus ADMIN_PASSWORD, DB_USER, DB_URL as needed
java -cp target/smart-campus-parking-2.2.0.jar server.WebServer
```
Open http://localhost:8080/ and sign in with the admin account.

| Setting | Meaning | Default |
|---|---|---|
| `PORT` | HTTP port | `8080` |
| `BIND_ADDRESS` | Interface to listen on. Use `0.0.0.0` only on a trusted network | `127.0.0.1` |
| `FRONTEND_DIR` | Folder with the HTML/CSS/JS | `./frontend` (falls back to the copy inside the jar) |

Pages: Login, Dashboard, Students, Staff, Vehicles, Parking Slots, Allocation, History, Reports.
The server serves the pages and the JSON API from one origin, so no CORS setup is needed.

**How it fits the existing code.** `server/` only translates HTTP to Java calls. Parking rules and the waiting list still live in `ParkingService`, vehicle rules in `VehicleService`, and SQL in the DAOs. New: `service.VehicleManagementService` (keeps DB and memory in step for vehicle create/update/delete), `service.DatabaseSync` (shared start-up loading, also used by the console app) and read-only DAOs `ParkingQueryDAO` and `AnalyticsDAO`.

**API** (all JSON, all except login/session need the session cookie, and every non-GET needs `X-Requested-With: fetch`):

| Endpoint | Purpose |
|---|---|
| `POST /api/login`, `POST /api/logout`, `GET /api/session` | Sign in/out |
| `GET/POST /api/students`, `PUT/DELETE /api/students/{id}` | Students (`?q=` search) |
| `GET/POST /api/staff`, `PUT/DELETE /api/staff/{id}` | Staff (`?q=` search) |
| `GET/POST /api/vehicles`, `GET/PUT/DELETE /api/vehicles/{reg}` | Vehicles (`?q=&vehicleType=&ownerType=`) |
| `GET/POST /api/slots` | Slots (`?status=&ownerType=&vehicleType=`) |
| `GET /api/parking/active`, `POST /api/parking/allocate`, `POST /api/parking/release` | Allocation |
| `GET /api/parking/status/{reg}`, `GET /api/parking/waiting`, `POST /api/parking/waiting/process` | Status and waiting list |
| `GET /api/history` | History (`?q=&status=&vehicleType=&from=&to=&limit=`) |
| `GET /api/dashboard`, `GET /api/reports` | Statistics |

Errors are `{"error": "..."}` with 400 (bad request), 401 (not signed in), 403, 404, 409 (conflict, e.g. duplicate), 422 (invalid field), 429 (too many login attempts) or 503 (database unavailable).

**Security notes.** Login sessions use a random token in an `HttpOnly; SameSite=Strict` cookie; failed logins are rate limited; all SQL is parameterised; all page text is escaped; static files are confined to the frontend folder; pages send a strict Content-Security-Policy (no inline scripts, no external resources). The server speaks plain HTTP and binds to localhost by default; put it behind HTTPS before exposing it beyond your machine.

**Business rules worth knowing.** A vehicle cannot be edited or deleted while parked; a vehicle with parking history cannot be deleted (history is kept); a student or staff member who still owns vehicles cannot be deleted. The waiting list lives in memory (as in the console app) and is empty after a restart.

## Tests

The tests are plain `main()` programs (no JUnit needed). After `mvn test-compile`:

```
java -cp target/classes:target/test-classes CollectionsFrameworkTest
java -cp target/classes:target/test-classes SmartCampusParkingIntegrationTest
java -cp target/classes:target/test-classes FixesRegressionTest
java -cp target/classes:target/test-classes WebServerSmokeTest      # run from the project folder
```
(On Windows use `;` instead of `:`.) None of these need a database.
`scripts/api-smoke-test.sh` (needs curl) checks the whole web API against a running server and database:
`BASE=http://localhost:8080 ADMIN_PASSWORD=... scripts/api-smoke-test.sh`.
`StudentVehicleRegistrationIntegrationTest` runs the combined student and staff vehicle registration checks against MySQL,
including duplicate rollback, stored vehicle type codes, owner linkage, staff vehicle registration and parking entry/exit. Run it
after `mvn test-compile` with `DB_PASSWORD` set. In PowerShell:

```
$mysqlJar = "$env:USERPROFILE\.m2\repository\com\mysql\mysql-connector-j\9.4.0\mysql-connector-j-9.4.0.jar"
java -cp "target/test-classes;target/classes;$mysqlJar" StudentVehicleRegistrationIntegrationTest
```

It keeps the student and staff car test records because parking history is retained; the other test vehicles and
owners are removed afterward.
`DatabaseTest`, `RegistrationTest`, `ParkingTest`, `ParkingExitTest`, `ParkingHistoryTest`,
`ParkingSearchTest`, `ParkingSlotTest`, `DashboardTest` and `VehicleTest` are manual smoke tests that
need MySQL and the schema.

## Changes in this version

**Data consistency**
* The menu's park/release now write to MySQL (previously only memory).
* Vehicles and active parkings are reloaded after a restart.
* Vehicle types are stored as database codes (`CAR`, `BIKE`, `ELECTRIC`) instead of display names such as `Electric Car`.
* Unregister now deletes from MySQL as well, and is refused while the vehicle is parked. Vehicles that have parking history cannot be deleted (history is kept).
* Staff vehicles can be registered (menu 37); students/staff can be created from the menu (38, 39).

**Logic**
* Waiting list keeps its order, and a vehicle that cannot be parked yet no longer blocks others.
* Parking duration is shown as hours and minutes (was always `0 Hours` for short stays).
* `allocateParking` locks the vehicle row; the schema adds unique indexes so a vehicle or slot can never have two ACTIVE records.
* The sorted parking report no longer uses O(n^2) counting.

**Robustness / security**
* Closed input (Ctrl+D, piped input) exits cleanly and stops worker threads; the worker is a daemon thread.
* The status monitor only prints when the numbers change.
* Admin credentials come from environment variables, and only a hash is kept in memory.
* DB user and URL are configurable; DAOs no longer print from inside database code; rollback errors no longer hide the original error.
* `Vehicle` validates its input and compares by registration number.

**Project**
* Standard Maven layout, runnable jar with the MySQL driver, test classes no longer packaged.
* Removed stale `.class` files, the duplicate `copy` folder, the empty `ParkingReportDAO.java`, and tool-generated `.github/modernize` files.
* Renamed `ParKingHistoryDAO` to `ParkingHistoryDAO`.

## Intentional behaviour kept

* The activity deque adds RELEASED entries at the **front** and PARKED entries at the **back** (a deliberate CE-2 deque demonstration, checked by the tests). Menu 18 now says so.
* `findVehicleByRegistrationNumber` uses `Collections.binarySearch` on purpose (CE-2 demonstration).

## Known limitations

* A new database connection is opened per operation (no pooling).
* The in-memory park/release holds the service lock while it talks to MySQL; fine for a console app, not for a high-traffic server.
