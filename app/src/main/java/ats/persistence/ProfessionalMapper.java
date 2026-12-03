package ats.persistence;

import ats.domain.ClinicLocation;
import ats.domain.HealthcareProfessional;
import ats.domain.Role;
import ats.domain.Specialty;
import ats.domain.User;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

class ProfessionalMapper extends DataMapper<HealthcareProfessional> {
    ProfessionalMapper(Database db, IdentityMap loaded) {
        super(db, loaded, "healthcare_professional");
    }

    @Override
    Map<String, Object> toRow(HealthcareProfessional hp) {
        return row("professional_id", hp.getProfessionalId(), "first_name", hp.getFirstName(), "last_name", hp.getLastName(),
                "title", hp.getTitle() == null ? "" : hp.getTitle(),
                "professional_info", hp.getProfessionalInfo().isEmpty() ? null : hp.getProfessionalInfo());
    }

    @Override
    HealthcareProfessional fromRow(ResultSet rs) throws SQLException {
        String id = rs.getString("professional_id");
        HealthcareProfessional hp = new HealthcareProfessional(id, rs.getString("first_name"), rs.getString("last_name"),
                rs.getString("title"));
        hp.setProfessionalInfo(rs.getString("professional_info"));
        readRole(db, id, hp);
        findLinks(Specialty.class, "professional_specialty", "professional_id", "specialty_name", id).forEach(hp::addSpecialty);
        findLinks(ClinicLocation.class, "professional_location", "professional_id", "location_id", id).forEach(hp::addLocation);
        return hp;
    }

    /** External physicians share the table, because referral.referring_professional_id refers to it. */
    @Override
    List<HealthcareProfessional> findAll() {
        return findAll("SELECT * FROM healthcare_professional WHERE professional_id NOT IN "
                + "(SELECT user_id FROM user_role WHERE role = 'EXTERNAL_PHYSICIAN') ORDER BY rowid");
    }

    @Override
    void saveLinks(HealthcareProfessional hp) throws SQLException {
        saveRole(db, hp.getProfessionalId(), hp.getRole());
        for (Specialty s : hp.getSpecialties()) {
            db.execute("INSERT INTO professional_specialty VALUES (?, ?)", hp.getProfessionalId(), s.getName());
        }
        for (ClinicLocation loc : hp.getLocations()) {
            db.execute("INSERT INTO professional_location VALUES (?, ?)", hp.getProfessionalId(), loc.getLocationId());
        }
    }

    @Override
    void deleteLinks(HealthcareProfessional hp) throws SQLException {
        db.execute("DELETE FROM professional_specialty WHERE professional_id = ?", hp.getProfessionalId());
        db.execute("DELETE FROM professional_location WHERE professional_id = ?", hp.getProfessionalId());
    }

    private static void readRole(Database db, String userId, User user) {
        db.query("SELECT role FROM user_role WHERE user_id = ?", r -> Role.valueOf(r.getString(1)), userId)
                .forEach(user::setRole);
    }

    static void saveRole(Database db, String userId, Role role) throws SQLException {
        db.execute("INSERT OR REPLACE INTO user_role VALUES (?, ?)", userId, role);
    }
}
