package dev.auroramoderacao.gui;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.protect.Category;
import dev.auroramoderacao.protect.Query;
import dev.auroramoderacao.util.ItemBuilder;
import dev.auroramoderacao.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/** Painel principal do AuroraProtect. */
public final class ProtectMenu extends Menu {

    public ProtectMenu(AuroraModeracao plugin) {
        super(plugin, 5, "auroraprotect");
    }

    @Override
    protected void build(Player viewer) {
        var vp = plugin.auroraProtect();
        boolean on = vp.inspecting().contains(viewer.getUniqueId());

        set(4, new ItemBuilder(Material.SPYGLASS).name(gradient("AuroraProtect", true))
                .lore(MUTED + "Histórico e rollback do servidor", "",
                        TEXT + "Blocos: " + ACCENT + vp.count(Category.BLOCK),
                        TEXT + "Containers: " + ACCENT + vp.count(Category.CONTAINER),
                        TEXT + "Mortes: " + ACCENT + vp.count(Category.KILL),
                        TEXT + "Chat: " + ACCENT + vp.count(Category.CHAT),
                        TEXT + "Comandos: " + ACCENT + vp.count(Category.COMMAND),
                        TEXT + "Sessões: " + ACCENT + vp.count(Category.SESSION),
                        TEXT + "Na fila: " + ACCENT + (vp.db() == null ? 0 : vp.db().queued()))
                .glow(true).build());

        set(11, toggleItem(Material.ENDER_EYE, Material.ENDER_PEARL, on, "Inspetor",
                MUTED + "Clique em um bloco para ver quem", MUTED + "mexeu nele (esquerdo = bloco,", MUTED + "direito = lado/baú)."),
                e -> {
                    if (!need(viewer, "aurora.protect.inspect")) return;
                    toggleInspector(viewer);
                    render(viewer);
                });

        set(13, new ItemBuilder(Material.PLAYER_HEAD).head(viewer).name(gradient("Buscar jogador", false))
                        .lore(MUTED + "Veja tudo que um jogador fez", MUTED + "e reverta o estrago.", "",
                                ACCENT + "Clique " + MUTED + "e digite o nome").build(),
                e -> {
                    if (!need(viewer, "aurora.protect.lookup")) return;
                    plugin.prompts().ask(viewer, "protect-prompt-player",
                            name -> new ProtectPlayerMenu(plugin, name.trim()).open(viewer));
                });

        set(15, new ItemBuilder(Material.COMPASS).name(gradient("Perto de mim", false))
                        .lore(MUTED + "Últimas ações em um raio de", MUTED + plugin.getConfig().getInt("auroraprotect.default-radius", 10) + " blocos.", "",
                                ACCENT + "Clique " + MUTED + "para buscar").build(),
                e -> {
                    if (!need(viewer, "aurora.protect.lookup")) return;
                    Query q = vp.near(viewer);
                    vp.lookup(q, "perto de mim", s -> vp.deliver(viewer, s, true, false));
                    viewer.closeInventory();
                });

        set(22, new ItemBuilder(Material.CLOCK).name(gradient("Atividade recente", false))
                        .lore(MUTED + "Tudo que aconteceu no servidor", MUTED + "na última hora.", "",
                                ACCENT + "Clique " + MUTED + "para buscar").build(),
                e -> {
                    if (!need(viewer, "aurora.protect.lookup")) return;
                    Query q = new Query();
                    q.since = System.currentTimeMillis() - 3_600_000L;
                    q.limit = plugin.getConfig().getInt("auroraprotect.lookup-limit", 500);
                    vp.lookup(q, "última hora", s -> vp.deliver(viewer, s, true, false));
                    viewer.closeInventory();
                });

        set(31, new ItemBuilder(Material.LAVA_BUCKET).name(BAD + "Limpar registros antigos")
                        .lore(MUTED + "Apaga registros mais velhos que", MUTED + "o tempo informado.", "",
                                ACCENT + "Clique " + MUTED + "e digite (ex: 30d)").build(),
                e -> {
                    if (!need(viewer, "aurora.protect.purge")) return;
                    plugin.prompts().ask(viewer, "protect-prompt-purge", text -> {
                        long ms = Text.parseDuration(text.trim());
                        if (ms < 86_400_000L) {
                            plugin.messages().send(viewer, "protect-bad-time", "param", text);
                            return;
                        }
                        new ConfirmMenu(plugin, "Limpar registros",
                                List.of(MUTED + "Apaga tudo com mais de " + TEXT + Text.formatDuration(ms)),
                                null, p -> {
                            p.closeInventory();
                            vp.purge(p, ms);
                        }, () -> new ProtectMenu(plugin).open(viewer)).open(viewer);
                    });
                });

        set(36, backButton(), e -> new MainMenu(plugin).open(viewer));
        set(40, new ItemBuilder(Material.BARRIER).name(BAD + "Fechar").build(), e -> viewer.closeInventory());
    }

    private void toggleInspector(Player p) {
        plugin.auroraProtect().toggleInspector(p);
    }
}
