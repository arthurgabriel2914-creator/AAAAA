package dev.auroramoderacao.staff;

import dev.auroramoderacao.AuroraModeracao;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Chat privado da staff (/sc). */
public final class StaffChat implements Listener {

    public static final String PERMISSION = "aurora.staffchat";

    private final AuroraModeracao plugin;
    private final Set<UUID> toggled = ConcurrentHashMap.newKeySet();

    public StaffChat(AuroraModeracao plugin) {
        this.plugin = plugin;
    }

    public void toggle(Player p) {
        boolean on = toggled.add(p.getUniqueId());
        if (!on) toggled.remove(p.getUniqueId());
        plugin.messages().send(p, on ? "staffchat-on" : "staffchat-off");
    }

    public void send(CommandSender from, String text) {
        String name = from instanceof Player ? from.getName() : "Console";
        var msg = plugin.messages().get("staffchat-format", "player", name, "message", text);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.hasPermission(PERMISSION)) p.sendMessage(msg);
        }
        Bukkit.getConsoleSender().sendMessage(msg);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        if (!toggled.contains(p.getUniqueId())) return;
        // cancela sempre, para nada da staff vazar no chat publico
        e.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(e.message());
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.hasPermission(PERMISSION)) send(p, text);
            else toggled.remove(p.getUniqueId());
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        toggled.remove(e.getPlayer().getUniqueId());
    }
}
