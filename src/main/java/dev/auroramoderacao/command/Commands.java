package dev.auroramoderacao.command;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.data.DataStore.VanishState;
import dev.auroramoderacao.data.Punishment;
import dev.auroramoderacao.gui.HistoryMenu;
import dev.auroramoderacao.gui.MainMenu;
import dev.auroramoderacao.manager.PunishmentManager;
import dev.auroramoderacao.manager.PunishmentManager.Target;
import dev.auroramoderacao.util.Messages;
import dev.auroramoderacao.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Executor e tab-complete de todos os comandos do AuroraModeracao. */
public final class Commands implements CommandExecutor, TabCompleter {

    public static final Pattern IP = Pattern.compile("^(\\d{1,3}\\.){3}\\d{1,3}$|^[0-9a-fA-F:]+:[0-9a-fA-F:]+$");
    private static final List<String> DURATIONS = List.of("30m", "1h", "6h", "1d", "7d", "30d", "perm", "auto");

    private final AuroraModeracao plugin;
    private final Messages msg;

    public Commands(AuroraModeracao plugin) {
        this.plugin = plugin;
        this.msg = plugin.messages();
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] raw) {
        String name = c.getName().toLowerCase(Locale.ROOT);

        // flag -s (silencioso) pode estar em qualquer lugar
        boolean silent = false;
        List<String> a = new ArrayList<>();
        for (String x : raw) {
            if (x.equalsIgnoreCase("-s")) {
                silent = s.hasPermission("aurora.silent");
            } else {
                a.add(x);
            }
        }

        switch (name) {
            case "aurora":
                return cmdAurora(s, a);
            case "ban":
                return cmdBan(s, label, a, silent);
            case "ipban":
                return cmdIpBan(s, a, silent);
            case "unban":
                return a.isEmpty() ? usage(s, "/unban <jogador|ip>") : unban(s, a.get(0));
            case "kick":
                return cmdKick(s, a, silent);
            case "mute":
                return cmdMute(s, label, a, silent);
            case "unmute":
                return cmdUnmute(s, a);
            case "warn":
                return cmdWarn(s, a, silent);
            case "history":
                return cmdHistory(s, a);
            case "banlist":
                return cmdBanlist(s);
            case "vanish":
                return cmdVanish(s, a);
            case "freeze":
                return cmdFreeze(s, a, false);
            case "unfreeze":
                return cmdFreeze(s, a, true);
            case "invsee":
                return cmdInvsee(s, a, false);
            case "endersee":
                return cmdInvsee(s, a, true);
            case "broadcast":
                return cmdBroadcast(s, a);
            case "vbroadcast":
                return cmdVoiceBroadcast(s, a);
            case "vmute":
                return cmdVoiceMute(s, a, true);
            case "vunmute":
                return cmdVoiceMute(s, a, false);
            case "vmuteall":
                return voiceMuteAll(s, true);
            case "vunmuteall":
                return voiceMuteAll(s, false);
            case "lockdown":
                return cmdLockdown(s, a);
            case "chat":
                return cmdChat(s, a);
            default:
                return false;
        }
    }

    // ------------------------------------------------------------------ helpers

    private boolean usage(CommandSender s, String usage) {
        msg.send(s, "usage", "usage", usage);
        return true;
    }

    private Target target(CommandSender s, String name) {
        Target t = plugin.punishments().resolve(name);
        if (t == null) msg.send(s, "player-not-found", "player", name);
        return t;
    }

    private Player online(CommandSender s, String name) {
        Player p = Bukkit.getPlayerExact(name);
        if (p == null) msg.send(s, "player-offline", "player", name);
        return p;
    }

    private static boolean isDuration(String s) {
        return s.equalsIgnoreCase("auto") || Text.looksLikeDuration(s);
    }

    private static long duration(String s) {
        return s.equalsIgnoreCase("auto") ? PunishmentManager.AUTO : Text.parseDuration(s);
    }

    private static String join(List<String> a, int from) {
        return from >= a.size() ? "" : String.join(" ", a.subList(from, a.size()));
    }

    private boolean perm(CommandSender s, String permission) {
        if (s.hasPermission(permission)) return true;
        msg.send(s, "no-permission");
        return false;
    }

    // -------------------------------------------------------------------- /aurora

    private boolean cmdAurora(CommandSender s, List<String> a) {
        if (!a.isEmpty() && a.get(0).equalsIgnoreCase("reload")) {
            if (!perm(s, "aurora.reload")) return true;
            plugin.reloadAll();
            msg.send(s, "reloaded");
            return true;
        }
        if (!a.isEmpty() && a.get(0).equalsIgnoreCase("about")) {
            for (var line : msg.getList("about", "version", plugin.getPluginMeta().getVersion())) s.sendMessage(line);
            return true;
        }
        if (!a.isEmpty() && a.get(0).equalsIgnoreCase("help")) {
            if (!perm(s, "aurora.menu")) return true;
            for (var line : msg.getList("help")) s.sendMessage(line);
            return true;
        }
        if (!(s instanceof Player p)) {
            msg.send(s, "only-players");
            return true;
        }
        if (!perm(s, "aurora.menu")) return true;
        new MainMenu(plugin).open(p);
        return true;
    }

    // ------------------------------------------------------------ banimentos

    private boolean cmdBan(CommandSender s, String label, List<String> a, boolean silent) {
        if (!perm(s, "aurora.ban")) return true;
        boolean temp = label.equalsIgnoreCase("tempban");
        if (a.isEmpty()) return usage(s, temp ? "/tempban <jogador> <duracao> [motivo]" : "/ban <jogador> [duracao] [motivo]");
        Target t = target(s, a.get(0));
        if (t == null) return true;
        long dur = 0;
        int idx = 1;
        if (a.size() > 1 && isDuration(a.get(1))) {
            dur = duration(a.get(1));
            idx = 2;
        } else if (temp) {
            return usage(s, "/tempban <jogador> <duracao> [motivo]");
        }
        plugin.punishments().ban(s, t, join(a, idx), dur, false, silent);
        return true;
    }

    private boolean cmdIpBan(CommandSender s, List<String> a, boolean silent) {
        if (!perm(s, "aurora.ipban")) return true;
        if (a.isEmpty()) return usage(s, "/ipban <jogador|ip> [duracao] [motivo]");
        long dur = 0;
        int idx = 1;
        if (a.size() > 1 && isDuration(a.get(1))) {
            dur = duration(a.get(1));
            idx = 2;
        }
        if (IP.matcher(a.get(0)).matches()) {
            plugin.punishments().ipBanAddress(s, a.get(0), join(a, idx), dur, silent);
            return true;
        }
        Target t = target(s, a.get(0));
        if (t == null) return true;
        plugin.punishments().ban(s, t, join(a, idx), dur, true, silent);
        return true;
    }

    private boolean unban(CommandSender s, String who) {
        if (!perm(s, "aurora.unban")) return true;
        plugin.punishments().unban(s, who);
        return true;
    }

    private boolean cmdKick(CommandSender s, List<String> a, boolean silent) {
        if (!perm(s, "aurora.kick")) return true;
        if (a.isEmpty()) return usage(s, "/kick <jogador> [motivo]");
        Player p = online(s, a.get(0));
        if (p == null) return true;
        plugin.punishments().kick(s, new Target(p.getUniqueId(), p.getName(), p), join(a, 1), silent);
        return true;
    }

    // ------------------------------------------------------------------ mutes

    private boolean cmdMute(CommandSender s, String label, List<String> a, boolean silent) {
        if (!perm(s, "aurora.mute")) return true;
        boolean temp = label.equalsIgnoreCase("tempmute");
        if (a.isEmpty()) return usage(s, temp ? "/tempmute <jogador> <duracao> [motivo]" : "/mute <jogador> [duracao] [motivo]");
        Target t = target(s, a.get(0));
        if (t == null) return true;
        long dur = 0;
        int idx = 1;
        if (a.size() > 1 && isDuration(a.get(1))) {
            dur = duration(a.get(1));
            idx = 2;
        } else if (temp) {
            return usage(s, "/tempmute <jogador> <duracao> [motivo]");
        }
        plugin.punishments().mute(s, t, join(a, idx), dur, silent);
        return true;
    }

    private boolean cmdUnmute(CommandSender s, List<String> a) {
        if (!perm(s, "aurora.unmute")) return true;
        if (a.isEmpty()) return usage(s, "/unmute <jogador>");
        Target t = target(s, a.get(0));
        if (t == null) return true;
        plugin.punishments().unmute(s, t);
        return true;
    }

    private boolean cmdWarn(CommandSender s, List<String> a, boolean silent) {
        if (!perm(s, "aurora.warn")) return true;
        if (a.isEmpty()) return usage(s, "/warn <jogador> [motivo]");
        Target t = target(s, a.get(0));
        if (t == null) return true;
        plugin.punishments().warn(s, t, join(a, 1), silent);
        return true;
    }

    // -------------------------------------------------------------- historico

    private boolean cmdHistory(CommandSender s, List<String> a) {
        if (!perm(s, "aurora.history")) return true;
        if (a.isEmpty()) return usage(s, "/history <jogador>");
        Target t = target(s, a.get(0));
        if (t == null) return true;
        if (s instanceof Player p) {
            new HistoryMenu(plugin, t.uuid(), t.name(), 0).open(p);
            return true;
        }
        List<Punishment> list = plugin.punishments().history(t.uuid());
        msg.send(s, "history-header", "player", t.name(), "count", list.size());
        for (int i = 0; i < Math.min(15, list.size()); i++) {
            Punishment p = list.get(i);
            msg.send(s, "history-line", "id", p.id, "type", p.type.name(), "reason", p.reason,
                    "staff", p.staff, "date", Text.formatDate(p.created),
                    "status", PunishmentManager.statusKey(p));
        }
        return true;
    }

    private boolean cmdBanlist(CommandSender s) {
        if (!perm(s, "aurora.banlist")) return true;
        List<Punishment> bans = plugin.punishments().activeBans();
        msg.send(s, "banlist-header", "count", bans.size());
        for (int i = 0; i < Math.min(20, bans.size()); i++) {
            Punishment p = bans.get(i);
            msg.send(s, "banlist-line", "id", p.id, "player", p.targetName, "reason", p.reason,
                    "duration", p.expires <= 0 ? "permanente" : Text.formatDuration(p.remainingMs()),
                    "type", p.type == Punishment.Type.IPBAN ? "IP" : "conta");
        }
        return true;
    }

    // ------------------------------------------------------------------ vanish

    private boolean cmdVanish(CommandSender s, List<String> a) {
        if (!perm(s, "aurora.vanish")) return true;
        String sub = a.isEmpty() ? "toggle" : a.get(0).toLowerCase(Locale.ROOT);

        if (sub.equals("list")) {
            List<Player> list = plugin.vanish().vanishedPlayers();
            if (list.isEmpty()) {
                msg.send(s, "vanish-list-empty");
            } else {
                msg.send(s, "vanish-list-header", "count", list.size());
                for (Player p : list) msg.send(s, "vanish-list-line", "player", p.getName());
            }
            return true;
        }
        if (!(s instanceof Player p)) {
            msg.send(s, "only-players");
            return true;
        }
        var vm = plugin.vanish();
        VanishState st = vm.state(p.getUniqueId());
        boolean on = vm.isVanished(p.getUniqueId());

        if ((sub.equals("pickup") && !perm(s, "aurora.vanish.pickup"))
                || (sub.equals("fake") && !perm(s, "aurora.vanish.fake"))
                || (sub.startsWith("vis") && !perm(s, "aurora.vanish.invisible"))) return true;

        switch (sub) {
            case "toggle" -> {
                plugin.toggleVanish(p);
            }
            case "on" -> {
                if (on) {
                    msg.send(p, "vanish-already-on");
                } else {
                    plugin.toggleVanish(p);
                }
            }
            case "off" -> {
                if (!on) {
                    msg.send(p, "vanish-already-off");
                } else {
                    plugin.toggleVanish(p);
                }
            }
            case "status" -> {
                msg.send(p, "vanish-status-header");
                msg.send(p, "vanish-status-line", "label", "Estado", "value", on ? "ligado" : "desligado");
                msg.send(p, "vanish-status-line", "label", "Visibilidade",
                        "value", st.visibleToStaff ? "a staff te vê brilhando" : "ninguém te vê, nem a staff");
                msg.send(p, "vanish-status-line", "label", "Coleta de itens", "value", st.pickup ? "ligada" : "desligada");
                msg.send(p, "vanish-status-line", "label", "Avisos falsos", "value", st.fake ? "ligados" : "desligados");
            }
            case "visibilidade", "visibility", "vis" -> {
                String v = a.size() > 1 ? a.get(1).toLowerCase(Locale.ROOT) : "toggle";
                boolean staffSees;
                if (v.equals("toggle")) {
                    staffSees = !st.visibleToStaff;
                } else if (v.equals("op") || v.equals("staff") || v.equals("sim")) {
                    staffSees = true;
                } else if (v.equals("ninguem") || v.equals("nao") || v.equals("não") || v.equals("off")) {
                    staffSees = false;
                } else {
                    return usage(s, "/vanish visibilidade <staff|ninguem>");
                }
                vm.setStaffVisibility(p, staffSees);
                msg.send(p, staffSees ? "vanish-vis-staff" : "vanish-vis-none");
            }
            case "pickup" -> {
                st.pickup = !st.pickup;
                plugin.data().markDirty();
                msg.send(p, st.pickup ? "vanish-pickup-on" : "vanish-pickup-off");
            }
            case "fake" -> {
                st.fake = !st.fake;
                plugin.data().markDirty();
                msg.send(p, st.fake ? "vanish-fake-on" : "vanish-fake-off");
            }
            default -> msg.send(p, "vanish-usage");
        }
        return true;
    }

    // ------------------------------------------------------------------ freeze

    private boolean cmdFreeze(CommandSender s, List<String> a, boolean forceOff) {
        if (!perm(s, "aurora.freeze")) return true;
        if (a.isEmpty()) return usage(s, forceOff ? "/unfreeze <jogador>" : "/freeze <jogador>");
        Target t = target(s, a.get(0));
        if (t == null) return true;
        if (forceOff) {
            if (!plugin.freeze().isFrozen(t.uuid())) {
                msg.send(s, "not-frozen", "player", t.name());
                return true;
            }
        }
        plugin.toggleFreeze(s, t.uuid());
        return true;
    }

    // ------------------------------------------------------------------ invsee

    private boolean cmdInvsee(CommandSender s, List<String> a, boolean ender) {
        if (!perm(s, ender ? "aurora.enderchest" : "aurora.invsee")) return true;
        if (!(s instanceof Player p)) {
            msg.send(s, "only-players");
            return true;
        }
        if (a.isEmpty()) return usage(s, ender ? "/endersee <jogador>" : "/invsee <jogador>");
        Player t = online(s, a.get(0));
        if (t == null) return true;
        if (ender) {
            plugin.openEnderChest(p, t);
        } else {
            plugin.openInvsee(p, t);
        }
        return true;
    }

    // --------------------------------------------------------------- broadcast

    private boolean cmdBroadcast(CommandSender s, List<String> a) {
        if (!perm(s, "aurora.broadcast")) return true;
        if (a.isEmpty()) return usage(s, "/broadcast [title|actionbar|all] <mensagem>");
        String mode = "chat";
        int idx = 0;
        String first = a.get(0).toLowerCase(Locale.ROOT);
        if (a.size() > 1 && (first.equals("title") || first.equals("actionbar") || first.equals("all") || first.equals("chat"))) {
            mode = first;
            idx = 1;
        }
        if (!mode.equals("chat") && !perm(s, "aurora.broadcast.title")) return true;
        plugin.broadcast(s, mode, join(a, idx));
        return true;
    }

    private boolean cmdVoiceBroadcast(CommandSender s, List<String> a) {
        if (!perm(s, "aurora.voice.broadcast")) return true;
        if (!a.isEmpty() && a.get(0).equalsIgnoreCase("end")) {
            plugin.voice().setBroadcaster(null);
            msg.send(s, "voice-broadcast-ended");
            return true;
        }
        if (!(s instanceof Player p)) {
            msg.send(s, "only-players");
            return true;
        }
        plugin.toggleVoiceBroadcast(p);
        return true;
    }

    private boolean cmdVoiceMute(CommandSender s, List<String> a, boolean mute) {
        if (!perm(s, "aurora.voice.mute")) return true;
        if (a.isEmpty()) return usage(s, mute ? "/vmute <jogador>" : "/vunmute <jogador>");
        Target t = target(s, a.get(0));
        if (t == null) return true;
        plugin.voice().setMuted(t.uuid(), mute);
        msg.send(s, mute ? "voice-muted-sender" : "voice-unmuted-sender", "player", t.name());
        if (t.online() != null) msg.send(t.online(), mute ? "voice-muted-target" : "voice-unmuted-target");
        return true;
    }

    private boolean voiceMuteAll(CommandSender s, boolean on) {
        if (!perm(s, "aurora.voice.muteall")) return true;
        plugin.voice().setMuteAll(on);
        msg.send(s, on ? "voice-muteall-on" : "voice-muteall-off");
        return true;
    }

    // ----------------------------------------------------------- protecao / chat

    private boolean cmdLockdown(CommandSender s, List<String> a) {
        if (!perm(s, "aurora.lockdown")) return true;
        var pr = plugin.protection();
        boolean on = a.isEmpty() ? !pr.isLockdown() : a.get(0).equalsIgnoreCase("on");
        if (!a.isEmpty() && !a.get(0).equalsIgnoreCase("on") && !a.get(0).equalsIgnoreCase("off")) {
            return usage(s, "/lockdown [on|off]");
        }
        pr.setLockdown(on);
        if (!on) pr.clearAttack();
        msg.send(s, on ? "lockdown-on" : "lockdown-off");
        return true;
    }

    private boolean cmdChat(CommandSender s, List<String> a) {
                if (a.isEmpty()) return usage(s, "/chat <clear|lock|unlock|slow> [segundos]");
        String acao = a.get(0).toLowerCase(Locale.ROOT);
        String node = switch (acao) {
            case "clear" -> "aurora.chat.clear";
            case "lock", "unlock" -> "aurora.chat.lock";
            case "slow" -> "aurora.chat.slow";
            default -> "aurora.chat";
        };
        if (!perm(s, node)) return true;
        var pr = plugin.protection();
        switch (a.get(0).toLowerCase(Locale.ROOT)) {
            case "clear" -> plugin.clearChat(s);
            case "lock" -> {
                pr.setChatLocked(true);
                msg.send(s, "chat-lock-on");
            }
            case "unlock" -> {
                pr.setChatLocked(false);
                msg.send(s, "chat-lock-off");
            }
            case "slow" -> {
                int sec = 0;
                if (a.size() > 1) {
                    try {
                        sec = Integer.parseInt(a.get(1));
                    } catch (NumberFormatException e) {
                        return usage(s, "/chat slow <segundos>");
                    }
                }
                pr.setSlowSeconds(sec);
                msg.send(s, sec > 0 ? "chat-slow-on" : "chat-slow-off", "seconds", sec);
            }
            default -> {
                return usage(s, "/chat <clear|lock|unlock|slow> [segundos]");
            }
        }
        return true;
    }

    // ------------------------------------------------------------------- tab

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String alias, String[] args) {
        String name = c.getName().toLowerCase(Locale.ROOT);
        String cur = args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();

        switch (name) {
            case "aurora" -> {
                if (args.length == 1) out.addAll(List.of("help", "about", "reload"));
            }
            case "vanish" -> {
                if (args.length == 1) {
                    out.addAll(List.of("on", "off", "toggle", "list", "status", "visibilidade", "pickup", "fake"));
                } else if (args.length == 2) {
                    out.addAll(List.of("staff", "ninguem"));
                }
            }
            case "broadcast" -> {
                if (args.length == 1) out.addAll(List.of("title", "actionbar", "all", "chat"));
            }
            case "vbroadcast" -> {
                if (args.length == 1) out.add("end");
            }
            case "lockdown" -> {
                if (args.length == 1) out.addAll(List.of("on", "off"));
            }
            case "chat" -> {
                if (args.length == 1) out.addAll(List.of("clear", "lock", "unlock", "slow"));
            }
            case "ban", "mute", "ipban" -> {
                if (args.length == 1) {
                    addPlayers(out);
                } else if (args.length == 2) {
                    out.addAll(DURATIONS);
                    out.add("-s");
                }
            }
            case "unban" -> {
                if (args.length == 1) {
                    for (Punishment p : plugin.punishments().activeBans()) out.add(p.targetName);
                }
            }
            case "vmuteall", "vunmuteall", "banlist" -> {
                // sem argumentos
            }
            default -> {
                if (args.length == 1) addPlayers(out);
                else if (args.length >= 2 && List.of("kick", "warn").contains(name)) out.add("-s");
            }
        }
        out.removeIf(o -> !o.toLowerCase(Locale.ROOT).startsWith(cur));
        return out;
    }

    private void addPlayers(List<String> out) {
        for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
    }
}
