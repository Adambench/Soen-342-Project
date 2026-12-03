package ats.persistence;

import ats.domain.AdministrativeStaff;
import ats.domain.Role;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

class AdministrativeStaffMapper extends DataMapper<AdministrativeStaff> {
    AdministrativeStaffMapper(Database db, IdentityMap loaded) {
        super(db, loaded, "administrative_staff");
    }

    @Override
    Map<String, Object> toRow(AdministrativeStaff s) {
        return row("staff_id", s.getUserId(), "name", s.getFullName());
    }

    @Override
    AdministrativeStaff fromRow(ResultSet rs) throws SQLException {
        String id = rs.getString("staff_id");
        Role role = db.query("SELECT role FROM user_role WHERE user_id = ?", r -> Role.valueOf(r.getString(1)), id).get(0);
        return new AdministrativeStaff(id, rs.getString("name"), role);
    }

    @Override
    void saveLinks(AdministrativeStaff s) throws SQLException {
        ProfessionalMapper.saveRole(db, s.getUserId(), s.getRole());
    }
}
