package ats;

import java.util.EnumSet;
import java.time.DayOfWeek;
import ats.domain.ReferralStatus;
import ats.domain.Referral;
import ats.domain.HealthcareProfessional;
import ats.domain.WorkingHours;
import ats.domain.AccessDeniedException;
import ats.domain.Activity;
import ats.domain.Appointment;
import ats.domain.AppointmentStatus;
import ats.domain.Availability;
import ats.domain.BookingException;
import ats.domain.OfferResponse;
import ats.domain.Role;
import ats.domain.WaitlistEntry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Waiting list, consultations and access rights. */
class WorkflowTest extends ClinicTestBase {

    private boolean isLogged(String text) {
        String user = clinic.session.getUser().getUserId();
        login(ADMIN);
        List<Activity> log = clinic.administrationController.viewActivityLog(null, null);
        login(user);
        return log.stream().anyMatch(a -> a.getDescription().contains(text));
    }

    @Test
    void cancelledSlotIsOfferedByPriority() {
        Appointment first = bookFamily(emilie, "09:00");
        bookFamily(olivier, "09:30");
        String claire = clinic.patientController.registerPatient("Claire", "Roy", NOV2, "514-555-0103", null).getPatientId();
        String daniel = clinic.patientController.registerPatient("Daniel", "Kim", NOV2, "514-555-0104", null).getPatientId();
        WaitlistEntry w1 = clinic.waitlistController.addToWaitingList(claire, TREMBLAY, null, null, null);
        WaitlistEntry w2 = clinic.waitlistController.addToWaitingList(daniel, null, "Family Medicine", NOV2, NOV3);
        WaitlistEntry other = clinic.waitlistController.addToWaitingList(daniel, TREMBLAY, null, NOV4, null);
        clinic.waitlistController.changeWaitlistPriority(w2.getEntryId(), 1);
        assertEquals(List.of(1, 2, 3), List.of(w2.getPriority(), w1.getPriority(), other.getPriority()));

        String slot = clinic.appointmentController.cancelAppointment(first.getAppointmentId()).getAvailabilityId();
        assertEquals(w2, clinic.waitlistController.offerAppointment(slot));
        clinic.waitlistController.recordOfferResponse(w2.getEntryId(), slot, OfferResponse.DECLINED);
        assertEquals(w1, clinic.waitlistController.offerAppointment(slot));
        clinic.waitlistController.recordOfferResponse(w1.getEntryId(), slot, OfferResponse.ACCEPTED);
        Appointment booked = clinic.bookingController.bookAppointment(claire, TREMBLAY, "S1", "L1", NOV2, t("09:00"));
        clinic.waitlistController.completeOffer(w1.getEntryId(), booked.getAppointmentId());
        assertEquals(booked, w1.getOfferedAppointment());
        assertEquals(List.of(w2, other), clinic.waitlistController.viewWaitingList(null, null));
        assertEquals(2, other.getPriority());
        assertThrows(BookingException.class, () -> clinic.waitlistController.offerAppointment("AV2"));
    }

    @Test
    void acceptedOfferThatCannotBeBookedKeepsItsPlace() {
        Appointment first = bookFamily(emilie, "09:00");
        bookFamily(olivier, "09:30");
        String claire = clinic.patientController.registerPatient("Claire", "Roy", NOV2, "514-555-0103", null).getPatientId();
        WaitlistEntry w = clinic.waitlistController.addToWaitingList(claire, TREMBLAY, null, null, null);
        String slot = clinic.appointmentController.cancelAppointment(first.getAppointmentId()).getAvailabilityId();
        clinic.waitlistController.recordOfferResponse(w.getEntryId(), slot, OfferResponse.ACCEPTED);
        clinic.waitlistController.returnToWaiting(w.getEntryId());
        assertEquals(w, clinic.waitlistController.offerAppointment(slot));
    }

    @Test
    void waitingListNeedsACriterionAndNoFreeSlot() {
        assertThrows(BookingException.class, () -> clinic.waitlistController.addToWaitingList("P1", null, null, null, null));
        assertThrows(BookingException.class, () -> clinic.waitlistController.addToWaitingList("P1", TREMBLAY, null, null, null));
    }

    @Test
    void consultationFromArrivalToAdditionalNotes() {
        String id = bookFamily(emilie, "09:00").getAppointmentId();
        login(TREMBLAY);
        assertThrows(BookingException.class, () -> clinic.consultationController.startConsultation(id));
        login(STAFF);
        arrive(id);
        login(TREMBLAY);
        clinic.consultationController.startConsultation(id);
        assertThrows(BookingException.class, () -> clinic.consultationController.endConsultation("too early"));
        clinic.consultationController.recordClinicalInfo("cough", "bronchitis", "rest", "two weeks");
        Appointment followUp = clinic.consultationController.requestFollowUp(NOV2, t("09:30"));
        Appointment done = clinic.consultationController.endConsultation("paid in cash, prescription given");
        assertEquals(AppointmentStatus.COMPLETED, done.getStatus());
        assertEquals("paid in cash, prescription given", done.getAdditionalNotes());
        assertEquals(AppointmentStatus.BOOKED, followUp.getStatus());
        assertEquals(1, emilie.getClinicalRecord().getConsultations().size());
        clinic.consultationController.viewClinicalRecord("P1");
        assertTrue(isLogged("VIEW_CLINICAL_RECORD"));
    }

    @Test
    void staffCloseAnAppointmentOnceClinicalInfoIsRecorded() {
        String id = bookFamily(emilie, "09:00").getAppointmentId();
        assertThrows(BookingException.class, () -> clinic.appointmentController.closeAppointment(id, ""));
        arrive(id);
        assertThrows(BookingException.class, () -> clinic.appointmentController.closeAppointment(id, ""));
        login(BOUCHARD); // not the professional of this appointment
        assertThrows(AccessDeniedException.class, () -> clinic.appointmentController.closeAppointment(id, ""));
        login(TREMBLAY);
        clinic.consultationController.startConsultation(id);
        clinic.consultationController.recordClinicalInfo("cough", "bronchitis", "rest", "");
        restartAt(NOV2);
        login(STAFF);
        assertEquals(AppointmentStatus.COMPLETED,
                clinic.appointmentController.closeAppointment(id, "paid").getStatus());
        assertTrue(isLogged("CLOSE_APPOINTMENT " + id + " P1"));
        restartAt(NOV2);
        assertEquals(1, emilie.getClinicalRecord().getConsultations().size());
        assertEquals("paid", emilie.getAppointments().get(0).getAdditionalNotes());
    }

    @Test
    void activityKeepsItsActionAndIdsApart() {
        String id = bookFamily(emilie, "09:00").getAppointmentId();
        clinic.appointmentController.confirmAppointment(id);
        restartAt(NOV2);
        login(ADMIN);
        List<Activity> log = clinic.administrationController.viewActivityLog(null, null);
        Activity confirm = log.stream().filter(a -> a.getAction().equals("CONFIRM_APPOINTMENT")).findFirst().orElseThrow();
        assertEquals(List.of(id, "P1"), List.of(confirm.getSubjectId(), confirm.getRelatedId()));
        Activity imported = log.stream().filter(a -> a.getAction().startsWith("IMPORT_AVAILABILITIES")).findFirst().orElseThrow();
        assertEquals(null, imported.getSubjectId());
        assertTrue(imported.getDescription().endsWith("slots)"));
    }

    @Test
    void deniedAccessIsRefusedAndLogged() {
        String id = bookFamily(emilie, "09:00").getAppointmentId();
        arrive(id);
        assertThrows(AccessDeniedException.class, () -> clinic.consultationController.startConsultation(id));
        assertTrue(isLogged("ACCESS_DENIED CLINICAL_ACCESS"));
        login(BOUCHARD); // clinical access, but not the professional of this appointment
        assertThrows(AccessDeniedException.class, () -> clinic.consultationController.startConsultation(id));
        assertThrows(AccessDeniedException.class, () -> clinic.appointmentController.cancelAppointment(id));
        assertThrows(AccessDeniedException.class, () -> clinic.exportController.exportAppointments(ats.domain.ExportFilter.PATIENT, "P1", null, "x.ics"));
        login(ADMIN);
        assertThrows(AccessDeniedException.class, () -> clinic.patientController.searchPatient("Lavoie"));
    }

    @Test
    void administratorManagesProfessionalsAndRoles() {
        Availability upcoming = bookFamily(emilie, "09:00").getSlot();
        login(ADMIN);
        String hp = clinic.administrationController.addProfessional("Lina", "Chan", "Dr.", "", List.of("Cardiology"), List.of("L2"), null).getProfessionalId();
        assertThrows(BookingException.class, () -> clinic.administrationController.updateProfessional(TREMBLAY, "Amélie", "Tremblay", "Dr.", "",
                List.of("Family Medicine"), List.of("L2"), null));
        assertFalse(upcoming.isFree());
        clinic.administrationController.assignRole(hp, Role.ADMINISTRATIVE_STAFF);
        assertThrows(BookingException.class, () -> clinic.administrationController.assignRole(ADMIN, Role.ADMINISTRATIVE_STAFF));
        assertThrows(BookingException.class, () -> clinic.administrationController.addProfessional("X", "Y", "", "", List.of("Magic"), List.of("L1"), null));
        assertThrows(BookingException.class, () -> clinic.administrationController.assignRole(hp, Role.EXTERNAL_PHYSICIAN));
    }

    @Test
    void workingHoursBecomeAvailabilitiesAndCannotStrandAnAppointment() {
        bookFamily(emilie, "09:00");
        login(ADMIN);
        WorkingHours morning = new WorkingHours("L1", NOV4, NOV4, EnumSet.of(DayOfWeek.WEDNESDAY), t("09:00"), t("10:00"), 30);
        HealthcareProfessional hp = clinic.administrationController.addProfessional("Lina", "Chan", "Dr.", "",
                List.of("Cardiology"), List.of("L1"), morning);
        assertEquals(2, hp.getAvailabilities().size());
        WorkingHours later = new WorkingHours("L1", NOV2, NOV2, EnumSet.of(DayOfWeek.MONDAY), t("13:00"), t("14:00"), 60);
        BookingException e = assertThrows(BookingException.class, () -> clinic.administrationController.updateProfessional(
                TREMBLAY, "Amélie", "Tremblay", "Dr.", "", List.of("Family Medicine"), List.of("L1"), later));
        assertTrue(e.getMessage().contains("does not fit"));
        assertEquals(2, clinic.professionals.findById(TREMBLAY).getAvailabilities().size());
    }

    @Test
    void aSlotWithACancelledAppointmentStaysOutOfTheNewWorkingHours() {
        String id = bookFamily(emilie, "09:00").getAppointmentId();
        clinic.appointmentController.cancelAppointment(id);
        login(ADMIN);
        WorkingHours later = new WorkingHours("L1", NOV2, NOV2, EnumSet.of(DayOfWeek.MONDAY), t("13:00"), t("14:00"), 60);
        clinic.administrationController.updateProfessional(TREMBLAY, "Amélie", "Tremblay", "Dr.", "",
                List.of("Family Medicine"), List.of("L1"), later);
        assertFalse(clinic.professionals.findAvailability("AV1").isFree());
        restartAt(NOV2);
        assertFalse(clinic.professionals.findAvailability("AV1").isFree());
        assertEquals(1, clinic.professionals.findById(TREMBLAY).getAvailabilities().stream()
                .filter(Availability::isFree).count());
        // the old hours can be given back
        login(STAFF);
        assertEquals(2, mondaySlots(TREMBLAY, "09:00", "10:00", 30).size());
    }

    @Test
    void externalPhysicianIssuesAndUpdatesOnlyTheirOwnReferrals() {
        Referral first = referToCardiology(emilie);
        Referral second = referToCardiology(olivier);
        assertEquals("Cardiology", first.getReferralType());
        assertThrows(AccessDeniedException.class, () -> clinic.referralController.startReferral("P1")); // staff
        restartAt(NOV2);
        login(first.getReferringProfessional().getReferrerId());
        clinic.referralController.updateReferralStatus(first.getReferralId(), ReferralStatus.CLOSED);
        assertThrows(AccessDeniedException.class,
                () -> clinic.referralController.updateReferralStatus(second.getReferralId(), ReferralStatus.CLOSED));
        assertThrows(AccessDeniedException.class, () -> clinic.patientController.searchPatient("Lavoie"));
    }

    @Test
    void arrivalIsRegisteredForTheEarliestAppointmentStillAwaited() {
        String later = bookFamily(emilie, "09:30").getAppointmentId();
        String earlier = bookFamily(emilie, "09:00").getAppointmentId();
        assertThrows(BookingException.class, () -> clinic.appointmentController.registerArrival(t("08:50")));
        clinic.appointmentController.findAppointment("P1", NOV2);
        assertThrows(BookingException.class, () -> clinic.appointmentController.registerArrival(t("08:50"))); // only Booked
        clinic.appointmentController.confirmAppointment(earlier);
        clinic.appointmentController.confirmAppointment(later);
        clinic.appointmentController.findAppointment("P1", NOV2);
        assertEquals(earlier, clinic.appointmentController.registerArrival(t("08:50")).getAppointmentId());
        clinic.appointmentController.findAppointment("P1", NOV2);
        assertEquals(later, clinic.appointmentController.registerArrival(t("09:20")).getAppointmentId());
        assertEquals(t("09:20"), clinic.patients.findAppointment(later).getArrivalTime());
    }

    @Test
    void csvHasExactlyTheSevenColumns() throws java.io.IOException {
        java.nio.file.Path out = dir.resolve("out.csv");
        clinic.availabilityController.exportAvailabilities(out.toString());
        String header = "First Name,Last Name,Title,Specialty,Date,Start,End";
        assertEquals(header, java.nio.file.Files.readAllLines(out).get(0));
        java.nio.file.Files.writeString(out, header + ",Location\n");
        assertThrows(BookingException.class, () -> clinic.availabilityController.importAvailabilities(out.toString()));
    }

    @Test
    void skippedSlotsAreReportedWithDateAndTime() {
        mondaySlots(TREMBLAY, "09:00", "10:30", 30);
        assertEquals(List.of("2026-11-02 09:00-09:30", "2026-11-02 09:30-10:00"),
                clinic.availabilityController.getLastSkipped());
    }
}
