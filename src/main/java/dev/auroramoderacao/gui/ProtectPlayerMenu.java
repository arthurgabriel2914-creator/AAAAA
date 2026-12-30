package dev.auroramoderacao.gui;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.protect.Category;
import dev.auroramoderacao.protect.Query;
import dev.auroramoderacao.util.ItemBuilder;
import dev.auroramoderacao.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/** AuroraProtect focado em um jogador: ver o que ele fez e reverter. */
public final class ProtectPlayerMenu extends Menu {

    private final String target;

    public ProtectPlayerMenu(AuroraModeracao plugin, String target) {
        super(plugin, 5, "auroraprotect · jogador");
        this.target = target;
    }

    private void open(Player viewer, Category cat, String label) {
        if (!need(viewer, "aurora.protect.lookup")) return;
        var vp = plugin.auroraProtect();
        Query q = vp.forPlayer(target, cat);
        vp.lookup(q, label + " de " + target, s -> vp.deliver(viewer, s, true, false));
        viewer.closeInventory();
    }

    private void entry(int slot, Player viewer, Material icon, String name, Category cat) {
        set(slot, new ItemBuilder(icon).name(gradient(name, false))
                        .lore(MUTED + "Registros de " + TEXT + Text.MM.escapeTags(target), "",
                                ACCENT + "Clique " + MUTED + "para ver").build(),
                e -> open(viewer, cat, name.toLowerCase()));
    }

    private void rollbackButton(int slot, Player viewer, long ms, String label) {
        set(slot, new ItemBuilder(Material.TNT).name(BAD + "Reverter " + label)
                        .lore(MUTED + "Desfaz blocos e baús de", TEXT + Text.MM.escapeTags(target) + MUTED + " nas últimas " + label + ".", "",
                                ACCENT + "Clique " + MUTED + "para confirmar").build(),
                e -> {
                    if (!need(viewer, "aurora.protect.rollback")) return;
                    if (!viewer.hasPermission("aurora.protect.global")) {
                        plugin.messages().send(viewer, "protect-global-denied");
                        return;
                    }
                    Query q = new Query();
                    q.users.add(target);
                    q.since = System.currentTimeMillis() - ms;
                    ConfirmMenu.rollback(plugin, viewer, q, false, () -> new ProtectPlayerMenu(plugin, target).open(viewer));
                });
    }

    @Override
    protected void build(Player viewer) {
        set(13, new ItemBuilder(Material.PLAYER_HEAD).head(Bukkit.getOfflinePlayer(target))
                .name(gradient(Text.MM.escapeTags(target), true))
                .lore(MUTED + "AuroraProtect", Bukkit.getPlayerExact(target) != null ? OK + "● online" : MUTED + "○ offline").build());

        entry(19, viewer, Material.GRASS_BLOCK, "Blocos", Category.BLOCK);
        entry(20, viewer, Material.CHEST, "Containers", Category.CONTAINER);
        entry(21, viewer, Material.IRON_SWORD, "Mortes", Category.KILL);
        entry(22, viewer, Material.PAPER, "Chat", Category.CHAT);
        entry(23, viewer, Material.COMMAND_BLOCK, "Comandos", Category.COMMAND);
        entry(24, viewer, Material.CLOCK, "Sessões", Category.SESSION);
        set(25, new ItemBuilder(Material.BOOK).name(gradient("Tudo (blocos + baús)", false))
                        .lore(MUTED + "Mistura blocos e containers.", "", ACCENT + "Clique " + MUTED + "para ver").build(),
                e -> open(viewer, null, "tudo"));

        rollbackButton(29, viewer, 3_600_000L, "1h");
        rollbackButton(31, viewer, 6 * 3_600_000L, "6h");
        rollbackButton(33, viewer, 24 * 3_600_000L, "24h");

        set(36, backButton(), e -> new ProtectMenu(plugin).open(viewer));
        set(40, new ItemBuilder(Material.BARRIER).name(BAD + "Fechar").build(), e -> viewer.closeInventory());
    }
}
