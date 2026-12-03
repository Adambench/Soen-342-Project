package ats.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One per patient, created when the patient is registered (CO1). Holds the ended consultations. */
public class ClinicalRecord {
    /** The record of patient P<n> is CR<n>. */
    public static ClinicalRecord of(String patientId) {
        return new ClinicalRecord("CR" + patientId.substring(1));
    }

    private final String recordId;
    private final List<Consultation> consultations = new ArrayList<>();

    public ClinicalRecord(String recordId) {
        this.recordId = recordId;
    }

    public void addConsultation(Consultation c) { consultations.add(c); }

    public String getRecordId() { return recordId; }
    public List<Consultation> getConsultations() { return Collections.unmodifiableList(consultations); }
}
