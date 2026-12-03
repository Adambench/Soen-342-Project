package ats.domain;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

public class Appointment {
    private final String appointmentId;
    private LocalDate date;
    private LocalTime startTime;
    private LocalTime endTime;
    private AppointmentStatus status = AppointmentStatus.REQUESTED;
    private LocalTime arrivalTime;
    private String additionalNotes = "";
    private Patient patient;
    private HealthcareProfessional professional;
    private MedicalService service;
    private ClinicLocation location;
    private Availability slot;             // 1: kept when cancelled, but the slot is free again
    private Referral referral;             // 0..1
    private Invoice invoice;               // 0..1
    private AdministrativeStaff manager;   // null until a staff member handles the appointment
    private final Set<Resource> reservedResources = new LinkedHashSet<>();

    public Appointment(String appointmentId) {
        this.appointmentId = appointmentId;
    }

    /** Sets patient, service and slot; professional, location, date and times come from the slot. */
    public void assignSlot(Patient p, MedicalService ms, Availability slot) {
        this.patient = p;
        this.service = ms;
        occupy(slot);
    }

    public void linkReferral(Referral r) {
        this.referral = r;
    }

    /** CO8, and the resource allocation included in UC3. Nothing changes when a check fails. */
    public void book() {
        requireStatus("booked", AppointmentStatus.REQUESTED);
        if (slot == null) {
            throw new BookingException("no slot held for this appointment");
        }
        if (service.isRequiresReferral() && referral == null) {
            throw new BookingException("referral required, appointment cannot be booked");
        }
        requireResources(slot);
        slot.reserve(this);
        reserveResources(service.getRequiredResources());
        patient.addAppointment(this);
        status = AppointmentStatus.BOOKED;
    }

    /** CO9 */
    public void confirm() {
        requireStatus("confirmed", AppointmentStatus.BOOKED);
        status = AppointmentStatus.CONFIRMED;
    }

    /** CO10. Frees the old slot and resources, takes the new ones and goes back to BOOKED. */
    public void reschedule(Availability newSlot) {
        requireStatus("rescheduled", AppointmentStatus.BOOKED, AppointmentStatus.CONFIRMED);
        requireResources(newSlot);
        newSlot.reserve(this);
        slot.release();
        releaseResources();
        occupy(newSlot);
        reserveResources(service.getRequiredResources());
        status = AppointmentStatus.BOOKED;
    }

    /** CO11. Frees the slot and the resources. */
    public void cancel() {
        requireStatus("cancelled", AppointmentStatus.REQUESTED, AppointmentStatus.BOOKED, AppointmentStatus.CONFIRMED);
        if (slot != null) {
            slot.release();
        }
        releaseResources();
        status = AppointmentStatus.CANCELLED;
    }

    /** CO12, restricted to a confirmed appointment as in the arrival SSD. */
    public void registerArrival(LocalDate today, LocalTime now) {
        requireStatus("checked in", AppointmentStatus.CONFIRMED);
        if (!date.equals(today)) {
            throw new BookingException("arrival can only be registered on the day of the appointment (" + date + ")");
        }
        arrivalTime = now;
        status = AppointmentStatus.ARRIVED;
    }

    /** CO15 */
    public void complete(String additionalNotes) {
        requireStatus("completed", AppointmentStatus.ARRIVED);
        this.additionalNotes = additionalNotes == null ? "" : additionalNotes;
        status = AppointmentStatus.COMPLETED;
    }

    /** Rebuilds an appointment read from the database and links it to its slot, patient and resources. */
    public static Appointment restore(String id, Patient p, MedicalService ms, HealthcareProfessional hp, ClinicLocation loc,
                                      LocalDate date, LocalTime start, LocalTime end, Availability slot, Referral referral,
                                      AppointmentStatus status, LocalTime arrivalTime,
                                      String additionalNotes, Collection<Resource> resources) {
        Appointment a = new Appointment(id);
        a.patient = p;
        a.service = ms;
        a.professional = hp;
        a.location = loc;
        a.date = date;
        a.startTime = start;
        a.endTime = end;
        a.slot = slot;
        a.referral = referral;
        a.status = status;
        a.arrivalTime = arrivalTime;
        a.additionalNotes = additionalNotes == null ? "" : additionalNotes;
        if (status == AppointmentStatus.CANCELLED) {
            slot.keepReference();
        } else {
            slot.occupy(a);
        }
        a.reserveResources(resources);
        p.addAppointment(a);
        return a;
    }

    public boolean isCancelled() {
        return status == AppointmentStatus.CANCELLED;
    }

    /**
     * Creator of CalendarEvent. The description is the appointment's additional notes (sd_export_ical). The patient's
     * name is left out of a professional's calendar.
     */
    public CalendarEvent toCalendarEvent(boolean includePatientName) {
        String title = professional.getTitle() == null || professional.getTitle().isEmpty() ? "" : professional.getTitle() + " ";
        String summary = title + professional.getLastName() + " - " + service.getName()
                + (includePatientName ? " - " + patient.getFullName() : "");
        return new CalendarEvent(appointmentId + "@ats.clinic", summary, date.atTime(startTime), date.atTime(endTime),
                location.getName() + ", " + location.getAddress(), additionalNotes);
    }

    public boolean occursAt(LocalDate date, LocalTime time) {
        return status != AppointmentStatus.CANCELLED && this.date.equals(date)
                && !time.isBefore(startTime) && time.isBefore(endTime);
    }

    /** 9:00-9:30 and 9:30-10:00 do not overlap. */
    public boolean overlaps(LocalDate date, LocalTime start, LocalTime end) {
        return status != AppointmentStatus.CANCELLED && this.date.equals(date)
                && start.isBefore(endTime) && end.isAfter(startTime);
    }

    /** Still to take place: BOOKED or CONFIRMED. */
    public boolean isUpcoming() {
        return status == AppointmentStatus.BOOKED || status == AppointmentStatus.CONFIRMED;
    }

    /** Taking the times from the slot keeps the appointment inside the professional's availability, with start before end. */
    private void occupy(Availability slot) {
        this.slot = slot;
        this.professional = slot.getProfessional();
        this.location = slot.getLocation();
        this.date = slot.getDate();
        this.startTime = slot.getStartTime();
        this.endTime = slot.getEndTime();
    }

    private void requireResources(Availability slot) {
        Resource taken = service.findUnavailableResource(slot, this);
        if (taken != null) {
            throw new BookingException("required resource unavailable (" + taken.getName() + ")");
        }
    }

    private void reserveResources(Collection<Resource> resources) {
        for (Resource r : resources) {
            r.reserve(this);
            reservedResources.add(r);
        }
    }

    /** The resource was removed from the system; only past appointments can still hold it then. */
    void forget(Resource r) {
        reservedResources.remove(r);
    }

    private void releaseResources() {
        reservedResources.forEach(r -> r.release(this));
        reservedResources.clear();
    }

    private void requireStatus(String action, AppointmentStatus... allowed) {
        for (AppointmentStatus s : allowed) {
            if (status == s) {
                return;
            }
        }
        throw new BookingException("appointment " + appointmentId + " cannot be " + action + ", its status is " + status);
    }

    public Invoice getInvoice() { return invoice; }
    void setInvoice(Invoice invoice) { this.invoice = invoice; }
    public AdministrativeStaff getManager() { return manager; }

    /** The staff member who last handled the appointment; null (a patient or professional acted) keeps the current one. */
    public void setManager(AdministrativeStaff staff) {
        if (staff != null) {
            manager = staff;
        }
    }

    public String getAppointmentId() { return appointmentId; }
    public LocalDate getDate() { return date; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
    public AppointmentStatus getStatus() { return status; }
    public LocalTime getArrivalTime() { return arrivalTime; }
    public String getAdditionalNotes() { return additionalNotes; }
    public Patient getPatient() { return patient; }
    public HealthcareProfessional getProfessional() { return professional; }
    public MedicalService getService() { return service; }
    public ClinicLocation getLocation() { return location; }
    public Availability getSlot() { return slot; }
    public Referral getReferral() { return referral; }
    public Set<Resource> getReservedResources() { return Collections.unmodifiableSet(reservedResources); }

    /** Leaves out the additional notes, which may hold clinical details. */
    @Override
    public String toString() {
        String resources = reservedResources.stream().map(Resource::getName).collect(Collectors.joining(", "));
        return String.format("%s: %s %s-%s, %s with %s at %s, service %s%s%s, status %s%s%s", appointmentId, date, startTime,
                endTime, patient.getFullName(), professional.getFullName(), location.getName(), service.getName(),
                referral == null ? "" : ", referral " + referral.getReferralId(),
                resources.isEmpty() ? "" : ", reserved " + resources, status,
                arrivalTime == null ? "" : " (arrived " + arrivalTime + ")",
                invoice == null ? "" : ", invoice " + invoice.getInvoiceNumber());
    }
}
