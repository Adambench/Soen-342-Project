package ats;

import ats.domain.AccessDeniedException;
import ats.domain.Appointment;
import ats.domain.AppointmentStatus;
import ats.domain.BookingException;
import ats.domain.Consultation;
import ats.domain.Invoice;
import ats.domain.InvoiceStatus;
import ats.domain.Prescription;
import ats.domain.Role;
import ats.domain.WaitlistEntry;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

/** Billing and prescription SSDs, the Patient actor, and the domain model's Manages and Is-offered. */
class DiagramsTest extends ClinicTestBase {

    /** A completed appointment with Dr. Tremblay for a service that RAMQ does not cover. */
    private Appointment completedUninsured() {
        login(ADMIN);
        String service = clinic.administrationController.addMedicalService("Sick note", "Family Medicine", false, false)
                .getServiceId();
        login(STAFF);
        Appointment a = clinic.bookingController.bookAppointment(emilie.getPatientId(), TREMBLAY, service, "L1", NOV2,
                t("09:00"));
        arrive(a.getAppointmentId());
        login(TREMBLAY);
        clinic.consultationController.startConsultation(a.getAppointmentId());
        clinic.consultationController.recordClinicalInfo("cough", "cold", "rest", "");
        clinic.consultationController.endConsultation("");
        login(STAFF);
        return a;
    }

    private static BigDecimal money(String amount) {
        return new BigDecimal(amount);
    }

    private static void fails(String message, org.junit.jupiter.api.function.Executable action) {
        assertEquals(message, assertThrows(BookingException.class, action).getMessage());
    }

    @Test
    void referralNeedsASpecialtyThatTheClinicOffers() {
        login(ADMIN);
        clinic.administrationController.addMedicalService("Brain exam", "Neurology", false, false);
        login(TREMBLAY);
        clinic.referralController.startReferral(emilie.getPatientId());
        fails("specialty not available",
                () -> clinic.referralController.enterReferralDetails("Neurology", "headaches", "Routine"));
        fails("specialty not available",
                () -> clinic.referralController.enterReferralDetails("Astrology", "headaches", "Routine"));
        assertTrue(emilie.getReferrals().isEmpty());
        clinic.referralController.enterReferralDetails("cardiology", "headaches", "Routine");
        assertEquals(1, emilie.getReferrals().size());
    }

    @Test
    void invoiceAndPaymentsFollowTheirSsds() {
        String insured = bookFamily(olivier, "09:30").getAppointmentId();
        String id = completedUninsured().getAppointmentId();
        fails("appointment not found", () -> clinic.billingController.startInvoice("A99"));
        fails("covered by insurance", () -> clinic.billingController.startInvoice(insured));
        clinic.billingController.startInvoice(id);
        fails("no fee recorded", () -> clinic.billingController.generateInvoice());
        fails("invalid amount", () -> clinic.billingController.recordFee("Note", money("0")));
        fails("invalid amount", () -> clinic.billingController.recordFee("Note", money("1.005")));
        assertEquals(money("25.00"), clinic.billingController.recordFee("Note", money("25")));
        assertEquals(money("35.50"), clinic.billingController.recordFee("Copy", money("10.50")));
        String number = clinic.billingController.generateInvoice().getInvoiceNumber();
        assertTrue(assertThrows(BookingException.class, () -> clinic.billingController.startInvoice(id))
                .getMessage().startsWith("invoice already exists"));

        fails("invoice not found", () -> clinic.billingController.selectInvoice("INV99"));
        clinic.billingController.selectInvoice(number);
        fails("invalid amount", () -> clinic.billingController.registerPayment(money("40"), "cash"));
        assertEquals(InvoiceStatus.PARTIALLY_PAID,
                clinic.billingController.registerPayment(money("5.50"), "cash").getStatus());

        restartAt(NOV2);
        Invoice read = clinic.billingController.selectInvoice(number);
        assertEquals(money("30.00"), read.getBalance());
        assertEquals(2, read.getFees().size());
        assertSame(read, clinic.patients.findAppointment(id).getInvoice());
        assertEquals(InvoiceStatus.PAID, clinic.billingController.registerPayment(money("30"), "card").getStatus());
        fails("already paid", () -> clinic.billingController.selectInvoice(number));
        login(TREMBLAY);
        assertThrows(AccessDeniedException.class, () -> clinic.billingController.startInvoice(id));
    }

    @Test
    void prescriptionFollowsItsSsd() {
        String id = bookFamily(emilie, "09:00").getAppointmentId();
        arrive(id);
        assertThrows(AccessDeniedException.class, () -> clinic.prescriptionController.startPrescription("C1")); // staff
        login(TREMBLAY);
        fails("consultation not active", () -> clinic.prescriptionController.startPrescription("C99"));
        Consultation c = clinic.consultationController.startConsultation(id);
        login(BOUCHARD);
        assertThrows(AccessDeniedException.class,
                () -> clinic.prescriptionController.startPrescription(c.getConsultationId()));
        login(TREMBLAY);
        clinic.prescriptionController.startPrescription(c.getConsultationId());
        fails("empty prescription", () -> clinic.prescriptionController.finalizePrescription());
        fails("invalid medication", () -> clinic.prescriptionController.addMedication("MED99", "1", "daily", "7 days"));
        fails("invalid medication", () -> clinic.prescriptionController.addMedication("MED1", "", "daily", "7 days"));
        clinic.prescriptionController.addMedication("MED1", "500 mg", "twice a day", "7 days");
        Prescription p = clinic.prescriptionController.finalizePrescription();
        assertEquals(NOV2, p.getDate());
        clinic.consultationController.recordClinicalInfo("cough", "cold", "rest", "");
        clinic.consultationController.endConsultation("");
        fails("consultation not active",
                () -> clinic.prescriptionController.startPrescription(c.getConsultationId()));

        restartAt(NOV2);
        Consultation read = clinic.consultationController.viewClinicalRecord("P1").getClinicalRecord()
                .getConsultations().get(0);
        assertEquals(p.getPrescriptionId(), read.getPrescriptions().get(0).getPrescriptionId());
        assertEquals("500 mg", read.getPrescriptions().get(0).getMedications().get(0).dosage());
    }

    @Test
    void patientBooksReschedulesAndCancelsOnlyTheirOwnAppointments() {
        String others = bookFamily(olivier, "09:30").getAppointmentId();
        login("P1");
        assertEquals(Role.PATIENT, clinic.session.getUser().getRole());
        assertThrows(AccessDeniedException.class, () -> bookFamily(olivier, "09:00"));
        assertThrows(AccessDeniedException.class, () -> clinic.appointmentController.cancelAppointment(others));
        assertThrows(AccessDeniedException.class,
                () -> clinic.appointmentController.rescheduleAppointment(others, NOV2, t("09:00")));
        assertThrows(AccessDeniedException.class,
                () -> clinic.bookingController.verifyReferralRequirement("P2", "S3", BOUCHARD));
        String own = bookFamily(emilie, "09:00").getAppointmentId();
        assertEquals(1, clinic.appointmentController.ownUpcomingAppointments().size());
        assertThrows(AccessDeniedException.class, () -> clinic.appointmentController.confirmAppointment(own));
        assertThrows(AccessDeniedException.class, () -> clinic.patientController.searchPatient("Côté"));
        clinic.appointmentController.cancelAppointment(own);
        assertEquals(AppointmentStatus.CANCELLED, clinic.patients.findAppointment(own).getStatus());
        assertNull(clinic.patients.findAppointment(own).getManager());
        login(ADMIN);
        assertThrows(BookingException.class,
                () -> clinic.administrationController.assignRole("P1", Role.ADMINISTRATIVE_STAFF));
        assertThrows(BookingException.class, () -> clinic.administrationController.addStaff("X", Role.PATIENT));
    }

    @Test
    void patientAsksToBeWaitlistedForThemself() {
        bookFamily(olivier, "09:00");
        bookFamily(olivier, "09:30");
        login("P1");
        assertThrows(AccessDeniedException.class, () -> clinic.waitlistController
                .requestWaitlistPlacement("P2", TREMBLAY, null, NOV2, NOV2));
        assertThrows(AccessDeniedException.class, () -> clinic.waitlistController
                .addToWaitingList("P1", TREMBLAY, null, NOV2, NOV2));
        WaitlistEntry w = clinic.waitlistController.requestWaitlistPlacement("P1", TREMBLAY, null, NOV2, NOV2);
        assertNull(w.getManager());
        assertTrue(w.getDescription().contains("2026-11-02 to 2026-11-02"));
    }

    @Test
    void managesAndIsOfferedAreSaved() throws SQLException {
        Appointment first = bookFamily(emilie, "09:00");
        bookFamily(olivier, "09:30");
        assertEquals(STAFF, first.getManager().getUserId());
        String claire = clinic.patientController.registerPatient("Claire", "Roy", NOV2, "514-555-0103", null).getPatientId();
        String entryId = clinic.waitlistController.addToWaitingList(claire, TREMBLAY, null, null, null).getEntryId();
        String slot = clinic.appointmentController.cancelAppointment(first.getAppointmentId()).getAvailabilityId();
        clinic.waitlistController.recordOfferResponse(entryId, slot, ats.domain.OfferResponse.ACCEPTED);
        String booked = clinic.bookingController.bookAppointment(claire, TREMBLAY, "S1", "L1", NOV2, t("09:00"))
                .getAppointmentId();
        clinic.waitlistController.completeOffer(entryId, booked);
        restartAt(NOV2);
        assertEquals(STAFF, clinic.patients.findAppointment(booked).getManager().getUserId());
        assertEquals(booked, column("SELECT appointment_id FROM waitlist_offered"));
        assertEquals(STAFF, column("SELECT staff_id FROM waitlist_manager"));
    }

    private String column(String sql) throws SQLException {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("test.db"));
             ResultSet rs = c.createStatement().executeQuery(sql)) {
            assertTrue(rs.next());
            return rs.getString(1);
        }
    }
}
