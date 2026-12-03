package ats.persistence;

import ats.domain.MedicalService;
import ats.domain.Resource;
import ats.domain.Specialty;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

class MedicalServiceMapper extends DataMapper<MedicalService> {
    MedicalServiceMapper(Database db, IdentityMap loaded) {
        super(db, loaded, "medical_service");
    }

    @Override
    Map<String, Object> toRow(MedicalService ms) {
        return row("service_id", ms.getServiceId(), "name", ms.getName(), "requires_referral", ms.isRequiresReferral(),
                "covered_by_ramq", ms.isCoveredByRAMQ(), "specialty_name", ms.getSpecialty().getName());
    }

    @Override
    MedicalService fromRow(ResultSet rs) throws SQLException {
        String id = rs.getString("service_id");
        MedicalService ms = new MedicalService(id, rs.getString("name"), rs.getBoolean("requires_referral"),
                rs.getBoolean("covered_by_ramq"), loaded.get(Specialty.class, rs.getString("specialty_name")));
        ms.setRequiredResources(findLinks(Resource.class, "service_resource", "service_id", "resource_id", id));
        return ms;
    }

    @Override
    void saveLinks(MedicalService ms) throws SQLException {
        for (Resource r : ms.getRequiredResources()) {
            db.execute("INSERT INTO service_resource VALUES (?, ?)", ms.getServiceId(), r.getResourceId());
        }
    }

    @Override
    void deleteLinks(MedicalService ms) throws SQLException {
        db.execute("DELETE FROM service_resource WHERE service_id = ?", ms.getServiceId());
    }
}
