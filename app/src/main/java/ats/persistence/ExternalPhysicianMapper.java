package ats.persistence;

import ats.domain.ExternalPhysician;
import ats.domain.Role;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/** An external physician is a healthcare_professional row whose role is EXTERNAL_PHYSICIAN. */
class ExternalPhysicianMapper extends DataMapper<ExternalPhysician> {
    ExternalPhysicianMapper(Database db, IdentityMap loaded) {
        super(db, loaded, "healthcare_professional");
    }

    /** The whole name goes in last_name: the system only knows these physicians by name. */
    @Override
    Map<String, Object> toRow(ExternalPhysician ep) {
        return row("professional_id", ep.getReferrerId(), "first_name", "", "last_name", ep.getFullName(), "title", "");
    }

    @Override
    ExternalPhysician fromRow(ResultSet rs) throws SQLException {
        return new ExternalPhysician(rs.getString("professional_id"), rs.getString("last_name"));
    }

    @Override
    List<ExternalPhysician> findAll() {
        return findAll("SELECT * FROM healthcare_professional WHERE professional_id IN "
                + "(SELECT user_id FROM user_role WHERE role = 'EXTERNAL_PHYSICIAN') ORDER BY rowid");
    }

    @Override
    void saveLinks(ExternalPhysician ep) throws SQLException {
        ProfessionalMapper.saveRole(db, ep.getReferrerId(), Role.EXTERNAL_PHYSICIAN);
    }
}
