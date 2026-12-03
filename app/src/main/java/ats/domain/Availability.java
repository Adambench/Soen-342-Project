package ats.domain;

import java.time.LocalDate;
import java.time.LocalTime;

/** One bookable slot of a healthcare professional at a clinic location. */
public class Availability {
    private final String availabilityId;
    private final LocalDate date;
    private final LocalTime startTime;
    private final LocalTime endTime;
    private final HealthcareProfessional professional;
    private final ClinicLocation location;
    private Appointment appointment; // 0..1: the appointment that occupies the slot
    private boolean referenced;      // a cancelled appointment still refers to the slot
    private boolean withdrawn;       // outside the new schedule, but still referred to: not offered any more

    Availability(String availabilityId, HealthcareProfessional professional, ClinicLocation location,
                 LocalDate date, LocalTime startTime, LocalTime endTime) {
        this.availabilityId = availabilityId;
        this.professional = professional;
        this.location = location;
        this.date = date;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public boolean isFree() {
        return appointment == null && !withdrawn;
    }

    public boolean isWithdrawn() {
        return withdrawn;
    }

    /** Also used when the database says the slot is BOOKED and no appointment turns out to occupy it. */
    public void withdraw() {
        this.withdrawn = true;
    }

    /** An appointment read from the database takes its slot back. */
    void occupy(Appointment a) {
        this.appointment = a;
        this.withdrawn = false;
    }

    /** True when the slot is AVAILABLE and fits the (optional) criteria; null means "any". */
    public boolean isOpenWithin(LocalDate dateFrom, LocalDate dateTo, LocalTime timeFrom, LocalTime timeTo) {
        return isFree()
                && (dateFrom == null || !date.isBefore(dateFrom))
                && (dateTo == null || !date.isAfter(dateTo))
                && (timeFrom == null || !startTime.isBefore(timeFrom))
                && (timeTo == null || !endTime.isAfter(timeTo));
    }

    public boolean covers(LocalDate date, LocalTime time) {
        return this.date.equals(date) && !time.isBefore(startTime) && time.isBefore(endTime);
    }

    /** 9:00-9:30 and 9:30-10:00 do not overlap. */
    public boolean overlaps(LocalDate date, LocalTime start, LocalTime end) {
        return this.date.equals(date) && start.isBefore(endTime) && end.isAfter(startTime);
    }

    public void reserve(Appointment a) {
        if (!isFree()) {
            throw new BookingException("slot " + availabilityId + " is already booked");
        }
        this.appointment = a;
    }

    void release() {
        this.appointment = null;
        this.referenced = true;
    }

    void keepReference() {
        this.referenced = true;
    }

    /** A slot that an appointment refers to, even a cancelled one, cannot be deleted. */
    boolean isRemovable() {
        return appointment == null && !referenced;
    }

    public String getAvailabilityId() { return availabilityId; }
    public LocalDate getDate() { return date; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
    public AvailabilityStatus getStatus() { return isFree() ? AvailabilityStatus.AVAILABLE : AvailabilityStatus.BOOKED; }
    public HealthcareProfessional getProfessional() { return professional; }
    public ClinicLocation getLocation() { return location; }
    public Appointment getAppointment() { return appointment; }

    @Override
    public String toString() {
        return String.format("%-5s %s %s-%s  %s (%s) at %s  [%s]", availabilityId, date, startTime, endTime,
                professional.getFullName(), professional.getSpecialtyNames(), location.getLocationId(), getStatus());
    }
}
