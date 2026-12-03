package ats.domain;

/** Association class of "Prescription Lists Medication". */
public record PrescribedMedication(Medication medication, String dosage, String frequency, String duration) {
    @Override
    public String toString() {
        return medication.getName() + ", " + dosage + ", " + frequency + ", " + duration;
    }
}
