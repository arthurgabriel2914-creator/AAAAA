package dev.auroramoderacao.command;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.gui.ProtectMenu;
import dev.auroramoderacao.protect.Category;
import dev.auroramoderacao.protect.LookupSession;
import dev.auroramoderacao.protect.Actions;
import dev.auroramoderacao.protect.Query;
import dev.auroramoderacao.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** /auroraprotect (aliases: vp, co, coreprotect). */
public final class ProtectCommand implements CommandExecutor, TabCompleter {

    private enum Mode { LOOKUP, ROLLBACK, PURGE }

    private static final class ParseException extends Exception {
        final String key;
        final Object[] pairs;

        ParseException(String key, Object... pairs) {
            super(key);
            this.key = key;
            this.pairs = pairs;
        }
    }

    private static final List<String> SUBS = List.of("inspect", "lookup", "rollback", "restore", "undo", "near",
            "page", "menu", "purge", "status", "tp", "help");
    private static final List<String> KEYS = List.of("u:", "t:", "r:", "a:", "i:", "e:", "w:");
    private static final List<String> ACTIONS = List.of("block", "+block", "-block", "break", "place", "explosion",
            "fire", "container", "+container", "-container", "kill", "chat", "command", "session", "+session", "-session");

    private final AuroraModeracao plugin;

    public ProtectCommand(AuroraModeracao plugin) {
        this.plugin = plugin;
    }

    private boolean need(CommandSender s, String perm) {
        if (s.hasPermission(perm)) return true;
        plugin.messages().send(s, "no-permission");
        return false;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        var vp = plugin.auroraProtect();
        if (!vp.enabled()) {
            plugin.messages().send(s, "protect-disabled");
            return true;
        }
        if (args.length == 0) {
            if (s instanceof Player p && need(s, "aurora.protect.menu")) new ProtectMenu(plugin).open(p);
            else sendHelp(s);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        List<String> rest = Arrays.asList(args).subList(1, args.length);
        try {
            switch (sub) {
                case "help", "?" -> sendHelp(s);
                case "menu", "gui" -> menu(s);
                case "inspect", "i" -> inspect(s);
                case "lookup", "l", "search" -> lookup(s, rest);
                case "near" -> near(s, rest);
                case "rollback", "rb", "rollback!" -> rollback(s, rest, false);
                case "restore", "rs" -> rollback(s, rest, true);
                case "undo" -> {
                    if (need(s, "aurora.protect.rollback")) vp.undoLast(s);
                }
                case "page", "p" -> page(s, rest);
                case "purge" -> purge(s, rest);
                case "status" -> status(s);
                case "tp" -> tp(s, rest);
                default -> sendHelp(s);
            }
        } catch (ParseException ex) {
            plugin.messages().send(s, ex.key, ex.pairs);
        }
        return true;
    }

    private void sendHelp(CommandSender s) {
        for (var line : plugin.messages().getList("protect-help")) s.sendMessage(line);
    }

    private void menu(CommandSender s) {
        if (!(s instanceof Player p)) {
            plugin.messages().send(s, "only-players");
            return;
        }
        if (!need(s, "aurora.protect.menu")) return;
        LookupSession last = plugin.auroraProtect().sessions().get(p.getUniqueId());
        if (last != null) new dev.auroramoderacao.gui.LookupMenu(plugin, last, 0).open(p);
        else new ProtectMenu(plugin).open(p);
    }

    private void inspect(CommandSender s) {
        if (!(s instanceof Player p)) {
            plugin.messages().send(s, "only-players");
            return;
        }
        if (!need(s, "aurora.protect.inspect")) return;
        plugin.auroraProtect().toggleInspector(p);
    }

    private void lookup(CommandSender s, List<String> args) throws ParseException {
        if (!need(s, "aurora.protect.lookup")) return;
        Set<String> flags = new HashSet<>();
        Query q = parse(s, args, Mode.LOOKUP, flags);
        q.limit = plugin.getConfig().getInt("auroraprotect.lookup-limit", 500);
        plugin.messages().send(s, "protect-searching");
        var vp = plugin.auroraProtect();
        vp.lookup(q, q.describe(), session -> {
            if (session.results().isEmpty()) {
                plugin.messages().send(s, "protect-no-results");
                return;
            }
            vp.deliver(s, session, flags.contains("-m"), flags.contains("-c"));
        });
    }

    private void near(CommandSender s, List<String> args) throws ParseException {
        if (!(s instanceof Player p)) {
            plugin.messages().send(s, "only-players");
            return;
        }
        if (!need(s, "aurora.protect.lookup")) return;
        Query q = plugin.auroraProtect().near(p);
        if (!args.isEmpty()) {
            try {
                int r = Integer.parseInt(args.get(0));
                if (r < 0 || r > 500) throw new NumberFormatException();
                q.radius = r;
            } catch (NumberFormatException ex) {
                throw new ParseException("protect-bad-param", "param", args.get(0));
            }
        }
        plugin.messages().send(s, "protect-searching");
        var vp = plugin.auroraProtect();
        vp.lookup(q, "raio " + q.radius, session -> {
            if (session.results().isEmpty()) {
                plugin.messages().send(s, "protect-no-results");
                return;
            }
            vp.deliver(s, session, false, false);
        });
    }

    private void rollback(CommandSender s, List<String> args, boolean restore) throws ParseException {
        if (!need(s, "aurora.protect.rollback")) return;
        Set<String> flags = new HashSet<>();
        Query q = parse(s, args, Mode.ROLLBACK, flags);
        var vp = plugin.auroraProtect();
        if (flags.contains("-d")) vp.rollbacker().dryRun(s, q, restore);
        else vp.rollback(s, q, restore);
    }

    private void page(CommandSender s, List<String> args) {
        LookupSession session = plugin.auroraProtect().sessions().get(dev.auroramoderacao.protect.AuroraProtect.senderKey(s));
        if (session == null) {
            plugin.messages().send(s, "protect-no-session");
            return;
        }
        int pg = 1;
        if (!args.isEmpty()) {
            try {
                pg = Integer.parseInt(args.get(0));
            } catch (NumberFormatException ignored) {
                pg = 1;
            }
        }
        plugin.auroraProtect().showPage(s, session, pg);
    }

    private void purge(CommandSender s, List<String> args) throws ParseException {
        if (!need(s, "aurora.protect.purge")) return;
        Set<String> flags = new HashSet<>();
        Query q = parse(s, args, Mode.PURGE, flags);
        long age = System.currentTimeMillis() - q.since;
        if (age < 86_400_000L) throw new ParseException("protect-purge-min");
        var vp = plugin.auroraProtect();
        var key = dev.auroramoderacao.protect.AuroraProtect.senderKey(s);
        long[] pending = vp.pendingPurge().get(key);
        long now = System.currentTimeMillis();
        long rounded = age / 60_000L;
        if (pending != null && pending[0] == rounded && pending[1] > now) {
            vp.pendingPurge().remove(key);
            vp.purge(s, age);
            return;
        }
        vp.pendingPurge().put(key, new long[]{rounded, now + 30_000L});
        plugin.messages().send(s, "protect-purge-confirm", "time", Text.formatDuration(age));
    }

    private void status(CommandSender s) {
        if (!need(s, "aurora.protect.status")) return;
        var vp = plugin.auroraProtect();
        plugin.messages().send(s, "protect-status",
                "blocks", vp.count(Category.BLOCK), "items", vp.count(Category.CONTAINER),
                "kills", vp.count(Category.KILL), "chat", vp.count(Category.CHAT),
                "commands", vp.count(Category.COMMAND), "sessions", vp.count(Category.SESSION),
                "queue", vp.db().queued(),
                "rollback", vp.rollbacker().running() ? "em andamento" : "livre");
    }

    private void tp(CommandSender s, List<String> args) {
        if (!(s instanceof Player p)) {
            plugin.messages().send(s, "only-players");
            return;
        }
        if (!need(s, "aurora.protect.tp") || args.size() < 4) return;
        World w = Bukkit.getWorld(args.get(0));
        if (w == null) return;
        try {
            double x = Integer.parseInt(args.get(1)) + 0.5;
            double y = Integer.parseInt(args.get(2)) + 1;
            double z = Integer.parseInt(args.get(3)) + 0.5;
            p.teleport(new Location(w, x, y, z));
        } catch (NumberFormatException ignored) {
            // coordenadas invalidas
        }
    }

    // ------------------------------------------------------------------ parser

    private Query parse(CommandSender s, List<String> args, Mode mode, Set<String> flags) throws ParseException {
        Query q = new Query();
        String radiusArg = null;
        String worldArg = null;
        boolean timeSet = false;

        for (String tok : args) {
            if (tok.startsWith("-") && tok.length() > 1 && tok.indexOf(':') < 0) {
                flags.add(tok.toLowerCase(Locale.ROOT));
                continue;
            }
            int i = tok.indexOf(':');
            if (i <= 0 || i == tok.length() - 1) throw new ParseException("protect-bad-param", "param", tok);
            String key = tok.substring(0, i).toLowerCase(Locale.ROOT);
            String val = tok.substring(i + 1);
            switch (key) {
                case "u", "user" -> {
                    for (String n : val.split(",")) if (!n.isBlank()) q.users.add(n.trim());
                }
                case "t", "time" -> {
                    long ms = Text.parseDuration(val);
                    if (ms <= 0) throw new ParseException("protect-bad-time", "param", tok);
                    q.since = System.currentTimeMillis() - ms;
                    timeSet = true;
                }
                case "r", "radius" -> radiusArg = val.toLowerCase(Locale.ROOT);
                case "w", "world" -> {
                    if (Bukkit.getWorld(val) == null) throw new ParseException("protect-bad-param", "param", tok);
                    worldArg = Bukkit.getWorld(val).getName();
                }
                case "a", "action" -> applyAction(q, val.toLowerCase(Locale.ROOT), tok, mode);
                case "i", "include" -> q.include.addAll(materials(val, tok));
                case "e", "exclude" -> q.exclude.addAll(materials(val, tok));
                default -> throw new ParseException("protect-bad-param", "param", tok);
            }
        }

        if ((mode == Mode.ROLLBACK || mode == Mode.PURGE) && !timeSet) throw new ParseException("protect-need-time");
        if (mode == Mode.PURGE) return q;

        Player pl = s instanceof Player p ? p : null;
        boolean hasUsers = !q.users.isEmpty();
        if (radiusArg == null) {
            if (hasUsers || pl == null) {
                radiusArg = "#global";
            } else if (mode == Mode.ROLLBACK) {
                throw new ParseException("protect-need-radius");
            } else {
                radiusArg = String.valueOf(plugin.getConfig().getInt("auroraprotect.default-radius", 10));
            }
        }

        boolean wide;
        if (radiusArg.equals("#global")) {
            q.world = worldArg;
            wide = true;
        } else if (radiusArg.equals("#world")) {
            q.world = worldArg != null ? worldArg : pl != null ? pl.getWorld().getName() : null;
            if (q.world == null) throw new ParseException("protect-radius-console");
            wide = true;
        } else {
            int r;
            try {
                r = Integer.parseInt(radiusArg);
            } catch (NumberFormatException ex) {
                throw new ParseException("protect-bad-param", "param", "r:" + radiusArg);
            }
            if (r < 0 || r > 5000) throw new ParseException("protect-bad-param", "param", "r:" + radiusArg);
            if (pl == null) throw new ParseException("protect-radius-console");
            q.world = pl.getWorld().getName();
            q.cx = pl.getLocation().getBlockX();
            q.cy = pl.getLocation().getBlockY();
            q.cz = pl.getLocation().getBlockZ();
            q.radius = r;
            int max = plugin.getConfig().getInt("auroraprotect.max-radius", 100);
            wide = max > 0 && r > max;
        }
        if (mode == Mode.ROLLBACK && wide && !s.hasPermission("aurora.protect.global")) {
            throw new ParseException("protect-global-denied");
        }
        if (mode == Mode.ROLLBACK && q.category != null
                && q.category != Category.BLOCK && q.category != Category.CONTAINER) {
            throw new ParseException("protect-bad-action", "param", q.category.label);
        }
        return q;
    }

    private void applyAction(Query q, String v, String tok, Mode mode) throws ParseException {
        switch (v) {
            case "block" -> q.category = Category.BLOCK;
            case "+block", "place" -> {
                q.category = Category.BLOCK;
                q.blockActions = Actions.PLACEMENTS;
            }
            case "-block", "break" -> {
                q.category = Category.BLOCK;
                q.blockActions = Actions.REMOVALS;
            }
            case "explosion" -> {
                q.category = Category.BLOCK;
                q.blockActions = Set.of(Actions.EXPLODE);
            }
            case "fire" -> {
                q.category = Category.BLOCK;
                q.blockActions = Set.of(Actions.BURN);
            }
            case "container" -> q.category = Category.CONTAINER;
            case "+container" -> {
                q.category = Category.CONTAINER;
                q.dir = 1;
            }
            case "-container" -> {
                q.category = Category.CONTAINER;
                q.dir = 0;
            }
            case "kill" -> q.category = Category.KILL;
            case "chat" -> q.category = Category.CHAT;
            case "command" -> q.category = Category.COMMAND;
            case "session" -> q.category = Category.SESSION;
            case "+session", "login" -> {
                q.category = Category.SESSION;
                q.dir = 1;
            }
            case "-session", "logout" -> {
                q.category = Category.SESSION;
                q.dir = 0;
            }
            default -> throw new ParseException("protect-bad-action", "param", tok);
        }
    }

    private List<String> materials(String csv, String tok) throws ParseException {
        List<String> out = new ArrayList<>();
        for (String raw : csv.split(",")) {
            if (raw.isBlank()) continue;
            Material m = Material.matchMaterial(raw.trim());
            if (m == null) throw new ParseException("protect-bad-material", "param", raw.trim());
            out.add(m.getKey().toString());
        }
        return out;
    }

    // ------------------------------------------------------------------ tab

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String sub : SUBS) if (sub.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(sub);
            return out;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (!(sub.equals("lookup") || sub.equals("l") || sub.equals("rollback") || sub.equals("rb")
                || sub.equals("restore") || sub.equals("rs") || sub.equals("purge"))) {
            return out;
        }
        String cur = args[args.length - 1].toLowerCase(Locale.ROOT);
        if (cur.startsWith("u:")) {
            String done = cur.substring(0, cur.lastIndexOf(',') + 1);
            String part = cur.substring(done.length() + (done.isEmpty() ? 2 : 0));
            String prefix = done.isEmpty() ? "u:" : done;
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(part)) out.add(prefix + p.getName());
            }
        } else if (cur.startsWith("a:")) {
            for (String a : ACTIONS) if (("a:" + a).startsWith(cur)) out.add("a:" + a);
        } else if (cur.startsWith("r:")) {
            for (String r : List.of("r:5", "r:10", "r:25", "r:50", "r:#world", "r:#global")) if (r.startsWith(cur)) out.add(r);
        } else if (cur.startsWith("t:")) {
            for (String t : List.of("t:30m", "t:1h", "t:6h", "t:1d", "t:7d")) if (t.startsWith(cur)) out.add(t);
        } else if (cur.startsWith("w:")) {
            for (World w : Bukkit.getWorlds()) if (("w:" + w.getName()).toLowerCase(Locale.ROOT).startsWith(cur)) out.add("w:" + w.getName());
        } else {
            for (String k : KEYS) if (k.startsWith(cur)) out.add(k);
            for (String f : List.of("-d", "-m", "-c")) if (f.startsWith(cur)) out.add(f);
        }
        return out;
    }
}
