package dev.auroramoderacao.gui;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.data.Punishment.Type;
import dev.auroramoderacao.util.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.UUID;

/** Acoes de moderacao sobre um jogador. */
public final class PlayerMenu extends Menu {

    private final UUID targetId;
    private final String targetName;

    public PlayerMenu(AuroraModeracao plugin, UUID targetId, String targetName) {
        super(plugin, 5, "jogador");
        this.targetId = targetId;
        this.targetName = targetName;
    }

    @Override
    protected void build(Player viewer) {
        Player target = Bukkit.getPlayer(targetId);
        boolean online = target != null;
        boolean frozen = plugin.freeze().isFrozen(targetId);
        boolean voiceMuted = plugin.voice().isMuted(targetId);

        ItemBuilder head = new ItemBuilder(Material.PLAYER_HEAD).head(Bukkit.getOfflinePlayer(targetId))
                .rawName(gradient(targetName, true));
        if (online) {
            head.lore(MUTED + "Vida: " + TEXT + Math.round(target.getHealth()) + MUTED + "  Fome: " + TEXT + target.getFoodLevel(),
                    MUTED + "Modo: " + TEXT + target.getGameMode().name().toLowerCase(),
                    MUTED + "Ping: " + TEXT + target.getPing() + "ms",
                    MUTED + "Mundo: " + TEXT + target.getWorld().getName(),
                    MUTED + "Avisos: " + TEXT + plugin.punishments().countWarns(targetId));
        } else {
            head.lore(BAD + "Offline", MUTED + "Avisos: " + TEXT + plugin.punishments().countWarns(targetId));
        }
        head.lore(MUTED + "Notas: " + TEXT + plugin.notes().list(targetId).size()
                + MUTED + "  Contas ligadas: " + TEXT + plugin.data().alts(targetId).size(),
                MUTED + "/note e /alts para ver");
        set(13, head.build());

        set(19, new ItemBuilder(Material.ANVIL).name(BAD + "Banir")
                        .lore(MUTED + "Escolha duração e motivo.", "", ACCENT + "Clique " + MUTED + "para abrir").build(),
                e -> {
                    if (need(viewer, "aurora.ban")) new PunishMenu(plugin, targetId, targetName, Type.BAN).open(viewer);
                });
        set(20, new ItemBuilder(Material.PAPER).name("<#fdba74>Mutar")
                        .lore(MUTED + "Chat (e voz, se configurado).", "", ACCENT + "Clique " + MUTED + "para abrir").build(),
                e -> {
                    if (need(viewer, "aurora.mute")) new PunishMenu(plugin, targetId, targetName, Type.MUTE).open(viewer);
                });
        set(21, new ItemBuilder(Material.YELLOW_DYE).name("<#fde68a>Avisar")
                        .lore(MUTED + "Registra um aviso.", "", ACCENT + "Clique " + MUTED + "para abrir").build(),
                e -> {
                    if (need(viewer, "aurora.warn")) new PunishMenu(plugin, targetId, targetName, Type.WARN).open(viewer);
                });
        set(22, new ItemBuilder(Material.IRON_BOOTS).name("<#93c5fd>Expulsar")
                        .lore(MUTED + "Remove do servidor agora.", "", ACCENT + "Clique " + MUTED + "para abrir").build(),
                e -> {
                    if (need(viewer, "aurora.kick")) new PunishMenu(plugin, targetId, targetName, Type.KICK).open(viewer);
                });
        set(23, new ItemBuilder(frozen ? Material.BLUE_ICE : Material.PACKED_ICE)
                        .name("<#a5f3fc>Congelar " + (frozen ? OK + "● ativo" : MUTED + "○ inativo"))
                        .lore(MUTED + "Impede movimento e interação.", "", ACCENT + "Clique " + MUTED + "para alternar")
                        .glow(frozen).build(),
                e -> {
                    if (!need(viewer, "aurora.freeze")) return;
                    plugin.toggleFreeze(viewer, targetId);
                    render(viewer);
                });
        set(24, new ItemBuilder(Material.CHEST).name(gradient("Inventário", false))
                        .lore(MUTED + "Veja e edite tudo, inclusive", MUTED + "armadura e mão secundária.", "", ACCENT + "Clique " + MUTED + "para abrir").build(),
                e -> {
                    if (!need(viewer, "aurora.invsee")) return;
                    Player t = Bukkit.getPlayer(targetId);
                    if (t == null) {
                        plugin.messages().send(viewer, "player-offline", "player", targetName);
                        return;
                    }
                    plugin.openInvsee(viewer, t);
                });
        set(25, new ItemBuilder(Material.ENDER_CHEST).name(gradient("Baú do Fim", false))
                        .lore(MUTED + "Abre o baú do fim dele.", "", ACCENT + "Clique " + MUTED + "para abrir").build(),
                e -> {
                    if (!need(viewer, "aurora.enderchest")) return;
                    Player t = Bukkit.getPlayer(targetId);
                    if (t == null) {
                        plugin.messages().send(viewer, "player-offline", "player", targetName);
                        return;
                    }
                    plugin.openEnderChest(viewer, t);
                });

        set(29, new ItemBuilder(Material.ENDER_PEARL).name(gradient("Teleportar até ele", false))
                        .lore(MUTED + "Leva você até o jogador.").build(),
                e -> {
                    if (!need(viewer, "aurora.menu")) return;
                    Player t = Bukkit.getPlayer(targetId);
                    if (t == null) {
                        plugin.messages().send(viewer, "player-offline", "player", targetName);
                        return;
                    }
                    viewer.teleport(t.getLocation());
                    viewer.closeInventory();
                });
        set(31, new ItemBuilder(Material.BOOK).name(gradient("Histórico", false))
                        .lore(MUTED + "Todas as punições dele.", "", ACCENT + "Clique " + MUTED + "para abrir").build(),
                e -> {
                    if (need(viewer, "aurora.history")) new HistoryMenu(plugin, targetId, targetName, 0).open(viewer);
                });
        set(32, new ItemBuilder(Material.SPYGLASS).name(gradient("AuroraProtect", false))
                        .lore(MUTED + "O que ele construiu, quebrou,", MUTED + "falou e mexeu. Com rollback.", "", ACCENT + "Clique " + MUTED + "para abrir").build(),
                e -> {
                    if (!need(viewer, "aurora.protect.menu")) return;
                    if (!plugin.auroraProtect().enabled()) {
                        plugin.messages().send(viewer, "protect-disabled");
                        return;
                    }
                    new ProtectPlayerMenu(plugin, targetName).open(viewer);
                });
        set(30, new ItemBuilder(Material.CHEST_MINECART).name(gradient("Backups de inventário", false))
                        .lore(MUTED + "Morte, entrada, saída e mais.", MUTED + "Restaure itens perdidos.", "", ACCENT + "Clique " + MUTED + "para abrir").build(),
                e -> {
                    if (!need(viewer, "aurora.restore.view")) return;
                    if (!plugin.auroraRestore().enabled()) {
                        plugin.messages().send(viewer, "restore-disabled");
                        return;
                    }
                    plugin.auroraRestore().openCategories(viewer, targetId, targetName);
                });
        set(33, new ItemBuilder(Material.NOTE_BLOCK)
                        .name(gradient("Mute de voz", false) + " " + (voiceMuted ? BAD + "● mutado" : OK + "○ liberado"))
                        .lore(MUTED + (plugin.voice().available() ? "Silencia só o voicechat." : "Simple Voice Chat não detectado."),
                                "", ACCENT + "Clique " + MUTED + "para alternar").glow(voiceMuted).build(),
                e -> {
                    if (!need(viewer, "aurora.voice.mute")) return;
                    boolean now = !plugin.data().voiceMuted.contains(targetId);
                    plugin.voice().setMuted(targetId, now);
                    plugin.messages().send(viewer, now ? "voice-muted-sender" : "voice-unmuted-sender", "player", targetName);
                    render(viewer);
                });

        set(36, backButton(), e -> new PlayersMenu(plugin, 0).open(viewer));
        set(40, new ItemBuilder(Material.BARRIER).name(BAD + "Fechar").build(), e -> viewer.closeInventory());
    }
}
