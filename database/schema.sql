-- Smart Campus Parking System - MySQL 8 schema
-- Reconstructed from the queries used by the DAO classes. Run once:
--     mysql -u root -p < database/schema.sql
--
-- If you already have a database, compare your tables with this file. In particular the
-- vehicle_type columns must use the codes CAR / BIKE / ELECTRIC (the Java code sends these).

CREATE DATABASE IF NOT EXISTS smart_campus_parking;
USE smart_campus_parking;

CREATE TABLE IF NOT EXISTS students (
    student_id    INT AUTO_INCREMENT PRIMARY KEY,
    name          VARCHAR(100) NOT NULL,
    enrollment_no VARCHAR(30)  NOT NULL UNIQUE,
    department    VARCHAR(100) NOT NULL
);

CREATE TABLE IF NOT EXISTS staff (
    staff_id    INT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    employee_id VARCHAR(30)  NOT NULL UNIQUE,
    department  VARCHAR(100) NOT NULL
);

CREATE TABLE IF NOT EXISTS vehicles (
    vehicle_id      INT AUTO_INCREMENT PRIMARY KEY,
    registration_no VARCHAR(20)  NOT NULL UNIQUE,
    owner_name      VARCHAR(100) NOT NULL,
    owner_type      ENUM('STUDENT','STAFF') NOT NULL,
    student_id      INT NULL,
    staff_id        INT NULL,
    vehicle_type    ENUM('CAR','BIKE','ELECTRIC') NOT NULL,
    CONSTRAINT fk_vehicle_student FOREIGN KEY (student_id) REFERENCES students(student_id),
    CONSTRAINT fk_vehicle_staff   FOREIGN KEY (staff_id)   REFERENCES staff(staff_id),
    CONSTRAINT chk_vehicle_owner CHECK (
        (owner_type = 'STUDENT' AND student_id IS NOT NULL AND staff_id IS NULL) OR
        (owner_type = 'STAFF'   AND staff_id   IS NOT NULL AND student_id IS NULL))
);

CREATE TABLE IF NOT EXISTS parking_slots (
    slot_id      INT AUTO_INCREMENT PRIMARY KEY,
    slot_number  VARCHAR(10) NOT NULL UNIQUE,
    zone         VARCHAR(10) NOT NULL,
    owner_type   ENUM('STUDENT','STAFF') NOT NULL,
    vehicle_type ENUM('CAR','BIKE','ELECTRIC') NOT NULL,
    status       ENUM('AVAILABLE','OCCUPIED') NOT NULL DEFAULT 'AVAILABLE',
    INDEX idx_slot_lookup (owner_type, vehicle_type, status)
);

CREATE TABLE IF NOT EXISTS parking_records (
    record_id  INT AUTO_INCREMENT PRIMARY KEY,
    vehicle_id INT NOT NULL,
    slot_id    INT NOT NULL,
    entry_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    exit_time  TIMESTAMP NULL DEFAULT NULL,
    status     ENUM('ACTIVE','COMPLETED') NOT NULL DEFAULT 'ACTIVE',
    -- Safety net against double parking: at most one ACTIVE row per vehicle and per slot,
    -- even if two requests race each other.
    active_vehicle_id INT GENERATED ALWAYS AS (IF(status = 'ACTIVE', vehicle_id, NULL)) STORED,
    active_slot_id    INT GENERATED ALWAYS AS (IF(status = 'ACTIVE', slot_id, NULL)) STORED,
    UNIQUE KEY uq_active_vehicle (active_vehicle_id),
    UNIQUE KEY uq_active_slot (active_slot_id),
    CONSTRAINT fk_record_vehicle FOREIGN KEY (vehicle_id) REFERENCES vehicles(vehicle_id),
    CONSTRAINT fk_record_slot    FOREIGN KEY (slot_id)    REFERENCES parking_slots(slot_id)
);

-- Seed 120 slots (20 per owner type and vehicle type), only when the table is empty.
-- Students: zones A (car), B (bike), C (electric). Staff: zones D, E, F.
INSERT INTO parking_slots (slot_number, zone, owner_type, vehicle_type)
WITH RECURSIVE numbers (n) AS (
    SELECT 1 UNION ALL SELECT n + 1 FROM numbers WHERE n < 20
)
SELECT CONCAT(c.zone, '-', LPAD(numbers.n, 2, '0')), c.zone, c.owner_type, c.vehicle_type
FROM numbers
CROSS JOIN (
    SELECT 'A' AS zone, 'STUDENT' AS owner_type, 'CAR'      AS vehicle_type UNION ALL
    SELECT 'B', 'STUDENT', 'BIKE'     UNION ALL
    SELECT 'C', 'STUDENT', 'ELECTRIC' UNION ALL
    SELECT 'D', 'STAFF',   'CAR'      UNION ALL
    SELECT 'E', 'STAFF',   'BIKE'     UNION ALL
    SELECT 'F', 'STAFF',   'ELECTRIC'
) AS c
WHERE NOT EXISTS (SELECT 1 FROM parking_slots);
