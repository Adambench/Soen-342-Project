package ats.catalog;

import ats.domain.Appointment;
import ats.domain.Consultation;
import ats.domain.UnitOfWork;

import java.util.LinkedHashMap;
import java.util.Map;

/** Consultations that are under way; ended ones are in the patient's ClinicalRecord. */
public class ConsultationRegistry {
    private final Map<Appointment, Consultation> underWay = new LinkedHashMap<>();
    private final UnitOfWork uow;

    public ConsultationRegistry(UnitOfWork uow) {
        this.uow = uow;
    }

    /** Creates the consultation, or returns the one already started (e.g. before the program was closed). */
    public Consultation findOrCreate(Appointment a) {
        Consultation c = underWay.get(a);
        if (c == null) {
            c = new Consultation(uow.nextId("C"), a);
            add(c);
            uow.registerNew(c);
        }
        return c;
    }

    /** The consultation under way for this appointment, or null. */
    public Consultation find(Appointment a) {
        return underWay.get(a);
    }

    /** The consultation under way with this id, or null. */
    public Consultation findById(String consultationId) {
        return underWay.values().stream().filter(c -> c.getConsultationId().equalsIgnoreCase(consultationId))
                .findFirst().orElse(null);
    }

    public void add(Consultation c) {
        underWay.put(c.getAppointment(), c);
    }

    public void remove(Consultation c) {
        underWay.remove(c.getAppointment());
    }
}
