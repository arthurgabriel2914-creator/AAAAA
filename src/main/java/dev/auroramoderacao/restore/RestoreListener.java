package dev.auroramoderacao.restore;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Dispara os backups automaticos. */
public final class RestoreListener implements Listener {

    private final AuroraRestore vr;

    public RestoreListener(AuroraRestore vr) {
        this.vr = vr;
    }

    // LOWEST: pega o inventario antes de qualquer plugin de "graves" limpar os itens
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        var last = p.getLastDamageCause();
        String cause = last == null ? null : last.getCause().name();
        if (last instanceof EntityDamageByEntityEvent by && cause != null) {
            cause += " (" + by.getDamager().getName() + ")";
        } else if (p.getKiller() != null && cause != null) {
            cause += " (" + p.getKiller().getName() + ")";
        }
        vr.save(p, RestoreReason.DEATH, cause, false);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        vr.save(e.getPlayer(), RestoreReason.JOIN, null, false);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        vr.save(e.getPlayer(), RestoreReason.QUIT, null, false);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(PlayerChangedWorldEvent e) {
        vr.save(e.getPlayer(), RestoreReason.WORLD_CHANGE, e.getFrom().getName() + " → " + e.getPlayer().getWorld().getName(), false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameMode(PlayerGameModeChangeEvent e) {
        vr.save(e.getPlayer(), RestoreReason.GAMEMODE_CHANGE,
                e.getPlayer().getGameMode().name() + " → " + e.getNewGameMode().name(), false);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getType() != InventoryType.ENDER_CHEST) return;
        if (!(e.getPlayer() instanceof Player p)) return;
        vr.save(p, RestoreReason.ENDER_CHEST, null, false);
    }
}
