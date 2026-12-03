package ats.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/** UC11. Issued by one consultation; it has a date once finalized. */
public class Prescription {
    private final String prescriptionId;
    private final Consultation consultation;
    private final List<PrescribedMedication> medications = new ArrayList<>();
    private LocalDate date;

    public Prescription(String prescriptionId, Consultation consultation) {
        this.prescriptionId = prescriptionId;
        this.consultation = consultation;
    }

    /** CO17 */
    public void addMedication(Medication m, String dosage, String frequency, String duration) {
        if (m == null || blank(dosage) || blank(frequency) || blank(duration)
                || medications.stream().anyMatch(line -> line.medication() == m)) {
            throw new BookingException("invalid medication");
        }
        medications.add(new PrescribedMedication(m, dosage.trim(), frequency.trim(), duration.trim()));
    }

    /** CO18: dates the prescription and associates it with its consultation. Also used when it is read back. */
    public void finalizePrescription(LocalDate today) {
        if (medications.isEmpty()) {
            throw new BookingException("empty prescription");
        }
        date = today;
        consultation.addPrescription(this);
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    public String getPrescriptionId() { return prescriptionId; }
    public Consultation getConsultation() { return consultation; }
    public LocalDate getDate() { return date; }
    public List<PrescribedMedication> getMedications() { return Collections.unmodifiableList(medications); }

    @Override
    public String toString() {
        return prescriptionId + (date == null ? "" : " of " + date) + ": "
                + medications.stream().map(PrescribedMedication::toString).collect(Collectors.joining("; "));
    }
}
