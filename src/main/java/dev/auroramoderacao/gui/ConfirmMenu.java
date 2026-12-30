package dev.auroramoderacao.gui;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.protect.Category;
import dev.auroramoderacao.protect.Query;
import dev.auroramoderacao.util.ItemBuilder;
import dev.auroramoderacao.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** Confirmacao generica (rollback, restore, purge). */
public final class ConfirmMenu extends Menu {

    private final String title;
    private final List<String> info;
    private final CompletableFuture<String> extra;
    private final Consumer<Player> onConfirm;
    private final Runnable onCancel;
    private volatile String extraLine;

    public ConfirmMenu(AuroraModeracao plugin, String title, List<String> info, CompletableFuture<String> extra,
                       Consumer<Player> onConfirm, Runnable onCancel) {
        super(plugin, 3, "confirmar");
        this.title = title;
        this.info = info;
        this.extra = extra;
        this.onConfirm = onConfirm;
        this.onCancel = onCancel;
    }

    /** Abre a confirmacao de um rollback/restore ja mostrando quantos registros serao afetados. */
    public static void rollback(AuroraModeracao plugin, Player viewer, Query q, boolean restore, Runnable back) {
        Query count = q.copy();
        count.rolled = restore ? 1 : 0;
        CompletableFuture<String> extra = plugin.auroraProtect().db().submit(() -> {
            int blocks = count.category == null || count.category == Category.BLOCK
                    ? plugin.auroraProtect().db().count(count, Category.BLOCK) : 0;
            int items = count.category == null || count.category == Category.CONTAINER
                    ? plugin.auroraProtect().db().count(count, Category.CONTAINER) : 0;
            return blocks + " blocos · " + items + " itens";
        });
        String mode = restore ? "Restaurar" : "Reverter";
        ConfirmMenu menu = new ConfirmMenu(plugin, mode,
                List.of(MUTED + "Filtro: " + TEXT + Text.MM.escapeTags(q.describe())),
                extra,
                p -> {
                    p.closeInventory();
                    plugin.auroraProtect().rollback(p, q, restore);
                },
                back);
        menu.open(viewer);
    }

    @Override
    public void open(Player viewer) {
        super.open(viewer);
        if (extra != null) {
            extra.whenComplete((text, err) -> plugin.auroraProtect().sync(() -> {
                extraLine = err != null ? "erro ao contar" : text;
                if (viewer.getOpenInventory().getTopInventory().getHolder() == this) render(viewer);
            }));
        }
    }

    @Override
    protected void build(Player viewer) {
        ItemBuilder b = new ItemBuilder(Material.PAPER).name(gradient(title, true));
        for (String line : info) b.lore(line);
        if (extra != null) {
            b.lore(MUTED + "Afetados: " + (extraLine == null ? ACCENT + "contando..." : TEXT + extraLine));
        }
        b.lore("", BAD + "Esta ação altera o mundo.");
        set(13, b.glow(true).build());

        set(11, new ItemBuilder(Material.LIME_CONCRETE).name(OK + "Confirmar")
                .lore(MUTED + "Executa agora.").build(), e -> onConfirm.accept(viewer));
        set(15, new ItemBuilder(Material.RED_CONCRETE).name(BAD + "Cancelar")
                .lore(MUTED + "Volta sem fazer nada.").build(), e -> {
            if (onCancel != null) onCancel.run();
            else viewer.closeInventory();
        });
    }
}
