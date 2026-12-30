package dev.auroramoderacao.gui;

import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import net.kyori.adventure.text.Component;

/** Holder de inventarios que so podem ser vistos (ex.: bau do fim sem permissao de edicao). */
public final class ReadOnlyHolder implements InventoryHolder {

    private final Inventory inventory;

    public ReadOnlyHolder(int size, Component title) {
        this.inventory = Bukkit.createInventory(this, size, title);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
