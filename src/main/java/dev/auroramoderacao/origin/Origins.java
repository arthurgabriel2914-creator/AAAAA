package dev.auroramoderacao.origin;

import dev.auroramoderacao.AuroraModeracao;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Origem dos itens. Itens que nao empilham guardam o historico neles mesmos (PDC).
 * Itens empilhaveis vao para um registro por jogador, para nao quebrar os stacks.
 */
public final class Origins {

    public record Record(long time, String type, String player, String world, int x, int y, int z,
                         String detail, int amount) {
    }

    private static final String SEP = "\u001f";
    private static final int MAX_HISTORY = 8;

    private final AuroraModeracao plugin;
    private final NamespacedKey historyKey;
    private final NamespacedKey idKey;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private Connection db;

    public Origins(AuroraModeracao plugin) {
        this.plugin = plugin;
        this.historyKey = NamespacedKey.fromString("auroraboreal:origem");
        this.idKey = NamespacedKey.fromString("auroraboreal:origem_id");
    }

    public void start() {
        long limit = System.currentTimeMillis() - plugin.getConfig().getLong("origem.dias", 30) * 86_400_000L;
        io.execute(() -> {
            try {
                plugin.getDataFolder().mkdirs();
                db = DriverManager.getConnection("jdbc:sqlite:" + new File(plugin.getDataFolder(), "origens.db"));
                try (Statement st = db.createStatement()) {
                    st.execute("CREATE TABLE IF NOT EXISTS log(t INTEGER, uuid TEXT, player TEXT, material TEXT, "
                            + "type TEXT, world TEXT, x INTEGER, y INTEGER, z INTEGER, detail TEXT, amount INTEGER)");
                    st.execute("CREATE INDEX IF NOT EXISTS log_idx ON log(uuid, material, t)");
                    st.execute("DELETE FROM log WHERE t < " + limit);
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.SEVERE, "Nao foi possivel abrir origens.db", e);
            }
        });
    }

    public void shutdown() {
        io.execute(() -> {
            try {
                if (db != null) db.close();
            } catch (SQLException ignored) {
            }
        });
        io.shutdown();
        try {
            io.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public static Record now(String type, Player p, Location loc, String detail, int amount) {
        return new Record(System.currentTimeMillis(), type, p == null ? "-" : p.getName(),
                loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ(), detail, amount);
    }

    public static boolean unique(ItemStack item) {
        return item != null && !item.getType().isAir() && item.getMaxStackSize() == 1;
    }

    /** Marca o item (se nao empilhar) e/ou grava no registro do jogador. */
    public void record(Player p, ItemStack item, Record r) {
        tag(item, r);
        if (p != null) log(p.getUniqueId(), item.getType().name(), r);
    }

    public void tag(ItemStack item, Record r) {
        if (!unique(item)) return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        List<String> lines = new ArrayList<>(Arrays.asList(
                meta.getPersistentDataContainer().getOrDefault(historyKey, PersistentDataType.STRING, "").split("\n")));
        lines.removeIf(String::isEmpty);
        lines.add(String.join(SEP, String.valueOf(r.time()), r.type(), r.player(), r.world(),
                String.valueOf(r.x()), String.valueOf(r.y()), String.valueOf(r.z()),
                r.detail().replace("\n", " "), String.valueOf(r.amount())));
        // a primeira linha e a origem verdadeira: nunca e descartada
        while (lines.size() > MAX_HISTORY) lines.remove(1);
        meta.getPersistentDataContainer().set(historyKey, PersistentDataType.STRING, String.join("\n", lines));
        if (!meta.getPersistentDataContainer().has(idKey, PersistentDataType.STRING)) {
            meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING,
                    UUID.randomUUID().toString().substring(0, 8));
        }
        item.setItemMeta(meta);
    }

    public List<Record> history(ItemStack item) {
        List<Record> out = new ArrayList<>();
        if (item == null || !item.hasItemMeta()) return out;
        String raw = item.getItemMeta().getPersistentDataContainer().get(historyKey, PersistentDataType.STRING);
        if (raw == null) return out;
        for (String line : raw.split("\n")) {
            String[] f = line.split(SEP, -1);
            if (f.length < 9) continue;
            out.add(new Record(Long.parseLong(f[0]), f[1], f[2], f[3], Integer.parseInt(f[4]),
                    Integer.parseInt(f[5]), Integer.parseInt(f[6]), f[7], Integer.parseInt(f[8])));
        }
        return out;
    }

    public String id(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
    }

    /** Quantos itens online tem o mesmo ID (mais de 1 = possivel duplicacao). */
    public int copies(String id) {
        int n = 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            for (ItemStack i : p.getInventory().getContents()) if (id.equals(id(i))) n++;
            for (ItemStack i : p.getEnderChest().getContents()) if (id.equals(id(i))) n++;
        }
        return n;
    }

    /** Junta registros iguais feitos no ultimo minuto. */
    public void log(UUID uuid, String material, Record r) {
        io.execute(() -> {
            if (db == null) return;
            try (PreparedStatement up = db.prepareStatement("UPDATE log SET amount = amount + ?, t = ?, x = ?, y = ?, z = ? "
                    + "WHERE uuid = ? AND material = ? AND type = ? AND world = ? AND detail = ? AND t > ?")) {
                bind(up, r.amount(), r.time(), r.x(), r.y(), r.z(), uuid.toString(), material, r.type(), r.world(),
                        r.detail(), r.time() - 60_000L);
                if (up.executeUpdate() > 0) return;
                try (PreparedStatement in = db.prepareStatement("INSERT INTO log VALUES(?,?,?,?,?,?,?,?,?,?,?)")) {
                    bind(in, r.time(), uuid.toString(), r.player(), material, r.type(), r.world(), r.x(), r.y(), r.z(),
                            r.detail(), r.amount());
                    in.executeUpdate();
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Erro ao gravar origem", e);
            }
        });
    }

    private static void bind(PreparedStatement st, Object... values) throws SQLException {
        for (int i = 0; i < values.length; i++) st.setObject(i + 1, values[i]);
    }

    public record Row(String material, Record record) {
    }

    /** Consulta fora da thread principal; material null = todos. */
    public void search(UUID uuid, String material, Consumer<List<Row>> callback) {
        io.execute(() -> {
            List<Row> out = new ArrayList<>();
            if (db != null) {
                try (PreparedStatement st = db.prepareStatement("SELECT * FROM log WHERE uuid = ? "
                        + "AND (? IS NULL OR material = ?) ORDER BY t DESC LIMIT 450")) {
                    bind(st, uuid.toString(), material, material);
                    try (ResultSet rs = st.executeQuery()) {
                        while (rs.next()) {
                            out.add(new Row(rs.getString("material"), new Record(rs.getLong("t"), rs.getString("type"),
                                    rs.getString("player"), rs.getString("world"), rs.getInt("x"), rs.getInt("y"),
                                    rs.getInt("z"), rs.getString("detail"), rs.getInt("amount"))));
                        }
                    }
                } catch (SQLException e) {
                    plugin.getLogger().log(Level.WARNING, "Erro ao consultar origem", e);
                }
            }
            if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> callback.accept(out));
        });
    }
}
