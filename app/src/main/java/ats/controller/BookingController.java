package ats.controller;

import ats.catalog.AppointmentRegistry;
import ats.catalog.LocationCatalog;
import ats.catalog.MedicalServiceCatalog;
import ats.catalog.PatientRegistry;
import ats.catalog.ProfessionalRegistry;
import ats.domain.Appointment;
import ats.domain.Availability;
import ats.domain.BookingException;
import ats.domain.ClinicLocation;
import ats.domain.HealthcareProfessional;
import ats.domain.MedicalService;
import ats.domain.Patient;
import ats.domain.Permission;
import ats.domain.Referral;
import ats.domain.Resource;
import ats.domain.SchedulingPolicy;
import ats.domain.SlotUnavailableException;
import ats.domain.UnitOfWork;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static ats.controller.Lookup.require;

/**
 * Use-case controller for UC3 Book appointment (includes UC4 Check availability and UC5 Verify referral).
 * Follows the SSDs: checkAvailability -> [selectSlot] -> verifyReferralRequirement -> [selectReferral] -> bookAppointment.
 */
public class BookingController {
    private final PatientRegistry patients;
    private final AppointmentRegistry appointments;
    private final ProfessionalRegistry professionals;
    private final MedicalServiceCatalog services;
    private final LocationCatalog locations;
    private final SchedulingPolicy policy;
    private final Session session;
    private final UnitOfWork uow;

    private Patient currentPatient;
    private MedicalService currentService;
    private List<Availability> proposedSlots = new ArrayList<>();
    private Availability heldSlot;
    private Referral selectedReferral;

    public BookingController(PatientRegistry patients, AppointmentRegistry appointments,
                             ProfessionalRegistry professionals,
                             MedicalServiceCatalog services, LocationCatalog locations, SchedulingPolicy policy,
                             Session session, UnitOfWork uow) {
        this.patients = patients;
        this.appointments = appointments;
        this.professionals = professionals;
        this.services = services;
        this.locations = locations;
        this.policy = policy;
        this.session = session;
        this.uow = uow;
    }

    /** UC4. True when the requested slot is free and is now held; false when it is taken (see getProposedSlots()). */
    public boolean checkAvailability(String patientId, String professionalId, String serviceId,
                                     String locationId, LocalDate date, LocalTime time) {
        session.require(Permission.BOOK_APPOINTMENT);
        session.requireOwn(patientId);
        clear();
        Patient p = require(patients.findById(patientId), "unknown patient " + patientId);
        HealthcareProfessional hp = require(professionals.findById(professionalId), "unknown professional " + professionalId);
        MedicalService ms = require(services.findById(serviceId), "unknown medical service " + serviceId);
        ClinicLocation loc = require(locations.findById(locationId), "unknown location " + locationId);

        currentPatient = p;
        currentService = ms;
        try {
            heldSlot = policy.findSlot(p, hp, ms, loc, date, time, null);
            return true;
        } catch (SlotUnavailableException e) {
            proposedSlots = e.getProposedSlots();
            return false;
        }
    }

    public List<Availability> getProposedSlots() {
        return Collections.unmodifiableList(proposedSlots);
    }

    public Availability getHeldSlot() {
        return heldSlot;
    }

    public void selectSlot(LocalDate date, LocalTime time) {
        session.require(Permission.BOOK_APPOINTMENT);
        session.requireOwn(currentPatient == null ? null : currentPatient.getPatientId());
        for (Availability av : proposedSlots) {
            if (av.covers(date, time)) {
                heldSlot = av;
                return;
            }
        }
        throw new BookingException("the chosen date and time is not one of the proposed slots");
    }

    /** UC5. Empty list = no referral required. Throws when a referral is required but none is valid. */
    public List<Referral> verifyReferralRequirement(String patientId, String serviceId, String professionalId) {
        session.requireOwn(patientId);
        Patient p = require(patients.findById(patientId), "unknown patient " + patientId);
        MedicalService ms = require(services.findById(serviceId), "unknown medical service " + serviceId);
        HealthcareProfessional hp = require(professionals.findById(professionalId), "unknown professional " + professionalId);
        if (!ms.isRequiresReferral()) {
            return Collections.emptyList();
        }
        List<Referral> valid = p.getOpenReferralsFor(hp);
        if (valid.isEmpty()) {
            throw new BookingException(p.getReferrals().isEmpty()
                    ? "referral required, appointment cannot be booked"
                    : "referral not valid for this service");
        }
        return valid;
    }

    public void selectReferral(String referralId) {
        session.require(Permission.BOOK_APPOINTMENT);
        session.requireOwn(currentPatient == null ? null : currentPatient.getPatientId());
        Referral r = currentPatient == null ? null : currentPatient.getReferral(referralId);
        if (r == null || heldSlot == null || !r.matches(heldSlot.getProfessional())) {
            throw new BookingException("referral " + referralId + " is not one of the valid referrals");
        }
        selectedReferral = r;
    }

    /**
     * UC3. Creates the Appointment (Creator) for the held slot and books it.
     * Booking also reserves the resources the service requires; when one is taken, nothing is saved.
     */
    public Appointment bookAppointment(String patientId, String professionalId, String serviceId,
                                       String locationId, LocalDate date, LocalTime time) {
        session.require(Permission.BOOK_APPOINTMENT);
        session.requireOwn(patientId);
        boolean holdsRequestedSlot = heldSlot != null && currentPatient != null
                && currentPatient.getPatientId().equalsIgnoreCase(patientId)
                && currentService.getServiceId().equalsIgnoreCase(serviceId)
                && heldSlot.getProfessional().getProfessionalId().equalsIgnoreCase(professionalId)
                && heldSlot.getLocation().getLocationId().equalsIgnoreCase(locationId)
                && heldSlot.covers(date, time);
        if (!holdsRequestedSlot && !checkAvailability(patientId, professionalId, serviceId, locationId, date, time)) {
            throw new BookingException("slot unavailable");
        }
        if (currentService.isRequiresReferral() && selectedReferral == null) {
            throw new BookingException("referral required: run verifyReferralRequirement and selectReferral first");
        }
        Resource taken = currentService.findUnavailableResource(heldSlot, null);
        if (taken != null) { // checked before an id is taken, so a refused booking leaves no gap
            throw new BookingException("required resource unavailable (" + taken.getName() + ")");
        }
        Appointment a = new Appointment(uow.nextId("A"));
        a.assignSlot(currentPatient, currentService, heldSlot);
        if (selectedReferral != null) {
            a.linkReferral(selectedReferral);
        }
        a.book();
        a.setManager(session.getStaff());
        appointments.add(a);
        uow.registerNew(a);
        uow.registerDirty(a.getSlot()); // now BOOKED
        session.logAndCommit("BOOK_APPOINTMENT", a.getAppointmentId(), a.getPatient().getPatientId());
        clear();
        return a;
    }

    private void clear() {
        currentPatient = null;
        currentService = null;
        heldSlot = null;
        selectedReferral = null;
        proposedSlots = new ArrayList<>();
    }
}
