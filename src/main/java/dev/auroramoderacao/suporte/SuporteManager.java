package dev.auroramoderacao.suporte;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.logging.Level;

/** Regras do suporte. Tudo que acontece num chamado vai para o historico em suporte.yml. */
public final class SuporteManager implements Listener {

    private static final int MAX_CLOSED = 500;
    private static final long COOLDOWN = 60_000L;

    private final AuroraModeracao plugin;
    private final File file;
    private final TreeMap<Integer, Ticket> tickets = new TreeMap<>();
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private int nextId = 1;

    public SuporteManager(AuroraModeracao plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "suporte.yml");
        load();
    }

    // ------------------------------------------------------------ consultas

    public Ticket get(int id) {
        return tickets.get(id);
    }

    public Ticket openOf(UUID player) {
        for (Ticket t : tickets.values()) {
            if (!t.closed && t.player.equals(player)) return t;
        }
        return null;
    }

    /** Abertos: mais antigos primeiro. Fechados: mais recentes primeiro. */
    public List<Ticket> list(boolean closed) {
        List<Ticket> out = new ArrayList<>();
        for (Ticket t : closed ? tickets.descendingMap().values() : tickets.values()) {
            if (t.closed == closed) out.add(t);
        }
        return out;
    }

    // ------------------------------------------------------------ jogador

    public void create(Player p, String reason) {
        Ticket current = openOf(p.getUniqueId());
        if (current != null) {
            msg(p, "Você já tem o chamado #" + current.id + " aberto. Use /suporte responder <mensagem>.");
            return;
        }
        if (System.currentTimeMillis() - cooldown.getOrDefault(p.getUniqueId(), 0L) < COOLDOWN) {
            msg(p, "Aguarde um pouco antes de abrir outro chamado.");
            return;
        }
        cooldown.put(p.getUniqueId(), System.currentTimeMillis());
        Ticket t = new Ticket(nextId++, p.getUniqueId(), p.getName(), cut(reason), System.currentTimeMillis());
        tickets.put(t.id, t);
        log(t, p.getName() + " abriu: " + t.reason);
        msg(p, "Chamado #" + t.id + " enviado. Aguarde a staff.");
        alert(t, p.getName() + " pediu suporte #" + t.id + ": " + t.reason);
    }

    public void reply(Player p, String text) {
        Ticket t = openOf(p.getUniqueId());
        if (t == null) {
            msg(p, "Você não tem chamado aberto. Use /suporte <motivo>.");
            return;
        }
        log(t, p.getName() + ": " + cut(text));
        msg(p, "Resposta enviada.");
        Player s = t.staff == null ? null : Bukkit.getPlayer(t.staff);
        if (s != null) msg(s, "#" + t.id + " " + p.getName() + ": " + cut(text));
        else alert(t, "#" + t.id + " " + p.getName() + ": " + cut(text));
    }

    public void cancel(Player p) {
        Ticket t = openOf(p.getUniqueId());
        if (t == null) {
            msg(p, "Você não tem chamado aberto.");
            return;
        }
        finish(t, p.getName() + " cancelou o chamado");
        msg(p, "Chamado #" + t.id + " cancelado.");
    }

    // ------------------------------------------------------------ staff

    /** O chamado precisa estar aberto e ser seu, livre, ou voce ter aurora.suporte.others. */
    private boolean canHandle(Player s, Ticket t) {
        if (!s.hasPermission("aurora.suporte.admin")) {
            msg(s, "Sem permissão.");
            return false;
        }
        if (t == null || t.closed) {
            msg(s, "Chamado não encontrado ou já fechado.");
            return false;
        }
        if (t.staff != null && !t.staff.equals(s.getUniqueId()) && !s.hasPermission("aurora.suporte.others")) {
            msg(s, "Este chamado está com " + t.staffName + ".");
            return false;
        }
        return true;
    }

    public void claim(Player s, Ticket t) {
        if (!canHandle(s, t)) return;
        if (s.getUniqueId().equals(t.player)) {
            msg(s, "Você não pode assumir o próprio chamado.");
            return;
        }
        t.staff = s.getUniqueId();
        t.staffName = s.getName();
        log(t, s.getName() + " assumiu o chamado");
        msg(s, "Você assumiu o chamado #" + t.id + ".");
        tell(t, s.getName() + " está cuidando do seu chamado.");
    }

    public void release(Player s, Ticket t) {
        if (!canHandle(s, t)) return;
        t.staff = null;
        t.staffName = null;
        log(t, s.getName() + " liberou o chamado");
        msg(s, "Chamado #" + t.id + " liberado.");
    }

    /** bring = false: staff vai ate o jogador; true: puxa o jogador. */
    public void teleport(Player s, Ticket t, boolean bring) {
        if (!canHandle(s, t)) return;
        if (!s.hasPermission(bring ? "aurora.suporte.puxar" : "aurora.suporte.tp")) {
            msg(s, "Sem permissão.");
            return;
        }
        Player p = Bukkit.getPlayer(t.player);
        if (p == null) {
            msg(s, t.name + " está offline.");
            return;
        }
        if (bring) p.teleportAsync(s.getLocation());
        else s.teleportAsync(p.getLocation());
        log(t, s.getName() + (bring ? " puxou o jogador" : " teleportou até o jogador"));
    }

    public void ask(Player s, Ticket t, String text) {
        if (!canHandle(s, t)) return;
        if (t.staff == null) claim(s, t);
        if (!s.getUniqueId().equals(t.staff)) {
            log(t, s.getName() + " (apoio): " + cut(text));
        } else {
            log(t, s.getName() + ": " + cut(text));
        }
        msg(s, "Enviado para " + t.name + ": " + cut(text));
        tell(t, s.getName() + ": " + cut(text));
        Player p = Bukkit.getPlayer(t.player);
        if (p == null) {
            msg(s, t.name + " está offline e verá a mensagem ao entrar.");
        } else {
            p.sendMessage(Component.text("[Clique para responder]", TextColor.color(0xf0abfc))
                    .clickEvent(ClickEvent.suggestCommand("/suporte responder "))
                    .hoverEvent(HoverEvent.showText(Component.text("/suporte responder <mensagem>"))));
        }
    }

    public void close(Player s, Ticket t, String note) {
        if (!canHandle(s, t)) return;
        String extra = note.isEmpty() ? "" : " (" + cut(note) + ")";
        finish(t, s.getName() + " fechou o chamado" + extra);
        msg(s, "Chamado #" + t.id + " fechado.");
        tell(t, "Seu chamado foi finalizado" + extra + ".");
    }

    public void showLog(Player s, Ticket t) {
        msg(s, "Chamado #" + t.id + " de " + t.name + " (" + (t.closed ? "fechado" : "aberto") + ")");
        for (String line : t.log) s.sendMessage(Component.text(" " + line, TextColor.color(0xa1a1aa)));
    }

    // ------------------------------------------------------------ util

    public void msg(Player p, String text) {
        p.sendMessage(Text.mm("<gradient:#a855f7:#f472b6><b>Suporte</b></gradient> <#52525b>» ")
                .append(Component.text(text, TextColor.color(0xfae8ff))));
    }

    private void tell(Ticket t, String text) {
        Player p = Bukkit.getPlayer(t.player);
        if (p != null) msg(p, text);
    }

    private void alert(Ticket t, String text) {
        for (Player s : Bukkit.getOnlinePlayers()) {
            if (!s.hasPermission("aurora.suporte.admin")) continue;
            msg(s, text);
            s.sendMessage(Component.text("[Abrir chamado]", TextColor.color(0x86efac))
                    .clickEvent(ClickEvent.runCommand("/suporteadmin ver " + t.id)));
            s.playSound(s.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
        }
    }

    private static String cut(String s) {
        return s.length() > 150 ? s.substring(0, 150) : s;
    }

    private void finish(Ticket t, String line) {
        t.closed = true;
        log(t, line);
    }

    private void log(Ticket t, String line) {
        t.log.add("[" + Text.formatDate(System.currentTimeMillis()) + "] " + line);
        save();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Ticket t = openOf(p.getUniqueId());
        if (t != null) {
            msg(p, "Seu chamado #" + t.id + " segue aberto.");
            if (!t.log.isEmpty()) msg(p, t.log.get(t.log.size() - 1));
        }
        if (p.hasPermission("aurora.suporte.admin")) {
            int open = list(false).size();
            if (open > 0) msg(p, open + " chamado(s) aberto(s). Use /suporteadmin.");
        }
    }

    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        nextId = y.getInt("proximo", 1);
        ConfigurationSection all = y.getConfigurationSection("chamados");
        if (all == null) return;
        for (String key : all.getKeys(false)) {
            ConfigurationSection c = all.getConfigurationSection(key);
            if (c == null) continue;
            Ticket t = new Ticket(Integer.parseInt(key), UUID.fromString(c.getString("player")),
                    c.getString("name"), c.getString("reason"), c.getLong("created"));
            String staff = c.getString("staff");
            if (staff != null) t.staff = UUID.fromString(staff);
            t.staffName = c.getString("staffName");
            t.closed = c.getBoolean("closed");
            t.log.addAll(c.getStringList("log"));
            tickets.put(t.id, t);
        }
    }

    private void save() {
        List<Ticket> closed = list(true);
        for (int i = MAX_CLOSED; i < closed.size(); i++) tickets.remove(closed.get(i).id);
        YamlConfiguration y = new YamlConfiguration();
        y.set("proximo", nextId);
        for (Ticket t : tickets.values()) {
            String k = "chamados." + t.id + ".";
            y.set(k + "player", t.player.toString());
            y.set(k + "name", t.name);
            y.set(k + "reason", t.reason);
            y.set(k + "created", t.created);
            y.set(k + "staff", t.staff == null ? null : t.staff.toString());
            y.set(k + "staffName", t.staffName);
            y.set(k + "closed", t.closed);
            y.set(k + "log", t.log);
        }
        try {
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Nao foi possivel salvar suporte.yml", ex);
        }
    }
}
