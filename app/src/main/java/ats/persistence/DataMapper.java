package ats.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Data Mapper (Fowler): moves one class of domain objects between memory and its table. Domain classes have no SQL.
 * A subclass gives the table name, the row of an object (Identity Field first, Foreign Key Mapping for the objects it
 * refers to) and how to rebuild an object. Many-to-many links use Association Table Mapping in saveLinks().
 */
abstract class DataMapper<T> {
    protected final Database db;
    protected final IdentityMap loaded;
    private final String table;

    DataMapper(Database db, IdentityMap loaded, String table) {
        this.db = db;
        this.loaded = loaded;
        this.table = table;
    }

    /** Column name to value; the first column is the primary key. */
    abstract Map<String, Object> toRow(T entity);

    abstract T fromRow(ResultSet rs) throws SQLException;

    void saveLinks(T entity) throws SQLException {
    }

    void deleteLinks(T entity) throws SQLException {
    }

    void insert(T entity) throws SQLException {
        Map<String, Object> row = toRow(entity);
        db.execute("INSERT INTO " + table + " (" + String.join(", ", row.keySet()) + ") VALUES ("
                + String.join(", ", Collections.nCopies(row.size(), "?")) + ")", row.values().toArray());
        saveLinks(entity);
    }

    void update(T entity) throws SQLException {
        Map<String, Object> row = toRow(entity);
        String key = row.keySet().iterator().next();
        Object id = row.remove(key);
        if (!row.isEmpty()) {
            StringJoiner columns = new StringJoiner(", ");
            row.keySet().forEach(c -> columns.add(c + " = ?"));
            Object[] values = new Object[row.size() + 1];
            row.values().toArray(values);
            values[row.size()] = id;
            db.execute("UPDATE " + table + " SET " + columns + " WHERE " + key + " = ?", values);
        }
        deleteLinks(entity);
        saveLinks(entity);
    }

    void delete(T entity) throws SQLException {
        Map<String, Object> row = toRow(entity);
        String key = row.keySet().iterator().next();
        deleteLinks(entity);
        db.execute("DELETE FROM " + table + " WHERE " + key + " = ?", row.get(key));
    }

    /** Reads the whole table in the order the rows were added, and fills the Identity Map. */
    List<T> findAll() {
        return findAll("SELECT * FROM " + table + " ORDER BY rowid");
    }

    /** The first column of the query must be the primary key. */
    protected List<T> findAll(String sql) {
        return db.query(sql, rs -> {
            T entity = fromRow(rs);
            loaded.put(entity, rs.getString(1));
            return entity;
        });
    }

    /** The objects of class "type" that an association table links to the owner. */
    protected <L> Collection<L> findLinks(Class<L> type, String linkTable, String ownerColumn, String linkColumn, String ownerId) {
        return db.query("SELECT " + linkColumn + " FROM " + linkTable + " WHERE " + ownerColumn + " = ? ORDER BY rowid",
                rs -> loaded.get(type, rs.getString(1)), ownerId);
    }

    /** Builds a row from column, value, column, value... */
    protected static Map<String, Object> row(Object... columnsAndValues) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < columnsAndValues.length; i += 2) {
            row.put((String) columnsAndValues[i], columnsAndValues[i + 1]);
        }
        return row;
    }

    protected static LocalDate date(ResultSet rs, String column) throws SQLException {
        String s = rs.getString(column);
        return s == null ? null : LocalDate.parse(s);
    }

    protected static LocalTime time(ResultSet rs, String column) throws SQLException {
        String s = rs.getString(column);
        return s == null ? null : LocalTime.parse(s);
    }
}
