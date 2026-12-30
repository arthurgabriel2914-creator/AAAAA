package dev.auroramoderacao.manager;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.data.DataStore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.UUID;

/** Freeze: impede movimento, interacao e comandos; avisa o jogador. */
public final class FreezeManager {

    private final AuroraModeracao plugin;
    private final DataStore data;
    private BukkitTask task;

    public FreezeManager(AuroraModeracao plugin) {
        this.plugin = plugin;
        this.data = plugin.data();
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 40L);
    }

    public void shutdown() {
        if (task != null) task.cancel();
    }

    public boolean isFrozen(UUID uuid) {
        return data.frozen.contains(uuid);
    }

    public int count() {
        return data.frozen.size();
    }

    public void freeze(Player target, String staff) {
        data.frozen.add(target.getUniqueId());
        data.markDirty();
        if (target.isInsideVehicle()) target.leaveVehicle();
        target.closeInventory();
        showTitle(target);
        plugin.messages().send(target, "frozen-target");
    }

    public void unfreeze(UUID uuid) {
        data.frozen.remove(uuid);
        data.markDirty();
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) {
            p.clearTitle();
            plugin.messages().send(p, "unfrozen-target");
        }
    }

    private void showTitle(Player p) {
        Component title = plugin.messages().get("freeze-title");
        Component sub = plugin.messages().get("freeze-subtitle");
        p.showTitle(Title.title(title, sub,
                Title.Times.times(Duration.ZERO, Duration.ofSeconds(3), Duration.ofMillis(500))));
    }

    private void tick() {
        for (UUID id : data.frozen) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) showTitle(p);
        }
    }
}
