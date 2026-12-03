package ats.controller;

import ats.catalog.ConsultationRegistry;
import ats.catalog.MedicationCatalog;
import ats.domain.BookingException;
import ats.domain.Consultation;
import ats.domain.Permission;
import ats.domain.Prescription;
import ats.domain.UnitOfWork;

import java.time.Clock;
import java.time.LocalDate;

import static ats.controller.Lookup.require;

/** UC11 Issue prescription (extends UC10): startPrescription -> addMedication* -> finalizePrescription. */
public class PrescriptionController {
    private final ConsultationRegistry consultations;
    private final MedicationCatalog medications;
    private final Session session;
    private final UnitOfWork uow;
    private final Clock clock;
    private Prescription current;

    public PrescriptionController(ConsultationRegistry consultations, MedicationCatalog medications, Session session,
                                  UnitOfWork uow, Clock clock) {
        this.consultations = consultations;
        this.medications = medications;
        this.session = session;
        this.uow = uow;
        this.clock = clock;
    }

    /** CO16. Returns the consultation, whose patient and clinical information are the summary. */
    public Consultation startPrescription(String consultationId) {
        session.require(Permission.PRESCRIBE);
        current = null;
        Consultation c = require(consultations.findById(consultationId), "consultation not active");
        if (c.getAppointment().getProfessional() != session.getUser()) {
            session.deny("START_PRESCRIPTION", consultationId);
        }
        current = new Prescription(uow.nextId("RX"), c);
        session.logAndCommit("START_PRESCRIPTION", current.getPrescriptionId(), c.getConsultationId());
        return c;
    }

    /** CO17 */
    public Prescription addMedication(String medicationId, String dosage, String frequency, String duration) {
        Prescription p = underWay();
        p.addMedication(medications.findById(medicationId), dosage, frequency, duration);
        return p;
    }

    /** CO18 */
    public Prescription finalizePrescription() {
        Prescription p = underWay();
        p.finalizePrescription(LocalDate.now(clock));
        uow.registerNew(p);
        session.logAndCommit("ISSUE_PRESCRIPTION", p.getPrescriptionId(), p.getConsultation().getConsultationId());
        current = null;
        return p;
    }

    private Prescription underWay() {
        session.require(Permission.PRESCRIBE);
        if (current == null || current.getConsultation().isEnded()
                || current.getConsultation().getAppointment().getProfessional() != session.getUser()) {
            throw new BookingException("consultation not active");
        }
        return current;
    }
}
