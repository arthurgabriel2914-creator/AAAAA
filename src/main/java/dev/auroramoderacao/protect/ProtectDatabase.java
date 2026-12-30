package dev.auroramoderacao.protect;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;

/**
 * Banco SQLite do AuroraProtect. Toda leitura/escrita roda em UMA thread propria,
 * entao a conexao nunca e usada em paralelo e o servidor nunca trava esperando o disco.
 */
public final class ProtectDatabase {

    @FunctionalInterface
    public interface SqlTask<T> {
        T run() throws Exception;
    }

    private static final String[] SCHEMA = {
            "CREATE TABLE IF NOT EXISTS vp_user (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE COLLATE NOCASE, uuid TEXT)",
            "CREATE INDEX IF NOT EXISTS idx_vp_user_uuid ON vp_user(uuid)",
            "CREATE TABLE IF NOT EXISTS vp_world (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE)",
            "CREATE TABLE IF NOT EXISTS vp_data (id INTEGER PRIMARY KEY AUTOINCREMENT, data TEXT NOT NULL UNIQUE, mat TEXT NOT NULL)",
            "CREATE TABLE IF NOT EXISTS vp_block (id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER NOT NULL, uid INTEGER NOT NULL, wid INTEGER NOT NULL,"
                    + " x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL, action INTEGER NOT NULL, old_id INTEGER NOT NULL, new_id INTEGER NOT NULL,"
                    + " rolled INTEGER NOT NULL DEFAULT 0)",
            "CREATE INDEX IF NOT EXISTS idx_vp_block_pos ON vp_block(wid, x, z, y, time)",
            "CREATE INDEX IF NOT EXISTS idx_vp_block_time ON vp_block(time)",
            "CREATE INDEX IF NOT EXISTS idx_vp_block_user ON vp_block(uid, time)",
            "CREATE TABLE IF NOT EXISTS vp_item (id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER NOT NULL, uid INTEGER NOT NULL, wid INTEGER NOT NULL,"
                    + " x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL, action INTEGER NOT NULL, mat TEXT NOT NULL, amount INTEGER NOT NULL,"
                    + " item BLOB, rolled INTEGER NOT NULL DEFAULT 0)",
            "CREATE INDEX IF NOT EXISTS idx_vp_item_pos ON vp_item(wid, x, z, y, time)",
            "CREATE INDEX IF NOT EXISTS idx_vp_item_time ON vp_item(time)",
            "CREATE INDEX IF NOT EXISTS idx_vp_item_user ON vp_item(uid, time)",
            "CREATE TABLE IF NOT EXISTS vp_kill (id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER NOT NULL, uid INTEGER NOT NULL, wid INTEGER NOT NULL,"
                    + " x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL, victim TEXT, detail TEXT)",
            "CREATE INDEX IF NOT EXISTS idx_vp_kill_time ON vp_kill(time)",
            "CREATE INDEX IF NOT EXISTS idx_vp_kill_user ON vp_kill(uid, time)",
            "CREATE TABLE IF NOT EXISTS vp_chat (id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER NOT NULL, uid INTEGER NOT NULL, wid INTEGER NOT NULL,"
                    + " x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL, message TEXT)",
            "CREATE INDEX IF NOT EXISTS idx_vp_chat_time ON vp_chat(time)",
            "CREATE INDEX IF NOT EXISTS idx_vp_chat_user ON vp_chat(uid, time)",
            "CREATE TABLE IF NOT EXISTS vp_command (id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER NOT NULL, uid INTEGER NOT NULL, wid INTEGER NOT NULL,"
                    + " x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL, command TEXT)",
            "CREATE INDEX IF NOT EXISTS idx_vp_command_time ON vp_command(time)",
            "CREATE INDEX IF NOT EXISTS idx_vp_command_user ON vp_command(uid, time)",
            "CREATE TABLE IF NOT EXISTS vp_session (id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER NOT NULL, uid INTEGER NOT NULL, wid INTEGER NOT NULL,"
                    + " x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL, action INTEGER NOT NULL, ip TEXT)",
            "CREATE INDEX IF NOT EXISTS idx_vp_session_time ON vp_session(time)",
            "CREATE INDEX IF NOT EXISTS idx_vp_session_user ON vp_session(uid, time)"
    };

    private static final int MAX_FLUSH = 50_000;

    private final AuroraProtect core;
    private final File file;
    private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "AuroraProtect-DB");
        t.setDaemon(true);
        return t;
    });
    private final Queue<Entry> queue = new ConcurrentLinkedQueue<>();

    // caches: so usados na thread do banco
    private final Map<String, Integer> users = new HashMap<>();
    private final Map<String, Integer> worlds = new HashMap<>();
    private final Map<String, Integer> datas = new HashMap<>();

    private Connection conn;
    private PreparedStatement psBlock;
    private PreparedStatement psItem;
    private PreparedStatement psKill;
    private PreparedStatement psChat;
    private PreparedStatement psCmd;
    private PreparedStatement psSession;
    private volatile boolean closed;

    public ProtectDatabase(AuroraProtect core, File file) {
        this.core = core;
        this.file = file;
    }

    // ------------------------------------------------------------------ ciclo de vida

    public boolean open() {
        try {
            Class.forName("org.sqlite.JDBC");
            File dir = file.getAbsoluteFile().getParentFile();
            if (dir != null && !dir.exists() && !dir.mkdirs()) {
                throw new SQLException("nao foi possivel criar " + dir);
            }
            conn = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
            try (Statement st = conn.createStatement()) {
                st.execute("PRAGMA journal_mode=WAL");
                st.execute("PRAGMA synchronous=NORMAL");
                for (String sql : SCHEMA) st.execute(sql);
            }
            psBlock = conn.prepareStatement("INSERT INTO vp_block(time,uid,wid,x,y,z,action,old_id,new_id) VALUES(?,?,?,?,?,?,?,?,?)");
            psItem = conn.prepareStatement("INSERT INTO vp_item(time,uid,wid,x,y,z,action,mat,amount,item) VALUES(?,?,?,?,?,?,?,?,?,?)");
            psKill = conn.prepareStatement("INSERT INTO vp_kill(time,uid,wid,x,y,z,victim,detail) VALUES(?,?,?,?,?,?,?,?)");
            psChat = conn.prepareStatement("INSERT INTO vp_chat(time,uid,wid,x,y,z,message) VALUES(?,?,?,?,?,?,?)");
            psCmd = conn.prepareStatement("INSERT INTO vp_command(time,uid,wid,x,y,z,command) VALUES(?,?,?,?,?,?,?)");
            psSession = conn.prepareStatement("INSERT INTO vp_session(time,uid,wid,x,y,z,action,ip) VALUES(?,?,?,?,?,?,?,?)");
            return true;
        } catch (Exception ex) {
            core.plugin().getLogger().log(Level.SEVERE,
                    "AuroraProtect: nao foi possivel abrir o banco (o driver SQLite do Paper e necessario)", ex);
            return false;
        }
    }

    /** Grava o que sobrou e fecha. Chamado no onDisable (thread principal). */
    public void close() {
        if (closed) return;
        closed = true;
        try {
            exec.submit(() -> {
                try {
                    flush();
                } catch (Exception ex) {
                    core.plugin().getLogger().log(Level.WARNING, "AuroraProtect: falha no flush final", ex);
                }
                try {
                    if (conn != null) conn.close();
                } catch (SQLException ignored) {
                    // ja fechando
                }
            }).get(15, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception ex) {
            core.plugin().getLogger().log(Level.WARNING, "AuroraProtect: falha ao fechar o banco", ex);
        }
        exec.shutdown();
    }

    public void enqueue(Entry e) {
        if (!closed) queue.add(e);
    }

    public int queued() {
        return queue.size();
    }

    /** Pede um flush em segundo plano. */
    public void requestFlush() {
        if (closed || queue.isEmpty()) return;
        exec.execute(() -> {
            try {
                flush();
            } catch (Exception ex) {
                core.plugin().getLogger().log(Level.WARNING, "AuroraProtect: falha ao gravar registros", ex);
            }
        });
    }

    /** Roda uma tarefa na thread do banco, depois de gravar a fila pendente (leituras sempre atuais). */
    public <T> CompletableFuture<T> submit(SqlTask<T> task) {
        CompletableFuture<T> f = new CompletableFuture<>();
        if (closed) {
            f.completeExceptionally(new IllegalStateException("banco fechado"));
            return f;
        }
        exec.execute(() -> {
            try {
                flush();
                f.complete(task.run());
            } catch (Throwable t) {
                f.completeExceptionally(t);
            }
        });
        return f;
    }

    // ------------------------------------------------------------------ escrita

    private void flush() throws SQLException {
        if (queue.isEmpty()) return;
        conn.setAutoCommit(false);
        int[] counts = new int[Category.values().length];
        try {
            Entry e;
            int n = 0;
            while (n < MAX_FLUSH && (e = queue.poll()) != null) {
                write(e, counts);
                n++;
            }
            psBlock.executeBatch();
            psItem.executeBatch();
            psKill.executeBatch();
            psChat.executeBatch();
            psCmd.executeBatch();
            psSession.executeBatch();
            conn.commit();
            for (Category c : Category.values()) {
                if (counts[c.ordinal()] > 0) core.addCount(c, counts[c.ordinal()]);
            }
        } catch (SQLException ex) {
            try {
                conn.rollback();
            } catch (SQLException ignored) {
                // nada a fazer
            }
            throw ex;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    private static int pos(PreparedStatement ps, Entry e, int uid, int wid) throws SQLException {
        ps.setLong(1, e.time());
        ps.setInt(2, uid);
        ps.setInt(3, wid);
        ps.setInt(4, e.x());
        ps.setInt(5, e.y());
        ps.setInt(6, e.z());
        return 7;
    }

    private void write(Entry e, int[] counts) throws SQLException {
        int uid = user(e.user(), e.uuid());
        int wid = world(e.world());
        if (e instanceof Entry.BlockLog b) {
            int i = pos(psBlock, e, uid, wid);
            psBlock.setInt(i++, b.action());
            psBlock.setInt(i++, data(b.oldData()));
            psBlock.setInt(i, data(b.newData()));
            psBlock.addBatch();
            counts[Category.BLOCK.ordinal()]++;
        } else if (e instanceof Entry.ItemLog it) {
            int i = pos(psItem, e, uid, wid);
            psItem.setInt(i++, it.action());
            psItem.setString(i++, it.material());
            psItem.setInt(i++, it.amount());
            psItem.setBytes(i, it.item());
            psItem.addBatch();
            counts[Category.CONTAINER.ordinal()]++;
        } else if (e instanceof Entry.KillLog k) {
            int i = pos(psKill, e, uid, wid);
            psKill.setString(i++, k.victim());
            psKill.setString(i, k.detail());
            psKill.addBatch();
            counts[Category.KILL.ordinal()]++;
        } else if (e instanceof Entry.ChatLog c) {
            int i = pos(psChat, e, uid, wid);
            psChat.setString(i, c.message());
            psChat.addBatch();
            counts[Category.CHAT.ordinal()]++;
        } else if (e instanceof Entry.CommandLog c) {
            int i = pos(psCmd, e, uid, wid);
            psCmd.setString(i, c.command());
            psCmd.addBatch();
            counts[Category.COMMAND.ordinal()]++;
        } else if (e instanceof Entry.SessionLog s) {
            int i = pos(psSession, e, uid, wid);
            psSession.setInt(i++, s.action());
            psSession.setString(i, s.ip());
            psSession.addBatch();
            counts[Category.SESSION.ordinal()]++;
        }
    }

    private int user(String name, UUID uuid) throws SQLException {
        String key = name.toLowerCase(Locale.ROOT);
        Integer id = users.get(key);
        if (id != null) return id;
        try (PreparedStatement ps = conn.prepareStatement("INSERT OR IGNORE INTO vp_user(name, uuid) VALUES(?, ?)")) {
            ps.setString(1, name);
            ps.setString(2, uuid == null ? null : uuid.toString());
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM vp_user WHERE name = ?")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                id = rs.getInt(1);
            }
        }
        users.put(key, id);
        return id;
    }

    private int world(String name) throws SQLException {
        Integer id = worlds.get(name);
        if (id != null) return id;
        try (PreparedStatement ps = conn.prepareStatement("INSERT OR IGNORE INTO vp_world(name) VALUES(?)")) {
            ps.setString(1, name);
            ps.executeUpdate();
        }
        id = findWorld(name);
        return id == null ? 0 : id;
    }

    private Integer findWorld(String name) throws SQLException {
        Integer id = worlds.get(name);
        if (id != null) return id;
        try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM vp_world WHERE name = ?")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                id = rs.getInt(1);
            }
        }
        worlds.put(name, id);
        return id;
    }

    private int data(String data) throws SQLException {
        Integer id = datas.get(data);
        if (id != null) return id;
        int br = data.indexOf('[');
        String mat = br < 0 ? data : data.substring(0, br);
        try (PreparedStatement ps = conn.prepareStatement("INSERT OR IGNORE INTO vp_data(data, mat) VALUES(?, ?)")) {
            ps.setString(1, data);
            ps.setString(2, mat);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM vp_data WHERE data = ?")) {
            ps.setString(1, data);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                id = rs.getInt(1);
            }
        }
        if (datas.size() > 50_000) datas.clear();
        datas.put(data, id);
        return id;
    }

    // ------------------------------------------------------------------ busca

    private static final class Where {
        final StringBuilder sql = new StringBuilder(" WHERE 1=1");
        final List<Object> args = new ArrayList<>();
    }

    private static String csv(List<? extends Number> nums) {
        StringBuilder sb = new StringBuilder();
        for (Number n : nums) {
            if (sb.length() > 0) sb.append(',');
            sb.append(n.longValue());
        }
        return sb.toString();
    }

    private static String marks(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(i == 0 ? "?" : ",?");
        return sb.toString();
    }

    /** Resolve nomes em ids (inclui nomes antigos da mesma conta). null = nenhum usuario conhecido. */
    private List<Integer> resolveUsers(List<String> names) throws SQLException {
        List<Integer> out = new ArrayList<>();
        for (String name : names) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id FROM vp_user WHERE name = ? OR (uuid IS NOT NULL AND uuid IN "
                            + "(SELECT uuid FROM vp_user WHERE name = ? AND uuid IS NOT NULL))")) {
                ps.setString(1, name);
                ps.setString(2, name);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) out.add(rs.getInt(1));
                }
            }
        }
        return out;
    }

    /** Monta o WHERE. Retorna null quando nada pode combinar. */
    private Where where(Query q, Category cat) throws SQLException {
        Where w = new Where();
        List<Long> ids = cat == Category.BLOCK ? q.blockIds : cat == Category.CONTAINER ? q.itemIds : null;
        if (ids != null) {
            if (ids.isEmpty()) return null;
            w.sql.append(" AND b.id IN (").append(csv(ids)).append(")");
        }
        if (q.since > 0) {
            w.sql.append(" AND b.time >= ?");
            w.args.add(q.since);
        }
        if (!q.users.isEmpty()) {
            List<Integer> uids = resolveUsers(q.users);
            if (uids.isEmpty()) return null;
            w.sql.append(" AND b.uid IN (").append(csv(uids)).append(")");
        }
        if (q.world != null) {
            Integer wid = findWorld(q.world);
            if (wid == null) return null;
            w.sql.append(" AND b.wid = ").append(wid);
            if (q.radius >= 0) {
                w.sql.append(" AND b.x BETWEEN ").append(q.cx - q.radius).append(" AND ").append(q.cx + q.radius);
                w.sql.append(" AND b.y BETWEEN ").append(q.cy - q.radius).append(" AND ").append(q.cy + q.radius);
                w.sql.append(" AND b.z BETWEEN ").append(q.cz - q.radius).append(" AND ").append(q.cz + q.radius);
            }
        }
        if (cat == Category.BLOCK) {
            if (q.blockActions != null) {
                w.sql.append(" AND b.action IN (").append(csv(new ArrayList<>(q.blockActions))).append(")");
            }
            if (!q.include.isEmpty()) {
                w.sql.append(" AND (od.mat IN (").append(marks(q.include.size())).append(") OR nd.mat IN (")
                        .append(marks(q.include.size())).append("))");
                w.args.addAll(q.include);
                w.args.addAll(q.include);
            }
            if (!q.exclude.isEmpty()) {
                w.sql.append(" AND od.mat NOT IN (").append(marks(q.exclude.size())).append(") AND nd.mat NOT IN (")
                        .append(marks(q.exclude.size())).append(")");
                w.args.addAll(q.exclude);
                w.args.addAll(q.exclude);
            }
        } else if (cat == Category.CONTAINER) {
            if (q.dir >= 0) w.sql.append(" AND b.action = ").append(q.dir);
            if (!q.include.isEmpty()) {
                w.sql.append(" AND b.mat IN (").append(marks(q.include.size())).append(")");
                w.args.addAll(q.include);
            }
            if (!q.exclude.isEmpty()) {
                w.sql.append(" AND b.mat NOT IN (").append(marks(q.exclude.size())).append(")");
                w.args.addAll(q.exclude);
            }
        } else if (cat == Category.SESSION && q.dir >= 0) {
            w.sql.append(" AND b.action = ").append(q.dir);
        }
        if ((cat == Category.BLOCK || cat == Category.CONTAINER) && q.rolled != null) {
            w.sql.append(" AND b.rolled = ").append(q.rolled);
        }
        return w;
    }

    private static String from(Category cat) {
        String base = " FROM " + cat.table + " b JOIN vp_user u ON u.id = b.uid JOIN vp_world w ON w.id = b.wid";
        if (cat == Category.BLOCK) {
            base += " JOIN vp_data od ON od.id = b.old_id JOIN vp_data nd ON nd.id = b.new_id";
        }
        return base;
    }

    private static String columns(Category cat, boolean withItem) {
        String common = "b.id, b.time, u.name, w.name, b.x, b.y, b.z";
        return switch (cat) {
            case BLOCK -> common + ", b.action, od.data, nd.data, b.rolled";
            case CONTAINER -> common + ", b.action, b.mat, b.amount, b.rolled" + (withItem ? ", b.item" : "");
            case KILL -> common + ", b.victim, b.detail";
            case CHAT -> common + ", b.message";
            case COMMAND -> common + ", b.command";
            case SESSION -> common + ", b.action, b.ip";
        };
    }

    private static void bind(PreparedStatement ps, List<Object> args) throws SQLException {
        for (int i = 0; i < args.size(); i++) ps.setObject(i + 1, args.get(i));
    }

    /** Busca registros (mais novos primeiro). Rodar dentro de submit(). */
    public List<Result> search(Query q, Category cat, int limit, boolean withItem) throws SQLException {
        Where w = where(q, cat);
        if (w == null) return new ArrayList<>();
        String sql = "SELECT " + columns(cat, withItem) + from(cat) + w.sql + " ORDER BY b.time DESC, b.id DESC LIMIT " + Math.max(1, limit);
        List<Result> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bind(ps, w.args);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long id = rs.getLong(1);
                    long time = rs.getLong(2);
                    String user = rs.getString(3);
                    String world = rs.getString(4);
                    int x = rs.getInt(5);
                    int y = rs.getInt(6);
                    int z = rs.getInt(7);
                    out.add(switch (cat) {
                        case BLOCK -> new Result(cat, id, time, user, world, x, y, z, rs.getInt(8),
                                rs.getString(9), rs.getString(10), 0, null, rs.getInt(11) == 1);
                        case CONTAINER -> new Result(cat, id, time, user, world, x, y, z, rs.getInt(8),
                                rs.getString(9), null, rs.getInt(10), withItem ? rs.getBytes(12) : null, rs.getInt(11) == 1);
                        case KILL -> new Result(cat, id, time, user, world, x, y, z, 0,
                                rs.getString(8), rs.getString(9), 0, null, false);
                        case CHAT, COMMAND -> new Result(cat, id, time, user, world, x, y, z, 0,
                                rs.getString(8), null, 0, null, false);
                        case SESSION -> new Result(cat, id, time, user, world, x, y, z, rs.getInt(8),
                                rs.getString(9), null, 0, null, false);
                    });
                }
            }
        }
        return out;
    }

    /** Busca padrao: blocos + containers misturados por data, ou uma categoria. */
    public List<Result> searchMixed(Query q) throws SQLException {
        if (q.category != null) return search(q, q.category, q.limit, false);
        List<Result> all = new ArrayList<>(search(q, Category.BLOCK, q.limit, false));
        all.addAll(search(q, Category.CONTAINER, q.limit, false));
        all.sort(Comparator.comparingLong(Result::time).reversed());
        return all.size() > q.limit ? new ArrayList<>(all.subList(0, q.limit)) : all;
    }

    public int count(Query q, Category cat) throws SQLException {
        Where w = where(q, cat);
        if (w == null) return 0;
        try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*)" + from(cat) + w.sql)) {
            bind(ps, w.args);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public void markRolled(Category cat, List<Long> ids, int value) throws SQLException {
        for (int from = 0; from < ids.size(); from += 500) {
            List<Long> part = ids.subList(from, Math.min(ids.size(), from + 500));
            try (Statement st = conn.createStatement()) {
                st.executeUpdate("UPDATE " + cat.table + " SET rolled = " + value + " WHERE id IN (" + csv(part) + ")");
            }
        }
    }

    public long[] counts() throws SQLException {
        Category[] cats = Category.values();
        long[] out = new long[cats.length];
        try (Statement st = conn.createStatement()) {
            for (Category c : cats) {
                try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + c.table)) {
                    out[c.ordinal()] = rs.next() ? rs.getLong(1) : 0;
                }
            }
        }
        return out;
    }

    /** Apaga registros mais antigos que "before". Retorna quantos foram removidos. */
    public int purge(long before) throws SQLException {
        int total = 0;
        try (Statement st = conn.createStatement()) {
            for (Category c : Category.values()) {
                total += st.executeUpdate("DELETE FROM " + c.table + " WHERE time < " + before);
            }
            if (total > 0) {
                st.execute("VACUUM");
            }
        }
        return total;
    }
}
