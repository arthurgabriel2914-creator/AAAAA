package dev.auroramoderacao.gui;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.restore.BackupInfo;
import dev.auroramoderacao.restore.RestoreReason;
import dev.auroramoderacao.util.ItemBuilder;
import dev.auroramoderacao.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.UUID;

/** AuroraRestore: lista (paginada) de backups de uma categoria. */
public final class RestoreListMenu extends Menu {

    private static final int[] SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43};

    private final UUID target;
    private final String name;
    private final RestoreReason reason;   // null = todos
    private final List<BackupInfo> list;
    private final int page;

    public RestoreListMenu(AuroraModeracao plugin, UUID target, String name, RestoreReason reason,
                           List<BackupInfo> list, int page) {
        super(plugin, 6, "restaurar · backups");
        this.target = target;
        this.name = name;
        this.reason = reason;
        this.list = list;
        this.page = page;
    }

    @Override
    protected void build(Player viewer) {
        int pages = Math.max(1, (list.size() + SLOTS.length - 1) / SLOTS.length);
        int pg = Math.max(0, Math.min(page, pages - 1));

        set(4, new ItemBuilder(reason == null ? Material.NETHER_STAR : reason.icon)
                .name(gradient((reason == null ? "Todos" : reason.label) + " — " + Text.MM.escapeTags(name), true))
                .lore(MUTED + "Backups: " + ACCENT + list.size(), MUTED + "Página: " + ACCENT + (pg + 1) + MUTED + "/" + pages)
                .glow(true).build());

        for (int i = 0; i < SLOTS.length; i++) {
            int idx = pg * SLOTS.length + i;
            if (idx >= list.size()) break;
            BackupInfo b = list.get(idx);
            RestoreReason r = b.reasonEnum();
            ItemBuilder ib = new ItemBuilder(r == null ? Material.CHEST : r.icon)
                    .name(gradient("#" + b.id() + " " + (r == null ? b.reason() : r.label), false))
                    .lore(MUTED + "Data: " + TEXT + Text.formatDate(b.time()),
                            MUTED + "Há: " + TEXT + Text.formatDuration(Math.max(1000L, System.currentTimeMillis() - b.time())),
                            MUTED + "Local: " + TEXT + Text.MM.escapeTags(b.readableLocation()),
                            MUTED + "Itens: " + ACCENT + b.itemCount());
            if (b.cause() != null) ib.lore(MUTED + "Causa: " + TEXT + Text.MM.escapeTags(b.cause()));
            ib.lore("", ACCENT + "Clique " + MUTED + "para ver os itens");
            set(SLOTS[i], ib.build(), e -> {
                if (!need(viewer, "aurora.restore.view")) return;
                plugin.auroraRestore().openPreview(viewer, b,
                        () -> new RestoreListMenu(plugin, target, name, reason, list, pg).open(viewer));
            });
        }

        int last = rows * 9;
        set(last - 9 + 3, new ItemBuilder(Material.ARROW).name(gradient("Página anterior", false)).build(), e -> {
            if (pg > 0) new RestoreListMenu(plugin, target, name, reason, list, pg - 1).open(viewer);
        });
        set(last - 9 + 4, backButton(), e -> plugin.auroraRestore().openCategories(viewer, target, name));
        set(last - 9 + 5, new ItemBuilder(Material.ARROW).name(gradient("Próxima página", false)).build(), e -> {
            if (pg < pages - 1) new RestoreListMenu(plugin, target, name, reason, list, pg + 1).open(viewer);
        });
    }
}
