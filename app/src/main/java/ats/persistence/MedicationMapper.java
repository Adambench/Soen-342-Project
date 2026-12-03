package ats.persistence;

import ats.domain.Medication;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

class MedicationMapper extends DataMapper<Medication> {
    MedicationMapper(Database db, IdentityMap loaded) {
        super(db, loaded, "medication");
    }

    @Override
    Map<String, Object> toRow(Medication m) {
        return row("medication_id", m.getMedicationId(), "name", m.getName());
    }

    @Override
    Medication fromRow(ResultSet rs) throws SQLException {
        return new Medication(rs.getString("medication_id"), rs.getString("name"));
    }
}
