package dev.auroramoderacao.gui;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.origin.Origins;
import dev.auroramoderacao.util.ItemBuilder;
import dev.auroramoderacao.util.Text;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Mostra o historico de um item ou o registro de um jogador. */
public final class OriginMenu extends Menu {

    private static final int PER_PAGE = 45;

    private final OfflinePlayer target;
    private final ItemStack item;
    private final List<Origins.Row> rows;
    private int page;

    /** item != null: historico do item. item == null: registro do jogador (rows). */
    public OriginMenu(AuroraModeracao plugin, OfflinePlayer target, ItemStack item, List<Origins.Row> rows) {
        super(plugin, 6, "origem · " + target.getName());
        this.target = target;
        this.item = item == null ? null : item.clone();
        this.rows = rows;
    }

    @Override
    protected void build(Player viewer) {
        if (item != null) buildItem(viewer);
        else buildLog(viewer);
    }

    private void buildItem(Player viewer) {
        set(4, item);
        List<Origins.Record> history = plugin.origins().history(item);
        for (int i = 0; i < history.size(); i++) {
            Origins.Record r = history.get(i);
            set(19 + i + (i >= 7 ? 2 : 0), entry(viewer, r, i == 0 ? "origem · " + r.type() : r.type(), icon(r.type())),
                    e -> teleport(viewer, r));
        }
        if (history.isEmpty()) {
            set(22, new ItemBuilder(Material.BARRIER).name(gradient("Sem marca no item", false))
                    .lore(MUTED + "Item empilhável ou anterior ao plugin.", MUTED + "Veja o registro abaixo.").build());
        }
        String id = plugin.origins().id(item);
        if (id != null) {
            int copies = plugin.origins().copies(id);
            set(40, new ItemBuilder(copies > 1 ? Material.REDSTONE_BLOCK : Material.NAME_TAG)
                    .name(gradient("ID " + id, false))
                    .lore(copies > 1 ? BAD + copies + " cópias online: possível duplicação!" : OK + "Nenhuma cópia detectada online")
                    .build());
        }
        set(49, new ItemBuilder(Material.WRITABLE_BOOK).name(gradient("Registro deste material", false))
                .lore(MUTED + "Tudo que " + target.getName() + " obteve desse tipo").build(),
                e -> plugin.origins().search(target.getUniqueId(), item.getType().name(),
                        found -> new OriginMenu(plugin, target, null, found).open(viewer)));
    }

    private void buildLog(Player viewer) {
        int start = page * PER_PAGE;
        for (int i = 0; i < PER_PAGE; i++) {
            if (start + i >= rows.size()) {
                set(i, null);
                continue;
            }
            Origins.Row row = rows.get(start + i);
            Material m = Material.matchMaterial(row.material());
            set(i, entry(viewer, row.record(), row.record().amount() + "x · " + row.record().type(),
                    m != null && m.isItem() ? m : Material.PAPER), e -> teleport(viewer, row.record()));
        }
        if (rows.isEmpty()) {
            set(22, new ItemBuilder(Material.BARRIER).name(gradient("Nenhum registro", false)).build());
        }
        if (page > 0) {
            set(45, new ItemBuilder(Material.ARROW).name(gradient("Anterior", false)).build(), e -> {
                page--;
                render(viewer);
            });
        }
        if (start + PER_PAGE < rows.size()) {
            set(53, new ItemBuilder(Material.ARROW).name(gradient("Próxima", false)).build(), e -> {
                page++;
                render(viewer);
            });
        }
    }

    private ItemStack entry(Player viewer, Origins.Record r, String title, Material icon) {
        List<String> lore = new ArrayList<>();
        lore.add(MUTED + "Quem: " + TEXT + r.player());
        lore.add(MUTED + "Quando: " + TEXT + Text.formatDate(r.time()));
        lore.add(MUTED + "Onde: " + TEXT + r.world() + " " + r.x() + " " + r.y() + " " + r.z());
        lore.add(MUTED + "Como:");
        for (String part : r.detail().split(" \\| ")) lore.add(ACCENT + part);
        if (viewer.hasPermission("aurora.protect.tp")) lore.add(MUTED + "Clique para ir até o local");
        return new ItemBuilder(icon).name(gradient(title, false)).lore(lore).build();
    }

    private void teleport(Player viewer, Origins.Record r) {
        var world = org.bukkit.Bukkit.getWorld(r.world());
        if (world == null || !viewer.hasPermission("aurora.protect.tp")) return;
        viewer.closeInventory();
        viewer.teleportAsync(new org.bukkit.Location(world, r.x() + 0.5, r.y() + 1, r.z() + 0.5));
    }

    private static Material icon(String type) {
        return switch (type) {
            case "Minerado" -> Material.IRON_PICKAXE;
            case "Comprado" -> Material.EMERALD;
            case "Craftado" -> Material.CRAFTING_TABLE;
            case "Ferraria" -> Material.SMITHING_TABLE;
            case "Drop de mob" -> Material.ZOMBIE_HEAD;
            case "Pescado" -> Material.FISHING_ROD;
            case "Baú de estrutura" -> Material.CHEST;
            case "Criativo" -> Material.COMMAND_BLOCK;
            case "Recebido" -> Material.HOPPER;
            default -> Material.PAPER;
        };
    }
}
