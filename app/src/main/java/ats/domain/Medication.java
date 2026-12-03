package ats.domain;

/** A medication of the MedicationCatalog. */
public class Medication {
    private final String medicationId;
    private final String name;

    public Medication(String medicationId, String name) {
        this.medicationId = medicationId;
        this.name = name;
    }

    public String getMedicationId() { return medicationId; }
    public String getName() { return name; }

    @Override
    public String toString() {
        return medicationId + ": " + name;
    }
}
