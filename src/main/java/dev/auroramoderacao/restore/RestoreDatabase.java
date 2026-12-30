package dev.auroramoderacao.restore;

import dev.auroramoderacao.protect.ProtectDatabase.SqlTask;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;

/** Banco SQLite do AuroraRestore (thread propria, nunca trava o servidor). */
public final class RestoreDatabase {

    public record Known(UUID uuid, String name) {
    }

    private final AuroraRestore core;
    private final File file;
    private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "AuroraRestore-DB");
        t.setDaemon(true);
        return t;
    });
    private Connection conn;
    private volatile boolean closed;

    public RestoreDatabase(AuroraRestore core, File file) {
        this.core = core;
        this.file = file;
    }

    public boolean open() {
        try {
            Class.forName("org.sqlite.JDBC");
            File dir = file.getAbsoluteFile().getParentFile();
            if (dir != null && !dir.exists() && !dir.mkdirs()) throw new SQLException("nao foi possivel criar " + dir);
            conn = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
            try (Statement st = conn.createStatement()) {
                st.execute("PRAGMA journal_mode=WAL");
                st.execute("PRAGMA synchronous=NORMAL");
                st.execute("CREATE TABLE IF NOT EXISTS vr_backup (id INTEGER PRIMARY KEY AUTOINCREMENT, uuid TEXT NOT NULL, name TEXT NOT NULL,"
                        + " reason TEXT NOT NULL, time INTEGER NOT NULL, world TEXT, x INTEGER, y INTEGER, z INTEGER, cause TEXT,"
                        + " item_count INTEGER NOT NULL, items BLOB NOT NULL)");
                st.execute("CREATE INDEX IF NOT EXISTS idx_vr_uuid ON vr_backup(uuid, reason, id)");
                st.execute("CREATE INDEX IF NOT EXISTS idx_vr_time ON vr_backup(time)");
                st.execute("CREATE INDEX IF NOT EXISTS idx_vr_name ON vr_backup(name COLLATE NOCASE)");
            }
            return true;
        } catch (Exception ex) {
            core.plugin().getLogger().log(Level.SEVERE,
                    "AuroraRestore: nao foi possivel abrir o banco (o driver SQLite do Paper e necessario)", ex);
            return false;
        }
    }

    public void close() {
        if (closed) return;
        closed = true;
        try {
            exec.submit(() -> {
                try {
                    if (conn != null) conn.close();
                } catch (SQLException ignored) {
                    // fechando
                }
            }).get(15, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception ex) {
            core.plugin().getLogger().log(Level.WARNING, "AuroraRestore: falha ao fechar o banco", ex);
        }
        exec.shutdown();
    }

    public <T> CompletableFuture<T> submit(SqlTask<T> task) {
        CompletableFuture<T> f = new CompletableFuture<>();
        if (closed) {
            f.completeExceptionally(new IllegalStateException("banco fechado"));
            return f;
        }
        exec.execute(() -> {
            try {
                f.complete(task.run());
            } catch (Throwable t) {
                f.completeExceptionally(t);
            }
        });
        return f;
    }

    // ------------------------------------------------------------------ escrita

    public void insert(UUID uuid, String name, String reason, long time, String world, int x, int y, int z,
                       String cause, int itemCount, byte[] items, int reasonLimit, int totalLimit) {
        submit(() -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO vr_backup(uuid,name,reason,time,world,x,y,z,cause,item_count,items) VALUES(?,?,?,?,?,?,?,?,?,?,?)")) {
                ps.setString(1, uuid.toString());
                ps.setString(2, name);
                ps.setString(3, reason);
                ps.setLong(4, time);
                ps.setString(5, world);
                ps.setInt(6, x);
                ps.setInt(7, y);
                ps.setInt(8, z);
                ps.setString(9, cause);
                ps.setInt(10, itemCount);
                ps.setBytes(11, items);
                ps.executeUpdate();
            }
            if (reasonLimit > 0) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM vr_backup WHERE uuid = ? AND reason = ? AND id NOT IN "
                                + "(SELECT id FROM vr_backup WHERE uuid = ? AND reason = ? ORDER BY id DESC LIMIT ?)")) {
                    ps.setString(1, uuid.toString());
                    ps.setString(2, reason);
                    ps.setString(3, uuid.toString());
                    ps.setString(4, reason);
                    ps.setInt(5, reasonLimit);
                    ps.executeUpdate();
                }
            }
            if (totalLimit > 0) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM vr_backup WHERE uuid = ? AND id NOT IN "
                                + "(SELECT id FROM vr_backup WHERE uuid = ? ORDER BY id DESC LIMIT ?)")) {
                    ps.setString(1, uuid.toString());
                    ps.setString(2, uuid.toString());
                    ps.setInt(3, totalLimit);
                    ps.executeUpdate();
                }
            }
            return null;
        }).exceptionally(ex -> {
            core.plugin().getLogger().log(Level.WARNING, "AuroraRestore: falha ao gravar backup", ex);
            return null;
        });
    }

    // ------------------------------------------------------------------ leitura (rodar via submit)

    private static BackupInfo map(ResultSet rs) throws SQLException {
        return new BackupInfo(rs.getLong(1), UUID.fromString(rs.getString(2)), rs.getString(3), rs.getString(4),
                rs.getLong(5), rs.getString(6), rs.getInt(7), rs.getInt(8), rs.getInt(9), rs.getString(10), rs.getInt(11));
    }

    private static final String COLS = "id, uuid, name, reason, time, world, x, y, z, cause, item_count";

    public List<BackupInfo> list(UUID uuid, String reason, int limit) throws SQLException {
        String sql = "SELECT " + COLS + " FROM vr_backup WHERE uuid = ?" + (reason == null ? "" : " AND reason = ?")
                + " ORDER BY id DESC LIMIT " + Math.max(1, limit);
        List<BackupInfo> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            if (reason != null) ps.setString(2, reason);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(map(rs));
            }
        }
        return out;
    }

    public BackupInfo latest(UUID uuid, String reason) throws SQLException {
        List<BackupInfo> l = list(uuid, reason, 1);
        return l.isEmpty() ? null : l.get(0);
    }

    public Map<String, Integer> counts(UUID uuid) throws SQLException {
        Map<String, Integer> out = new LinkedHashMap<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT reason, COUNT(*) FROM vr_backup WHERE uuid = ? GROUP BY reason")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.put(rs.getString(1), rs.getInt(2));
            }
        }
        return out;
    }

    public byte[] items(long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT items FROM vr_backup WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getBytes(1) : null;
            }
        }
    }

    public Known findByName(String name) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT uuid, name FROM vr_backup WHERE name = ? COLLATE NOCASE ORDER BY id DESC LIMIT 1")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new Known(UUID.fromString(rs.getString(1)), rs.getString(2)) : null;
            }
        }
    }

    public List<String> names() throws SQLException {
        List<String> out = new ArrayList<>();
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery("SELECT DISTINCT name FROM vr_backup")) {
            while (rs.next()) out.add(rs.getString(1));
        }
        return out;
    }

    public long total() throws SQLException {
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM vr_backup")) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    }

    public int cleanup(long before) throws SQLException {
        try (Statement st = conn.createStatement()) {
            int n = st.executeUpdate("DELETE FROM vr_backup WHERE time < " + before);
            if (n > 0) st.execute("VACUUM");
            return n;
        }
    }
}
