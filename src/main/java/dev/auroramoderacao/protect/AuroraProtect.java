package dev.auroramoderacao.protect;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.gui.LookupMenu;
import dev.auroramoderacao.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.logging.Level;

/** AuroraProtect: registro de blocos, containers, mortes, chat, comandos e sessoes + rollback. */
public final class AuroraProtect {

    public static final String AIR = "minecraft:air";
    private static final UUID CONSOLE = new UUID(0L, 0L);

    private final AuroraModeracao plugin;
    private ProtectDatabase db;
    private Rollbacker rollbacker;
    private boolean enabled;
    private final AtomicLong[] counts = new AtomicLong[Category.values().length];

    private final Set<UUID> inspecting = ConcurrentHashMap.newKeySet();
    private final Map<UUID, LookupSession> sessions = new ConcurrentHashMap<>();
    private final Map<UUID, Rollbacker.UndoOp> undo = new ConcurrentHashMap<>();
    private final Map<UUID, long[]> pendingPurge = new ConcurrentHashMap<>();

    // config em cache
    private boolean logBlocks;
    private boolean logExplosions;
    private boolean logFire;
    private boolean logBuckets;
    private boolean logContainers;
    private boolean logKills;
    private boolean logMobKills;
    private boolean logChat;
    private boolean logCommands;
    private boolean logSessions;
    private Set<String> ignoredWorlds = Set.of();
    private Set<String> ignoredUsers = Set.of();
    private Set<String> ignoredCommands = Set.of();

    private BukkitTask flushTask;
    private BukkitTask retentionTask;

    public AuroraProtect(AuroraModeracao plugin) {
        this.plugin = plugin;
        for (int i = 0; i < counts.length; i++) counts[i] = new AtomicLong();
    }

    // ------------------------------------------------------------------ ciclo de vida

    public void start() {
        refresh();
        if (!plugin.getConfig().getBoolean("auroraprotect.enabled", true)) {
            plugin.getLogger().info("AuroraProtect desligado no config.yml");
            return;
        }
        db = new ProtectDatabase(this, new File(plugin.getDataFolder(), "auroraprotect.db"));
        if (!db.open()) {
            db = null;
            return;
        }
        enabled = true;
        rollbacker = new Rollbacker(plugin, this);
        plugin.getServer().getPluginManager().registerEvents(new ProtectListener(plugin, this), plugin);

        long interval = Math.max(10L, plugin.getConfig().getLong("auroraprotect.flush-interval-ticks", 40L));
        flushTask = plugin.getServer().getScheduler().runTaskTimerAsynchronously(plugin, db::requestFlush, interval, interval);
        retentionTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::autoPurge, 1200L, 20L * 60 * 60 * 6);

        db.submit(db::counts).thenAccept(arr -> {
            for (int i = 0; i < arr.length; i++) counts[i].addAndGet(arr[i]);
        });
    }

    public void shutdown() {
        if (flushTask != null) flushTask.cancel();
        if (retentionTask != null) retentionTask.cancel();
        enabled = false;
        if (db != null) db.close();
    }

    /** Le de novo as opcoes do config.yml (nao reabre o banco). */
    public void refresh() {
        var c = plugin.getConfig();
        logBlocks = c.getBoolean("auroraprotect.log.blocks", true);
        logExplosions = c.getBoolean("auroraprotect.log.explosions", true);
        logFire = c.getBoolean("auroraprotect.log.fire", true);
        logBuckets = c.getBoolean("auroraprotect.log.buckets", true);
        logContainers = c.getBoolean("auroraprotect.log.containers", true);
        logKills = c.getBoolean("auroraprotect.log.kills", true);
        logMobKills = c.getBoolean("auroraprotect.log.mob-kills", true);
        logChat = c.getBoolean("auroraprotect.log.chat", true);
        logCommands = c.getBoolean("auroraprotect.log.commands", true);
        logSessions = c.getBoolean("auroraprotect.log.sessions", true);
        ignoredWorlds = lower(c.getStringList("auroraprotect.ignored-worlds"), false);
        ignoredUsers = lower(c.getStringList("auroraprotect.ignored-users"), true);
        ignoredCommands = lower(c.getStringList("auroraprotect.ignored-commands"), true);
    }

    private static Set<String> lower(List<String> in, boolean lowercase) {
        Set<String> out = ConcurrentHashMap.newKeySet();
        for (String s : in) out.add(lowercase ? s.toLowerCase(Locale.ROOT) : s);
        return out;
    }

    // ------------------------------------------------------------------ acessores

    public AuroraModeracao plugin() {
        return plugin;
    }

    public ProtectDatabase db() {
        return db;
    }

    public Rollbacker rollbacker() {
        return rollbacker;
    }

    public boolean enabled() {
        return enabled && db != null;
    }

    public boolean logBlocks() {
        return logBlocks;
    }

    public boolean logExplosions() {
        return logExplosions;
    }

    public boolean logFire() {
        return logFire;
    }

    public boolean logBuckets() {
        return logBuckets;
    }

    public boolean logContainers() {
        return logContainers;
    }

    public boolean logKills() {
        return logKills;
    }

    public boolean logMobKills() {
        return logMobKills;
    }

    public boolean logChat() {
        return logChat;
    }

    public boolean logCommands() {
        return logCommands;
    }

    public boolean logSessions() {
        return logSessions;
    }

    public boolean commandIgnored(String firstWord) {
        String w = firstWord.toLowerCase(Locale.ROOT);
        int colon = w.indexOf(':');
        if (colon >= 0) w = w.substring(colon + 1);
        return ignoredCommands.contains(w);
    }

    /** Liga/desliga o inspetor de um jogador. */
    public void toggleInspector(Player p) {
        if (inspecting.remove(p.getUniqueId())) {
            plugin.messages().send(p, "protect-inspect-off");
        } else {
            inspecting.add(p.getUniqueId());
            plugin.messages().send(p, "protect-inspect-on");
        }
    }

    public Set<UUID> inspecting() {
        return inspecting;
    }

    public Map<UUID, LookupSession> sessions() {
        return sessions;
    }

    public Map<UUID, Rollbacker.UndoOp> undo() {
        return undo;
    }

    public Map<UUID, long[]> pendingPurge() {
        return pendingPurge;
    }

    public long count(Category c) {
        return counts[c.ordinal()].get();
    }

    public void addCount(Category c, long n) {
        counts[c.ordinal()].addAndGet(n);
    }

    public static UUID senderKey(CommandSender s) {
        return s instanceof Player p ? p.getUniqueId() : CONSOLE;
    }

    public boolean skip(World w, String user) {
        if (!enabled()) return true;
        if (w != null && ignoredWorlds.contains(w.getName())) return true;
        return user != null && ignoredUsers.contains(user.toLowerCase(Locale.ROOT));
    }

    // ------------------------------------------------------------------ gravacao

    public void block(String user, UUID uuid, Location l, int action, String oldData, String newData) {
        if (l.getWorld() == null || skip(l.getWorld(), user) || oldData.equals(newData)) return;
        db.enqueue(new Entry.BlockLog(System.currentTimeMillis(), user, uuid, l.getWorld().getName(),
                l.getBlockX(), l.getBlockY(), l.getBlockZ(), action, oldData, newData));
    }

    public void item(String user, UUID uuid, Location l, int action, String material, int amount, byte[] bytes) {
        if (l.getWorld() == null || skip(l.getWorld(), user)) return;
        db.enqueue(new Entry.ItemLog(System.currentTimeMillis(), user, uuid, l.getWorld().getName(),
                l.getBlockX(), l.getBlockY(), l.getBlockZ(), action, material, amount, bytes));
    }

    public void kill(String user, UUID uuid, Location l, String victim, String detail) {
        if (l.getWorld() == null || skip(l.getWorld(), user)) return;
        db.enqueue(new Entry.KillLog(System.currentTimeMillis(), user, uuid, l.getWorld().getName(),
                l.getBlockX(), l.getBlockY(), l.getBlockZ(), victim, detail));
    }

    public void chat(Player p, String message) {
        Location l = p.getLocation();
        if (l.getWorld() == null || skip(l.getWorld(), p.getName())) return;
        db.enqueue(new Entry.ChatLog(System.currentTimeMillis(), p.getName(), p.getUniqueId(), l.getWorld().getName(),
                l.getBlockX(), l.getBlockY(), l.getBlockZ(), message));
    }

    public void command(Player p, String command) {
        Location l = p.getLocation();
        if (l.getWorld() == null || skip(l.getWorld(), p.getName())) return;
        db.enqueue(new Entry.CommandLog(System.currentTimeMillis(), p.getName(), p.getUniqueId(), l.getWorld().getName(),
                l.getBlockX(), l.getBlockY(), l.getBlockZ(), command));
    }

    public void session(Player p, int action, String ip) {
        Location l = p.getLocation();
        if (l.getWorld() == null || skip(l.getWorld(), p.getName())) return;
        db.enqueue(new Entry.SessionLog(System.currentTimeMillis(), p.getName(), p.getUniqueId(), l.getWorld().getName(),
                l.getBlockX(), l.getBlockY(), l.getBlockZ(), action, ip));
    }

    // ------------------------------------------------------------------ buscas

    /** Busca em segundo plano; o callback roda na thread principal. */
    public void lookup(Query q, String title, Consumer<LookupSession> callback) {
        db.submit(() -> db.searchMixed(q)).whenComplete((list, err) -> sync(() -> {
            if (err != null) {
                plugin.getLogger().log(Level.WARNING, "AuroraProtect: falha na busca", err);
                callback.accept(new LookupSession(title, q, List.of()));
                return;
            }
            callback.accept(new LookupSession(title, q, list));
        }));
    }

    public void sync(Runnable r) {
        if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, r);
    }

    /** Inspetor: historico de um bloco exato. */
    public void inspect(Player viewer, Block target) {
        Query q = new Query();
        q.world = target.getWorld().getName();
        q.cx = target.getX();
        q.cy = target.getY();
        q.cz = target.getZ();
        q.radius = 0;
        q.limit = 200;
        String title = "bloco " + target.getX() + " " + target.getY() + " " + target.getZ();
        lookup(q, title, session -> {
            if (session.results().isEmpty()) {
                plugin.messages().send(viewer, "protect-inspect-empty",
                        "x", target.getX(), "y", target.getY(), "z", target.getZ());
                return;
            }
            sessions.put(viewer.getUniqueId(), session);
            showPage(viewer, session, 1);
        });
    }

    /** Entrega o resultado de uma busca: menu ou chat. */
    public void deliver(CommandSender to, LookupSession session, boolean forceMenu, boolean forceChat) {
        sessions.put(senderKey(to), session);
        boolean menu = to instanceof Player
                && !forceChat
                && (forceMenu || "menu".equalsIgnoreCase(plugin.getConfig().getString("auroraprotect.lookup-output", "menu")));
        if (menu) {
            new LookupMenu(plugin, session, 0).open((Player) to);
        } else {
            showPage(to, session, 1);
        }
    }

    private String st(String s) {
        return plugin.getConfig().getBoolean("style.small-caps", true) ? Text.small(s) : s;
    }

    private String esc(String s) {
        return Text.MM.escapeTags(s == null ? "" : s);
    }

    public void showPage(CommandSender to, LookupSession s, int page) {
        int per = Math.max(3, plugin.getConfig().getInt("auroraprotect.results-per-page", 8));
        int total = s.results().size();
        int pages = Math.max(1, (total + per - 1) / per);
        int pg = Math.max(1, Math.min(page, pages));

        to.sendMessage(plugin.messages().get("protect-results-header", "title", s.title(),
                "count", total, "page", pg, "pages", pages));
        for (int i = (pg - 1) * per; i < Math.min(total, pg * per); i++) {
            to.sendMessage(line(s.results().get(i)));
        }
        Component nav = Component.empty();
        if (pg > 1) {
            nav = nav.append(Text.mm("<#f0abfc>« " + st("anterior") + "  ")
                    .clickEvent(ClickEvent.runCommand("/auroraprotect page " + (pg - 1))));
        }
        if (to instanceof Player) {
            nav = nav.append(Text.mm("<#c084fc>[" + st("abrir menu") + "]")
                    .clickEvent(ClickEvent.runCommand("/auroraprotect menu"))
                    .hoverEvent(HoverEvent.showText(Text.mm("<#fae8ff>" + st("abre estes resultados no menu")))));
        }
        if (pg < pages) {
            nav = nav.append(Text.mm("  <#f0abfc>" + st("próxima") + " »")
                    .clickEvent(ClickEvent.runCommand("/auroraprotect page " + (pg + 1))));
        }
        to.sendMessage(nav);
    }

    /** Uma linha de resultado no chat (com hover e clique para teleportar). */
    public Component line(Result r) {
        String what = Format.what(r);
        String mm = "<#71717a>" + st("há ") + esc(Format.ago(r.time())) + " <#52525b>│ <#f0abfc>" + esc(r.user())
                + " <#fae8ff>" + esc(what)
                + (r.rolled() ? " <#52525b>" + st("(revertido)") : "")
                + " <#52525b>(" + r.x() + "/" + r.y() + "/" + r.z() + ")";
        Component c = Text.mm(mm);
        Component hover = Text.mm("<#c084fc>" + st("mundo") + ": <#fae8ff>" + esc(r.world())
                + "\n<#c084fc>" + st("data") + ": <#fae8ff>" + Text.formatDate(r.time())
                + "\n<#52525b>#" + r.id() + "\n<#71717a>" + st("clique para teleportar"));
        return c.hoverEvent(HoverEvent.showText(hover))
                .clickEvent(ClickEvent.runCommand("/auroraprotect tp " + r.world() + " " + r.x() + " " + r.y() + " " + r.z()));
    }

    // ------------------------------------------------------------------ rollback / purge

    public void rollback(CommandSender who, Query q, boolean restore) {
        if (!enabled()) {
            plugin.messages().send(who, "protect-disabled");
            return;
        }
        rollbacker.run(who, q, restore);
    }

    public void undoLast(CommandSender who) {
        Rollbacker.UndoOp op = undo.remove(senderKey(who));
        if (op == null) {
            plugin.messages().send(who, "protect-undo-none");
            return;
        }
        Query q = new Query();
        q.blockIds = op.blockIds();
        q.itemIds = op.itemIds();
        rollbacker.run(who, q, !op.restore());
    }

    public void purge(CommandSender who, long maxAgeMs) {
        long before = System.currentTimeMillis() - maxAgeMs;
        db.submit(() -> db.purge(before)).whenComplete((n, err) -> sync(() -> {
            if (err != null) {
                plugin.getLogger().log(Level.WARNING, "AuroraProtect: falha no purge", err);
                return;
            }
            for (Category c : Category.values()) counts[c.ordinal()].set(0);
            db.submit(db::counts).thenAccept(arr -> {
                for (int i = 0; i < arr.length; i++) counts[i].set(arr[i]);
            });
            plugin.messages().send(who, "protect-purge-done", "count", n);
        }));
    }

    private void autoPurge() {
        if (!enabled()) return;
        int days = plugin.getConfig().getInt("auroraprotect.retention-days", 0);
        if (days <= 0) return;
        long before = System.currentTimeMillis() - days * 86_400_000L;
        db.submit(() -> db.purge(before)).thenAccept(n -> {
            if (n > 0) plugin.getLogger().info("AuroraProtect: " + n + " registros antigos removidos");
        });
    }

    // ------------------------------------------------------------------ atalhos para menus

    public Query forPlayer(String name, Category cat) {
        Query q = new Query();
        q.users.add(name);
        q.category = cat;
        q.limit = plugin.getConfig().getInt("auroraprotect.lookup-limit", 500);
        return q;
    }

    public Query near(Player p) {
        Query q = new Query();
        q.world = p.getWorld().getName();
        q.cx = p.getLocation().getBlockX();
        q.cy = p.getLocation().getBlockY();
        q.cz = p.getLocation().getBlockZ();
        q.radius = plugin.getConfig().getInt("auroraprotect.default-radius", 10);
        q.limit = plugin.getConfig().getInt("auroraprotect.lookup-limit", 500);
        return q;
    }

    public List<String> categoryNames() {
        List<String> l = new ArrayList<>();
        for (Category c : Category.values()) l.add(c.label);
        return l;
    }
}
