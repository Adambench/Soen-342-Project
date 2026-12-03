package ats.persistence;

import ats.domain.ClinicalRecord;
import ats.domain.Patient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

/** The ClinicalRecord has no attribute of its own: its id follows from the patient's, so it needs no column. */
class PatientMapper extends DataMapper<Patient> {
    PatientMapper(Database db, IdentityMap loaded) {
        super(db, loaded, "patient");
    }

    @Override
    Map<String, Object> toRow(Patient p) {
        return row("patient_id", p.getPatientId(), "first_name", p.getFirstName(), "last_name", p.getLastName(),
                "date_of_birth", p.getDateOfBirth(), "phone_number", p.getPhoneNumber(),
                "insurance_number", p.getInsuranceNumber(), "insurance_type", p.getInsuranceType());
    }

    @Override
    Patient fromRow(ResultSet rs) throws SQLException {
        return new Patient(rs.getString("patient_id"), rs.getString("first_name"), rs.getString("last_name"),
                date(rs, "date_of_birth"), rs.getString("phone_number"), rs.getString("insurance_number"),
                rs.getString("insurance_type"), ClinicalRecord.of(rs.getString("patient_id")));
    }
}
