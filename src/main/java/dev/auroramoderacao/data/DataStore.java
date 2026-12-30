package dev.auroramoderacao.data;

import dev.auroramoderacao.AuroraModeracao;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

/** Armazenamento em data.yml (carrega no inicio, salva em segundo plano). */
public final class DataStore {

    /** Estado persistente do vanish de um jogador. */
    public static final class VanishState {
        public boolean on;
        public boolean visibleToStaff = true; // false = ninguem ve, nem staff
        public boolean pickup;
        public boolean fake;
    }

    private final AuroraModeracao plugin;
    private final File file;
    private volatile boolean dirty;
    private final Object ioLock = new Object();

    public final List<Punishment> punishments = new CopyOnWriteArrayList<>();
    public final AtomicInteger nextId = new AtomicInteger(1);
    public final Map<UUID, String> names = new ConcurrentHashMap<>();   // uuid -> ultimo nome
    public final Map<UUID, String> lastIp = new ConcurrentHashMap<>();  // uuid -> ultimo ip
    public final Map<UUID, Set<String>> ipHistory = new ConcurrentHashMap<>(); // uuid -> ips usados
    public final Set<UUID> exempt = ConcurrentHashMap.newKeySet();    // aurora.exempt visto no ultimo login
    public final Map<UUID, Integer> pesos = new ConcurrentHashMap<>(); // cargo visto no ultimo login
    public final Map<UUID, VanishState> vanish = new ConcurrentHashMap<>();
    public final Set<UUID> frozen = ConcurrentHashMap.newKeySet();
    public final Set<UUID> voiceMuted = ConcurrentHashMap.newKeySet();
    public final Set<UUID> trusted = ConcurrentHashMap.newKeySet();   // staff com bypass de protecao

    public DataStore(AuroraModeracao plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml");
    }

    public void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        nextId.set(Math.max(1, y.getInt("next-id", 1)));

        ConfigurationSection ps = y.getConfigurationSection("punishments");
        if (ps != null) {
            for (String key : ps.getKeys(false)) {
                ConfigurationSection s = ps.getConfigurationSection(key);
                if (s == null) continue;
                try {
                    Punishment p = Punishment.load(Integer.parseInt(key), s);
                    if (p != null) punishments.add(p);
                } catch (NumberFormatException ignored) {
                    // chave invalida
                }
            }
        }
        readUuidMap(y.getConfigurationSection("names"), names);
        readUuidMap(y.getConfigurationSection("last-ip"), lastIp);

        ConfigurationSection ws = y.getConfigurationSection("pesos");
        if (ws != null) {
            for (String key : ws.getKeys(false)) {
                try {
                    pesos.put(UUID.fromString(key), ws.getInt(key));
                } catch (IllegalArgumentException ignored) {
                    // uuid invalido
                }
            }
        }

        ConfigurationSection vs = y.getConfigurationSection("vanish");
        if (vs != null) {
            for (String key : vs.getKeys(false)) {
                try {
                    ConfigurationSection s = vs.getConfigurationSection(key);
                    if (s == null) continue;
                    VanishState st = new VanishState();
                    st.on = s.getBoolean("on");
                    st.visibleToStaff = s.getBoolean("staff-sees", true);
                    st.pickup = s.getBoolean("pickup");
                    st.fake = s.getBoolean("fake");
                    vanish.put(UUID.fromString(key), st);
                } catch (IllegalArgumentException ignored) {
                    // uuid invalido
                }
            }
        }
        readUuidSet(y.getStringList("frozen"), frozen);
        readUuidSet(y.getStringList("voice-muted"), voiceMuted);
        readUuidSet(y.getStringList("trusted"), trusted);
        readUuidSet(y.getStringList("exempt"), exempt);
        ConfigurationSection hist = y.getConfigurationSection("ip-history");
        if (hist != null) {
            for (String key : hist.getKeys(false)) {
                try {
                    for (String ip : hist.getStringList(key)) rememberIp(UUID.fromString(key), ip);
                } catch (IllegalArgumentException ignored) {
                    // uuid invalido
                }
            }
        }
        lastIp.forEach(this::rememberIp); // dados de versoes anteriores
    }

    public void rememberIp(UUID id, String ip) {
        if (ip == null || ip.isBlank()) return;
        Set<String> ips = ipHistory.computeIfAbsent(id, k -> ConcurrentHashMap.newKeySet());
        ips.add(ip);
        var it = ips.iterator();
        while (ips.size() > 20 && it.hasNext()) {
            if (!it.next().equals(ip)) it.remove();
        }
    }

    /** Outras contas que ja usaram algum IP em comum. */
    public List<UUID> alts(UUID id) {
        Set<String> mine = new java.util.HashSet<>(ipHistory.getOrDefault(id, Set.of()));
        mine.removeAll(plugin.getConfig().getStringList("alts.ignored-ips"));
        return ipHistory.entrySet().stream()
                .filter(e -> !e.getKey().equals(id) && !java.util.Collections.disjoint(mine, e.getValue()))
                .map(Map.Entry::getKey)
                .toList();
    }

    private static void readUuidMap(ConfigurationSection s, Map<UUID, String> out) {
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            try {
                out.put(UUID.fromString(k), s.getString(k, ""));
            } catch (IllegalArgumentException ignored) {
                // uuid invalido
            }
        }
    }

    private static void readUuidSet(List<String> in, Set<UUID> out) {
        for (String s : in) {
            try {
                out.add(UUID.fromString(s));
            } catch (IllegalArgumentException ignored) {
                // uuid invalido
            }
        }
    }

    public void markDirty() {
        dirty = true;
    }

    /** Serializa na thread principal e grava o arquivo fora dela. */
    public void saveAsyncIfDirty() {
        if (!dirty) return;
        dirty = false;
        String yaml = serialize();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> write(yaml));
    }

    public void saveNow() {
        dirty = false;
        write(serialize());
    }

    private String serialize() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("next-id", nextId.get());
        ConfigurationSection ps = y.createSection("punishments");
        for (Punishment p : punishments) {
            p.save(ps.createSection(String.valueOf(p.id)));
        }
        ConfigurationSection n = y.createSection("names");
        names.forEach((k, v) -> n.set(k.toString(), v));
        ConfigurationSection ip = y.createSection("last-ip");
        lastIp.forEach((k, v) -> ip.set(k.toString(), v));
        ConfigurationSection ws = y.createSection("pesos");
        pesos.forEach((k, v) -> ws.set(k.toString(), v));
        ConfigurationSection vs = y.createSection("vanish");
        vanish.forEach((k, st) -> {
            if (!st.on && st.visibleToStaff && !st.pickup && !st.fake) return;
            ConfigurationSection s = vs.createSection(k.toString());
            s.set("on", st.on);
            s.set("staff-sees", st.visibleToStaff);
            s.set("pickup", st.pickup);
            s.set("fake", st.fake);
        });
        y.set("frozen", frozen.stream().map(UUID::toString).toList());
        y.set("voice-muted", voiceMuted.stream().map(UUID::toString).toList());
        y.set("trusted", trusted.stream().map(UUID::toString).toList());
        y.set("exempt", exempt.stream().map(UUID::toString).toList());
        ConfigurationSection hist = y.createSection("ip-history");
        ipHistory.forEach((k, v) -> hist.set(k.toString(), new java.util.ArrayList<>(v)));
        return y.saveToString();
    }

    private void write(String yaml) {
        synchronized (ioLock) {
            try {
                File dir = file.getParentFile();
                if (!dir.exists() && !dir.mkdirs()) {
                    throw new IOException("nao foi possivel criar " + dir);
                }
                File tmp = new File(dir, "data.yml.tmp");
                Files.writeString(tmp.toPath(), yaml, StandardCharsets.UTF_8);
                Files.move(tmp.toPath(), file.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Falha ao salvar data.yml", e);
            }
        }
    }
}
