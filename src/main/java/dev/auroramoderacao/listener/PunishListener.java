package dev.auroramoderacao.listener;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.data.Punishment;
import dev.auroramoderacao.util.Text;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.List;
import java.util.Locale;

/** Impede bans de entrarem e mutes de falarem. */
public final class PunishListener implements Listener {

    private final AuroraModeracao plugin;

    public PunishListener(AuroraModeracao plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        String ip = e.getAddress() == null ? null : e.getAddress().getHostAddress();
        Punishment ban = plugin.punishments().activeBan(e.getUniqueId(), ip);
        if (ban != null) {
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, plugin.punishments().banScreen(ban));
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        Punishment mute = plugin.punishments().activeMute(p.getUniqueId());
        if (mute == null) return;
        e.setCancelled(true);
        String remaining = mute.expires <= 0 ? "permanente" : Text.formatDuration(mute.remainingMs());
        Component c = plugin.messages().get("mute-blocked", "reason", mute.reason, "duration", remaining);
        p.sendMessage(c);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        Punishment mute = plugin.punishments().activeMute(p.getUniqueId());
        if (mute == null) return;
        String label = e.getMessage().substring(1).split(" ")[0].toLowerCase(Locale.ROOT);
        if (label.contains(":")) label = label.substring(label.indexOf(':') + 1);
        List<String> blocked = plugin.getConfig().getStringList("punishments.mute-blocked-commands");
        if (blocked.contains(label)) {
            e.setCancelled(true);
            plugin.messages().send(p, "mute-blocked", "reason", mute.reason,
                    "duration", mute.expires <= 0 ? "permanente" : Text.formatDuration(mute.remainingMs()));
        }
    }
}
