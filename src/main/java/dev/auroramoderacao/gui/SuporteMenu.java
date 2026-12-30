package dev.auroramoderacao.gui;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.suporte.Ticket;
import dev.auroramoderacao.util.ItemBuilder;
import dev.auroramoderacao.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/** Lista de chamados abertos ou o registro (logs) dos fechados. */
public final class SuporteMenu extends Menu {

    private static final int PER_PAGE = 36;
    private final boolean closed;
    private final int page;

    public SuporteMenu(AuroraModeracao plugin, boolean closed, int page) {
        super(plugin, 6, closed ? "logs do suporte" : "chamados abertos");
        this.closed = closed;
        this.page = page;
    }

    @Override
    protected void build(Player viewer) {
        List<Ticket> list = plugin.suporte().list(closed);
        for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < list.size(); i++) {
            Ticket t = list.get(page * PER_PAGE + i);
            ItemBuilder b = new ItemBuilder(Material.PLAYER_HEAD)
                    .head(Bukkit.getOfflinePlayer(t.player))
                    .rawName(gradient("#" + t.id + " " + t.name, true))
                    .lore(MUTED + Text.formatDate(t.created),
                            TEXT + "Motivo: " + ACCENT + Text.MM.escapeTags(t.reason),
                            TEXT + "Staff: " + ACCENT + (t.staffName == null ? "ninguém" : t.staffName),
                            "", ACCENT + "Clique " + MUTED + "para abrir")
                    .glow(!closed && t.staff == null);
            set(9 + i, b.build(), e -> new TicketMenu(plugin, t).open(viewer));
        }
        if (page > 0) set(45, backButton(), e -> new SuporteMenu(plugin, closed, page - 1).open(viewer));
        if ((page + 1) * PER_PAGE < list.size()) {
            set(53, new ItemBuilder(Material.ARROW).name(gradient("Próxima", false)).build(),
                    e -> new SuporteMenu(plugin, closed, page + 1).open(viewer));
        }
        set(49, new ItemBuilder(closed ? Material.BELL : Material.WRITABLE_BOOK)
                        .name(gradient(closed ? "Ver abertos" : "Ver logs", false)).build(),
                e -> {
                    if (need(viewer, closed ? "aurora.suporte.admin" : "aurora.suporte.logs")) {
                        new SuporteMenu(plugin, !closed, 0).open(viewer);
                    }
                });
    }
}
