package dev.auroramoderacao.listener;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.manager.ProtectionManager.Verdict;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Locale;

/** Liga o ProtectionManager aos eventos do servidor. */
public final class ProtectionListener implements Listener {

    private final AuroraModeracao plugin;

    public ProtectionListener(AuroraModeracao plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        if (e.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        String ip = e.getAddress() == null ? null : e.getAddress().getHostAddress();
        Component kick = plugin.protection().checkLogin(e.getName(), e.getUniqueId(), ip);
        if (kick != null) {
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, kick);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        plugin.protection().onJoin(p);
        var banned = plugin.data().alts(p.getUniqueId()).stream()
                .filter(id -> plugin.punishments().activeBan(id, null) != null)
                .map(id -> plugin.data().names.getOrDefault(id, "?"))
                .toList();
        if (!banned.isEmpty()) {
            plugin.protection().alertStaff("alert-alt-banned", "player", p.getName(), "alts", String.join(", ", banned));
        }
        int notes = plugin.notes().list(p.getUniqueId()).size();
        if (notes > 0) plugin.protection().alertStaff("alert-notes", "player", p.getName(), "count", notes);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.protection().onQuit(e.getPlayer());
        plugin.voice().forget(e.getPlayer().getUniqueId());
        if (e.getPlayer().getUniqueId().equals(plugin.voice().broadcaster())) {
            plugin.voice().setBroadcaster(null);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        String text = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                .serialize(e.message());
        Verdict v = plugin.protection().checkChat(e.getPlayer(), text);
        if (v != null) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(plugin.messages().get(v.key(), v.pairs()));
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        String label = e.getMessage().substring(1).split(" ")[0].toLowerCase(Locale.ROOT);
        if (plugin.protection().isBlockedCommand(p, label)) {
            e.setCancelled(true);
            p.sendMessage(Component.translatable("command.unknown.command", NamedTextColor.RED));
            return;
        }
        Verdict v = plugin.protection().checkCommandSpam(p);
        if (v != null) {
            e.setCancelled(true);
            p.sendMessage(plugin.messages().get(v.key(), v.pairs()));
        }
    }
}
