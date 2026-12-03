package ats.catalog;

import ats.domain.Medication;
import ats.domain.UnitOfWork;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class MedicationCatalog {
    private final Map<String, Medication> medications = new LinkedHashMap<>();
    private final UnitOfWork uow;

    public MedicationCatalog(UnitOfWork uow) {
        this.uow = uow;
    }

    public Medication createMedication(String name) {
        Medication m = new Medication(uow.nextId("MED"), name);
        add(m);
        uow.registerNew(m);
        return m;
    }

    public void add(Medication m) {
        medications.put(m.getMedicationId(), m);
    }

    public Medication findById(String medicationId) {
        return medicationId == null ? null : medications.get(medicationId.trim().toUpperCase());
    }

    public List<Medication> getAll() {
        return new ArrayList<>(medications.values());
    }
}
