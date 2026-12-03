package ats.controller;

import ats.catalog.AppointmentRegistry;
import ats.catalog.ConsultationRegistry;
import ats.catalog.PatientRegistry;
import ats.domain.Appointment;
import ats.domain.AppointmentStatus;
import ats.domain.Availability;
import ats.domain.BookingException;
import ats.domain.Consultation;
import ats.domain.Patient;
import ats.domain.Permission;
import ats.domain.SchedulingPolicy;
import ats.domain.UnitOfWork;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.stream.Collectors;

import static ats.controller.Lookup.require;

/** UC10 Conduct consultation and record clinical information, UC12 Request follow-up. */
public class ConsultationController {
    private final PatientRegistry patients;
    private final AppointmentRegistry appointments;
    private final ConsultationRegistry consultations;
    private final SchedulingPolicy policy;
    private final Session session;
    private final UnitOfWork uow;
    private Consultation current;

    public ConsultationController(PatientRegistry patients, AppointmentRegistry appointments,
                                  ConsultationRegistry consultations, SchedulingPolicy policy,
                                  Session session, UnitOfWork uow) {
        this.patients = patients;
        this.appointments = appointments;
        this.consultations = consultations;
        this.policy = policy;
        this.session = session;
        this.uow = uow;
    }

    /** The logged-in professional's own appointments of that day, to pick the one to conduct. */
    public List<Appointment> ownAppointments(LocalDate date) {
        session.require(Permission.CLINICAL_ACCESS);
        return patients.getAppointments().stream()
                .filter(a -> a.getProfessional() == session.getUser() && a.getDate().equals(date))
                .collect(Collectors.toList());
    }

    /** CO13. Only the professional who conducts the appointment, with clinical access, may start it. */
    public Consultation startConsultation(String appointmentId) {
        session.require(Permission.CLINICAL_ACCESS);
        current = null;
        Appointment a = require(patients.findAppointment(appointmentId), "unknown appointment " + appointmentId);
        if (a.getProfessional() != session.getUser()) {
            session.deny("START_CONSULTATION", appointmentId);
        }
        if (a.getStatus() != AppointmentStatus.ARRIVED) {
            throw new BookingException("consultation cannot start, patient not checked in (status " + a.getStatus() + ")");
        }
        current = consultations.findOrCreate(a);
        session.logAndCommit("START_CONSULTATION", current.getConsultationId(), a.getAppointmentId());
        return current;
    }

    public void recordClinicalInfo(String observations, String diagnoses, String treatmentRecommendations,
                                   String followUpRequirements) {
        Consultation c = underWay();
        c.recordClinicalInfo(observations, diagnoses, treatmentRecommendations, followUpRequirements);
        uow.registerDirty(c);
        session.logAndCommit("RECORD_CLINICAL_INFO", c.getConsultationId(), null);
    }

    /** CO19. Same patient, professional, service, location and referral. Throws SlotUnavailableException when taken. */
    public Appointment requestFollowUp(LocalDate date, LocalTime time) {
        Consultation c = underWay();
        if (c.getFollowUp() != null) {
            throw new BookingException("a follow-up is already booked (" + c.getFollowUp().getAppointmentId() + ")");
        }
        Appointment a = c.getAppointment();
        Availability slot = policy.findSlot(a.getPatient(), a.getProfessional(), a.getService(), a.getLocation(), date, time, null);
        Appointment f = new Appointment(uow.nextId("A"));
        f.assignSlot(a.getPatient(), a.getService(), slot);
        f.linkReferral(a.getReferral());
        f.book();
        appointments.add(f);
        c.setFollowUp(f);
        uow.registerNew(f);
        uow.registerDirty(slot);
        uow.registerDirty(c);
        session.logAndCommit("REQUEST_FOLLOW_UP", f.getAppointmentId(), c.getConsultationId());
        return f;
    }

    /** CO15. The additional notes are kept with the appointment, which becomes Completed. */
    public Appointment endConsultation(String additionalNotes) {
        Consultation c = underWay();
        c.end(additionalNotes);
        consultations.remove(c);
        uow.registerDirty(c);
        uow.registerDirty(c.getAppointment());
        session.logAndCommit("END_CONSULTATION", c.getConsultationId(), c.getAppointment().getAppointmentId());
        current = null;
        return c.getAppointment();
    }

    /** Reading clinical information is logged. */
    public Patient viewClinicalRecord(String patientId) {
        session.require(Permission.CLINICAL_ACCESS);
        Patient p = require(patients.findById(patientId), "unknown patient " + patientId);
        session.logAndCommit("VIEW_CLINICAL_RECORD", p.getClinicalRecord().getRecordId(), p.getPatientId());
        return p;
    }

    private Consultation underWay() {
        session.require(Permission.CLINICAL_ACCESS);
        if (current == null || current.isEnded() || current.getAppointment().getProfessional() != session.getUser()) {
            throw new BookingException("no consultation under way");
        }
        return current;
    }
}
