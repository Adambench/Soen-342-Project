package ats.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public class WaitlistEntry {
    private final String entryId;
    private final LocalDateTime requestedAt;
    private final LocalDate dateFrom;
    private final LocalDate dateTo;
    private int priority;
    private WaitlistStatus status = WaitlistStatus.WAITING;
    private final Set<String> declinedSlotIds = new LinkedHashSet<>();
    private final Patient patient;
    private final HealthcareProfessional professional; // 0..1
    private final Specialty specialty;                 // 0..1
    private Appointment offered;                       // 0..1: booked from an accepted offer
    private AdministrativeStaff manager;               // null until a staff member handles the entry

    public WaitlistEntry(String entryId, LocalDateTime requestedAt, Patient patient, HealthcareProfessional professional,
                         Specialty specialty, LocalDate dateFrom, LocalDate dateTo) {
        this.entryId = entryId;
        this.requestedAt = requestedAt;
        this.patient = patient;
        this.professional = professional;
        this.specialty = specialty;
        this.dateFrom = dateFrom;
        this.dateTo = dateTo;
    }

    /** True when this Waiting entry wants the free slot, has not declined it and the patient is free at that time. */
    public boolean matches(Availability slot) {
        return isWaiting()
                && slot.isFree()
                && !declinedSlotIds.contains(slot.getAvailabilityId())
                && !patient.overlapsAppointment(slot, null)
                && (professional == null || slot.getProfessional() == professional)
                && (specialty == null || slot.getProfessional().hasSpecialty(specialty))
                && (dateFrom == null || !slot.getDate().isBefore(dateFrom))
                && (dateTo == null || !slot.getDate().isAfter(dateTo));
    }

    public boolean isWaiting() {
        return status == WaitlistStatus.WAITING;
    }

    public void markAccepted() {
        status = WaitlistStatus.ACCEPTED;
    }

    /** The booking that followed the acceptance failed. */
    public void returnToWaiting() {
        status = WaitlistStatus.WAITING;
    }

    public void markRemoved() {
        status = WaitlistStatus.REMOVED;
    }

    public void markDeclined(String availabilityId) {
        declinedSlotIds.add(availabilityId);
    }

    /** The slot was removed from the schedule. */
    public boolean forgetSlot(String availabilityId) {
        return declinedSlotIds.remove(availabilityId);
    }

    /** What the patient is waiting for, in words. */
    public String getDescription() {
        return (professional == null ? "any professional" : professional.getFullName())
                + (specialty == null ? "" : ", " + specialty) + ", " + (dateFrom == null ? "any date" : dateFrom)
                + " to " + (dateTo == null ? "any date" : dateTo);
    }

    public Appointment getOfferedAppointment() { return offered; }
    public void setOfferedAppointment(Appointment a) { offered = a; }
    public AdministrativeStaff getManager() { return manager; }

    public void setManager(AdministrativeStaff staff) {
        if (staff != null) {
            manager = staff;
        }
    }

    public String getEntryId() { return entryId; }
    public LocalDateTime getRequestedAt() { return requestedAt; }
    public LocalDate getDateFrom() { return dateFrom; }
    public LocalDate getDateTo() { return dateTo; }
    public int getPriority() { return priority; }
    public void setPriority(int priority) { this.priority = priority; }
    public WaitlistStatus getStatus() { return status; }
    public Set<String> getDeclinedSlotIds() { return Collections.unmodifiableSet(declinedSlotIds); }
    public Patient getPatient() { return patient; }
    public HealthcareProfessional getProfessional() { return professional; }
    public Specialty getSpecialty() { return specialty; }

    @Override
    public String toString() {
        return String.format("%d. %s: %s (tel %s), %s, %s", priority, entryId, patient.getFullName(),
                patient.getPhoneNumber(), getDescription(), status);
    }
}
