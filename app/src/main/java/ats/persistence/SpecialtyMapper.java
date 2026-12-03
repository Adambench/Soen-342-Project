package ats.persistence;

import ats.domain.Specialty;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

class SpecialtyMapper extends DataMapper<Specialty> {
    SpecialtyMapper(Database db, IdentityMap loaded) {
        super(db, loaded, "specialty");
    }

    @Override
    Map<String, Object> toRow(Specialty s) {
        return row("name", s.getName());
    }

    @Override
    Specialty fromRow(ResultSet rs) throws SQLException {
        return new Specialty(rs.getString("name"));
    }
}
