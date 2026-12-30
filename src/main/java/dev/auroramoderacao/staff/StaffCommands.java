package dev.auroramoderacao.staff;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.manager.PunishmentManager;
import dev.auroramoderacao.manager.PunishmentManager.Target;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** /staffchat, /staff, /note e /alts. */
public final class StaffCommands implements CommandExecutor, TabCompleter {

    private final AuroraModeracao plugin;

    public StaffCommands(AuroraModeracao plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        var msg = plugin.messages();
        String name = c.getName().toLowerCase(Locale.ROOT);
        switch (name) {
            case "staffchat" -> {
                if (a.length > 0) plugin.staffChat().send(s, String.join(" ", a));
                else if (s instanceof Player p) plugin.staffChat().toggle(p);
                else msg.send(s, "only-players");
            }
            case "staff" -> {
                if (s instanceof Player p) plugin.staffMode().toggle(p);
                else msg.send(s, "only-players");
            }
            case "note" -> note(s, a);
            case "alts" -> alts(s, a);
            default -> {
                return false;
            }
        }
        return true;
    }

    private Target target(CommandSender s, String name) {
        Target t = plugin.punishments().resolve(name);
        if (t == null) plugin.messages().send(s, "player-not-found", "player", name);
        return t;
    }

    private void note(CommandSender s, String[] a) {
        var msg = plugin.messages();
        if (a.length == 0) {
            msg.send(s, "usage", "usage", "/note <jogador> [add <texto>|remove <numero>]");
            return;
        }
        Target t = target(s, a[0]);
        if (t == null) return;
        Notes notes = plugin.notes();
        if (a.length >= 3 && a[1].equalsIgnoreCase("add")) {
            String text = String.join(" ", List.of(a).subList(2, a.length));
            notes.add(t.uuid(), PunishmentManager.staffName(s), text);
            msg.send(s, "note-added", "player", t.name());
        } else if (a.length == 3 && a[1].equalsIgnoreCase("remove")) {
            if (!s.hasPermission("aurora.note.remove")) {
                msg.send(s, "no-permission");
                return;
            }
            int n;
            try {
                n = Integer.parseInt(a[2]);
            } catch (NumberFormatException e) {
                n = -1;
            }
            msg.send(s, notes.remove(t.uuid(), n) ? "note-removed" : "note-invalid", "player", t.name());
        } else if (a.length == 1) {
            List<String> list = notes.list(t.uuid());
            msg.send(s, "note-header", "player", t.name(), "count", list.size());
            for (int i = 0; i < list.size(); i++) msg.send(s, "note-line", "id", i + 1, "note", list.get(i));
        } else {
            msg.send(s, "usage", "usage", "/note <jogador> [add <texto>|remove <numero>]");
        }
    }

    private void alts(CommandSender s, String[] a) {
        var msg = plugin.messages();
        if (a.length == 0) {
            msg.send(s, "usage", "usage", "/alts <jogador>");
            return;
        }
        Target t = target(s, a[0]);
        if (t == null) return;
        List<UUID> alts = plugin.data().alts(t.uuid());
        msg.send(s, "alts-header", "player", t.name(), "count", alts.size());
        for (UUID id : alts) {
            String status = plugin.punishments().activeBan(id, null) != null ? "banido"
                    : Bukkit.getPlayer(id) != null ? "online" : "offline";
            msg.send(s, "alts-line", "player", plugin.data().names.getOrDefault(id, "?"), "status", status);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String alias, String[] a) {
        List<String> out = new ArrayList<>();
        String name = c.getName().toLowerCase(Locale.ROOT);
        if (a.length == 1 && (name.equals("note") || name.equals("alts"))) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        } else if (a.length == 2 && name.equals("note")) {
            out.add("add");
            out.add("remove");
        }
        String cur = a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(o -> !o.toLowerCase(Locale.ROOT).startsWith(cur));
        return out;
    }
}
