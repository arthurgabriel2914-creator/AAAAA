package dev.auroramoderacao.listener;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.gui.Menu;
import dev.auroramoderacao.gui.ReadOnlyHolder;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.function.Consumer;

/** Cliques nos menus e captura de texto do chat (prompts). */
public final class GuiListener implements Listener {

    private final AuroraModeracao plugin;

    public GuiListener(AuroraModeracao plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        if (e.getInventory().getHolder() instanceof Menu menu) {
            menu.handleClick(e);
        } else if (e.getInventory().getHolder() instanceof ReadOnlyHolder) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Menu menu) {
            menu.handleDrag(e);
        } else if (e.getInventory().getHolder() instanceof ReadOnlyHolder) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof Menu menu && e.getPlayer() instanceof Player p) {
            menu.onClose(p);
        }
    }

    /** Se o jogador tem um prompt pendente, a proxima mensagem vai para ele (e nao para o chat). */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        if (!plugin.prompts().has(p.getUniqueId())) return;
        e.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        Consumer<String> callback = plugin.prompts().take(p.getUniqueId());
        if (callback == null) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (text.equalsIgnoreCase("cancelar") || text.equalsIgnoreCase("cancel") || text.isEmpty()) {
                plugin.messages().send(p, "prompt-cancelled");
                return;
            }
            callback.accept(text);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.prompts().clear(e.getPlayer().getUniqueId());
    }
}
