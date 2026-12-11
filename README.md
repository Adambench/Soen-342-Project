# Soen-342-Project

Abderraouf El Khalil Karoun 40315753 

Mountaga Sy 40312584 

Adam Benchekroun 40306874

## Code

- [`app/`](app/README.md): the final application (Iteration III). Java, command line, SQLite database, iCalendar export. Its README explains how to build, run and test it.
- [`poc/`](poc/README.md): the proof of concept of Iteration II.
- `artifacts/`: reports and diagrams.

# The demo video
The demo video is in iteration 4 under the name demo video. Inside there's a link to the video
 
# Appointment Tracking System

The final version of the clinic's Appointment Tracking System: a command-line Java application that keeps its data in a SQLite database and exports appointments to iCalendar (`.ics`) files.

## Run

You need Java 17 or newer (`java -version`). Maven is not needed, the wrapper in this folder downloads it. The first build needs an internet connection.

```
cd app
./run.sh                        # macOS / Linux
run.bat                         # Windows
```

Or by hand:

```
./mvnw package                  # compiles, runs the tests, creates target/ats.jar
java -jar target/ats.jar
```

On Windows, use `mvnw.cmd` instead of `./mvnw`. `run.bat` only builds the first time, so run `mvnw.cmd package` after a code change.

| Option | Meaning |
|---|---|
| `--db=FILE` | The SQLite file. Default: `data/ats.db`, created on the first run. Delete it to start over. A file made by an earlier version has other tables and is refused. |
| `--today=YYYY-MM-DD` | Pretend it is this day. The sample availabilities are in November 2026, so use `--today=2026-11-02` to register arrivals and export calendars with them. |

Run the tests with `./mvnw test`. They use temporary databases.

## Log in

Type a user id. There are no passwords: the user id identifies who does what in the activity log and decides the rights.

| Id | Role | Can do |
|---|---|---|
| `ST1` | Administrative staff | Patients, availabilities, appointments (including closing them), waiting list, calendar export, invoices and payments |
| `ST2` | System administrator | Professionals and their working hours, external physicians, staff, roles, medical services, resources, activity log |
| `HP1`, `HP2`, ... | Healthcare professional | Consultations, prescriptions and clinical records, issuing referrals and updating their status, closing their own appointments |
| `EP1`, ... | External referring physician | Issuing referrals, updating the status of the referrals they issued |
| `P1`, ... | Patient | Booking, rescheduling and cancelling their own appointments; asking for the waiting list while booking |

The menu shows only what the user may do. Typing the number of another command is refused, and the attempt is logged.

A new database contains `ST1` and `ST2`, two locations, five medical services and four resources. It has **no professionals, availabilities or patients**. Log in as `ST1` and choose 5 to import `data/availabilities.csv` (the sample rows of the handout), which creates the professionals HP1 to HP5.

## Scripted demo

```
rm -f data/demo.db
java -jar target/ats.jar --db=data/demo.db --today=2026-11-02 < demo/demo_input.txt
```

The expected output is in `demo/sample_output.txt`. `demo/DEMO_SCRIPT.md` is the same scenario step by step, for the demo video.

The story has two patients. Olivier hurt his knee and is referred to an orthopedist; Émilie has chest pain and needs a cardiologist. Both services need the clinic's only Assisting nurse. `demo/clinic_schedule.csv` holds Dr. Tremblay's slots (family medicine, 9:00 on Nov 2, 3 and 9) and Dr. Lefebvre's (orthopedics, Thursday Nov 5 at 10:00).

1. **Main scenario:**
   - Setup: the system administrator adds the cardiologist, Dr. Bouchard (HP1), and an external physician, Dr. Roy (EP1). Reception imports Dr. Tremblay (HP2) and Dr. Lefebvre (HP3) from the CSV, makes Dr. Bouchard's availabilities (Thursday and Friday at 10:00), exports all the slots to CSV, and registers Émilie (P1) and Olivier (P2).
   - Olivier: Dr. Roy refers him to orthopedics. Olivier logs in himself, books Dr. Tremblay at 9:00 today, then books Dr. Lefebvre on Thursday at 10:00. The referral is linked, and the X-ray room and the Assisting nurse are reserved.
   - Émilie calls the reception. The cardiologist is refused because she has no referral. Dr. Tremblay at 9:00 today is taken, so the next slots are proposed; she only wants today, so she goes on the waiting list.
   - Olivier cancels his 9:00. The freed slot is offered to Émilie, and she accepts. Reception confirms the appointment and registers her arrival, then tries to start the consultation and is refused (logged).
   - Dr. Tremblay conducts the consultation, books a follow-up, closes the appointment with additional notes, and refers Émilie to cardiology.
   - Reception books the cardiologist on Thursday at 10:00. This is refused: the nurse is already reserved for Olivier. On Friday at 10:00 it works, and the ECG machine and the nurse are reserved.
   - Reception exports Dr. Tremblay's calendar to iCal. The file has no patient names, and Olivier's cancelled appointment is left out.
2. **Finally**, the system administrator logs in again and views the activity log, which holds everything from the scenario.

## Features

| Menu | Feature |
|---|---|
| 1, 2 | Register and search patients |
| 3 to 6 | Search and make availabilities, import and export them as CSV |
| 7 to 12 | Book (shows the open slots, offers the waiting list when none suits), list, confirm, reschedule and cancel appointments, register an arrival |
| 13 | Export appointments to iCalendar |
| 14 to 18 | Waiting list by professional, specialty or date range; priorities; offering a free slot. After a cancellation or a rescheduling, the freed slot is offered to the eligible patients in priority order. |
| 19, 20 | Conduct a consultation, view a clinical record. During a consultation, a prescription can be issued from the predefined medications. Closing the appointment asks for the **additional notes**. |
| 21, 22 | Issue a referral, update its status (professionals and external physicians) |
| 23 to 31 | Professionals (information and working hours), staff, roles, activity log, medical services, resources |
| 32 | List the ids of the reference data |
| 33 | Close an appointment (staff, or the professional of the appointment), once the clinical information is recorded |
| 34 | Add an external referring physician |
| 35 | Generate the invoice of a completed appointment whose service RAMQ does not cover |
| 36 | Register a payment on an invoice |

Billing and prescriptions follow the iteration 2 sequence diagrams. Nothing is sent to an insurance provider or a pharmacy.

### iCalendar export

Staff export the appointments of a **professional**, a **patient** or a **type of referral** (the specialty the referral requests; blank means all referrals). The file has the appointments from today on, or from the start date given, and never the cancelled ones.

An event holds the appointment id, the professional and service, the time, the location and the appointment's additional notes (the description in `sd_export_ical.png`). Patient names are left out of the export of a professional and included in the two others (`includePatientName = filter != PROFESSIONAL`). It never holds insurance data, phone numbers, clinical reasons or diagnoses as such, but **additional notes are free text**: whatever is typed there leaves the system with the file.

## Business rules (OCL)

| Rule | Where it is enforced |
|---|---|
| 1. An appointment starts before it ends | `HealthcareProfessional.addAvailability` (an appointment takes its times from its slot); `CHECK` in the database |
| 2. A referral has a referring professional | `Referral` constructor; `NOT NULL` in the database |
| 3. A referral has a requested specialty or professional | `Referral` constructor; `CHECK` in the database |
| 4. A booked appointment is within the professional's availability | `SchedulingPolicy.findSlot`, `Appointment`: an appointment takes its professional, date and times from one `Availability` |
| 5. A professional is not double booked | `HealthcareProfessional.addAvailability` refuses overlapping slots, `Availability` refuses a second appointment; unique index in the database |
| 6. A resource is not double booked | `Appointment`, `Resource` |

9:00-9:30 and 9:30-10:00 do not overlap. `ConstraintsTest` has a test for each rule.

## Design

| Package | Content |
|---|---|
| `ats` | `Main` (options), `Clinic` (creates and connects the objects, adds the reference data) |
| `ats.ui` | `ClinicCLI`, `Console`: read input, call a controller, print the result |
| `ats.controller` | One controller per group of use cases, and `Session` (current user, rights) |
| `ats.domain` | The domain classes and their rules. No SQL and no iCal4j. |
| `ats.catalog` | Registries and catalogs that find the domain objects, and the activity log |
| `ats.csv` | CSV import and export of availabilities |
| `ats.ical` | `ICal4jCalendarGateway` |
| `ats.persistence` | SQLite data mappers |

**Gateway.** `CalendarExportGateway` is an interface in the domain, and `ICal4jCalendarGateway` is the only class that uses the iCal4j library. `ExportController` gives it `CalendarEvent` objects, which hold only the data that may leave the system.

**Data source patterns.** *Data Mapper*: one mapper per persisted class, so the domain classes know nothing about the database. *Unit of Work*: the domain side sees the interface `UnitOfWork`; `SqliteUnitOfWork` saves the changes of an operation in one transaction.

**O-R structural patterns.**

| Pattern | Where |
|---|---|
| Identity Map | `IdentityMap`: one object per row |
| Identity Field | The system ids (`P1`, `A1`, ...) are the primary keys; the next number follows the highest one in the database |
| Foreign Key Mapping | For example `appointment.patient_id`, `referral.patient_id` |
| Association Table Mapping | `professional_specialty`, `professional_location`, `service_resource`, `appointment_resource` |
| Concrete Table Inheritance | `User`: `administrative_staff` and `healthcare_professional` (which also holds the external physicians, as `referral.referring_professional_id` points there) |

The tables are in `src/main/resources/schema.sql` and follow `artifacts/iteration3/system_data_model.png`. All data is loaded when the program starts, so only one program at a time should use a database file.

## Where the artifacts disagree

Iteration 3 was followed first, then iteration 2, then iteration 1.

| Conflict | What the code does |
|---|---|
| The data model has no table for consultations, roles, administrative staff, prescriptions or billing | Extra tables: `consultation`, `user_role`, `administrative_staff`, `medication`, `prescription`, `prescribed_medication`, `invoice`, `fee`, `payment` |
| External physicians are a class of the domain model, but `referral` points to `healthcare_professional` | They are rows of that table, with the role `EXTERNAL_PHYSICIAN` |
| `appointment.availability_id` is required and unique, but a cancellation frees the slot | A cancelled appointment keeps the reference; the index is unique only among the others |
| The domain model gives a waitlist entry a description; the data model, class diagram and SSD do not | Derived from the request, not stored |
| Staff "manage" appointments and waitlist entries, and an entry "is offered" an appointment (domain model), with no column for either | Extra tables `appointment_manager`, `waitlist_manager`, `waitlist_offered` |
| "Manages" has exactly one staff member, but patients book too | The staff member who last handled it; none until one does |
| The class diagram says an export has no clinical notes; the sequence diagram puts the additional notes in the description | Follows the sequence diagram |
| The referral sequence diagram returns the status "pending", which is not a referral status | A new referral is `OPEN` |
| The arrival sequence diagram (iteration 2) has `registerArrival(arrivalTime)`; CO12 (iteration 1) has `registerArrival(appointmentId)` | Follows the sequence diagram; with several appointments that day, the earliest still awaited |
| `ActivityLog.record(userId, action, subjectId, relatedId)` has no place for a detail | The detail is part of the action, for example `UPDATE_REFERRAL_STATUS CLOSED` |
| Billing and prescriptions are in iterations 1 and 2, not in the iteration 3 use case diagram | Implemented, from the iteration 2 diagrams |
| The arrival sequence diagram asks for a confirmed appointment; CO12 also accepts a booked one | Confirmed only |

List appointments, View clinical record, Add medical service and the reference data list are not use cases of the iteration 3 diagram; they are kept to make the program usable.

## Assumptions

- A patient logs in with their patient id, without a password, like the other users.
- Billing belongs to the administrative staff. Only the professional of a consultation prescribes in it.
- Only a completed appointment can be invoiced (CO22). Amounts have at most two decimals.
- When a patient frees a slot, staff offer it to the waiting list with command 18.
- The CSV file has only the seven columns of the diagrams, so it holds neither the location nor the booking status: imported slots are open and at the default location.
- A booked appointment takes a whole availability slot, so its length is the length of the slot.
- The working hours of a professional (CO27, CO28) are stored as the availabilities they produce. New working hours replace the free slots of their date range.
- The type of a referral is the requested specialty, or else the first specialty of the requested professional.
- A date in the past is not refused when booking, because the contracts do not ask for it. The program prints a note.
- Arrival can only be registered on the day of the appointment.
- A patient is only added to the waiting list when no free slot matches the request.
- A failed save stops the program. The database keeps the state before the failed operation.
