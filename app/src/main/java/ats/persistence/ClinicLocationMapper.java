package ats.persistence;

import ats.domain.ClinicLocation;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

class ClinicLocationMapper extends DataMapper<ClinicLocation> {
    ClinicLocationMapper(Database db, IdentityMap loaded) {
        super(db, loaded, "clinic_location");
    }

    @Override
    Map<String, Object> toRow(ClinicLocation loc) {
        return row("location_id", loc.getLocationId(), "name", loc.getName(), "address", loc.getAddress());
    }

    @Override
    ClinicLocation fromRow(ResultSet rs) throws SQLException {
        return new ClinicLocation(rs.getString("location_id"), rs.getString("name"), rs.getString("address"));
    }
}
