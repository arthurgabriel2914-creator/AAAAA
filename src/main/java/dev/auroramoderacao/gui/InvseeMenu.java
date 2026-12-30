package dev.auroramoderacao.gui;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.util.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.scheduler.BukkitTask;

import java.util.UUID;

/**
 * Invsee completo: inventario (27 + hotbar), armadura (4) e mao secundaria.
 * Atualiza ao vivo; com aurora.invsee.edit a staff pode mover itens.
 *
 * Layout (54 slots):
 *   0-26  inventario principal      27-35 hotbar
 *   37-40 rotulos das armaduras     46-49 capacete, peitoral, calcas, botas
 *   42    rotulo da offhand         51    mao secundaria
 *   45    info do jogador           53    fechar
 */
public final class InvseeMenu extends Menu {

    private static final int[] ARMOR_SLOTS = {46, 47, 48, 49};
    private static final int OFFHAND_SLOT = 51;
    private static final int INFO_SLOT = 45;
    private static final int CLOSE_SLOT = 53;

    private final UUID targetId;
    private final String targetName;
    private final boolean editable;
    private BukkitTask task;
    private boolean pendingPush;

    public InvseeMenu(AuroraModeracao plugin, Player target, boolean editable) {
        super(plugin, 6, "inv · " + target.getName());
        this.targetId = target.getUniqueId();
        this.targetName = target.getName();
        this.editable = editable;
    }

    // ------------------------------------------------------------ mapeamento

    /** slot do menu (0-35) -> indice no PlayerInventory (0-8 hotbar, 9-35 principal). */
    private static int invIndex(int guiSlot) {
        return guiSlot < 27 ? guiSlot + 9 : guiSlot - 27;
    }

    private static boolean isStorageSlot(int slot) {
        return slot >= 0 && slot <= 35;
    }

    private static boolean isArmorSlot(int slot) {
        return slot >= 46 && slot <= 49;
    }

    private static boolean isEditableSlot(int slot) {
        return isStorageSlot(slot) || isArmorSlot(slot) || slot == OFFHAND_SLOT;
    }

    // ------------------------------------------------------------- abertura

    @Override
    public void open(Player viewer) {
        render(viewer);
        viewer.openInventory(inventory);
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            Player target = Bukkit.getPlayer(targetId);
            if (target == null || !viewer.isOnline()) {
                stop();
                viewer.closeInventory();
                return;
            }
            if (!pendingPush) pull(target);
        }, 5L, 5L);
    }

    private void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    @Override
    public void onClose(Player p) {
        stop();
    }

    @Override
    protected void build(Player viewer) {
        // armaduras e offhand sao esvaziados para o jogador real, nao ficam como painel
        for (int i = 0; i < ARMOR_SLOTS.length; i++) inventory.setItem(ARMOR_SLOTS[i], null);
        inventory.setItem(OFFHAND_SLOT, null);
        for (int i = 0; i < 36; i++) inventory.setItem(i, null);

        String[] labels = {"Capacete", "Peitoral", "Calças", "Botas"};
        for (int i = 0; i < labels.length; i++) {
            set(37 + i, new ItemBuilder(Material.PURPLE_STAINED_GLASS_PANE).name(gradient(labels[i], false)).build());
        }
        set(42, new ItemBuilder(Material.PURPLE_STAINED_GLASS_PANE).name(gradient("Mão secundária", false)).build());

        set(CLOSE_SLOT, new ItemBuilder(Material.BARRIER).name(BAD + "Fechar").build(), e -> viewer.closeInventory());

        Player target = Bukkit.getPlayer(targetId);
        if (target != null) pull(target);
    }

    // ------------------------------------------------------------ sincronizar

    /** Jogador -> menu. */
    private void pull(Player target) {
        PlayerInventory inv = target.getInventory();
        for (int slot = 0; slot < 36; slot++) {
            inventory.setItem(slot, inv.getItem(invIndex(slot)));
        }
        inventory.setItem(ARMOR_SLOTS[0], inv.getHelmet());
        inventory.setItem(ARMOR_SLOTS[1], inv.getChestplate());
        inventory.setItem(ARMOR_SLOTS[2], inv.getLeggings());
        inventory.setItem(ARMOR_SLOTS[3], inv.getBoots());
        inventory.setItem(OFFHAND_SLOT, inv.getItemInOffHand());

        inventory.setItem(INFO_SLOT, new ItemBuilder(Material.PLAYER_HEAD).head(target)
                .rawName(gradient(targetName, true))
                .lore(MUTED + "Vida: " + TEXT + Math.round(target.getHealth()) + MUTED + "  Fome: " + TEXT + target.getFoodLevel(),
                        MUTED + "XP: " + TEXT + "nível " + target.getLevel(),
                        MUTED + "Modo: " + TEXT + target.getGameMode().name().toLowerCase(),
                        "",
                        editable ? OK + "Edição liberada" : MUTED + "Somente visualização")
                .build());
    }

    /** Menu -> jogador (apenas com permissao de edicao). */
    private void push() {
        pendingPush = false;
        if (!editable) return;
        Player target = Bukkit.getPlayer(targetId);
        if (target == null) return;
        PlayerInventory inv = target.getInventory();
        for (int slot = 0; slot < 36; slot++) {
            inv.setItem(invIndex(slot), clean(inventory.getItem(slot)));
        }
        inv.setHelmet(clean(inventory.getItem(ARMOR_SLOTS[0])));
        inv.setChestplate(clean(inventory.getItem(ARMOR_SLOTS[1])));
        inv.setLeggings(clean(inventory.getItem(ARMOR_SLOTS[2])));
        inv.setBoots(clean(inventory.getItem(ARMOR_SLOTS[3])));
        inv.setItemInOffHand(clean(inventory.getItem(OFFHAND_SLOT)));
        target.updateInventory();
    }

    private static ItemStack clean(ItemStack item) {
        return item == null || item.getType().isAir() ? null : item;
    }

    // ---------------------------------------------------------------- eventos

    @Override
    public void handleClick(InventoryClickEvent e) {
        Inventory top = inventory;
        boolean inTop = e.getClickedInventory() != null && e.getClickedInventory().equals(top);

        if (!editable) {
            e.setCancelled(true);
            if (inTop && e.getSlot() == CLOSE_SLOT) e.getWhoClicked().closeInventory();
            return;
        }

        // cliques proibidos: puxar itens "no ar" ou mover em massa pode atingir slots decorativos
        InventoryAction action = e.getAction();
        if (action == InventoryAction.COLLECT_TO_CURSOR
                || (!inTop && action == InventoryAction.MOVE_TO_OTHER_INVENTORY)
                || e.getClick() == ClickType.DOUBLE_CLICK) {
            e.setCancelled(true);
            return;
        }

        if (!inTop) return; // inventario do proprio staff: livre

        int slot = e.getSlot();
        if (slot == CLOSE_SLOT) {
            e.setCancelled(true);
            e.getWhoClicked().closeInventory();
            return;
        }
        if (!isEditableSlot(slot)) {
            e.setCancelled(true);
            return;
        }
        // numero (hotbar swap) com decoracao: o slot clicado ja e editavel, entao e seguro
        schedulePush();
    }

    @Override
    public void handleDrag(InventoryDragEvent e) {
        for (int slot : e.getRawSlots()) {
            if (slot < inventory.getSize() && (!editable || !isEditableSlot(slot))) {
                e.setCancelled(true);
                return;
            }
        }
        if (editable) schedulePush();
    }

    private void schedulePush() {
        pendingPush = true;
        Bukkit.getScheduler().runTask(plugin, this::push);
    }
}
