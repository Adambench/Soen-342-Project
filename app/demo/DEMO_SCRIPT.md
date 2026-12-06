# Demo script (about 6½ minutes)

Each feature is shown once, and the story covers every critical use case of the iteration 3 diagram.

Before recording, from `app/`:

```
./mvnw -q package -DskipTests
rm -f data/demo.db export/*
java -jar target/ats.jar --db=data/demo.db --today=2026-11-02
```

The inputs are the same as in `demo_input_1.txt` and `demo_input_2.txt`. **⏎** means press Enter on an empty line. Type `0` to log out after each user's part. `demo/sample_output.txt` shows the expected screens.

At every "Patient id (blank = list the patients)" prompt, press ⏎ so that the patients are printed before you type the id.

What each service needs (from the reference data, shown when choosing a service):

| Service | Referral | Resources |
|---|---|---|
| S1 General consultation | no | none |
| S3 Cardiology consultation | required | ECG machine, Assisting nurse |
| S5 Orthopedic evaluation | required | X-ray room, Assisting nurse |

There is only **one** Assisting nurse, so a cardiology and an orthopedic appointment cannot be at the same time.

The story has two patients. **Olivier Côté** hurt his knee, and his own doctor refers him to an orthopedist. **Émilie Lavoie** has chest pain and needs a cardiologist. Both need the clinic's only Assisting nurse.

| # | Time | Who | Menu: inputs | Use cases | What to say |
|---|---|---|---|---|---|
| | | | **Setting up the clinic** | | |
| 1 | 0:00 | `ST2` | **23**: `Marc`, `Bouchard`, ⏎, `Cardiologist, licence 12345`, `Cardiology`, `L1`, `N`<br>**34**: `Dr. Jeanne Roy` | Manage professionals | The administrator adds the cardiologist (HP1) and an external referring physician (EP1). |
| 2 | 0:20 | `ST1` | **5**: `demo/clinic_schedule.csv` | Import availabilities from CSV | The CSV holds the family doctor Dr. Tremblay (HP2, 9:00 slots) and the orthopedist Dr. Lefebvre (HP3, Thursday 10:00). |
| 3 | 0:35 | | **4**: `HP1`, ⏎, `2026-11-05`, `2026-11-06`, ⏎, `THU,FRI`, `10:00`, `11:00`, `60` | Make availability | Dr. Bouchard sees patients Thursday and Friday at 10:00. |
| 4 | 0:50 | | **6**: ⏎ | Export availabilities to CSV | All six slots are written to `export/availabilities.csv`. |
| 5 | 1:00 | | **1**: `Émilie`, `Lavoie`, `1990-05-01`, `514-555-0101`, `LAVE90550112`<br>**1**: `Olivier`, `Côté`, `1985-03-02`, `514-555-0102`, ⏎ | Register patient | This creates P1 and P2, each with a clinical record. The RAMQ number must be unique. |
| | | | **Olivier** | | |
| 6 | 1:25 | `EP1` | **21**: `P2`, `Orthopedics`, ⏎, `Knee pain after a fall`, ⏎ | Issue referral (external physician) | Olivier's own doctor, outside the clinic, refers him to orthopedics (R1). |
| 7 | 1:40 | `P2` | **7**: `S1`, `HP2`, ⏎, `2026-11-02`, `09:00` | Patient actor, Book appointment, Search availability | Olivier books for himself; he can only book for himself. Booking lists the open slots first. He takes Dr. Tremblay's 9:00 today. |
| 8 | 1:55 | | **7**: `S5`, `HP3`, ⏎, `2026-11-05`, `10:00`, ⏎ | Verify referral, Allocate required resources | Orthopedics requires a referral: R1 is found and linked. The service needs the X-ray room and the Assisting nurse. Both are free on Thursday at 10:00, so both are reserved. |
| | | | **Émilie calls the reception** | | |
| 9 | 2:15 | `ST1` | **7**: ⏎, `P1`, `S3`, `HP1`, ⏎, `2026-11-05`, `10:00` | Verify referral | She asks for the cardiologist. The slot is free, but she has no referral, so the booking is refused. |
| 10 | 2:30 | | **7**: ⏎, `P1`, `S1`, `HP2`, ⏎, `2026-11-02`, `09:00`, ⏎, `Y`, `2026-11-02`, `2026-11-02` | Check availability, Add to waiting list | She then asks for her family doctor today at 9:00. Olivier has it, so the next free slots are proposed. She only wants today, so she goes on the waiting list. |
| 11 | 2:55 | | **11**: `A1`, `Y`, `Y`, `S1` | Cancel, Offer appointment to waitlisted patient | Olivier calls: he will see the orthopedist instead and cancels his 9:00. The freed slot is offered to the first eligible patient on the waiting list. Émilie accepts and is booked (A3). |
| 12 | 3:15 | | **9**: `A3`<br>**12**: ⏎, `P1`, `08:55` | Confirm appointment, Register arrival | The appointment is confirmed, and Émilie arrives at 8:55. |
| 13 | 3:30 | | **19** | Clinical access | Reception tries to start the consultation. It has no clinical access, so this is refused, and the attempt is logged. |
| | | | **Émilie's consultation** | | |
| 14 | 3:35 | `HP2` | **19**: `A3`, `Chest pain when climbing stairs`, `Suspected angina`, `See a cardiologist`, `Review after the cardiology visit`, `N`, `Y`, `2026-11-09`, `09:00`, `Y`, `Bring your list of medications to the cardiology visit.` | Conduct consultation, Request follow-up, Close appointment | Dr. Tremblay, who has clinical access, does it. She records the clinical information and books a follow-up. She closes the appointment with additional notes (iteration 3), and it becomes Completed. |
| 15 | 4:20 | | **21**: `P1`, `Cardiology`, ⏎, `Chest pain on effort`, `Urgent` | Issue referral | She refers Émilie to cardiology (R2, OPEN). |
| | | | **Back at the reception** | | |
| 16 | 4:35 | `ST1` | **7**: ⏎, `P1`, `S3`, `HP1`, ⏎, `2026-11-05`, `10:00`, ⏎ | Allocate required resources (resource taken) | The same booking as in step 9. The referral is now valid and Dr. Bouchard is free, but cardiology needs the ECG machine **and** the Assisting nurse, and the nurse is with Olivier on Thursday at 10:00. The booking is refused and nothing is saved. |
| 17 | 5:00 | | **7**: ⏎, `P1`, `S3`, `HP1`, ⏎, `2026-11-06`, `10:00`, ⏎ | Book, Verify referral, Allocate required resources | Friday at 10:00 works: R2 is linked, and the ECG machine and the nurse are reserved. |
| 18 | 5:20 | | **13**: `1`, `HP2`, ⏎, ⏎ | Export appointments to iCal | This is Dr. Tremblay's calendar from today. In a second terminal, run `grep -A8 BEGIN:VEVENT export/hp2.ics`. The file has the time, service, location and notes, but no patient name, RAMQ number or diagnosis. Olivier's cancelled appointment is left out. The export goes through the Gateway pattern (`ICal4jCalendarGateway`). Log out, then ⏎ to quit. |
| | | | **The next day** | | |
| 19 | 5:50 | `ST2` | Start the program again with the same command. **27**: ⏎, ⏎ | View activity log, Persistence | After the restart, everything is still there (SQLite). Every action is logged with its user, including the denied access. |

These use cases are in the diagram but left out to stay under 7 minutes: Reschedule, Update referral status, Manage user roles, Manage predefined resources, and Change priority, View or Remove on the waiting list. To show one, add it after step 15 for referral status (`22`) or after step 19 for the administrator commands (`26`, `29`, `31`).
