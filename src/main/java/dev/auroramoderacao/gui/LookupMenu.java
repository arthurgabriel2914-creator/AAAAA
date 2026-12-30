package dev.auroramoderacao.gui;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.protect.Category;
import dev.auroramoderacao.protect.Format;
import dev.auroramoderacao.protect.LookupSession;
import dev.auroramoderacao.protect.Query;
import dev.auroramoderacao.protect.Result;
import dev.auroramoderacao.util.ItemBuilder;
import dev.auroramoderacao.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.List;

/** Resultados de uma busca do AuroraProtect (paginado). */
public final class LookupMenu extends Menu {

    private static final int[] SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43};

    private final LookupSession session;
    private final int page;

    public LookupMenu(AuroraModeracao plugin, LookupSession session, int page) {
        super(plugin, 6, "auroraprotect");
        this.session = session;
        this.page = page;
    }

    @Override
    protected void build(Player viewer) {
        List<Result> list = session.results();
        int pages = Math.max(1, (list.size() + SLOTS.length - 1) / SLOTS.length);
        int pg = Math.max(0, Math.min(page, pages - 1));

        set(4, new ItemBuilder(Material.SPYGLASS).name(gradient("AuroraProtect — " + Text.MM.escapeTags(session.title()), true))
                .lore(MUTED + "Filtro: " + TEXT + Text.MM.escapeTags(session.query().describe()),
                        MUTED + "Registros: " + ACCENT + list.size(),
                        MUTED + "Página: " + ACCENT + (pg + 1) + MUTED + "/" + pages)
                .glow(true).build());

        boolean canTp = viewer.hasPermission("aurora.protect.tp");
        for (int i = 0; i < SLOTS.length; i++) {
            int idx = pg * SLOTS.length + i;
            if (idx >= list.size()) break;
            Result r = list.get(idx);
            ItemBuilder b = new ItemBuilder(Format.icon(r))
                    .rawName("<#f0abfc>" + Text.small(Text.MM.escapeTags(r.user())) + " <#fae8ff>"
                            + Text.MM.escapeTags(clip(Format.what(r))))
                    .lore(MUTED + "Quando: " + TEXT + "há " + Format.ago(r.time()),
                            MUTED + "Data: " + TEXT + Text.formatDate(r.time()),
                            MUTED + "Local: " + TEXT + r.x() + " " + r.y() + " " + r.z() + MUTED + " (" + Text.MM.escapeTags(r.world()) + ")");
            if (r.cat() == Category.CHAT || r.cat() == Category.COMMAND) {
                b.lore(MUTED + "Texto: " + TEXT + Text.MM.escapeTags(clip(r.a() == null ? "" : r.a())));
            }
            if (r.cat() == Category.SESSION && r.a() != null && viewer.hasPermission("aurora.protect.ip")) {
                b.lore(MUTED + "IP: " + TEXT + Text.MM.escapeTags(r.a()));
            }
            if (r.rolled()) b.lore(BAD + "revertido");
            if (canTp) b.lore("", ACCENT + "Clique " + MUTED + "para teleportar");
            b.glow(r.rolled());
            set(SLOTS[i], b.build(), e -> {
                if (!need(viewer, "aurora.protect.tp")) return;
                World w = Bukkit.getWorld(r.world());
                if (w == null) return;
                viewer.teleport(new Location(w, r.x() + 0.5, r.y() + 1, r.z() + 0.5));
                viewer.closeInventory();
            });
        }

        int last = rows * 9;
        boolean blocky = session.query().category == null
                || session.query().category == Category.BLOCK
                || session.query().category == Category.CONTAINER;
        if (blocky && viewer.hasPermission("aurora.protect.rollback")) {
            set(last - 9 + 2, new ItemBuilder(Material.TNT).name(BAD + "Reverter (rollback)")
                            .lore(MUTED + "Desfaz as ações deste filtro.", "", ACCENT + "Clique " + MUTED + "para confirmar").build(),
                    e -> confirm(viewer, false));
            set(last - 9 + 6, new ItemBuilder(Material.SLIME_BLOCK).name(OK + "Restaurar (restore)")
                            .lore(MUTED + "Refaz ações já revertidas.", "", ACCENT + "Clique " + MUTED + "para confirmar").build(),
                    e -> confirm(viewer, true));
        }
        set(last - 9 + 3, new ItemBuilder(Material.ARROW).name(gradient("Página anterior", false)).build(), e -> {
            if (pg > 0) new LookupMenu(plugin, session, pg - 1).open(viewer);
        });
        set(last - 9 + 4, backButton(), e -> new ProtectMenu(plugin).open(viewer));
        set(last - 9 + 5, new ItemBuilder(Material.ARROW).name(gradient("Próxima página", false)).build(), e -> {
            if (pg < pages - 1) new LookupMenu(plugin, session, pg + 1).open(viewer);
        });
    }

    private static String clip(String s) {
        return s.length() > 48 ? s.substring(0, 47) + "…" : s;
    }

    private void confirm(Player viewer, boolean restore) {
        if (!need(viewer, "aurora.protect.rollback")) return;
        Query q = session.query().copy();
        ConfirmMenu.rollback(plugin, viewer, q, restore, () -> new LookupMenu(plugin, session, page).open(viewer));
    }
}
