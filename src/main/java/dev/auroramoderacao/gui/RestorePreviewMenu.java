package dev.auroramoderacao.gui;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.restore.BackupInfo;
import dev.auroramoderacao.restore.AuroraRestore;
import dev.auroramoderacao.util.ItemBuilder;
import dev.auroramoderacao.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** AuroraRestore: itens de um backup + botoes de restaurar, teleportar e exportar. */
public final class RestorePreviewMenu extends Menu {

    private final BackupInfo info;
    private final ItemStack[] items;
    private final Runnable back;

    public RestorePreviewMenu(AuroraModeracao plugin, BackupInfo info, ItemStack[] items, Runnable back) {
        super(plugin, 6, "restaurar · " + info.name());
        this.info = info;
        this.items = items;
        this.back = back;
    }

    private static boolean empty(ItemStack it) {
        return it == null || it.getType().isAir();
    }

    /** Mostra o item na posicao do menu; clique pega uma copia (com permissao). */
    private void show(Player viewer, int menuSlot, int itemIndex) {
        if (itemIndex >= items.length) return;
        ItemStack it = items[itemIndex];
        if (empty(it)) return;
        set(menuSlot, it.clone(), e -> {
            if (!viewer.hasPermission("aurora.restore.take")) {
                plugin.messages().send(viewer, "no-permission");
                return;
            }
            for (ItemStack left : viewer.getInventory().addItem(it.clone()).values()) {
                viewer.getWorld().dropItem(viewer.getLocation(), left);
            }
        });
    }

    @Override
    protected void build(Player viewer) {
        // fundo escuro nas areas de itens para destacar o conteudo
        for (int i = 0; i < 45; i++) set(i, pane(Material.GRAY_STAINED_GLASS_PANE));

        if (info.isEnderChest()) {
            for (int i = 0; i < 27; i++) {
                set(i, new ItemStack(Material.AIR));
                show(viewer, i, i);
            }
        } else {
            for (int i = 0; i < 27; i++) {          // inventario principal (9..35)
                set(i, new ItemStack(Material.AIR));
                show(viewer, i, i + 9);
            }
            for (int i = 0; i < 9; i++) {           // hotbar
                set(27 + i, new ItemStack(Material.AIR));
                show(viewer, 27 + i, i);
            }
            // armadura (capacete, peitoral, calca, botas) e mao secundaria
            int[] armor = {39, 38, 37, 36};
            for (int i = 0; i < 4; i++) {
                set(36 + i, new ItemStack(Material.AIR));
                show(viewer, 36 + i, armor[i]);
            }
            set(41, new ItemStack(Material.AIR));
            show(viewer, 41, 40);
        }

        set(4 + 36 + 4, new ItemBuilder(Material.PAPER).name(gradient("Informações", false))
                .lore(MUTED + "Jogador: " + TEXT + Text.MM.escapeTags(info.name()),
                        MUTED + "Data: " + TEXT + Text.formatDate(info.time()),
                        MUTED + "Local: " + TEXT + Text.MM.escapeTags(info.readableLocation()),
                        MUTED + "Causa: " + TEXT + (info.cause() == null ? "—" : Text.MM.escapeTags(info.cause())),
                        MUTED + "Itens: " + ACCENT + info.itemCount(), "",
                        MUTED + "Clique num item para pegar uma cópia.").build());

        int last = rows * 9;
        Player target = Bukkit.getPlayer(info.uuid());
        String online = target != null ? OK + "● online" : BAD + "○ offline";

        set(last - 9 + 2, new ItemBuilder(Material.ENDER_PEARL).name(gradient("Teleportar", false))
                        .lore(MUTED + "Local: " + TEXT + Text.MM.escapeTags(info.readableLocation()), "",
                                ACCENT + "Clique " + MUTED + "para ir").build(),
                e -> {
                    if (!need(viewer, "aurora.restore.teleport")) return;
                    if (!plugin.auroraRestore().teleport(viewer, info)) {
                        plugin.messages().send(viewer, "restore-world-missing");
                        return;
                    }
                    viewer.closeInventory();
                });

        set(last - 9 + 3, new ItemBuilder(Material.PISTON).name(BAD + "Substituir")
                        .lore(MUTED + "Troca " + (info.isEnderChest() ? "o baú do Fim" : "o inventário") + " atual", MUTED + "por este backup.",
                                MUTED + "O estado atual é salvo antes.", online, "", ACCENT + "Clique " + MUTED + "para restaurar").build(),
                e -> apply(viewer, AuroraRestore.Mode.REPLACE));

        set(last - 9 + 4, backButton(), e -> back.run());

        set(last - 9 + 5, new ItemBuilder(Material.HOPPER).name(OK + "Adicionar")
                        .lore(MUTED + "Devolve os itens sem apagar", MUTED + "o que ele tem agora.",
                                MUTED + "O que não couber cai no chão.", online, "", ACCENT + "Clique " + MUTED + "para adicionar").build(),
                e -> apply(viewer, AuroraRestore.Mode.MERGE));

        set(last - 9 + 6, new ItemBuilder(Material.SHULKER_BOX).name(gradient("Exportar em shulkers", false))
                        .lore(MUTED + "Entrega os itens para você", MUTED + "dentro de shulker boxes.", "",
                                ACCENT + "Clique " + MUTED + "para exportar").build(),
                e -> {
                    if (!need(viewer, "aurora.restore.export")) return;
                    int n = plugin.auroraRestore().export(viewer, info, items);
                    plugin.messages().send(viewer, "restore-exported", "count", n);
                });
    }

    private void apply(Player viewer, AuroraRestore.Mode mode) {
        if (!need(viewer, "aurora.restore.restore")) return;
        Player target = Bukkit.getPlayer(info.uuid());
        if (target == null) {
            plugin.messages().send(viewer, "restore-offline");
            return;
        }
        plugin.auroraRestore().restore(viewer, target, info, items, mode);
        viewer.closeInventory();
    }
}
