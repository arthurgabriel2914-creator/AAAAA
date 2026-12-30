package dev.auroramoderacao.gui;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.util.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Painel principal do AuroraModeracao. */
public final class MainMenu extends Menu {

    public MainMenu(AuroraModeracao plugin) {
        super(plugin, 5, "void moderation");
    }

    @Override
    protected void build(Player viewer) {
        boolean vanished = plugin.vanish().isVanished(viewer.getUniqueId());

        set(4, new ItemBuilder(Material.NETHER_STAR)
                .name(gradient("AuroraModeração", true))
                .lore(MUTED + "Painel da staff",
                        "",
                        TEXT + "Online: " + ACCENT + Bukkit.getOnlinePlayers().size(),
                        TEXT + "Em vanish: " + ACCENT + plugin.vanish().activeCount(),
                        TEXT + "Congelados: " + ACCENT + plugin.freeze().count(),
                        TEXT + "Bans ativos: " + ACCENT + plugin.punishments().activeBans().size(),
                        TEXT + "Lockdown: " + (plugin.protection().isLockdown() ? BAD + "ativo" : OK + "desligado"),
                        TEXT + "Ataque bot: " + (plugin.protection().isUnderAttack() ? BAD + "detectado" : OK + "não"))
                .glow(true).build());

        set(11, new ItemBuilder(Material.PLAYER_HEAD).head(viewer)
                        .name(gradient("Jogadores", false))
                        .lore(MUTED + "Veja quem está online e", MUTED + "abra as ações de moderação.", "",
                                ACCENT + "Clique " + MUTED + "para abrir").build(),
                e -> {
                    if (need(viewer, "aurora.menu")) new PlayersMenu(plugin, 0).open(viewer);
                });

        set(13, new ItemBuilder(vanished ? Material.ENDER_EYE : Material.ENDER_PEARL)
                        .name(gradient("Vanish", false) + " " + (vanished ? OK + "● ligado" : BAD + "○ desligado"))
                        .lore(MUTED + "Fique invisível para os jogadores.", "",
                                ACCENT + "Clique " + MUTED + "para alternar")
                        .glow(vanished).build(),
                e -> {
                    if (!need(viewer, "aurora.vanish")) return;
                    plugin.toggleVanish(viewer);
                    render(viewer);
                });

        set(15, new ItemBuilder(Material.WRITABLE_BOOK)
                        .name(gradient("Punições recentes", false))
                        .lore(MUTED + "Últimos bans, mutes, avisos", MUTED + "e kicks do servidor.", "",
                                ACCENT + "Clique " + MUTED + "para abrir").build(),
                e -> {
                    if (need(viewer, "aurora.history")) new HistoryMenu(plugin, null, "Servidor", 0).open(viewer);
                });

        set(22, new ItemBuilder(Material.SPYGLASS)
                        .name(gradient("AuroraProtect", false))
                        .lore(MUTED + "Histórico de blocos, baús, mortes,", MUTED + "chat e rollback do servidor.", "",
                                ACCENT + "Clique " + MUTED + "para abrir").build(),
                e -> {
                    if (!need(viewer, "aurora.protect.menu")) return;
                    if (!plugin.auroraProtect().enabled()) {
                        plugin.messages().send(viewer, "protect-disabled");
                        return;
                    }
                    new ProtectMenu(plugin).open(viewer);
                });

        set(24, new ItemBuilder(Material.BELL)
                        .name(gradient("Suporte", false))
                        .lore(MUTED + "Chamados abertos: " + ACCENT + plugin.suporte().list(false).size(),
                                MUTED + "Atendimento e logs.", "",
                                ACCENT + "Clique " + MUTED + "para abrir").build(),
                e -> {
                    if (need(viewer, "aurora.suporte.admin")) new SuporteMenu(plugin, false, 0).open(viewer);
                });

        set(29, new ItemBuilder(Material.SHIELD)
                        .name(gradient("Proteção e voz", false))
                        .lore(MUTED + "Lockdown, antibot, filtros de chat,", MUTED + "voicechat e muito mais.", "",
                                ACCENT + "Clique " + MUTED + "para abrir").build(),
                e -> {
                    if (need(viewer, "aurora.protection")) new ControlMenu(plugin).open(viewer);
                });

        set(31, new ItemBuilder(Material.BELL)
                        .name(gradient("Enviar aviso", false))
                        .lore(MUTED + "Envia um aviso para todo o", MUTED + "servidor (chat + título).", "",
                                ACCENT + "Clique " + MUTED + "e digite no chat").build(),
                e -> {
                    if (!need(viewer, "aurora.broadcast")) return;
                    plugin.prompts().ask(viewer, "prompt-broadcast", text -> plugin.broadcast(viewer, "all", text));
                });

        set(33, new ItemBuilder(Material.COMPARATOR)
                        .name(gradient("Recarregar", false))
                        .lore(MUTED + "Recarrega config.yml e messages.yml.", "",
                                ACCENT + "Clique " + MUTED + "para recarregar").build(),
                e -> {
                    if (!need(viewer, "aurora.reload")) return;
                    plugin.reloadAll();
                    viewer.sendMessage(plugin.messages().get("reloaded"));
                    viewer.closeInventory();
                });

        set(36, new ItemBuilder(Material.AMETHYST_SHARD)
                .rawName("<gradient:#a855f7:#f472b6><b>oiVoid</b></gradient>")
                .lore(MUTED + "criado por " + ACCENT + "oiVoid", MUTED + "AuroraModeração v" + plugin.getPluginMeta().getVersion())
                .glow(true).build());

        set(40, new ItemBuilder(Material.BARRIER).name(BAD + "Fechar").build(), e -> viewer.closeInventory());
    }
}
