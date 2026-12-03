package ats.persistence;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/** The connection to the SQLite file, and the JDBC code that all mappers share. */
public class Database implements AutoCloseable {

    @FunctionalInterface
    interface RowReader<T> {
        T read(ResultSet rs) throws SQLException;
    }

    @FunctionalInterface
    interface Work {
        void run() throws SQLException;
    }

    private final Connection connection;

    public Database(String filePath) {
        try {
            Path parent = Paths.get(filePath).toAbsolutePath().getParent();
            Files.createDirectories(parent);
            connection = DriverManager.getConnection("jdbc:sqlite:" + filePath);
            try (Statement st = connection.createStatement()) {
                st.execute("PRAGMA foreign_keys = ON");
                try (ResultSet old = st.executeQuery("SELECT 1 FROM sqlite_master WHERE name = 'id_sequence'")) {
                    if (old.next()) {
                        throw new PersistenceException("the database " + filePath
                                + " was made by an earlier version: delete it or use --db with another file", null);
                    }
                }
                st.executeUpdate(readSchema());
            }
        } catch (IOException | SQLException e) {
            throw new PersistenceException("cannot open the database " + filePath + ": " + e.getMessage(), e);
        }
    }

    private static String readSchema() throws IOException {
        try (InputStream in = Database.class.getResourceAsStream("/schema.sql")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** All or nothing. Foreign keys are checked at the end, so the order of the statements does not matter. */
    void inTransaction(Work work) throws SQLException {
        connection.setAutoCommit(false);
        try {
            execute("PRAGMA defer_foreign_keys = ON");
            work.run();
            connection.commit();
        } catch (SQLException | RuntimeException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    /** Dates, times and enums are written as their ISO text or name. */
    void execute(String sql, Object... values) throws SQLException {
        try (PreparedStatement ps = prepare(sql, values)) {
            ps.execute();
        }
    }

    <T> List<T> query(String sql, RowReader<T> reader, Object... values) {
        try (PreparedStatement ps = prepare(sql, values); ResultSet rs = ps.executeQuery()) {
            List<T> result = new ArrayList<>();
            while (rs.next()) {
                result.add(reader.read(rs));
            }
            return result;
        } catch (SQLException e) {
            throw new PersistenceException("cannot read the database: " + e.getMessage(), e);
        }
    }

    private PreparedStatement prepare(String sql, Object... values) throws SQLException {
        PreparedStatement ps = connection.prepareStatement(sql);
        for (int i = 0; i < values.length; i++) {
            Object v = values[i];
            ps.setObject(i + 1, v == null || v instanceof Number || v instanceof Boolean ? v : v.toString());
        }
        return ps;
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            throw new PersistenceException("cannot close the database: " + e.getMessage(), e);
        }
    }
}
