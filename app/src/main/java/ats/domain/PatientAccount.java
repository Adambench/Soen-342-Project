package ats.domain;

/** A patient who logs in (Patient actor of Book, Reschedule and Cancel appointment). The user id is the patient id. */
public class PatientAccount extends User {
    private final Patient patient;

    public PatientAccount(Patient patient) {
        super(patient.getPatientId(), Role.PATIENT);
        this.patient = patient;
    }

    @Override
    public String getFullName() {
        return patient.getFullName();
    }
}
