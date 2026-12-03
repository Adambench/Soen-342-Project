package ats.persistence;

import ats.domain.Resource;
import ats.domain.ResourceType;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

class ResourceMapper extends DataMapper<Resource> {
    ResourceMapper(Database db, IdentityMap loaded) {
        super(db, loaded, "resource");
    }

    @Override
    Map<String, Object> toRow(Resource r) {
        return row("resource_id", r.getResourceId(), "name", r.getName(), "type", r.getType());
    }

    /** The "resource in use" check is done by the ResourceCatalog; what is left are past links, which go too. */
    @Override
    void delete(Resource r) throws SQLException {
        db.execute("DELETE FROM service_resource WHERE resource_id = ?", r.getResourceId());
        db.execute("DELETE FROM appointment_resource WHERE resource_id = ?", r.getResourceId());
        super.delete(r);
    }

    @Override
    Resource fromRow(ResultSet rs) throws SQLException {
        return new Resource(rs.getString("resource_id"), rs.getString("name"), ResourceType.valueOf(rs.getString("type")));
    }
}
