#!/usr/bin/env bash
# End-to-end API check against a RUNNING server and database (needs curl).
#   BASE=http://localhost:8080 ADMIN_USERNAME=admin ADMIN_PASSWORD=admin123 scripts/api-smoke-test.sh
# Creates a few records with a unique suffix, so it can be run repeatedly.
set -u
BASE="${BASE:-http://localhost:8080}"
USER_NAME="${ADMIN_USERNAME:-admin}"
PASS_WORD="${ADMIN_PASSWORD:-admin123}"
JAR="$(mktemp)"; trap 'rm -f "$JAR" /tmp/.scp_out.$$' EXIT
SUFFIX="$(date +%s | tail -c 4)$RANDOM"
pass=0; fail=0

call() {   # call METHOD PATH [JSON]  -> sets STATUS and BODY
  local m="$1" p="$2" d="${3:-}"
  if [ -n "$d" ]; then
    STATUS=$(curl -s -o /tmp/.scp_out.$$ -w '%{http_code}' -b "$JAR" -c "$JAR" -X "$m" "$BASE$p" \
      -H 'X-Requested-With: fetch' -H 'Content-Type: application/json' -d "$d")
  else
    STATUS=$(curl -s -o /tmp/.scp_out.$$ -w '%{http_code}' -b "$JAR" -c "$JAR" -X "$m" "$BASE$p" \
      -H 'X-Requested-With: fetch')
  fi
  BODY=$(cat /tmp/.scp_out.$$)
}
check() {  # check "name" expected_status [expected_substring]
  if [ "$STATUS" = "$2" ] && { [ -z "${3:-}" ] || printf '%s' "$BODY" | grep -q -- "$3"; }; then
    pass=$((pass+1)); printf '  PASS  %s\n' "$1"
  else
    fail=$((fail+1)); printf '  FAIL  %s (got %s: %.150s)\n' "$1" "$STATUS" "$BODY"
  fi
}

call GET /api/students;                                                                     check "login required" 401
call POST /api/login "{\"username\":\"$USER_NAME\",\"password\":\"wrong-$SUFFIX\"}";        check "wrong password refused" 401
call POST /api/login "{\"username\":\"$USER_NAME\",\"password\":\"$PASS_WORD\"}";           check "login" 200 authenticated

CAR_REG="SMK-$SUFFIX"
BIKE_REG="BIK-$SUFFIX"
EV_REG="EV-$SUFFIX"
DUP_ENROLLMENT_REG="ENR-$SUFFIX"
STAFF_REG="STA-$SUFFIX"
STAFF_BIKE_REG="STB-$SUFFIX"
call POST /api/students "{\"name\":\"Smoke Student\",\"enrollmentNo\":\"SMK$SUFFIX\",\"department\":\"QA\",\"registrationNo\":\"$CAR_REG\",\"vehicleType\":\"CAR\"}"
check "create student and car together" 201 '"vehicleCount":1'
SID=$(printf '%s' "$BODY" | sed -n 's/.*"id":\([0-9]*\).*/\1/p')
call GET "/api/students?q=SMK$SUFFIX";                                                   check "student vehicle count is one" 200 '"vehicleCount":1'
call GET "/api/vehicles?q=$CAR_REG";                                                    check "student vehicle appears in management" 200 "Smoke Student"
call POST /api/students "{\"name\":\"Duplicate Enrollment\",\"enrollmentNo\":\"SMK$SUFFIX\",\"department\":\"QA\",\"registrationNo\":\"$DUP_ENROLLMENT_REG\",\"vehicleType\":\"CAR\"}"; check "duplicate enrollment refused" 409 "enrollment number"
call GET "/api/vehicles?q=$DUP_ENROLLMENT_REG";                                         check "duplicate enrollment leaves no vehicle" 200 '[]'
call POST /api/students "{\"name\":\"Smoke Bike Student\",\"enrollmentNo\":\"BIK$SUFFIX\",\"department\":\"QA\",\"registrationNo\":\"$BIKE_REG\",\"vehicleType\":\"BIKE\"}"; check "create student and bike together" 201 '"vehicleCount":1'
call POST /api/students "{\"name\":\"Smoke EV Student\",\"enrollmentNo\":\"EV$SUFFIX\",\"department\":\"QA\",\"registrationNo\":\"$EV_REG\",\"vehicleType\":\"ELECTRIC_CAR\"}"; check "create student and electric vehicle together" 201 '"vehicleCount":1'
call POST /api/students "{\"name\":\"Duplicate Plate\",\"enrollmentNo\":\"PLT$SUFFIX\",\"department\":\"QA\",\"registrationNo\":\"$CAR_REG\",\"vehicleType\":\"BIKE\"}"; check "duplicate vehicle refused" 409 "already registered"
call GET "/api/students?q=PLT$SUFFIX";                                                    check "duplicate plate rolls back student" 200 '[]'
call PUT "/api/students/$SID" "{\"name\":\"Smoke Student 2\",\"enrollmentNo\":\"SMK$SUFFIX\",\"department\":\"QA\"}"; check "update student" 200 "Smoke Student 2"
call GET "/api/students?q=SMK$SUFFIX";                                                      check "search students" 200 "SMK$SUFFIX"

call POST /api/staff "{\"name\":\"Smoke Staff\",\"employeeId\":\"EMS$SUFFIX\",\"department\":\"QA\",\"registrationNo\":\"$STAFF_REG\",\"vehicleType\":\"CAR\"}"
check "create staff and car together" 201 '"vehicleCount":1'
FID=$(printf '%s' "$BODY" | sed -n 's/.*"id":\([0-9]*\).*/\1/p')
call GET "/api/vehicles?q=$STAFF_REG";                                                 check "staff vehicle appears in management" 200 "Smoke Staff"
call POST /api/staff "{\"name\":\"Duplicate Employee\",\"employeeId\":\"EMS$SUFFIX\",\"department\":\"QA\",\"registrationNo\":\"ED-$SUFFIX\",\"vehicleType\":\"BIKE\"}"; check "duplicate employee ID refused" 409 "employee ID"
call GET "/api/vehicles?q=ED-$SUFFIX";                                                 check "duplicate employee leaves no vehicle" 200 '[]'
call POST /api/staff "{\"name\":\"Duplicate Staff Plate\",\"employeeId\":\"DPS$SUFFIX\",\"department\":\"QA\",\"registrationNo\":\"$STAFF_REG\",\"vehicleType\":\"BIKE\"}"; check "duplicate staff vehicle refused" 409 "already registered"
call GET "/api/staff?q=DPS$SUFFIX";                                                    check "duplicate staff plate leaves no staff" 200 '[]'
call POST /api/vehicles "{\"registrationNo\":\"$STAFF_BIKE_REG\",\"ownerType\":\"STAFF\",\"ownerId\":$FID,\"vehicleType\":\"BIKE\"}"; check "existing staff vehicle endpoint still works" 201 "$STAFF_BIKE_REG"

call POST /api/vehicles "{\"registrationNo\":\"$CAR_REG\",\"ownerType\":\"STUDENT\",\"ownerId\":$SID,\"vehicleType\":\"CAR\"}"; check "duplicate vehicle refused" 409
call POST /api/vehicles "{\"registrationNo\":\"ZZ-$SUFFIX\",\"ownerType\":\"STAFF\",\"ownerId\":999999,\"vehicleType\":\"BIKE\"}"; check "unknown owner refused" 404
call POST /api/vehicles "{\"registrationNo\":\"ZZ-$SUFFIX\",\"ownerType\":\"STAFF\",\"ownerId\":$FID,\"vehicleType\":\"TRUCK\"}"; check "bad vehicle type refused" 422
call GET "/api/vehicles?vehicleType=CAR&q=$CAR_REG";                                      check "filter vehicles" 200 "$CAR_REG"

call POST /api/parking/allocate "{\"registrationNo\":\"$CAR_REG\"}";                       check "allocate newly registered vehicle" 200 slotNumber
call POST /api/parking/allocate "{\"registrationNo\":\"$CAR_REG\"}";                       check "double allocation refused" 409
call DELETE "/api/students/$SID";                                                            check "owner with vehicles cannot be deleted" 409
call PUT "/api/vehicles/$CAR_REG" "{\"ownerType\":\"STUDENT\",\"ownerId\":$SID,\"vehicleType\":\"BIKE\"}"; check "parked vehicle cannot be edited" 409
call GET /api/parking/active;                                                               check "active parking lists it" 200 "$CAR_REG"
call GET "/api/parking/status/$CAR_REG";                                                   check "parking status" 200 '"parked":true'
call POST /api/parking/release "{\"registrationNo\":\"$CAR_REG\"}";                    check "release newly registered vehicle" 200 released
call POST /api/parking/release "{\"registrationNo\":\"$CAR_REG\"}";                    check "second release refused" 404
call GET "/api/history?q=$CAR_REG&status=COMPLETED";                                      check "history shows the visit" 200 "$CAR_REG"
call POST /api/parking/allocate "{\"registrationNo\":\"$STAFF_REG\"}";                  check "allocate newly registered staff vehicle" 200 slotNumber
call POST /api/parking/release "{\"registrationNo\":\"$STAFF_REG\"}";                  check "release newly registered staff vehicle" 200 released
call GET /api/slots?status=AVAILABLE;                                                       check "slots" 200 slotNumber
call GET /api/dashboard;                                                                    check "dashboard" 200 totalSlots
call GET /api/reports;                                                                      check "reports" 200 dailyTraffic
call GET /api/parking/waiting;                                                              check "waiting list" 200
call POST /api/logout;                                                                      check "logout" 200
call GET /api/students;                                                                     check "session ended" 401

printf '\n%d passed, %d failed\n' "$pass" "$fail"
[ "$fail" -eq 0 ]
