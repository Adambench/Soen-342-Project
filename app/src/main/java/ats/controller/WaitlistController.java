package ats.controller;

import ats.domain.Appointment;
import ats.catalog.PatientRegistry;
import ats.catalog.ProfessionalRegistry;
import ats.domain.Availability;
import ats.domain.BookingException;
import ats.domain.HealthcareProfessional;
import ats.domain.OfferResponse;
import ats.domain.Patient;
import ats.domain.Permission;
import ats.domain.UnitOfWork;
import ats.domain.WaitingList;
import ats.domain.WaitlistEntry;
import ats.domain.WaitlistStatus;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import static ats.controller.Lookup.require;

/** Add patient to waiting list, Offer appointment to waitlisted patient, Manage waiting list. */
public class WaitlistController {
    private final PatientRegistry patients;
    private final ProfessionalRegistry professionals;
    private final WaitingList waitingList;
    private final Session session;
    private final UnitOfWork uow;
    private final Clock clock;

    public WaitlistController(PatientRegistry patients, ProfessionalRegistry professionals, WaitingList waitingList, Session session, UnitOfWork uow, Clock clock) {
        this.patients = patients;
        this.professionals = professionals;
        this.waitingList = waitingList;
        this.session = session;
        this.uow = uow;
        this.clock = clock;
    }

    public WaitlistEntry addToWaitingList(String patientId, String professionalId, String specialty,
                                          LocalDate dateFrom, LocalDate dateTo) {
        session.require(Permission.MANAGE_WAITLIST);
        return add(patientId, professionalId, specialty, dateFrom, dateTo);
    }

    private WaitlistEntry add(String patientId, String professionalId, String specialty, LocalDate dateFrom,
                              LocalDate dateTo) {
        if (!validateRequest(professionalId, specialty, dateFrom, dateTo)) {
            throw new BookingException("invalid request: give a professional, a specialty or a date range (dateFrom not after dateTo)");
        }
        Patient patient = require(patients.findById(patientId), "patient not found (register the patient first)");
        List<HealthcareProfessional> found = professionals.findProfessionals(professionalId, specialty);
        if (found.isEmpty()) {
            throw new BookingException("no matching professional");
        }
        LocalDate searchFrom = dateFrom == null ? LocalDate.now(clock) : dateFrom; // old free slots do not count
        for (HealthcareProfessional hp : found) {
            if (!hp.getOpenAvailabilities(searchFrom, dateTo, null, null).isEmpty()) {
                throw new BookingException("slots available: book an appointment instead");
            }
        }
        WaitlistEntry entry = waitingList.addEntry(patient, professionalId, specialty, dateFrom, dateTo);
        entry.setManager(session.getStaff());
        uow.registerDirty(entry);
        session.logAndCommit("ADD_TO_WAITLIST", entry.getEntryId(), patient.getPatientId());
        return entry;
    }

    /** The Book appointment SSD's name for asking to be waitlisted when no slot suits. */
    public WaitlistEntry requestWaitlistPlacement(String patientId, String professionalId, String specialtyId,
                                                  LocalDate startDate, LocalDate endDate) {
        session.require(Permission.BOOK_APPOINTMENT);
        session.requireOwn(patientId);
        return add(patientId, professionalId, specialtyId, startDate, endDate);
    }

    /** Both criteria optional (null). By priority. */
    public List<WaitlistEntry> viewWaitingList(String professionalId, String specialty) {
        session.require(Permission.MANAGE_WAITLIST);
        return waitingList.getWaiting().stream()
                .filter(e -> professionalId == null || (e.getProfessional() != null
                        && e.getProfessional().getProfessionalId().equalsIgnoreCase(professionalId)))
                .filter(e -> specialty == null || (e.getSpecialty() != null
                        && e.getSpecialty().getName().equalsIgnoreCase(specialty)))
                .collect(Collectors.toList());
    }

    public void changeWaitlistPriority(String entryId, int newPriority) {
        session.require(Permission.MANAGE_WAITLIST);
        WaitlistEntry entry = findWaiting(entryId, "entry not available");
        waitingList.changePriority(entry, newPriority);
        entry.setManager(session.getStaff());
        uow.registerDirty(entry);
        session.logAndCommit("CHANGE_WAITLIST_PRIORITY " + newPriority, entryId, null);
    }

    public void removeFromWaitingList(String entryId) {
        session.require(Permission.MANAGE_WAITLIST);
        WaitlistEntry entry = findWaiting(entryId, "entry not found");
        entry.markRemoved();
        entry.setManager(session.getStaff());
        waitingList.close(entry);
        session.logAndCommit("REMOVE_FROM_WAITLIST", entryId, null);
    }

    /** Returns the highest-priority eligible entry for a freed slot (the patient to phone). */
    public WaitlistEntry offerAppointment(String availabilityId) {
        session.require(Permission.MANAGE_WAITLIST);
        String slotId = findSlot(availabilityId).getAvailabilityId();
        WaitlistEntry entry = require(waitingList.findNextEligible(slotId), "no eligible patient");
        session.logAndCommit("OFFER_APPOINTMENT", entry.getEntryId(), slotId);
        return entry;
    }

    /**
     * Declined: the entry stays Waiting and is not offered this slot again.
     * Accepted: the slot must now be booked (UC3); call completeOffer or returnToWaiting with the outcome. Until then the
     * acceptance is not saved, so a patient cannot lose their place when the program stops halfway.
     */
    public void recordOfferResponse(String entryId, String availabilityId, OfferResponse response) {
        session.require(Permission.MANAGE_WAITLIST);
        WaitlistEntry entry = findWaiting(entryId, "unknown waitlist entry " + entryId);
        Availability slot = findSlot(availabilityId);
        entry.setManager(session.getStaff());
        if (response == OfferResponse.ACCEPTED) {
            entry.markAccepted();
        } else {
            entry.markDeclined(slot.getAvailabilityId());
            uow.registerDirty(entry);
        }
        session.logAndCommit("OFFER_" + response, entryId, slot.getAvailabilityId());
    }

    /** The accepted slot was booked: the entry leaves the list. */
    public void completeOffer(String entryId, String appointmentId) {
        WaitlistEntry entry = findAccepted(entryId);
        Appointment a = require(patients.findAppointment(appointmentId), "unknown appointment " + appointmentId);
        if (a.getPatient() != entry.getPatient()) {
            throw new BookingException("that appointment is another patient's");
        }
        entry.setOfferedAppointment(a);
        waitingList.close(entry);
        session.logAndCommit("OFFER_BOOKED", entryId, null);
    }

    /** The accepted slot could not be booked: the entry gets its place back. */
    public void returnToWaiting(String entryId) {
        findAccepted(entryId).returnToWaiting();
        session.logAndCommit("OFFER_NOT_BOOKED", entryId, null);
    }

    private WaitlistEntry findAccepted(String entryId) {
        session.require(Permission.MANAGE_WAITLIST);
        WaitlistEntry entry = waitingList.findEntry(entryId);
        if (entry == null || entry.getStatus() != WaitlistStatus.ACCEPTED) {
            throw new BookingException("no accepted offer for " + entryId);
        }
        return entry;
    }

    private WaitlistEntry findWaiting(String entryId, String error) {
        WaitlistEntry entry = waitingList.findEntry(entryId);
        if (entry == null || !entry.isWaiting()) {
            throw new BookingException(error);
        }
        return entry;
    }

    private Availability findSlot(String availabilityId) {
        return require(professionals.findAvailability(availabilityId), "unknown availability " + availabilityId);
    }

    private boolean validateRequest(String professionalId, String specialty, LocalDate dateFrom, LocalDate dateTo) {
        boolean somethingGiven = professionalId != null || specialty != null || dateFrom != null || dateTo != null;
        boolean rangeOk = dateFrom == null || dateTo == null || !dateFrom.isAfter(dateTo);
        return somethingGiven && rangeOk;
    }
}
