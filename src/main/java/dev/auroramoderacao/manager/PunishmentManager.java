package dev.auroramoderacao.manager;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.data.DataStore;
import dev.auroramoderacao.data.Punishment;
import dev.auroramoderacao.data.Punishment.Type;
import dev.auroramoderacao.util.Messages;
import dev.auroramoderacao.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Bans, mutes, warns e kicks. */
public final class PunishmentManager {

    /** Alvo de uma punicao (online ou conhecido do cache). */
    public record Target(UUID uuid, String name, Player online) {
    }

    /** Duracao "auto": escolhida pela escala do motivo. */
    public static final long AUTO = -2L;
    private static final String REPLACED = "substituída";

    private final AuroraModeracao plugin;
    private final DataStore data;
    private final Messages msg;

    public PunishmentManager(AuroraModeracao plugin) {
        this.plugin = plugin;
        this.data = plugin.data();
        this.msg = plugin.messages();
    }

    // ------------------------------------------------------------------ alvo

    public Target resolve(String name) {
        Player p = Bukkit.getPlayerExact(name);
        if (p != null) return new Target(p.getUniqueId(), p.getName(), p);
        for (var e : data.names.entrySet()) {
            if (e.getValue().equalsIgnoreCase(name)) {
                return new Target(e.getKey(), e.getValue(), null);
            }
        }
        OfflinePlayer off = Bukkit.getOfflinePlayerIfCached(name);
        if (off != null) {
            return new Target(off.getUniqueId(), off.getName() != null ? off.getName() : name, null);
        }
        return null;
    }

    public static String ipOf(Player p) {
        return p.getAddress() == null ? null : p.getAddress().getAddress().getHostAddress();
    }

    public static String staffName(CommandSender s) {
        return s instanceof Player ? s.getName() : "Console";
    }

    // --------------------------------------------------------------- consulta

    public Punishment activeBan(UUID uuid, String ip) {
        Punishment best = null;
        for (Punishment p : data.punishments) {
            if (!p.type.isBan() || !p.isInForce()) continue;
            boolean match = (p.target != null && p.target.equals(uuid))
                    || (p.type == Type.IPBAN && ip != null && ip.equals(p.ip));
            if (match) best = p;
        }
        return best;
    }

    public Punishment activeIpBan(String ip) {
        for (Punishment p : data.punishments) {
            if (p.type == Type.IPBAN && p.isInForce() && ip.equals(p.ip)) return p;
        }
        return null;
    }

    public Punishment activeMute(UUID uuid) {
        Punishment best = null;
        for (Punishment p : data.punishments) {
            if (p.type == Type.MUTE && p.isInForce() && uuid.equals(p.target)) best = p;
        }
        return best;
    }

    public boolean isMuted(UUID uuid) {
        return activeMute(uuid) != null;
    }

    public List<Punishment> history(UUID uuid) {
        List<Punishment> out = new ArrayList<>();
        for (Punishment p : data.punishments) {
            if (uuid.equals(p.target)) out.add(p);
        }
        out.sort(Comparator.comparingLong((Punishment p) -> p.created).reversed());
        return out;
    }

    public List<Punishment> recent(int limit) {
        List<Punishment> out = new ArrayList<>(data.punishments);
        out.sort(Comparator.comparingLong((Punishment p) -> p.created).reversed());
        return out.size() > limit ? new ArrayList<>(out.subList(0, limit)) : out;
    }

    public List<Punishment> activeBans() {
        List<Punishment> out = new ArrayList<>();
        for (Punishment p : data.punishments) {
            if (p.type.isBan() && p.isInForce()) out.add(p);
        }
        out.sort(Comparator.comparingLong((Punishment p) -> p.created).reversed());
        return out;
    }

    public int countWarns(UUID uuid) {
        int n = 0;
        for (Punishment p : data.punishments) {
            if (p.type == Type.WARN && p.active && uuid.equals(p.target)) n++;
        }
        return n;
    }

    public static String statusKey(Punishment p) {
        if (!p.active) return "removida";
        if (p.isExpired()) return "expirada";
        return "ativa";
    }

    // ---------------------------------------------------------------- criacao

    private Punishment create(Type type, UUID target, String name, String ip, String reason,
                              String staff, long durationMs) {
        long now = System.currentTimeMillis();
        Punishment p = new Punishment(data.nextId.getAndIncrement(), type, target, name, ip, reason,
                staff, now, durationMs > 0 ? now + durationMs : 0, type != Type.KICK);
        data.punishments.add(p);
        data.markDirty();
        return p;
    }

    private boolean canPunish(CommandSender staff, Target t) {
        if (staff instanceof Player sp && sp.getUniqueId().equals(t.uuid())) {
            msg.send(staff, "cannot-self");
            return false;
        }
        if (!dev.auroramoderacao.staff.Cargos.podeAgir(plugin, staff, t.uuid(), t.online())) {
            msg.send(staff, "target-exempt", "player", t.name());
            return false;
        }
        if (t.online() == null && staff instanceof Player sp && !sp.hasPermission("aurora.punish.offline")) {
            msg.send(staff, "no-permission");
            return false;
        }
        if (t.online() != null && t.online().hasPermission("aurora.exempt")) {
            msg.send(staff, "target-exempt", "player", t.name());
            return false;
        }
        if (t.online() == null && data.exempt.contains(t.uuid()) && staff instanceof Player) {
            msg.send(staff, "target-exempt", "player", t.name());
            return false;
        }
        return true;
    }

    // ------------------------------------------------------- escala e limites

    /** Resolve a duracao "auto"; retorna -1 se o motivo nao tem escala. */
    private long escalate(CommandSender staff, UUID target, Type type, String reason) {
        var section = plugin.getConfig().getConfigurationSection("punishments.escalation");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                if (!key.equalsIgnoreCase(reason)) continue;
                List<String> steps = section.getStringList(key);
                if (steps.isEmpty()) break;
                int before = 0;
                for (Punishment p : data.punishments) {
                    boolean sameKind = type == Type.MUTE ? p.type == Type.MUTE : p.type.isBan();
                    // punicoes anuladas pela staff nao contam como reincidencia
                    boolean annulled = p.removedBy != null && !REPLACED.equals(p.removedBy);
                    if (sameKind && !annulled && target.equals(p.target) && p.reason.equalsIgnoreCase(reason)) before++;
                }
                long ms = Text.parseDuration(steps.get(Math.min(before, steps.size() - 1)));
                if (ms >= 0) return ms;
                break;
            }
        }
        msg.send(staff, "no-escalation", "reason", reason);
        return -1;
    }

    /**
     * Confere o limite do cargo (punishments.limits.<cargo>).
     * Sem nenhum cargo com limite, ou com aurora.limit.bypass, nao ha limite.
     */
    private boolean withinLimit(CommandSender staff, UUID target, Type type, long durationMs) {
        if (!(staff instanceof Player sp) || sp.hasPermission("aurora.limit.bypass")) return true;
        var limits = plugin.getConfig().getConfigurationSection("punishments.limits");
        if (limits == null) return true;
        String kind = type == Type.MUTE ? "mute" : "ban";
        boolean limited = false;
        long max = -1; // -1 = nao pode
        for (String role : limits.getKeys(false)) {
            if (!sp.hasPermission("aurora.limit." + role)) continue;
            limited = true;
            long ms = Text.parseDuration(limits.getString(role + "." + kind, "nao"));
            if (ms == 0) return true; // perm
            max = Math.max(max, ms);
        }
        if (!limited) return true;
        boolean ok = durationMs > 0 && durationMs <= max;
        // tambem nao pode encurtar uma punicao maior que o proprio limite
        for (Punishment p : data.punishments) {
            boolean sameKind = type == Type.MUTE ? p.type == Type.MUTE : p.type.isBan();
            if (target != null && sameKind && p.isInForce() && target.equals(p.target)
                    && (p.expires <= 0 || p.remainingMs() > max)) {
                ok = false;
            }
        }
        if (!ok) msg.send(staff, "limit-exceeded", "max", max > 0 ? Text.formatDuration(max) : "nenhum");
        return ok;
    }

    private String defaultReason(String reason) {
        return reason == null || reason.isBlank()
                ? plugin.getConfig().getString("punishments.default-reason", "Sem motivo informado")
                : reason.trim();
    }

    // ------------------------------------------------------------------ acoes

    public boolean ban(CommandSender staff, Target t, String reason, long durationMs, boolean ipBan, boolean silent) {
        if (!canPunish(staff, t)) return false;
        reason = defaultReason(reason);
        Type kind = ipBan ? Type.IPBAN : Type.BAN;
        if (durationMs == AUTO) durationMs = escalate(staff, t.uuid(), kind, reason);
        if (durationMs < 0 || !withinLimit(staff, t.uuid(), kind, durationMs)) return false;
        String ip = t.online() != null ? ipOf(t.online()) : data.lastIp.get(t.uuid());
        if (ipBan && ip == null) {
            msg.send(staff, "no-ip-known", "player", t.name());
            return false;
        }
        revokeActive(t.uuid(), true, REPLACED, false);
        Punishment p = create(ipBan ? Type.IPBAN : Type.BAN, t.uuid(), t.name(), ipBan ? ip : null,
                reason, staffName(staff), durationMs);

        if (t.online() != null) t.online().kick(banScreen(p));
        if (ipBan) kickIpMatches(p);

        announce(ipBan ? "notify-ipban" : "notify-ban", ipBan ? "public-ipban" : "public-ban", silent,
                "staff", staffName(staff), "player", t.name(), "reason", reason,
                "duration", Text.formatDuration(durationMs), "id", p.id);
        return true;
    }

    /** IP ban direto por endereco (jogador nao necessariamente conhecido). */
    public boolean ipBanAddress(CommandSender staff, String ip, String reason, long durationMs, boolean silent) {
        reason = defaultReason(reason);
        if (durationMs == AUTO) {
            msg.send(staff, "no-escalation", "reason", reason);
            return false;
        }
        if (!withinLimit(staff, null, Type.IPBAN, durationMs)) return false;
        Punishment p = create(Type.IPBAN, null, ip, ip, reason, staffName(staff), durationMs);
        kickIpMatches(p);
        announce("notify-ipban", "public-ipban", silent,
                "staff", staffName(staff), "player", ip, "reason", reason,
                "duration", Text.formatDuration(durationMs), "id", p.id);
        return true;
    }

    private void kickIpMatches(Punishment p) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.hasPermission("aurora.exempt")) continue;
            if (p.ip != null && p.ip.equals(ipOf(online))) {
                online.kick(banScreen(p));
            }
        }
    }

    public boolean unban(CommandSender staff, String nameOrIp) {
        String by = staffName(staff);
        Target alvo = resolve(nameOrIp);
        for (Punishment p : data.punishments) {
            boolean mesmo = nameOrIp.equals(p.ip) || (alvo != null && alvo.uuid().equals(p.target));
            if (p.type.isBan() && p.isInForce() && mesmo && !podeRevogar(staff, p)) return false;
        }
        int n = 0;
        if (dev.auroramoderacao.command.Commands.IP.matcher(nameOrIp).matches()) {
            for (Punishment p : data.punishments) {
                if (p.type == Type.IPBAN && p.isInForce() && nameOrIp.equals(p.ip)) {
                    revokeOne(p, by);
                    n++;
                }
            }
        } else {
            Target t = resolve(nameOrIp);
            if (t != null) n = revokeActive(t.uuid(), true, by, true);
        }
        if (n == 0) {
            msg.send(staff, "not-banned", "player", nameOrIp);
            return false;
        }
        announce("notify-unban", null, true, "staff", by, "player", nameOrIp);
        return true;
    }

    public boolean mute(CommandSender staff, Target t, String reason, long durationMs, boolean silent) {
        if (!canPunish(staff, t)) return false;
        reason = defaultReason(reason);
        if (durationMs == AUTO) durationMs = escalate(staff, t.uuid(), Type.MUTE, reason);
        if (durationMs < 0 || !withinLimit(staff, t.uuid(), Type.MUTE, durationMs)) return false;
        revokeActive(t.uuid(), false, REPLACED, false);
        Punishment p = create(Type.MUTE, t.uuid(), t.name(), null, reason, staffName(staff), durationMs);
        if (t.online() != null) {
            msg.send(t.online(), "muted-target", "reason", reason, "duration", Text.formatDuration(durationMs));
        }
        announce("notify-mute", "public-mute", silent,
                "staff", staffName(staff), "player", t.name(), "reason", reason,
                "duration", Text.formatDuration(durationMs), "id", p.id);
        return true;
    }

    /** Sem a permissao .others, a staff so revoga o que ela mesma aplicou. */
    private boolean podeRevogar(CommandSender staff, Punishment p) {
        String perm = p.type == Type.MUTE ? "aurora.unmute.others" : "aurora.unban.others";
        if (!(staff instanceof Player) || staff.getName().equalsIgnoreCase(p.staff) || staff.hasPermission(perm)) {
            return true;
        }
        msg.send(staff, "no-permission");
        return false;
    }

    public boolean unmute(CommandSender staff, Target t) {
        for (Punishment p : data.punishments) {
            if (p.type == Type.MUTE && p.isInForce() && t.uuid().equals(p.target) && !podeRevogar(staff, p)) return false;
        }
        int n = revokeActive(t.uuid(), false, staffName(staff), true);
        if (n == 0) {
            msg.send(staff, "not-muted", "player", t.name());
            return false;
        }
        if (t.online() != null) msg.send(t.online(), "unmuted-target");
        announce("notify-unmute", null, true, "staff", staffName(staff), "player", t.name());
        return true;
    }

    public boolean warn(CommandSender staff, Target t, String reason, boolean silent) {
        if (!canPunish(staff, t)) return false;
        reason = defaultReason(reason);
        Punishment p = create(Type.WARN, t.uuid(), t.name(), null, reason, staffName(staff), 0);
        if (t.online() != null) {
            msg.send(t.online(), "warned-target", "reason", reason);
            t.online().playSound(t.online().getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.7f);
        }
        announce("notify-warn", "public-warn", silent,
                "staff", staffName(staff), "player", t.name(), "reason", reason, "id", p.id);

        int limit = plugin.getConfig().getInt("punishments.auto-ban-warns", 0);
        if (limit > 0 && countWarns(t.uuid()) >= limit) {
            long dur = Text.parseDuration(plugin.getConfig().getString("punishments.auto-ban-duration", "1d"));
            ban(Bukkit.getConsoleSender(), t, "Limite de avisos atingido (" + limit + ")", Math.max(dur, 0), false, false);
        }
        return true;
    }

    public boolean kick(CommandSender staff, Target t, String reason, boolean silent) {
        if (t.online() == null) {
            msg.send(staff, "player-offline", "player", t.name());
            return false;
        }
        if (!canPunish(staff, t)) return false;
        reason = defaultReason(reason);
        Punishment p = create(Type.KICK, t.uuid(), t.name(), null, reason, staffName(staff), 0);
        t.online().kick(msg.get("kick-screen-text", "reason", reason, "id", p.id));
        announce("notify-kick", "public-kick", silent,
                "staff", staffName(staff), "player", t.name(), "reason", reason, "id", p.id);
        return true;
    }

    // ---------------------------------------------------------------- revogar

    private int revokeActive(UUID uuid, boolean bans, String by, boolean report) {
        int n = 0;
        for (Punishment p : data.punishments) {
            if (!p.isInForce() || !uuid.equals(p.target)) continue;
            if (bans ? p.type.isBan() : p.type == Type.MUTE) {
                revokeOne(p, by);
                n++;
            }
        }
        return n;
    }

    private void revokeOne(Punishment p, String by) {
        p.active = false;
        p.removedBy = by;
        p.removedAt = System.currentTimeMillis();
        data.markDirty();
    }

    /** Usado pelo menu de historico. */
    public boolean revokeById(int id, CommandSender staff) {
        for (Punishment p : data.punishments) {
            if (p.id == id && p.isInForce() && p.type != Type.KICK) {
                if (p.type != Type.WARN && !podeRevogar(staff, p)) return false;
                revokeOne(p, staffName(staff));
                if (p.type == Type.MUTE && p.target != null) {
                    Player t = Bukkit.getPlayer(p.target);
                    if (t != null) msg.send(t, "unmuted-target");
                }
                announce(p.type == Type.MUTE ? "notify-unmute" : "notify-unban", null, true,
                        "staff", staffName(staff), "player", p.targetName);
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------- telas

    public Component banScreen(Punishment p) {
        boolean showStaff = plugin.getConfig().getBoolean("punishments.show-staff-on-screen", false);
        String remaining = p.expires <= 0 ? "Permanente" : Text.formatDuration(p.remainingMs());
        String expires = p.expires <= 0 ? "Nunca" : Text.formatDate(p.expires);
        List<Component> lines = msg.getList(p.type == Type.IPBAN ? "ipban-screen" : "ban-screen",
                "reason", p.reason,
                "duration", remaining,
                "expires", expires,
                "id", p.id,
                "staff", showStaff ? p.staff : "Staff",
                "appeal", plugin.getConfig().getString("punishments.appeal", "Fale com a staff"));
        return Component.join(JoinConfiguration.newlines(), lines);
    }

    private void announce(String staffKey, String publicKey, boolean silent, Object... pairs) {
        Component staffMsg = msg.get(staffKey, pairs);
        Component pub = null;
        if (publicKey != null && !silent && plugin.getConfig().getBoolean("punishments.public-broadcast", true)) {
            pub = msg.get(publicKey, pairs);
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.hasPermission("aurora.notify")) {
                p.sendMessage(staffMsg);
            } else if (pub != null) {
                p.sendMessage(pub);
            }
        }
        Bukkit.getConsoleSender().sendMessage(staffMsg);
        // nao manda IPs para o Discord
        Object[] safe = pairs.clone();
        for (int i = 1; i < safe.length; i += 2) {
            String v = String.valueOf(safe[i]);
            if ("player".equals(safe[i - 1]) && (v.matches("[0-9.]+\\.[0-9]+\\.[0-9]+\\.[0-9]+") || v.contains(":"))) {
                safe[i] = "[IP oculto]";
            }
        }
        plugin.discord().send("punishments", msg.plain(staffKey, safe));
    }

    public static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
