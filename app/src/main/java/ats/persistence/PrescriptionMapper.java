package ats.persistence;

import ats.domain.Consultation;
import ats.domain.Medication;
import ats.domain.PrescribedMedication;
import ats.domain.Prescription;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

class PrescriptionMapper extends DataMapper<Prescription> {
    PrescriptionMapper(Database db, IdentityMap loaded) {
        super(db, loaded, "prescription");
    }

    @Override
    Map<String, Object> toRow(Prescription p) {
        return row("prescription_id", p.getPrescriptionId(), "consultation_id", p.getConsultation().getConsultationId(),
                "date", p.getDate());
    }

    @Override
    Prescription fromRow(ResultSet rs) throws SQLException {
        String id = rs.getString("prescription_id");
        Prescription p = new Prescription(id, loaded.get(Consultation.class, rs.getString("consultation_id")));
        db.query("SELECT * FROM prescribed_medication WHERE prescription_id = ? ORDER BY rowid",
                        r -> new String[]{r.getString("medication_id"), r.getString("dosage"), r.getString("frequency"),
                                r.getString("duration")}, id)
                .forEach(l -> p.addMedication(loaded.get(Medication.class, l[0]), l[1], l[2], l[3]));
        p.finalizePrescription(date(rs, "date"));
        return p;
    }

    @Override
    void saveLinks(Prescription p) throws SQLException {
        for (PrescribedMedication line : p.getMedications()) {
            db.execute("INSERT INTO prescribed_medication VALUES (?, ?, ?, ?, ?)", p.getPrescriptionId(),
                    line.medication().getMedicationId(), line.dosage(), line.frequency(), line.duration());
        }
    }

    @Override
    void deleteLinks(Prescription p) throws SQLException {
        db.execute("DELETE FROM prescribed_medication WHERE prescription_id = ?", p.getPrescriptionId());
    }
}
