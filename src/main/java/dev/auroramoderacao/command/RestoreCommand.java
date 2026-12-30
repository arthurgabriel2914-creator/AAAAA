package dev.auroramoderacao.command;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.restore.RestoreReason;
import dev.auroramoderacao.restore.AuroraRestore;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.logging.Level;

/** /aurorarestore (aliases: vr, invrestore, inventoryrestore, axir). */
public final class RestoreCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS = List.of("view", "latest", "save", "saveall", "cleanup", "help");

    private final AuroraModeracao plugin;

    public RestoreCommand(AuroraModeracao plugin) {
        this.plugin = plugin;
    }

    private boolean need(CommandSender s, String perm) {
        if (s.hasPermission(perm)) return true;
        plugin.messages().send(s, "no-permission");
        return false;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        var vr = plugin.auroraRestore();
        if (!vr.enabled()) {
            plugin.messages().send(s, "restore-disabled");
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            for (var line : plugin.messages().getList("restore-help")) s.sendMessage(line);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "view", "v" -> view(s, args);
            case "latest", "last" -> latest(s, args);
            case "save" -> save(s, args);
            case "saveall" -> saveAll(s);
            case "cleanup" -> {
                if (need(s, "aurora.restore.cleanup")) vr.cleanup(s);
            }
            default -> {
                for (var line : plugin.messages().getList("restore-help")) s.sendMessage(line);
            }
        }
        return true;
    }

    private void view(CommandSender s, String[] args) {
        if (!(s instanceof Player p)) {
            plugin.messages().send(s, "only-players");
            return;
        }
        if (!need(s, "aurora.restore.view")) return;
        if (args.length < 2) {
            plugin.messages().send(s, "usage", "usage", "/vr view <jogador>");
            return;
        }
        plugin.auroraRestore().resolve(args[1], t -> {
            if (t == null) {
                plugin.messages().send(s, "restore-unknown-player");
                return;
            }
            plugin.auroraRestore().openCategories(p, t.uuid(), t.name());
        });
    }

    /** /vr latest <jogador> [motivo] [add]: restaura o ultimo backup (padrao: morte). */
    private void latest(CommandSender s, String[] args) {
        if (!need(s, "aurora.restore.restore")) return;
        if (args.length < 2) {
            plugin.messages().send(s, "usage", "usage", "/vr latest <jogador> [death|join|quit|manual|automatic...] [add]");
            return;
        }
        RestoreReason reason = RestoreReason.DEATH;
        AuroraRestore.Mode mode = AuroraRestore.Mode.REPLACE;
        for (int i = 2; i < args.length; i++) {
            if (args[i].equalsIgnoreCase("add")) {
                mode = AuroraRestore.Mode.MERGE;
            } else {
                RestoreReason r = RestoreReason.of(args[i]);
                if (r == null) {
                    plugin.messages().send(s, "restore-bad-reason", "param", args[i]);
                    return;
                }
                reason = r;
            }
        }
        final RestoreReason fReason = reason;
        final AuroraRestore.Mode fMode = mode;
        var vr = plugin.auroraRestore();
        vr.resolve(args[1], t -> {
            if (t == null) {
                plugin.messages().send(s, "restore-unknown-player");
                return;
            }
            Player target = Bukkit.getPlayer(t.uuid());
            if (target == null) {
                plugin.messages().send(s, "restore-offline");
                return;
            }
            vr.db().submit(() -> vr.db().latest(t.uuid(), fReason.name())).whenComplete((info, err) -> vr.sync(() -> {
                if (err != null) {
                    plugin.getLogger().log(Level.WARNING, "AuroraRestore: falha ao buscar o ultimo backup", err);
                    plugin.messages().send(s, "restore-error");
                    return;
                }
                if (info == null) {
                    plugin.messages().send(s, "restore-latest-none", "reason", fReason.label);
                    return;
                }
                vr.loadItems(info, items -> {
                    if (items == null) {
                        plugin.messages().send(s, "restore-error");
                        return;
                    }
                    Player again = Bukkit.getPlayer(t.uuid());
                    if (again == null) {
                        plugin.messages().send(s, "restore-offline");
                        return;
                    }
                    vr.restore(s, again, info, items, fMode);
                });
            }));
        });
    }

    private void save(CommandSender s, String[] args) {
        if (!need(s, "aurora.restore.save")) return;
        if (args.length < 2) {
            plugin.messages().send(s, "usage", "usage", "/vr save <jogador>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            plugin.messages().send(s, "player-offline", "player", args[1]);
            return;
        }
        plugin.auroraRestore().saveBoth(target, RestoreReason.MANUAL, "manual por " + s.getName(), true);
        plugin.messages().send(s, "restore-saved", "player", target.getName());
    }

    private void saveAll(CommandSender s) {
        if (!need(s, "aurora.restore.save")) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            plugin.auroraRestore().saveBoth(p, RestoreReason.MANUAL, "manual por " + s.getName(), true);
        }
        plugin.messages().send(s, "restore-saved-all", "count", Bukkit.getOnlinePlayers().size());
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        String cur = args[args.length - 1].toLowerCase(Locale.ROOT);
        if (args.length == 1) {
            for (String sub : SUBS) if (sub.startsWith(cur)) out.add(sub);
            return out;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2 && List.of("view", "v", "latest", "last", "save").contains(sub)) {
            TreeSet<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
            if (!sub.equals("save")) names.addAll(plugin.auroraRestore().knownNames());
            for (String n : names) if (n.toLowerCase(Locale.ROOT).startsWith(cur)) out.add(n);
        } else if (args.length >= 3 && (sub.equals("latest") || sub.equals("last"))) {
            for (RestoreReason r : RestoreReason.values()) {
                String k = r.configKey;
                if (k.startsWith(cur)) out.add(k);
            }
            if ("add".startsWith(cur)) out.add("add");
        }
        return out;
    }
}
