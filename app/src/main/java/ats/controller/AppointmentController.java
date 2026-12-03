package ats.controller;

import ats.catalog.ConsultationRegistry;
import ats.catalog.PatientRegistry;
import ats.domain.Appointment;
import ats.domain.AppointmentStatus;
import ats.domain.Availability;
import ats.domain.BookingException;
import ats.domain.Consultation;
import ats.domain.HealthcareProfessional;
import ats.domain.Patient;
import ats.domain.Permission;
import ats.domain.SchedulingPolicy;
import ats.domain.UnitOfWork;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import static ats.controller.Lookup.require;

/** UC6 Confirm, UC7 Reschedule, UC8 Cancel, UC9 Register patient arrival, Close appointment. */
public class AppointmentController {
    private final PatientRegistry patients;
    private final ConsultationRegistry consultations;
    private final SchedulingPolicy policy;
    private final Session session;
    private final UnitOfWork uow;
    private final Clock clock;
    private List<Appointment> found = List.of(); // by findAppointment, for registerArrival

    public AppointmentController(PatientRegistry patients, ConsultationRegistry consultations, SchedulingPolicy policy,
                                 Session session, UnitOfWork uow, Clock clock) {
        this.patients = patients;
        this.consultations = consultations;
        this.policy = policy;
        this.session = session;
        this.uow = uow;
        this.clock = clock;
    }

    /** All criteria optional (null); includes cancelled and completed appointments. */
    public List<Appointment> listAppointments(String patientId, String professionalId, LocalDate from, LocalDate to) {
        session.require(Permission.VIEW_APPOINTMENTS);
        return patients.getAppointments().stream()
                .filter(a -> patientId == null || a.getPatient().getPatientId().equalsIgnoreCase(patientId))
                .filter(a -> professionalId == null || a.getProfessional().getProfessionalId().equalsIgnoreCase(professionalId))
                .filter(a -> (from == null || !a.getDate().isBefore(from)) && (to == null || !a.getDate().isAfter(to)))
                .collect(Collectors.toList());
    }

    public Appointment confirmAppointment(String appointmentId) {
        session.require(Permission.MANAGE_APPOINTMENTS);
        Appointment a = find(appointmentId);
        a.confirm();
        return save(a, "CONFIRM_APPOINTMENT");
    }

    /** Throws SlotUnavailableException, with alternatives, when the new slot is taken. Returns the slot that was freed. */
    public Availability rescheduleAppointment(String appointmentId, LocalDate date, LocalTime time) {
        Appointment a = find(appointmentId);
        if (!a.isUpcoming()) {
            throw new BookingException("only a booked or confirmed appointment can be rescheduled (status " + a.getStatus() + ")");
        }
        Availability oldSlot = a.getSlot();
        a.reschedule(policy.findSlot(a.getPatient(), a.getProfessional(), a.getService(), a.getLocation(), date, time, a));
        uow.registerDirty(oldSlot);
        uow.registerDirty(a.getSlot());
        save(a, "RESCHEDULE_APPOINTMENT");
        return oldSlot;
    }

    /** Returns the slot that was freed, to be offered to the waiting list. */
    public Availability cancelAppointment(String appointmentId) {
        Appointment a = find(appointmentId);
        Availability freed = a.getSlot();
        a.cancel();
        uow.registerDirty(freed);
        save(a, "CANCEL_APPOINTMENT");
        return freed;
    }

    /** The patient's appointments of that day that are not cancelled. */
    public List<Appointment> findAppointment(String patientId, LocalDate date) {
        session.require(Permission.VIEW_APPOINTMENTS);
        found = List.of();
        Patient p = require(patients.findById(patientId), "unknown patient " + patientId);
        List<Appointment> sameDay = p.getAppointments().stream().filter(a -> a.getDate().equals(date)).collect(Collectors.toList());
        if (sameDay.isEmpty()) {
            throw new BookingException("no appointment found");
        }
        List<Appointment> active = sameDay.stream().filter(a -> a.getStatus() != AppointmentStatus.CANCELLED)
                .collect(Collectors.toList());
        if (active.isEmpty()) {
            throw new BookingException("appointment cancelled");
        }
        active.sort(Comparator.comparing(Appointment::getStartTime));
        found = active;
        return active;
    }

    /** CO12, for the appointment found by findAppointment; with several that day, the earliest confirmed one. */
    public Appointment registerArrival(LocalTime arrivalTime) {
        session.require(Permission.MANAGE_APPOINTMENTS);
        if (found.isEmpty()) {
            throw new BookingException("find the patient's appointment first");
        }
        Appointment a = found.stream().filter(x -> x.getStatus() == AppointmentStatus.CONFIRMED).findFirst()
                .orElseGet(() -> found.stream().filter(Appointment::isUpcoming).findFirst().orElse(found.get(0)));
        a.registerArrival(LocalDate.now(clock), arrivalTime);
        found = List.of();
        return save(a, "REGISTER_ARRIVAL");
    }

    /**
     * Close appointment (administrative staff, or the professional who conducts it): finishes a consultation that was
     * recorded but not ended. It joins
     * the clinical record and the appointment becomes Completed. The clinical information is not shown here.
     */
    public Appointment closeAppointment(String appointmentId, String additionalNotes) {
        session.require(Permission.CLOSE_APPOINTMENT);
        Appointment a = require(patients.findAppointment(appointmentId), "unknown appointment " + appointmentId);
        if (session.getUser() instanceof HealthcareProfessional && a.getProfessional() != session.getUser()) {
            session.deny("CLOSE_APPOINTMENT", appointmentId);
        }
        if (a.getStatus() != AppointmentStatus.ARRIVED) {
            throw new BookingException("only an appointment whose patient has arrived can be closed (status " + a.getStatus() + ")");
        }
        Consultation c = consultations.find(a);
        if (c == null || !c.hasClinicalInfo()) {
            throw new BookingException("the professional has not recorded the clinical information yet");
        }
        c.end(additionalNotes);
        consultations.remove(c);
        uow.registerDirty(c);
        return save(a, "CLOSE_APPOINTMENT");
    }

    /** The logged-in patient's appointments that can still be rescheduled or cancelled. */
    public List<Appointment> ownUpcomingAppointments() {
        session.require(Permission.BOOK_APPOINTMENT);
        Patient p = require(patients.findById(session.getUser().getUserId()), "only for a patient");
        return p.getAppointments().stream().filter(Appointment::isUpcoming).collect(Collectors.toList());
    }

    /** A patient only finds their own appointments. */
    private Appointment find(String appointmentId) {
        session.require(Permission.BOOK_APPOINTMENT);
        Appointment a = require(patients.findAppointment(appointmentId), "unknown appointment " + appointmentId);
        session.requireOwn(a.getPatient().getPatientId());
        return a;
    }

    private Appointment save(Appointment a, String action) {
        a.setManager(session.getStaff());
        uow.registerDirty(a);
        session.logAndCommit(action, a.getAppointmentId(), a.getPatient().getPatientId());
        return a;
    }
}
