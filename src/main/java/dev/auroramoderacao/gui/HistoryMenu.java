package dev.auroramoderacao.gui;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.data.Punishment;
import dev.auroramoderacao.manager.PunishmentManager;
import dev.auroramoderacao.util.ItemBuilder;
import dev.auroramoderacao.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Historico de punicoes (de um jogador ou do servidor). */
public final class HistoryMenu extends Menu {

    private static final int[] SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43};

    private final UUID target;   // null = servidor inteiro
    private final String label;
    private final int page;

    public HistoryMenu(AuroraModeracao plugin, UUID target, String label, int page) {
        super(plugin, 6, "histórico");
        this.target = target;
        this.label = label;
        this.page = page;
    }

    private static Material icon(Punishment.Type t) {
        return switch (t) {
            case BAN -> Material.RED_CONCRETE;
            case IPBAN -> Material.TNT;
            case MUTE -> Material.ORANGE_CONCRETE;
            case WARN -> Material.YELLOW_CONCRETE;
            case KICK -> Material.LIGHT_BLUE_CONCRETE;
        };
    }

    @Override
    protected void build(Player viewer) {
        List<Punishment> list = target == null
                ? plugin.punishments().recent(200)
                : new ArrayList<>(plugin.punishments().history(target));
        int pages = Math.max(1, (list.size() + SLOTS.length - 1) / SLOTS.length);
        int pg = Math.min(page, pages - 1);

        set(4, new ItemBuilder(Material.BOOK).name(gradient("Histórico — " + label, true))
                .lore(MUTED + "Registros: " + ACCENT + list.size(), MUTED + "Página: " + ACCENT + (pg + 1) + MUTED + "/" + pages).build());

        for (int i = 0; i < SLOTS.length; i++) {
            int idx = pg * SLOTS.length + i;
            if (idx >= list.size()) break;
            Punishment p = list.get(idx);
            boolean inForce = p.isInForce() && p.type != Punishment.Type.KICK && p.type != Punishment.Type.WARN;
            String status = PunishmentManager.statusKey(p);
            ItemBuilder b = new ItemBuilder(icon(p.type))
                    .name(gradient("#" + p.id + " " + p.type.name(), false) + " " + (inForce ? OK + "● ativa" : MUTED + status))
                    .lore(MUTED + "Alvo: " + TEXT + p.targetName,
                            MUTED + "Motivo: " + TEXT + Text.MM.escapeTags(p.reason),
                            MUTED + "Staff: " + TEXT + p.staff,
                            MUTED + "Data: " + TEXT + Text.formatDate(p.created),
                            MUTED + "Duração: " + TEXT + (p.type == Punishment.Type.WARN || p.type == Punishment.Type.KICK
                                    ? "-" : (p.expires <= 0 ? "permanente" : Text.formatDuration(p.expires - p.created))));
            if (p.removedBy != null) b.lore(MUTED + "Removida por: " + TEXT + p.removedBy);
            if (inForce) b.lore("", ACCENT + "Clique " + MUTED + "para revogar");
            b.glow(inForce);
            set(SLOTS[i], b.build(), e -> {
                if (!inForce) return;
                String perm = p.type == Punishment.Type.MUTE ? "aurora.unmute" : "aurora.unban";
                if (!need(viewer, perm)) return;
                plugin.punishments().revokeById(p.id, viewer);
                render(viewer);
            });
        }

        int last = rows * 9;
        set(last - 9 + 3, new ItemBuilder(Material.ARROW).name(gradient("Página anterior", false)).build(), e -> {
            if (pg > 0) new HistoryMenu(plugin, target, label, pg - 1).open(viewer);
        });
        set(last - 9 + 4, backButton(), e -> {
            if (target == null) {
                new MainMenu(plugin).open(viewer);
            } else {
                new PlayerMenu(plugin, target, label).open(viewer);
            }
        });
        set(last - 9 + 5, new ItemBuilder(Material.ARROW).name(gradient("Próxima página", false)).build(), e -> {
            if (pg < pages - 1) new HistoryMenu(plugin, target, label, pg + 1).open(viewer);
        });
    }
}
