package dev.auroramoderacao.gui;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.suporte.SuporteManager;
import dev.auroramoderacao.suporte.Ticket;
import dev.auroramoderacao.util.ItemBuilder;
import dev.auroramoderacao.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Acoes de um chamado. */
public final class TicketMenu extends Menu {

    private final Ticket t;

    public TicketMenu(AuroraModeracao plugin, Ticket t) {
        super(plugin, 4, "chamado #" + t.id);
        this.t = t;
    }

    @Override
    protected void build(Player viewer) {
        SuporteManager s = plugin.suporte();
        set(4, new ItemBuilder(Material.PLAYER_HEAD)
                .head(Bukkit.getOfflinePlayer(t.player))
                .rawName(gradient(t.name, true))
                .lore(TEXT + "Motivo: " + ACCENT + Text.MM.escapeTags(t.reason),
                        TEXT + "Staff: " + ACCENT + (t.staffName == null ? "ninguém" : t.staffName),
                        TEXT + "Status: " + (t.closed ? BAD + "fechado" : OK + "aberto"))
                .build());

        set(31, backButton(), e -> new SuporteMenu(plugin, t.closed, 0).open(viewer));

        ItemBuilder history = new ItemBuilder(Material.BOOK).name(gradient("Histórico", false));
        for (int i = Math.max(0, t.log.size() - 8); i < t.log.size(); i++) {
            history.lore(MUTED + Text.MM.escapeTags(t.log.get(i)));
        }
        history.lore("", ACCENT + "Clique " + MUTED + "para ver tudo no chat");
        set(t.closed ? 13 : 16, history.build(), e -> {
            if (!need(viewer, "aurora.suporte.logs")) return;
            viewer.closeInventory();
            s.showLog(viewer, t);
        });
        if (t.closed) return;

        boolean mine = viewer.getUniqueId().equals(t.staff);
        set(10, item(mine ? Material.RED_DYE : Material.LIME_DYE, mine ? "Liberar" : "Assumir"), e -> {
            if (mine) s.release(viewer, t);
            else s.claim(viewer, t);
            render(viewer);
        });
        set(11, item(Material.ENDER_PEARL, "Ir até ele"), e -> {
            viewer.closeInventory();
            s.teleport(viewer, t, false);
        });
        set(12, item(Material.LEAD, "Puxar até mim"), e -> {
            viewer.closeInventory();
            s.teleport(viewer, t, true);
        });
        set(13, item(Material.OAK_SIGN, "Perguntar"), e ->
                plugin.prompts().ask(viewer, "prompt-suporte-pergunta", text -> s.ask(viewer, t, text)));
        set(14, item(Material.CHEST, "Ver inventário"), e -> {
            if (!need(viewer, "aurora.invsee")) return;
            Player target = Bukkit.getPlayer(t.player);
            if (target == null) s.msg(viewer, t.name + " está offline.");
            else plugin.openInvsee(viewer, target);
        });
        set(15, item(Material.BARRIER, "Fechar chamado"), e ->
                plugin.prompts().ask(viewer, "prompt-suporte-fechar",
                        text -> s.close(viewer, t, text.equals("-") ? "" : text)));
    }

    private static org.bukkit.inventory.ItemStack item(Material m, String name) {
        return new ItemBuilder(m).name(gradient(name, false)).build();
    }
}
