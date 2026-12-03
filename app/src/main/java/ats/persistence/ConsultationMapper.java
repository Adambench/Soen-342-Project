package ats.persistence;

import ats.domain.Appointment;
import ats.domain.Consultation;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

class ConsultationMapper extends DataMapper<Consultation> {
    ConsultationMapper(Database db, IdentityMap loaded) {
        super(db, loaded, "consultation");
    }

    @Override
    Map<String, Object> toRow(Consultation c) {
        return row("consultation_id", c.getConsultationId(), "appointment_id", c.getAppointment().getAppointmentId(),
                "observations", c.getObservations(), "diagnoses", c.getDiagnoses(),
                "treatment_recommendations", c.getTreatmentRecommendations(),
                "follow_up_requirements", c.getFollowUpRequirements(),
                "follow_up_id", c.getFollowUp() == null ? null : c.getFollowUp().getAppointmentId(), "ended", c.isEnded());
    }

    @Override
    Consultation fromRow(ResultSet rs) throws SQLException {
        Consultation c = new Consultation(rs.getString("consultation_id"),
                loaded.get(Appointment.class, rs.getString("appointment_id")));
        c.recordClinicalInfo(rs.getString("observations"), rs.getString("diagnoses"),
                rs.getString("treatment_recommendations"), rs.getString("follow_up_requirements"));
        c.setFollowUp(loaded.get(Appointment.class, rs.getString("follow_up_id")));
        if (rs.getBoolean("ended")) {
            c.addToRecord();
        }
        return c;
    }
}
