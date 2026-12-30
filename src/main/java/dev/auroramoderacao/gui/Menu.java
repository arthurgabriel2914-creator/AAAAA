package dev.auroramoderacao.gui;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.util.ItemBuilder;
import dev.auroramoderacao.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Base dos menus: tema preto + roxo com gradiente claro. */
public abstract class Menu implements InventoryHolder {

    public static final String GRAD_A = "#a855f7";
    public static final String GRAD_B = "#f472b6";
    public static final String TEXT = "<#fae8ff>";
    public static final String MUTED = "<#71717a>";
    public static final String ACCENT = "<#c084fc>";
    public static final String OK = "<#86efac>";
    public static final String BAD = "<#fca5a5>";

    protected final AuroraModeracao plugin;
    protected final int rows;
    protected final Inventory inventory;
    private final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();

    protected Menu(AuroraModeracao plugin, int rows, String title) {
        this.plugin = plugin;
        this.rows = rows;
        this.inventory = Bukkit.createInventory(this, rows * 9, Text.mm(gradient(Text.small(title), true)));
    }

    public static String gradient(String text, boolean bold) {
        String inner = bold ? "<b>" + text + "</b>" : text;
        return "<gradient:" + GRAD_A + ":" + GRAD_B + ">" + inner + "</gradient>";
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    /** Preenche o conteudo do menu. Chamado a cada abertura/atualizacao. */
    protected abstract void build(Player viewer);

    public void open(Player viewer) {
        render(viewer);
        viewer.openInventory(inventory);
    }

    public void render(Player viewer) {
        inventory.clear();
        actions.clear();
        fill();
        build(viewer);
    }

    // ------------------------------------------------------------- helpers

    protected static ItemStack pane(Material m) {
        return new ItemBuilder(m).name(" ").build();
    }

    /** Fundo preto com cantos e detalhes roxos. */
    protected void fill() {
        ItemStack black = pane(Material.BLACK_STAINED_GLASS_PANE);
        ItemStack purple = pane(Material.PURPLE_STAINED_GLASS_PANE);
        ItemStack magenta = pane(Material.PINK_STAINED_GLASS_PANE);
        int size = rows * 9;
        for (int i = 0; i < size; i++) inventory.setItem(i, black);
        inventory.setItem(0, purple);
        inventory.setItem(8, purple);
        inventory.setItem(size - 9, purple);
        inventory.setItem(size - 1, purple);
        inventory.setItem(1, magenta);
        inventory.setItem(7, magenta);
        inventory.setItem(size - 8, magenta);
        inventory.setItem(size - 2, magenta);
    }

    protected void set(int slot, ItemStack item) {
        inventory.setItem(slot, item);
    }

    protected void set(int slot, ItemStack item, Consumer<InventoryClickEvent> action) {
        inventory.setItem(slot, item);
        actions.put(slot, action);
    }

    protected boolean need(Player p, String permission) {
        if (p.hasPermission(permission)) return true;
        plugin.messages().send(p, "no-permission");
        p.closeInventory();
        return false;
    }

    protected void click(Player p) {
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.5f);
    }

    protected ItemStack backButton() {
        return new ItemBuilder(Material.ARROW).name(gradient("Voltar", false)).lore(MUTED + "Retorna ao menu anterior").build();
    }

    protected ItemStack toggleItem(Material on, Material off, boolean state, String name, String... lore) {
        ItemBuilder b = new ItemBuilder(state ? on : off)
                .name(gradient(name, false) + " " + (state ? OK + "● ligado" : BAD + "○ desligado"))
                .glow(state);
        b.lore(lore);
        b.lore("", ACCENT + "Clique " + MUTED + "para alternar");
        return b.build();
    }

    // ------------------------------------------------------------- eventos

    public void handleClick(InventoryClickEvent e) {
        e.setCancelled(true);
        if (e.getClickedInventory() == null || !e.getClickedInventory().equals(inventory)) return;
        Consumer<InventoryClickEvent> action = actions.get(e.getSlot());
        if (action != null && e.getWhoClicked() instanceof Player p) {
            click(p);
            action.accept(e);
        }
    }

    public void handleDrag(InventoryDragEvent e) {
        for (int slot : e.getRawSlots()) {
            if (slot < inventory.getSize()) {
                e.setCancelled(true);
                return;
            }
        }
    }

    public void onClose(Player p) {
        // sobrescreva se precisar limpar algo
    }
}
