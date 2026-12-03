package ats.persistence;

import ats.domain.Activity;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

/** Activities are only ever added; the database numbers them. */
class ActivityMapper extends DataMapper<Activity> {
    ActivityMapper(Database db, IdentityMap loaded) {
        super(db, loaded, "activity");
    }

    @Override
    Map<String, Object> toRow(Activity a) {
        return row("date", a.getDate(), "time", a.getTime(), "user_id", a.getUserId(),
                "action", a.getAction(), "subject_id", a.getSubjectId(), "related_id", a.getRelatedId(), "description", a.getDescription());
    }

    @Override
    Activity fromRow(ResultSet rs) throws SQLException {
        return new Activity(date(rs, "date"), time(rs, "time"), rs.getString("user_id"), rs.getString("action"),
                rs.getString("subject_id"), rs.getString("related_id"), rs.getString("description"));
    }
}
