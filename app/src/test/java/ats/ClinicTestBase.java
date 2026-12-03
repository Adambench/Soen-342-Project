package ats;

import ats.domain.Appointment;
import ats.domain.AppointmentStatus;
import ats.domain.Availability;
import ats.domain.Patient;
import ats.domain.Referral;
import ats.domain.WeeklyPattern;
import ats.persistence.Database;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.EnumSet;
import java.util.List;

/** A clinic on a temporary database, on Monday 2026-11-02, with the handout's availabilities imported (AV1 to AV8). */
abstract class ClinicTestBase {
    static final ZoneId ZONE = ZoneId.of("America/Toronto");
    static final LocalDate NOV2 = LocalDate.of(2026, 11, 2);
    static final LocalDate NOV3 = LocalDate.of(2026, 11, 3);
    static final LocalDate NOV4 = LocalDate.of(2026, 11, 4);
    static final String STAFF = "ST1";
    static final String ADMIN = "ST2";
    static final String TREMBLAY = "HP1"; // Family Medicine, AV1 AV2
    static final String BOUCHARD = "HP2"; // Cardiology, AV3 AV8
    static final String GAGNON = "HP3";   // Primary Care, AV4

    @TempDir
    Path dir;
    Database db;
    Clinic clinic;
    Patient emilie;
    Patient olivier;

    @BeforeEach
    void open() {
        openAt(NOV2);
        login(STAFF);
        clinic.availabilityController.importAvailabilities("data/availabilities.csv");
        emilie = clinic.patientController.registerPatient("Émilie", "Lavoie", LocalDate.of(1990, 5, 1), "514-555-0101",
                "LAVE90550112");
        olivier = clinic.patientController.registerPatient("Olivier", "Côté", LocalDate.of(1985, 3, 2), "514-555-0102", null);
    }

    @AfterEach
    void close() {
        db.close();
    }

    void openAt(LocalDate today) {
        db = new Database(dir.resolve("test.db").toString());
        clinic = new Clinic(db, Clock.fixed(ZonedDateTime.of(today, LocalTime.of(8, 0), ZONE).toInstant(), ZONE));
    }

    /** As if the program was closed and started again: everything is read from the database. */
    void restartAt(LocalDate today) {
        String user = clinic.session.getUser().getUserId();
        db.close();
        openAt(today);
        login(user);
        emilie = clinic.patients.findById("P1");
        olivier = clinic.patients.findById("P2");
    }

    void login(String userId) {
        clinic.session.login(userId);
    }

    static LocalTime t(String time) {
        return LocalTime.parse(time);
    }

    /** Register patient arrival, as in its SSD: confirms the appointment first if needed. */
    void arrive(String appointmentId) {
        Appointment a = clinic.patients.findAppointment(appointmentId);
        if (a.getStatus() == AppointmentStatus.BOOKED) {
            clinic.appointmentController.confirmAppointment(appointmentId);
        }
        clinic.appointmentController.findAppointment(a.getPatient().getPatientId(), a.getDate());
        clinic.appointmentController.registerArrival(t("08:00"));
    }

    Appointment bookFamily(Patient p, String time) {
        return clinic.bookingController.bookAppointment(p.getPatientId(), TREMBLAY, "S1", "L1", NOV2, t(time));
    }

    Appointment bookCardiology(Patient p, LocalDate date, String time) {
        clinic.bookingController.checkAvailability(p.getPatientId(), BOUCHARD, "S3", "L1", date, t(time));
        Referral r = clinic.bookingController.verifyReferralRequirement(p.getPatientId(), "S3", BOUCHARD).get(0);
        clinic.bookingController.selectReferral(r.getReferralId());
        return clinic.bookingController.bookAppointment(p.getPatientId(), BOUCHARD, "S3", "L1", date, t(time));
    }

    Referral referToCardiology(Patient p) {
        String before = clinic.session.getUser().getUserId();
        login(ADMIN);
        String physician = clinic.administrationController.addExternalPhysician("Dr. Jeanne Roy").getReferrerId();
        login(physician);
        clinic.referralController.startReferral(p.getPatientId());
        Referral r = clinic.referralController.enterReferralDetails("Cardiology", "chest pain", "Urgent");
        login(before);
        return r;
    }

    List<Availability> mondaySlots(String professionalId, String from, String to, int minutes) {
        return clinic.availabilityController.makeAvailability(professionalId, "L1", NOV2, NOV2,
                new WeeklyPattern(EnumSet.of(DayOfWeek.MONDAY)), t(from), t(to), minutes);
    }
}
