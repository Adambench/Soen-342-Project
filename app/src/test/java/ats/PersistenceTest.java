package ats;

import ats.domain.BookingException;
import ats.domain.Appointment;
import ats.domain.AppointmentStatus;
import ats.domain.Availability;
import ats.domain.Consultation;
import ats.domain.HealthcareProfessional;
import ats.domain.OfferResponse;
import ats.domain.Referral;
import ats.domain.ReferralStatus;
import ats.domain.ResourceType;
import ats.domain.Role;
import ats.domain.WaitlistEntry;
import ats.persistence.PersistenceException;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Everything is found again after a restart. */
class PersistenceTest extends ClinicTestBase {

    @Test
    void referenceDataIsAddedOnce() {
        int services = clinic.services.getAll().size();
        restartAt(NOV2);
        assertEquals(services, clinic.services.getAll().size());
        assertEquals(5, clinic.professionals.getAll().size());
        assertEquals(8, clinic.professionals.getAll().stream().mapToInt(hp -> hp.getAvailabilities().size()).sum());
        assertEquals(2, clinic.services.findById("S3").getRequiredResources().size());
        assertEquals("LAVE90550112", emilie.getInsuranceNumber());
        assertEquals("RAMQ", emilie.getInsuranceType());
        assertNull(olivier.getInsuranceNumber());
    }

    @Test
    void bookedAppointmentStillOccupiesItsSlotAndResources() {
        Referral r = referToCardiology(emilie);
        Appointment before = bookCardiology(emilie, NOV2, "10:00");
        restartAt(NOV2);
        Appointment a = clinic.patients.findAppointment(before.getAppointmentId());
        assertEquals(before.toString(), a.toString());
        assertEquals(r.getReferralId(), a.getReferral().getReferralId());
        assertEquals("Dr. Jeanne Roy", a.getReferral().getReferringProfessional().getFullName());
        assertEquals("chest pain", a.getReferral().getClinicalReason());
        assertSame(a, clinic.professionals.findAvailability("AV3").getAppointment()); // Identity Map: one object per row
        assertSame(emilie, a.getPatient());
        assertFalse(clinic.resources.findById("RES1").isFree(NOV2, t("10:30"), t("10:45"), null));
        assertFalse(clinic.bookingController.checkAvailability("P2", BOUCHARD, "S3", "L1", NOV2, t("10:00")));
    }

    @Test
    void rescheduledAndCancelledAppointments() {
        String moved = bookFamily(emilie, "09:00").getAppointmentId();
        clinic.appointmentController.rescheduleAppointment(moved, NOV2, t("09:30"));
        String cancelled = bookFamily(olivier, "09:00").getAppointmentId();
        clinic.appointmentController.cancelAppointment(cancelled);
        restartAt(NOV2);
        assertEquals(t("09:30"), clinic.patients.findAppointment(moved).getStartTime());
        assertEquals(AppointmentStatus.CANCELLED, clinic.patients.findAppointment(cancelled).getStatus());
        assertTrue(clinic.professionals.findAvailability("AV1").isFree());
        assertFalse(clinic.professionals.findAvailability("AV2").isFree());
        assertNotNull(bookFamily(olivier, "09:00")); // the freed slot can be booked again
    }

    @Test
    void openConsultationCanBeContinuedAndEndedOneIsInTheRecord() {
        String id = bookFamily(emilie, "09:00").getAppointmentId();
        arrive(id);
        login(TREMBLAY);
        clinic.consultationController.startConsultation(id);
        clinic.consultationController.recordClinicalInfo("cough", "", "", "");
        restartAt(NOV2);
        Consultation c = clinic.consultationController.startConsultation(id);
        assertEquals("cough", c.getObservations());
        clinic.consultationController.requestFollowUp(NOV2, t("09:30"));
        clinic.consultationController.endConsultation("additional notes");
        restartAt(NOV3);
        Appointment a = clinic.patients.findAppointment(id);
        assertEquals(AppointmentStatus.COMPLETED, a.getStatus());
        assertEquals(t("08:00"), a.getArrivalTime());
        assertEquals("additional notes", a.getAdditionalNotes());
        Consultation saved = emilie.getClinicalRecord().getConsultations().get(0);
        assertSame(a, saved.getAppointment());
        assertEquals(t("09:30"), saved.getFollowUp().getStartTime());
    }

    @Test
    void waitingListKeepsPrioritiesAndDeclinedSlots() {
        String first = bookFamily(emilie, "09:00").getAppointmentId();
        bookFamily(emilie, "09:30");
        WaitlistEntry w = clinic.waitlistController.addToWaitingList("P2", TREMBLAY, "Family Medicine", NOV2, NOV4);
        WaitlistEntry w2 = clinic.waitlistController.addToWaitingList("P1", TREMBLAY, null, NOV4, null);
        clinic.waitlistController.changeWaitlistPriority(w2.getEntryId(), 1);
        String slot = clinic.appointmentController.cancelAppointment(first).getAvailabilityId();
        clinic.waitlistController.recordOfferResponse(w.getEntryId(), slot, OfferResponse.DECLINED);
        String expected = clinic.waitlistController.viewWaitingList(null, null).toString();
        restartAt(NOV2);
        assertEquals(expected, clinic.waitlistController.viewWaitingList(null, null).toString());
        assertThrows(BookingException.class, () -> clinic.waitlistController.offerAppointment(slot));
        clinic.waitlistController.removeFromWaitingList(w2.getEntryId());
        restartAt(NOV2);
        assertEquals(1, clinic.waitlistController.viewWaitingList(null, null).get(0).getPriority());
    }

    @Test
    void professionalRolesAndDroppedLocations() {
        login(ADMIN);
        String info = "licence 123";
        clinic.administrationController.updateProfessional(BOUCHARD, "Marc", "Bouchard", "Dr.", info, List.of("Cardiology", "Primary Care"), List.of("L2"), null);
        clinic.administrationController.assignRole(GAGNON, Role.ADMINISTRATIVE_STAFF);
        restartAt(NOV2);
        HealthcareProfessional hp = clinic.professionals.findById(BOUCHARD);
        assertEquals(info, hp.getProfessionalInfo());
        assertEquals("Cardiology, Primary Care", hp.getSpecialtyNames());
        assertFalse(hp.practisesAt(clinic.locations.findById("L1")));
        assertTrue(hp.getAvailabilities().isEmpty()); // free slots at the dropped location are gone
        assertEquals(Role.ADMINISTRATIVE_STAFF, clinic.users.findById(GAGNON).getRole());
    }

    @Test
    void resourceIsRemovedOnlyWithoutUpcomingReservations() {
        login(ADMIN);
        String room = clinic.administrationController.addResource("Room 7", ResourceType.ROOM).getResourceId();
        clinic.administrationController.setRequiredResources("S1", List.of(room));
        login(STAFF);
        String id = bookFamily(emilie, "09:00").getAppointmentId();
        login(ADMIN);
        assertThrows(RuntimeException.class, () -> clinic.administrationController.removeResource(room));
        restartAt(NOV3);
        clinic.administrationController.removeResource(room);
        assertTrue(clinic.patients.findAppointment(id).getReservedResources().isEmpty());
        login(STAFF);
        clinic.appointmentController.cancelAppointment(id); // saving the appointment again must not bring it back
        restartAt(NOV3);
        assertNull(clinic.resources.findById(room));
        assertTrue(clinic.services.findById("S1").getRequiredResources().isEmpty());
        assertTrue(clinic.patients.findAppointment(id).getReservedResources().isEmpty());
    }

    @Test
    void referralStatusActivityLogAndIds() {
        Referral r = referToCardiology(emilie);
        login(BOUCHARD);
        clinic.referralController.updateReferralStatus(r.getReferralId(), ReferralStatus.CLOSED);
        login(ADMIN);
        int activities = clinic.administrationController.viewActivityLog(null, null).size();
        restartAt(NOV2);
        assertEquals(ReferralStatus.CLOSED, clinic.patients.findReferral(r.getReferralId()).getStatus());
        assertEquals(activities, clinic.administrationController.viewActivityLog(null, null).size());
        login(STAFF);
        assertEquals("P3", clinic.patientController.registerPatient("New", "Patient", NOV2, "1", null).getPatientId());
        Availability av = mondaySlots(TREMBLAY, "15:00", "15:30", 30).get(0);
        assertEquals("AV9", av.getAvailabilityId());
    }

    @Test
    void failedSaveIsRolledBackAndStopsFurtherSaves() throws SQLException {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("test.db")); Statement st = c.createStatement()) {
            st.execute("DROP TABLE appointment_resource"); // makes the second statement of the next booking fail
            st.execute("DROP TABLE activity");
        }
        assertThrows(PersistenceException.class, () -> bookFamily(emilie, "09:00"));
        assertThrows(PersistenceException.class, () -> clinic.patientController.registerPatient("A", "B", NOV2, "1", null));
        restartAt(NOV2);
        assertTrue(emilie.getAppointments().isEmpty());
        assertEquals(2, clinic.patients.getAll().size());
    }

    @Test
    void databaseRefusesAReferralWithoutReferringProfessional() throws SQLException {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("test.db")); Statement st = c.createStatement()) {
            assertThrows(SQLException.class, () -> st.execute(
                    "INSERT INTO referral VALUES ('R9', 'P1', NULL, 'Cardiology', NULL, 'Cardiology', 'x', 'x', 'OPEN')"));
            assertThrows(SQLException.class, () -> st.execute(
                    "INSERT INTO referral VALUES ('R9', 'P1', 'HP1', NULL, NULL, 'x', 'x', 'x', 'OPEN')"));
        }
    }
}
