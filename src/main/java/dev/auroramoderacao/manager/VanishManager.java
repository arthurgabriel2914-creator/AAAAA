package dev.auroramoderacao.manager;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.data.DataStore;
import dev.auroramoderacao.data.DataStore.VanishState;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Vanish: esconde jogadores, brilho para a staff, bossbar e avisos falsos. */
public final class VanishManager {

    public static final String SEE_PERMISSION = "aurora.vanish.see";

    private final AuroraModeracao plugin;
    private final DataStore data;
    private final Set<UUID> active = ConcurrentHashMap.newKeySet(); // vanishados online
    private final Map<UUID, BossBar> bars = new HashMap<>();
    private BukkitTask task;

    public VanishManager(AuroraModeracao plugin) {
        this.plugin = plugin;
        this.data = plugin.data();
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        // restaura vanish de quem ja esta online (reload do plugin)
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (state(p.getUniqueId()).on) enable(p, true);
        }
        for (Player p : Bukkit.getOnlinePlayers()) sync(p);
    }

    public void shutdown() {
        if (task != null) task.cancel();
        for (Player p : Bukkit.getOnlinePlayers()) {
            BossBar bar = bars.get(p.getUniqueId());
            if (bar != null) p.hideBossBar(bar);
            if (active.contains(p.getUniqueId())) {
                p.setGlowing(false);
                for (Player other : Bukkit.getOnlinePlayers()) {
                    if (!other.equals(p)) other.showPlayer(plugin, p);
                }
            }
        }
        bars.clear();
        active.clear();
    }

    public VanishState state(UUID uuid) {
        return data.vanish.computeIfAbsent(uuid, k -> new VanishState());
    }

    public boolean isVanished(UUID uuid) {
        return active.contains(uuid);
    }

    public int activeCount() {
        return active.size();
    }

    public List<Player> vanishedPlayers() {
        List<Player> out = new ArrayList<>();
        for (UUID id : active) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) out.add(p);
        }
        return out;
    }

    // ------------------------------------------------------------ ligar/desligar

    public void enable(Player p, boolean silent) {
        VanishState st = state(p.getUniqueId());
        st.on = true;
        data.markDirty();
        active.add(p.getUniqueId());
        if (!silent) {
            effects(p.getLocation());
            if (st.fake) {
                Bukkit.broadcast(Component.translatable("multiplayer.player.left", NamedTextColor.YELLOW,
                        p.displayName()));
            }
        }
        p.setSleepingIgnored(true);
        p.setCollidable(false);
        refresh(p);
        applyGlow(p);
        updateBar(p);
    }

    public void disable(Player p) {
        VanishState st = state(p.getUniqueId());
        st.on = false;
        data.markDirty();
        active.remove(p.getUniqueId());
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (!other.equals(p)) other.showPlayer(plugin, p);
        }
        p.setGlowing(false);
        p.setSleepingIgnored(false);
        p.setCollidable(true);
        hideBar(p);
        effects(p.getLocation());
        if (st.fake) {
            Bukkit.broadcast(Component.translatable("multiplayer.player.joined", NamedTextColor.YELLOW,
                    p.displayName()));
        }
    }

    public void onQuit(Player p) {
        active.remove(p.getUniqueId());
        BossBar bar = bars.remove(p.getUniqueId());
        if (bar != null) p.hideBossBar(bar);
    }

    private void effects(Location loc) {
        if (loc.getWorld() == null) return;
        loc.getWorld().spawnParticle(Particle.CLOUD, loc.clone().add(0, 1, 0), 40, 0.3, 0.5, 0.3, 0.02);
        loc.getWorld().spawnParticle(Particle.SMOKE, loc.clone().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.02);
    }

    // -------------------------------------------------------------- visibilidade

    /** Atualiza como todos veem o jogador vanishado. */
    public void refresh(Player vanished) {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            updateVisibility(vanished, viewer);
        }
    }

    /** Atualiza o que um jogador (recem-entrado) enxerga dos vanishados. */
    public void sync(Player viewer) {
        for (UUID id : active) {
            Player v = Bukkit.getPlayer(id);
            if (v != null) updateVisibility(v, viewer);
        }
    }

    private boolean shouldSee(Player vanished, Player viewer) {
        return state(vanished.getUniqueId()).visibleToStaff && viewer.hasPermission(SEE_PERMISSION);
    }

    private void updateVisibility(Player vanished, Player viewer) {
        if (vanished.equals(viewer)) return;
        if (shouldSee(vanished, viewer)) {
            viewer.showPlayer(plugin, vanished);
        } else {
            viewer.hidePlayer(plugin, vanished);
        }
    }

    public void setStaffVisibility(Player p, boolean staffSees) {
        state(p.getUniqueId()).visibleToStaff = staffSees;
        data.markDirty();
        if (active.contains(p.getUniqueId())) {
            refresh(p);
            applyGlow(p);
            updateBar(p);
        }
    }

    // ------------------------------------------------------------------- visuais

    private void applyGlow(Player p) {
        boolean glow = active.contains(p.getUniqueId()) && state(p.getUniqueId()).visibleToStaff;
        if (p.isGlowing() != glow) p.setGlowing(glow);
    }

    public void updateBar(Player p) {
        if (!plugin.getConfig().getBoolean("vanish.bossbar", true)) return;
        boolean staffSees = state(p.getUniqueId()).visibleToStaff;
        Component title = plugin.messages().get(staffSees ? "vanish-bar-staff" : "vanish-bar-none");
        BossBar bar = bars.get(p.getUniqueId());
        if (bar == null) {
            bar = BossBar.bossBar(title, 1f, BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);
            bars.put(p.getUniqueId(), bar);
            p.showBossBar(bar);
        }
        bar.name(title);
        bar.color(staffSees ? BossBar.Color.PURPLE : BossBar.Color.RED);
    }

    private void hideBar(Player p) {
        BossBar bar = bars.remove(p.getUniqueId());
        if (bar != null) p.hideBossBar(bar);
    }

    /** Roda a cada segundo: mantem brilho e corrige visibilidade (permissoes que mudaram). */
    private void tick() {
        for (UUID id : new ArrayList<>(active)) {
            Player v = Bukkit.getPlayer(id);
            if (v == null) continue;
            applyGlow(v);
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                if (viewer.equals(v)) continue;
                if (viewer.canSee(v) != shouldSee(v, viewer)) {
                    updateVisibility(v, viewer);
                }
            }
        }
    }
}
