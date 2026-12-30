package dev.auroramoderacao.gui;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.data.Punishment.Type;
import dev.auroramoderacao.manager.PunishmentManager.Target;
import dev.auroramoderacao.util.ItemBuilder;
import dev.auroramoderacao.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.UUID;

/** Escolha de duracao e motivo, depois confirma a punicao. */
public final class PunishMenu extends Menu {

    private static final int[] DURATION_SLOTS = {10, 11, 12, 13, 14, 15, 16};
    private static final int[] REASON_SLOTS = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33};

    private final UUID targetId;
    private final String targetName;
    private final Type type;

    private String duration;      // texto (ex.: "7d", "perm")
    private String reason;
    private boolean ipBan;

    public PunishMenu(AuroraModeracao plugin, UUID targetId, String targetName, Type type) {
        super(plugin, 6, switch (type) {
            case BAN -> "banir";
            case MUTE -> "mutar";
            case WARN -> "avisar";
            default -> "expulsar";
        });
        this.targetId = targetId;
        this.targetName = targetName;
        this.type = type;
        List<String> durations = plugin.getConfig().getStringList("punishments.durations");
        this.duration = durations.isEmpty() ? "perm" : durations.get(0);
    }

    private boolean usesDuration() {
        return type == Type.BAN || type == Type.MUTE;
    }

    @Override
    protected void build(Player viewer) {
        set(4, new ItemBuilder(Material.PLAYER_HEAD).head(Bukkit.getOfflinePlayer(targetId))
                .rawName(gradient(targetName, true))
                .lore(MUTED + "Ação: " + TEXT + type.name().toLowerCase()).build());

        if (usesDuration()) {
            List<String> durations = plugin.getConfig().getStringList("punishments.durations");
            for (int i = 0; i < DURATION_SLOTS.length && i < durations.size(); i++) {
                String d = durations.get(i);
                boolean selected = d.equalsIgnoreCase(duration);
                long ms = Text.parseDuration(d);
                String label = d.equalsIgnoreCase("auto") ? "Automática"
                        : ms == 0 ? "Permanente" : Text.formatDuration(ms);
                set(DURATION_SLOTS[i], new ItemBuilder(selected ? Material.LIME_CONCRETE : Material.GRAY_CONCRETE)
                                .name((selected ? OK : TEXT) + label)
                                .lore(selected ? OK + "Selecionado" : ACCENT + "Clique " + MUTED + "para escolher")
                                .glow(selected).build(),
                        e -> {
                            duration = d;
                            render(viewer);
                        });
            }
        }

        List<String> reasons = plugin.getConfig().getStringList("punishments.reasons");
        int shown = Math.min(reasons.size(), REASON_SLOTS.length - 1);
        for (int i = 0; i < shown; i++) {
            String r = reasons.get(i);
            boolean selected = r.equals(reason);
            set(REASON_SLOTS[i], new ItemBuilder(selected ? Material.PURPLE_CONCRETE : Material.BLACK_CONCRETE)
                            .name((selected ? gradient(Text.MM.escapeTags(r), false) : TEXT + Text.MM.escapeTags(r)))
                            .lore(selected ? OK + "Selecionado" : ACCENT + "Clique " + MUTED + "para escolher")
                            .glow(selected).build(),
                    e -> {
                        reason = r;
                        render(viewer);
                    });
        }
        set(REASON_SLOTS[shown], new ItemBuilder(Material.OAK_SIGN).name(gradient("Outro motivo...", false))
                        .lore(MUTED + "Digite o motivo no chat.", "", ACCENT + "Clique " + MUTED + "para escrever").build(),
                e -> plugin.prompts().ask(viewer, "prompt-reason", text -> {
                    reason = text;
                    this.open(viewer);
                }));

        if (type == Type.BAN) {
            set(53, new ItemBuilder(ipBan ? Material.TNT : Material.GUNPOWDER)
                            .name(gradient("Banir também o IP", false) + " " + (ipBan ? BAD + "● sim" : MUTED + "○ não"))
                            .lore(MUTED + "Bloqueia contas no mesmo IP.", "", ACCENT + "Clique " + MUTED + "para alternar")
                            .glow(ipBan).build(),
                    e -> {
                        if (!need(viewer, "aurora.ipban")) return;
                        ipBan = !ipBan;
                        render(viewer);
                    });
        }

        String durText = !usesDuration() ? "-" : duration.equalsIgnoreCase("auto") ? "Automática"
                : Text.parseDuration(duration) == 0 ? "Permanente" : Text.formatDuration(Text.parseDuration(duration));
        set(49, new ItemBuilder(Material.EMERALD).name(OK + "Confirmar").glow(true)
                        .lore(MUTED + "Jogador: " + TEXT + targetName,
                                MUTED + "Duração: " + TEXT + durText,
                                MUTED + "Motivo: " + TEXT + (reason == null ? "(padrão)" : Text.MM.escapeTags(reason)),
                                "", ACCENT + "Clique " + MUTED + "para aplicar").build(),
                e -> confirm(viewer));

        set(45, backButton(), e -> new PlayerMenu(plugin, targetId, targetName).open(viewer));
    }

    private void confirm(Player viewer) {
        Target t = plugin.punishments().resolve(targetName);
        if (t == null) {
            plugin.messages().send(viewer, "player-not-found", "player", targetName);
            viewer.closeInventory();
            return;
        }
        long ms = !usesDuration() ? 0
                : duration.equalsIgnoreCase("auto") ? dev.auroramoderacao.manager.PunishmentManager.AUTO
                : Math.max(Text.parseDuration(duration), 0);
        var pm = plugin.punishments();
        switch (type) {
            case BAN -> pm.ban(viewer, t, reason, ms, ipBan, false);
            case MUTE -> pm.mute(viewer, t, reason, ms, false);
            case WARN -> pm.warn(viewer, t, reason, false);
            default -> pm.kick(viewer, t, reason, false);
        }
        viewer.closeInventory();
    }
}
