package dev.auroramoderacao.manager;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.data.DataStore;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Protecoes: lockdown, antibot, limites por IP, anti-VPN, filtros de chat e comandos. */
public final class ProtectionManager {

    /** Resultado de uma verificacao: chave da mensagem + placeholders. */
    public record Verdict(String key, Object[] pairs) {
        static Verdict of(String key, Object... pairs) {
            return new Verdict(key, pairs);
        }
    }

    private static final Pattern IP_PATTERN = Pattern.compile("\\b(?:\\d{1,3}\\s?[.,]\\s?){3}\\d{1,3}\\b");
    private static final Pattern LINK_PATTERN = Pattern.compile(
            "(?i)\\b[a-z0-9-]{2,}\\s?(?:\\.|\\(dot\\)|\\[dot\\]|\\sdot\\s)\\s?(?:com|net|org|gg|br|io|xyz|me|tk|ml|ga|cf|gq|ru|club|fun|online|site|gl|ly)\\b");

    private final AuroraModeracao plugin;
    private final DataStore data;

    private volatile boolean lockdown;
    private volatile boolean chatLocked;
    private volatile int slowSeconds;
    private volatile long attackUntil;

    private final Deque<Long> recentJoins = new ArrayDeque<>();
    private final Map<String, Deque<Long>> ipLogins = new ConcurrentHashMap<>();
    private final Map<String, Integer> ipOnline = new ConcurrentHashMap<>();
    private final Map<String, long[]> vpnCache = new ConcurrentHashMap<>(); // ip -> {flag, timestamp}
    private final Map<UUID, Long> lastChat = new ConcurrentHashMap<>();
    private final Map<UUID, String> lastMessage = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastMessageAt = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastCommand = new ConcurrentHashMap<>();
    private final Deque<Long> vpnLookups = new ArrayDeque<>();
    private HttpClient http;

    public ProtectionManager(AuroraModeracao plugin) {
        this.plugin = plugin;
        this.data = plugin.data();
    }

    private FileConfiguration cfg() {
        return plugin.getConfig();
    }

    public boolean enabled() {
        return cfg().getBoolean("protection.enabled", true);
    }

    // ------------------------------------------------------------- estados

    public boolean isLockdown() {
        return lockdown;
    }

    public void setLockdown(boolean value) {
        this.lockdown = value;
    }

    public boolean isChatLocked() {
        return chatLocked;
    }

    public void setChatLocked(boolean value) {
        this.chatLocked = value;
    }

    public int slowSeconds() {
        return slowSeconds;
    }

    public void setSlowSeconds(int seconds) {
        this.slowSeconds = Math.max(0, seconds);
    }

    public boolean isUnderAttack() {
        return System.currentTimeMillis() < attackUntil;
    }

    public void clearAttack() {
        attackUntil = 0;
    }

    public boolean antiBotEnabled() {
        return cfg().getBoolean("protection.antibot.enabled", true);
    }

    public void setAntiBot(boolean value) {
        cfg().set("protection.antibot.enabled", value);
        plugin.saveConfig();
    }

    public boolean chatFilterEnabled() {
        return cfg().getBoolean("protection.chat.enabled", true);
    }

    public void setChatFilter(boolean value) {
        cfg().set("protection.chat.enabled", value);
        plugin.saveConfig();
    }

    public boolean antiVpnEnabled() {
        return cfg().getBoolean("protection.anti-vpn.enabled", false);
    }

    public void setAntiVpn(boolean value) {
        cfg().set("protection.anti-vpn.enabled", value);
        plugin.saveConfig();
    }

    // ------------------------------------------------------------ jogadores online

    public void onJoin(Player p) {
        String ip = PunishmentManager.ipOf(p);
        if (ip != null) ipOnline.merge(ip, 1, Integer::sum);
        data.names.put(p.getUniqueId(), p.getName());
        if (ip != null) data.lastIp.put(p.getUniqueId(), ip);
        data.rememberIp(p.getUniqueId(), ip);
        updateExempt(p);
        if (p.hasPermission("aurora.protection.bypass")) data.trusted.add(p.getUniqueId());
        data.markDirty();
    }

    private void updateExempt(Player p) {
        if (p.hasPermission("aurora.exempt")) data.exempt.add(p.getUniqueId());
        else data.exempt.remove(p.getUniqueId());
        int peso = dev.auroramoderacao.staff.Cargos.peso(p);
        if (peso > 0) data.pesos.put(p.getUniqueId(), peso);
        else data.pesos.remove(p.getUniqueId());
        data.markDirty();
    }

    public void onQuit(Player p) {
        updateExempt(p);
        String ip = PunishmentManager.ipOf(p);
        if (ip != null) {
            ipOnline.computeIfPresent(ip, (k, v) -> v <= 1 ? null : v - 1);
        }
        UUID id = p.getUniqueId();
        lastChat.remove(id);
        lastMessage.remove(id);
        lastMessageAt.remove(id);
        lastCommand.remove(id);
    }

    // ---------------------------------------------------------------- login

    /**
     * Chamado na thread assincrona do pre-login.
     * @return componente de kick, ou null se o login e permitido
     */
    public Component checkLogin(String name, UUID uuid, String ip) {
        if (!enabled()) return null;
        var m = plugin.messages();

        if (data.trusted.contains(uuid)) return null;
        if (cfg().getStringList("protection.bypass-names").stream().anyMatch(n -> n.equalsIgnoreCase(name))) return null;
        if (ip != null && cfg().getStringList("protection.ip-whitelist").contains(ip)) return null;

        // nome
        if (cfg().getBoolean("protection.name-filter.enabled", true)) {
            String regex = cfg().getString("protection.name-filter.regex", "^[A-Za-z0-9_.]{3,16}$");
            if (!safeMatches(regex, name)) return m.get("kick-name", "reason", "nome invalido");
            for (String pattern : cfg().getStringList("protection.name-filter.blocked-patterns")) {
                if (safeFind(pattern, name)) return m.get("kick-name", "reason", "nome bloqueado");
            }
        }

        if (lockdown) return m.get("kick-lockdown");

        boolean knownPlayer = data.names.containsKey(uuid);

        if (antiBotEnabled()) {
            long now = System.currentTimeMillis();
            if (now < attackUntil && !knownPlayer) return m.get("kick-antibot");
            if (recordJoinAndDetect(now)) {
                if (!knownPlayer) return m.get("kick-antibot");
            }
        }

        if (ip != null) {
            int maxAccounts = cfg().getInt("protection.ip-limits.max-accounts-per-ip", 3);
            if (maxAccounts > 0 && ipOnline.getOrDefault(ip, 0) >= maxAccounts) {
                return m.get("kick-ip-limit");
            }
            int maxLogins = cfg().getInt("protection.ip-limits.max-logins-per-window", 4);
            int window = cfg().getInt("protection.ip-limits.window-seconds", 30);
            if (maxLogins > 0 && tooManyLogins(ip, maxLogins, window)) {
                return m.get("kick-ip-rate");
            }
            if (antiVpnEnabled() && !knownTrustedByName(name) && isVpn(ip)) {
                return m.get("kick-vpn");
            }
        }
        return null;
    }

    private boolean knownTrustedByName(String name) {
        return cfg().getStringList("protection.anti-vpn.allowed-names").stream().anyMatch(n -> n.equalsIgnoreCase(name));
    }

    private synchronized boolean recordJoinAndDetect(long now) {
        int threshold = cfg().getInt("protection.antibot.join-threshold", 8);
        long window = cfg().getInt("protection.antibot.window-seconds", 10) * 1000L;
        recentJoins.addLast(now);
        while (!recentJoins.isEmpty() && now - recentJoins.peekFirst() > window) recentJoins.pollFirst();
        if (threshold > 0 && recentJoins.size() >= threshold && now >= attackUntil) {
            attackUntil = now + cfg().getInt("protection.antibot.attack-duration-seconds", 120) * 1000L;
            int seconds = cfg().getInt("protection.antibot.attack-duration-seconds", 120);
            Bukkit.getScheduler().runTask(plugin, () -> alertStaff("alert-attack", "seconds", seconds));
            return true;
        }
        return now < attackUntil;
    }

    private boolean tooManyLogins(String ip, int max, int windowSeconds) {
        long now = System.currentTimeMillis();
        Deque<Long> q = ipLogins.computeIfAbsent(ip, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && now - q.peekFirst() > windowSeconds * 1000L) q.pollFirst();
            q.addLast(now);
            return q.size() > max;
        }
    }

    /** Limpeza periodica de mapas antigos. */
    public void cleanup() {
        long now = System.currentTimeMillis();
        ipLogins.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                return e.getValue().isEmpty() || now - e.getValue().peekLast() > 600_000L;
            }
        });
        vpnCache.entrySet().removeIf(e -> now - e.getValue()[1] > 21_600_000L);
    }

    // --------------------------------------------------------------- anti-VPN

    private boolean isVpn(String ip) {
        try {
            InetAddress addr = InetAddress.getByName(ip);
            if (addr.isLoopbackAddress() || addr.isSiteLocalAddress() || addr.isLinkLocalAddress()
                    || addr.isAnyLocalAddress()) {
                return false;
            }
        } catch (Exception e) {
            return false;
        }
        long now = System.currentTimeMillis();
        long[] cached = vpnCache.get(ip);
        if (cached != null && now - cached[1] < 21_600_000L) return cached[0] == 1;

        synchronized (vpnLookups) {          // limite do plano gratuito: ~45/min
            while (!vpnLookups.isEmpty() && now - vpnLookups.peekFirst() > 60_000L) vpnLookups.pollFirst();
            if (vpnLookups.size() >= 40) return false;
            vpnLookups.addLast(now);
        }
        try {
            if (http == null) {
                http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
            }
            HttpRequest req = HttpRequest.newBuilder(
                            URI.create("http://ip-api.com/json/" + ip + "?fields=status,proxy,hosting"))
                    .timeout(Duration.ofSeconds(3)).GET().build();
            String body = http.send(req, HttpResponse.BodyHandlers.ofString()).body().replace(" ", "");
            if (!body.contains("\"status\":\"success\"")) return false;
            boolean flagged = body.contains("\"proxy\":true")
                    || (cfg().getBoolean("protection.anti-vpn.block-hosting", false) && body.contains("\"hosting\":true"));
            vpnCache.put(ip, new long[]{flagged ? 1 : 0, now});
            return flagged;
        } catch (Exception e) {
            return false; // falha na consulta: deixa entrar
        }
    }

    // ------------------------------------------------------------------ chat

    public Verdict checkChat(Player p, String message) {
        if (!enabled() || p.hasPermission("aurora.protection.bypass")) return null;
        long now = System.currentTimeMillis();
        UUID id = p.getUniqueId();

        if (chatLocked) return Verdict.of("chat-locked");
        if (!chatFilterEnabled()) return null;

        Long last = lastChat.get(id);
        if (slowSeconds > 0 && last != null && now - last < slowSeconds * 1000L) {
            long left = (slowSeconds * 1000L - (now - last) + 999) / 1000;
            return Verdict.of("chat-slow", "seconds", left);
        }
        long minDelay = cfg().getLong("protection.chat.min-delay-ms", 600);
        if (last != null && now - last < minDelay) return Verdict.of("chat-too-fast");

        String norm = message.trim().toLowerCase(Locale.ROOT);
        long repeatMs = cfg().getInt("protection.chat.repeat-block-seconds", 15) * 1000L;
        String prev = lastMessage.get(id);
        Long prevAt = lastMessageAt.get(id);
        if (repeatMs > 0 && prev != null && prevAt != null && prev.equals(norm) && now - prevAt < repeatMs) {
            return Verdict.of("chat-repeat");
        }

        if (cfg().getBoolean("protection.chat.caps.enabled", true)) {
            int minLen = cfg().getInt("protection.chat.caps.min-length", 8);
            int maxPct = cfg().getInt("protection.chat.caps.max-percent", 70);
            int letters = 0;
            int upper = 0;
            for (char c : message.toCharArray()) {
                if (Character.isLetter(c)) {
                    letters++;
                    if (Character.isUpperCase(c)) upper++;
                }
            }
            if (letters >= minLen && upper * 100 / letters > maxPct) return Verdict.of("chat-caps");
        }

        if (cfg().getBoolean("protection.chat.block-links", true) && containsLink(message)) {
            alertStaffAsync("alert-link", "player", p.getName(), "message", message);
            return Verdict.of("chat-link");
        }

        if (containsBlockedWord(message)) {
            if (cfg().getBoolean("protection.chat.alert-staff", true)) {
                alertStaffAsync("alert-word", "player", p.getName(), "message", message);
            }
            return Verdict.of("chat-blocked-word");
        }

        lastChat.put(id, now);
        lastMessage.put(id, norm);
        lastMessageAt.put(id, now);
        return null;
    }

    private boolean containsLink(String message) {
        String check = message;
        for (String allowed : cfg().getStringList("protection.chat.link-whitelist")) {
            check = check.replaceAll("(?i)" + Pattern.quote(allowed), "");
        }
        return IP_PATTERN.matcher(check).find() || LINK_PATTERN.matcher(check).find();
    }

    private boolean containsBlockedWord(String message) {
        Set<String> blocked = new HashSet<>();
        for (String w : cfg().getStringList("protection.chat.blocked-words")) {
            blocked.add(normalizeWord(w));
        }
        if (blocked.isEmpty()) return false;
        for (String token : message.split("[\\s.,;:!?()\\[\\]{}\"'/\\\\|-]+")) {
            if (token.isEmpty()) continue;
            if (blocked.contains(normalizeWord(token))) return true;
        }
        return false;
    }

    /** minusculas, troca leet (4->a, 3->e...) e colapsa letras repetidas. */
    private static String normalizeWord(String w) {
        StringBuilder sb = new StringBuilder();
        char prev = 0;
        for (char c : w.toLowerCase(Locale.ROOT).toCharArray()) {
            c = switch (c) {
                case '4', '@' -> 'a';
                case '3' -> 'e';
                case '1', '!' -> 'i';
                case '0' -> 'o';
                case '$', '5' -> 's';
                default -> c;
            };
            if (!Character.isLetterOrDigit(c)) continue;
            if (c == prev) continue;
            sb.append(c);
            prev = c;
        }
        return sb.toString();
    }

    // -------------------------------------------------------------- comandos

    public boolean isBlockedCommand(Player p, String label) {
        if (!enabled() || p.hasPermission("aurora.protection.bypass")) return false;
        String l = label.toLowerCase(Locale.ROOT);
        List<String> blocked = cfg().getStringList("protection.commands.blocked");
        return blocked.contains(l);
    }

    public Verdict checkCommandSpam(Player p) {
        if (!enabled() || p.hasPermission("aurora.protection.bypass")) return null;
        long cd = cfg().getLong("protection.commands.cooldown-ms", 400);
        if (cd <= 0) return null;
        long now = System.currentTimeMillis();
        Long last = lastCommand.put(p.getUniqueId(), now);
        if (last != null && now - last < cd) return Verdict.of("cmd-too-fast");
        return null;
    }

    // ---------------------------------------------------------------- alertas

    public void alertStaff(String key, Object... pairs) {
        Component c = plugin.messages().get(key, pairs);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.hasPermission("aurora.notify")) p.sendMessage(c);
        }
        Bukkit.getConsoleSender().sendMessage(c);
        String category = switch (key) {
            case "alert-link", "alert-word" -> "chat-filter";
            case "notify-protect-rollback" -> "rollback";
            case "alert-notes" -> null; // notas sao internas
            default -> "alerts";
        };
        if (category != null) plugin.discord().send(category, plugin.messages().plain(key, pairs));
    }

    private void alertStaffAsync(String key, Object... pairs) {
        Bukkit.getScheduler().runTask(plugin, () -> alertStaff(key, pairs));
    }

    private static boolean safeMatches(String regex, String input) {
        try {
            return Pattern.compile(regex).matcher(input).matches();
        } catch (Exception e) {
            return true;
        }
    }

    private static boolean safeFind(String regex, String input) {
        try {
            return Pattern.compile(regex).matcher(input).find();
        } catch (Exception e) {
            return false;
        }
    }
}
