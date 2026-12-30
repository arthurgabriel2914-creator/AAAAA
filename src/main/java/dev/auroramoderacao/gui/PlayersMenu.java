package dev.auroramoderacao.gui;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.util.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Lista paginada de jogadores online. */
public final class PlayersMenu extends Menu {

    private static final int[] SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43};

    private final int page;

    public PlayersMenu(AuroraModeracao plugin, int page) {
        super(plugin, 6, "jogadores");
        this.page = page;
    }

    @Override
    protected void build(Player viewer) {
        List<Player> list = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (viewer.canSee(p) || p.equals(viewer)) list.add(p);
        }
        list.sort(Comparator.comparing(p -> p.getName().toLowerCase()));

        int pages = Math.max(1, (list.size() + SLOTS.length - 1) / SLOTS.length);
        int pg = Math.min(page, pages - 1);

        set(4, new ItemBuilder(Material.PLAYER_HEAD).head(viewer)
                .name(gradient("Jogadores online", true))
                .lore(MUTED + "Total: " + ACCENT + list.size(), MUTED + "Página: " + ACCENT + (pg + 1) + MUTED + "/" + pages).build());

        for (int i = 0; i < SLOTS.length; i++) {
            int idx = pg * SLOTS.length + i;
            if (idx >= list.size()) break;
            Player target = list.get(idx);
            boolean vanished = plugin.vanish().isVanished(target.getUniqueId());
            boolean frozen = plugin.freeze().isFrozen(target.getUniqueId());
            boolean muted = plugin.punishments().isMuted(target.getUniqueId());
            ItemBuilder b = new ItemBuilder(Material.PLAYER_HEAD).head(target)
                    .rawName(gradient(target.getName(), false))
                    .lore(MUTED + "Ping: " + TEXT + target.getPing() + "ms",
                            MUTED + "Modo: " + TEXT + target.getGameMode().name().toLowerCase(),
                            MUTED + "Mundo: " + TEXT + target.getWorld().getName(),
                            (vanished ? OK + "● vanish " : "") + (frozen ? "<#93c5fd>● congelado " : "") + (muted ? BAD + "● mutado" : ""),
                            "",
                            ACCENT + "Clique " + MUTED + "para gerenciar");
            set(SLOTS[i], b.build(), e -> {
                if (!need(viewer, "aurora.menu")) return;
                if (!target.isOnline()) {
                    plugin.messages().send(viewer, "player-offline", "player", target.getName());
                    return;
                }
                new PlayerMenu(plugin, target.getUniqueId(), target.getName()).open(viewer);
            });
        }

        int last = rows * 9;
        set(last - 9 + 3, new ItemBuilder(Material.ARROW).name(gradient("Página anterior", false)).build(), e -> {
            if (pg > 0) new PlayersMenu(plugin, pg - 1).open(viewer);
        });
        set(last - 9 + 4, backButton(), e -> new MainMenu(plugin).open(viewer));
        set(last - 9 + 5, new ItemBuilder(Material.ARROW).name(gradient("Próxima página", false)).build(), e -> {
            if (pg < pages - 1) new PlayersMenu(plugin, pg + 1).open(viewer);
        });
    }
}
