package dev.auroramoderacao.manager;

import dev.auroramoderacao.AuroraModeracao;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Captura a proxima mensagem do chat de um jogador (usado nos menus). */
public final class PromptManager {

    private final AuroraModeracao plugin;
    private final Map<UUID, Consumer<String>> prompts = new ConcurrentHashMap<>();

    public PromptManager(AuroraModeracao plugin) {
        this.plugin = plugin;
    }

    public void ask(Player player, String messageKey, Consumer<String> callback) {
        player.closeInventory();
        prompts.put(player.getUniqueId(), callback);
        plugin.messages().send(player, messageKey);
        plugin.messages().send(player, "prompt-cancel-hint");
    }

    public boolean has(UUID id) {
        return prompts.containsKey(id);
    }

    public Consumer<String> take(UUID id) {
        return prompts.remove(id);
    }

    public void clear(UUID id) {
        prompts.remove(id);
    }
}
