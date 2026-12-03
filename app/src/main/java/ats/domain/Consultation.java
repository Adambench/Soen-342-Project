package ats.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Clinical information for one appointment. It joins the patient's ClinicalRecord when it ends. */
public class Consultation {
    private final String consultationId;
    private final Appointment appointment;
    private String observations = "";
    private String diagnoses = "";
    private String treatmentRecommendations = "";
    private String followUpRequirements = "";
    private Appointment followUp; // 0..1
    private final List<Prescription> prescriptions = new ArrayList<>();
    private boolean ended;

    public Consultation(String consultationId, Appointment appointment) {
        this.consultationId = consultationId;
        this.appointment = appointment;
    }

    /** CO14 */
    public void recordClinicalInfo(String observations, String diagnoses, String treatmentRecommendations,
                                   String followUpRequirements) {
        this.observations = text(observations);
        this.diagnoses = text(diagnoses);
        this.treatmentRecommendations = text(treatmentRecommendations);
        this.followUpRequirements = text(followUpRequirements);
    }

    public boolean hasClinicalInfo() {
        return !(observations + diagnoses + treatmentRecommendations + followUpRequirements).isBlank();
    }

    /** CO15: the consultation joins the clinical record and the appointment becomes COMPLETED. */
    public void end(String additionalNotes) {
        if (!hasClinicalInfo()) {
            throw new BookingException("record the clinical information before ending the consultation");
        }
        appointment.complete(additionalNotes);
        addToRecord();
    }

    /** Also used when an ended consultation is read from the database. */
    public void addToRecord() {
        ended = true;
        appointment.getPatient().getClinicalRecord().addConsultation(this);
    }

    private static String text(String s) {
        return s == null ? "" : s;
    }

    public String getConsultationId() { return consultationId; }
    public Appointment getAppointment() { return appointment; }
    public String getObservations() { return observations; }
    public String getDiagnoses() { return diagnoses; }
    public String getTreatmentRecommendations() { return treatmentRecommendations; }
    public String getFollowUpRequirements() { return followUpRequirements; }
    public Appointment getFollowUp() { return followUp; }
    public void setFollowUp(Appointment followUp) { this.followUp = followUp; }
    public boolean isEnded() { return ended; }
    public List<Prescription> getPrescriptions() { return Collections.unmodifiableList(prescriptions); }
    void addPrescription(Prescription p) { prescriptions.add(p); }

    @Override
    public String toString() {
        return String.format("%s on %s with %s: observations \"%s\", diagnoses \"%s\", treatment \"%s\", follow-up \"%s\"%s%s%s",
                consultationId, appointment.getDate(), appointment.getProfessional().getFullName(), observations, diagnoses,
                treatmentRecommendations, followUpRequirements,
                followUp == null ? "" : ", follow-up appointment " + followUp.getAppointmentId(),
                appointment.getAdditionalNotes().isEmpty() ? "" : ", notes \"" + appointment.getAdditionalNotes() + "\"",
                prescriptions.isEmpty() ? "" : ", prescriptions " + prescriptions);
    }
}
