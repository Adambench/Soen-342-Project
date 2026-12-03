package ats;

import ats.domain.Appointment;
import ats.domain.AppointmentStatus;
import ats.domain.Availability;
import ats.domain.BookingException;
import ats.domain.HealthcareProfessional;
import ats.domain.Referral;
import ats.domain.ReferralStatus;
import ats.domain.ResourceType;
import ats.domain.SlotUnavailableException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The six OCL rules of Iteration III and the other booking constraints. */
class ConstraintsTest extends ClinicTestBase {

    @Test
    void ocl1_startIsBeforeEnd() {
        HealthcareProfessional hp = clinic.professionals.findById(TREMBLAY);
        assertThrows(BookingException.class, () -> hp.addAvailability(NOV4, t("10:00"), t("10:00"), clinic.locations.getDefault()));
        assertThrows(BookingException.class, () -> hp.addAvailability(NOV4, t("10:00"), t("09:00"), clinic.locations.getDefault()));
        Appointment a = bookFamily(emilie, "09:00");
        assertTrue(a.getStartTime().isBefore(a.getEndTime()));
    }

    @Test
    void ocl2_referralHasAReferringProfessional() {
        assertThrows(BookingException.class, () -> new Referral("R9", emilie, null,
                clinic.specialties.findByName("Cardiology"), null, "reason", "Routine"));
    }

    @Test
    void ocl3_referralHasARequestedSpecialtyOrProfessional() {
        HealthcareProfessional hp = clinic.professionals.findById(BOUCHARD);
        assertThrows(BookingException.class, () -> new Referral("R9", emilie, hp, null, null, "reason", "Routine"));
        new Referral("R9", emilie, hp, null, hp, "reason", "Routine");
        new Referral("R9", emilie, hp, clinic.specialties.findByName("Cardiology"), null, "reason", "Routine");
    }

    @Test
    void ocl4_appointmentIsWithinTheAvailability() {
        assertFalse(clinic.bookingController.checkAvailability("P1", TREMBLAY, "S1", "L1", NOV2, t("12:00")));
        Appointment a = bookFamily(emilie, "09:00");
        assertEquals(a.getSlot().getStartTime(), a.getStartTime());
        assertEquals(a.getSlot().getEndTime(), a.getEndTime());
        assertSame(a.getSlot().getProfessional(), a.getProfessional());
    }

    @Test
    void ocl5_professionalIsNotDoubleBooked_butAdjacentSlotsAreFine() {
        bookFamily(emilie, "09:00");
        assertFalse(clinic.bookingController.checkAvailability("P2", TREMBLAY, "S1", "L1", NOV2, t("09:00")));
        assertEquals(List.of("AV2"), clinic.bookingController.getProposedSlots().stream().map(Availability::getAvailabilityId).toList());
        assertThrows(BookingException.class, () -> bookFamily(olivier, "09:15"));
        assertEquals(AppointmentStatus.BOOKED, bookFamily(olivier, "09:30").getStatus());
        // a slot that overlaps 09:00-09:30 cannot even be created
        assertEquals(0, mondaySlots(TREMBLAY, "09:15", "09:45", 30).size());
    }

    @Test
    void ocl6_resourceIsNotDoubleBooked_butAdjacentReservationsAreFine() {
        login(ADMIN);
        String room = clinic.administrationController.addResource("Room 7", ResourceType.ROOM).getResourceId();
        clinic.administrationController.setRequiredResources("S1", List.of(room));
        clinic.administrationController.setRequiredResources("S2", List.of(room));
        login(STAFF);
        mondaySlots(TREMBLAY, "11:00", "12:00", 30);
        bookFamily(emilie, "11:00"); // takes the room 11:00-11:30
        BookingException e = assertThrows(BookingException.class, () -> clinic.bookingController.bookAppointment("P2", GAGNON, "S2", "L1", NOV2, t("11:00")));
        assertTrue(e.getMessage().contains("Room 7"));
        assertTrue(olivier.getAppointments().isEmpty());
        assertTrue(clinic.professionals.findAvailability("AV4").isFree());
        assertEquals(1, bookFamily(olivier, "11:30").getReservedResources().size());
    }

    @Test
    void cancellingFreesTheSlotAndTheResources() {
        referToCardiology(emilie);
        Appointment a = bookCardiology(emilie, NOV2, "10:00");
        assertEquals(2, a.getReservedResources().size());
        Availability freed = clinic.appointmentController.cancelAppointment(a.getAppointmentId());
        assertTrue(freed.isFree());
        assertSame(freed, a.getSlot()); // the data model keeps the reference
        assertTrue(clinic.resources.getAll().stream().allMatch(r -> r.getReservations().isEmpty()));
    }

    @Test
    void patientCannotBeInTwoPlaces() {
        mondaySlots(GAGNON, "09:00", "09:30", 30);
        bookFamily(emilie, "09:00");
        assertThrows(BookingException.class, () -> clinic.bookingController.checkAvailability("P1", GAGNON, "S2", "L1", NOV2, t("09:00")));
    }

    @Test
    void serviceThatRequiresAReferralNeedsAnOpenMatchingOne() {
        assertThrows(BookingException.class, () -> bookCardiology(emilie, NOV2, "10:00"));
        assertThrows(BookingException.class, () -> clinic.bookingController.bookAppointment("P1", BOUCHARD, "S3", "L1", NOV2, t("10:00")));
        Referral r = referToCardiology(emilie);
        login(BOUCHARD);
        clinic.referralController.updateReferralStatus(r.getReferralId(), ReferralStatus.CLOSED);
        login(STAFF);
        assertThrows(BookingException.class, () -> bookCardiology(emilie, NOV2, "10:00"));
        login(BOUCHARD);
        clinic.referralController.updateReferralStatus(r.getReferralId(), ReferralStatus.OPEN);
        login(STAFF);
        assertSame(r, bookCardiology(emilie, NOV2, "10:00").getReferral());
    }

    @Test
    void reschedulingMovesTheSlotAndGoesBackToBooked() {
        Appointment a = bookFamily(emilie, "09:00");
        clinic.appointmentController.confirmAppointment(a.getAppointmentId());
        bookFamily(olivier, "09:30");
        assertThrows(SlotUnavailableException.class,
                () -> clinic.appointmentController.rescheduleAppointment(a.getAppointmentId(), NOV2, t("09:30")));
        assertEquals(t("09:00"), a.getStartTime());
        mondaySlots(TREMBLAY, "14:00", "14:30", 30);
        Availability freed = clinic.appointmentController.rescheduleAppointment(a.getAppointmentId(), NOV2, t("14:00"));
        assertEquals("AV1", freed.getAvailabilityId());
        assertTrue(freed.isFree());
        assertEquals(AppointmentStatus.BOOKED, a.getStatus());
        assertEquals(t("14:00"), a.getStartTime());
    }

    @Test
    void statusTransitionsAreChecked() {
        String id = bookFamily(emilie, "09:00").getAppointmentId();
        clinic.appointmentController.confirmAppointment(id);
        assertThrows(BookingException.class, () -> clinic.appointmentController.confirmAppointment(id));
        arrive(id);
        assertThrows(BookingException.class, () -> clinic.appointmentController.cancelAppointment(id));
        assertThrows(BookingException.class, () -> clinic.appointmentController.rescheduleAppointment(id, NOV2, t("09:30")));
    }

    @Test
    void arrivalOnlyOnTheDayOfTheAppointment() {
        referToCardiology(emilie);
        String id = bookCardiology(emilie, NOV4, "14:00").getAppointmentId();
        assertThrows(BookingException.class, () -> arrive(id));
    }

    @Test
    void insuranceNumberIsUnique() {
        assertThrows(BookingException.class, () -> clinic.patientController.registerPatient("A", "B", NOV2, "1", "lave90550112"));
    }
}
