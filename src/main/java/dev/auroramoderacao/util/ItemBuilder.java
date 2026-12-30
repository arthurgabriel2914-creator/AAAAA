package dev.auroramoderacao.util;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;

/** Construtor simples de itens com nome/lore em MiniMessage. */
public final class ItemBuilder {

    private final ItemStack item;
    private final List<Component> lore = new ArrayList<>();
    private Component name;
    private boolean glow;
    private OfflinePlayer owner;

    public ItemBuilder(Material material) {
        this.item = new ItemStack(material);
    }

    /** Nome em small caps. */
    public ItemBuilder name(String mm) {
        this.name = Text.plain(Text.mm(Text.smallMm(mm)));
        return this;
    }

    /** Nome sem small caps (nomes de jogadores, marcas). */
    public ItemBuilder rawName(String mm) {
        this.name = Text.plain(Text.mm(mm));
        return this;
    }

    public ItemBuilder lore(String... lines) {
        for (String l : lines) {
            lore.add(Text.plain(Text.mm(Text.smallMm(l))));
        }
        return this;
    }

    public ItemBuilder lore(List<String> lines) {
        for (String l : lines) {
            lore.add(Text.plain(Text.mm(Text.smallMm(l))));
        }
        return this;
    }

    public ItemBuilder amount(int amount) {
        item.setAmount(Math.max(1, Math.min(64, amount)));
        return this;
    }

    public ItemBuilder glow(boolean glow) {
        this.glow = glow;
        return this;
    }

    public ItemBuilder head(OfflinePlayer player) {
        this.owner = player;
        return this;
    }

    public ItemStack build() {
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (name != null) meta.displayName(name);
            if (!lore.isEmpty()) meta.lore(lore);
            if (glow) {
                meta.setEnchantmentGlintOverride(true);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            if (owner != null && meta instanceof SkullMeta skull) {
                skull.setOwningPlayer(owner);
            }
            item.setItemMeta(meta);
        }
        return item;
    }
}
