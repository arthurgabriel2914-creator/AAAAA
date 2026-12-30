package dev.auroramoderacao.listener;

import com.destroystokyo.paper.event.server.PaperServerListPingEvent;
import dev.auroramoderacao.AuroraModeracao;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Regras do vanish: entrada/saida silenciosa, sem coleta, sem alvo, sem placas de pressao. */
public final class VanishListener implements Listener {

    private final AuroraModeracao plugin;

    public VanishListener(AuroraModeracao plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (plugin.vanish().state(p.getUniqueId()).on) {
            if (!p.hasPermission("aurora.vanish")) {
                // perdeu a permissao enquanto estava fora: sai do vanish
                plugin.vanish().state(p.getUniqueId()).on = false;
            } else {
                e.joinMessage(null);
                plugin.vanish().enable(p, true);
                plugin.messages().send(p, "vanish-still-on");
            }
        }
        plugin.vanish().sync(p);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline()) plugin.vanish().sync(p);
        });
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        if (plugin.vanish().isVanished(p.getUniqueId())) {
            e.quitMessage(null);
        }
        plugin.vanish().onQuit(p);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && plugin.vanish().isVanished(p.getUniqueId())
                && !plugin.vanish().state(p.getUniqueId()).pickup) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent e) {
        if (e.getTarget() instanceof Player p && plugin.vanish().isVanished(p.getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPhysical(PlayerInteractEvent e) {
        if (e.getAction() == Action.PHYSICAL && plugin.vanish().isVanished(e.getPlayer().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        if (plugin.vanish().isVanished(e.getPlayer().getUniqueId())) {
            e.deathMessage(null);
        }
    }

    @EventHandler
    public void onAdvancement(PlayerAdvancementDoneEvent e) {
        if (plugin.vanish().isVanished(e.getPlayer().getUniqueId())) {
            e.message(null);
        }
    }

    /** Nao conta vanishados na lista de servidores. */
    @EventHandler
    public void onPing(PaperServerListPingEvent e) {
        int hidden = plugin.vanish().activeCount();
        if (hidden > 0) {
            e.setNumPlayers(Math.max(0, e.getNumPlayers() - hidden));
        }
    }
}
