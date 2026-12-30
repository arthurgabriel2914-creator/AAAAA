package dev.auroramoderacao.gui;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.restore.RestoreReason;
import dev.auroramoderacao.util.ItemBuilder;
import dev.auroramoderacao.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;

/** AuroraRestore: categorias de backup de um jogador. */
public final class RestoreCategoryMenu extends Menu {

    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 20, 22, 24};

    private final UUID target;
    private final String name;
    private final Map<String, Integer> counts;

    public RestoreCategoryMenu(AuroraModeracao plugin, UUID target, String name, Map<String, Integer> counts) {
        super(plugin, 4, "restaurar · inventário");
        this.target = target;
        this.name = name;
        this.counts = counts;
    }

    @Override
    protected void build(Player viewer) {
        int total = counts.values().stream().mapToInt(Integer::intValue).sum();
        boolean online = Bukkit.getPlayer(target) != null;

        set(4, new ItemBuilder(Material.PLAYER_HEAD).head(Bukkit.getOfflinePlayer(target))
                .rawName(gradient(Text.MM.escapeTags(name), true))
                .lore(MUTED + "Backups: " + ACCENT + total, online ? OK + "● online" : BAD + "○ offline (não dá para restaurar agora)")
                .build());

        int i = 0;
        set(SLOTS[i++], new ItemBuilder(Material.NETHER_STAR).name(gradient("Todos", false))
                        .lore(MUTED + "Backups: " + ACCENT + total, "", ACCENT + "Clique " + MUTED + "para ver").glow(true).build(),
                e -> plugin.auroraRestore().openList(viewer, target, name, null, 0));

        for (RestoreReason r : RestoreReason.values()) {
            int n = counts.getOrDefault(r.name(), 0);
            if (i >= SLOTS.length) break;
            set(SLOTS[i++], new ItemBuilder(r.icon).name(gradient(r.label, false))
                            .lore(MUTED + "Backups: " + (n > 0 ? ACCENT : BAD) + n, "",
                                    n > 0 ? ACCENT + "Clique " + MUTED + "para ver" : MUTED + "Nenhum backup")
                            .build(),
                    e -> {
                        if (n > 0) plugin.auroraRestore().openList(viewer, target, name, r, 0);
                    });
        }

        set(27, backButton(), e -> viewer.closeInventory());
        set(31, new ItemBuilder(Material.BARRIER).name(BAD + "Fechar").build(), e -> viewer.closeInventory());
    }
}
