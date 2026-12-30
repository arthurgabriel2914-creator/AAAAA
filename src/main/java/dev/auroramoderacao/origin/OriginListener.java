package dev.auroramoderacao.origin;

import dev.auroramoderacao.AuroraModeracao;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.*;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

/** Captura de onde cada item veio. */
public final class OriginListener implements Listener {

    private final AuroraModeracao plugin;
    private final Origins origins;

    public OriginListener(AuroraModeracao plugin) {
        this.plugin = plugin;
        this.origins = plugin.origins();
    }

    private static String name(Material m) {
        return m.name().toLowerCase().replace('_', ' ');
    }

    private static String tool(Player p) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) return "mão vazia";
        StringBuilder sb = new StringBuilder(name(hand.getType()));
        hand.getEnchantments().forEach((e, lvl) -> sb.append(", ").append(e.getKey().getKey()).append(' ').append(lvl));
        return sb.toString();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMine(BlockDropItemEvent e) {
        Player p = e.getPlayer();
        Material block = e.getBlockState().getType();
        for (Item drop : e.getItems()) {
            ItemStack item = drop.getItemStack();
            // shulker colocada e quebrada de novo mantem o proprio historico
            if (Tag.SHULKER_BOXES.isTagged(item.getType())) continue;
            origins.record(p, item, Origins.now("Minerado", p, e.getBlock().getLocation(),
                    "bloco: " + name(block) + " | com: " + tool(p), item.getAmount()));
            drop.setItemStack(item);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onKill(EntityDeathEvent e) {
        Player p = e.getEntity().getKiller();
        if (p == null || e.getEntity() instanceof Player) return;
        for (ItemStack item : e.getDrops()) {
            if (item == null || item.getType().isAir() || !origins.history(item).isEmpty()) continue;
            origins.record(p, item, Origins.now("Drop de mob", p, e.getEntity().getLocation(),
                    "mob: " + e.getEntityType().getKey().getKey() + " | com: " + tool(p), item.getAmount()));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFish(PlayerFishEvent e) {
        if (e.getState() != PlayerFishEvent.State.CAUGHT_FISH || !(e.getCaught() instanceof Item caught)) return;
        ItemStack item = caught.getItemStack();
        origins.record(e.getPlayer(), item, Origins.now("Pescado", e.getPlayer(), e.getHook().getLocation(),
                "com: vara de pesca", item.getAmount()));
        caught.setItemStack(item);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLoot(LootGenerateEvent e) {
        String table = e.getLootTable().getKey().getKey();
        if (table.startsWith("entities/") || table.startsWith("gameplay/fishing")) return;
        Player p = e.getEntity() instanceof Player pl ? pl : null;
        Location loc = e.getLootContext().getLocation();
        List<ItemStack> loot = new ArrayList<>(e.getLoot());
        for (ItemStack item : loot) {
            if (item == null || item.getType().isAir()) continue;
            origins.record(p, item, Origins.now("Baú de estrutura", p, loc, "loot: " + table, item.getAmount()));
        }
        e.setLoot(loot);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || e.getCurrentItem() == null) return;
        StringJoiner used = new StringJoiner(", ");
        for (ItemStack i : e.getInventory().getMatrix()) if (i != null) used.add(name(i.getType()));
        Location loc = e.getInventory().getLocation() != null ? e.getInventory().getLocation() : p.getLocation();
        watch(p, e.getCurrentItem().getType(), "Craftado", loc, "ingredientes: " + used);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSmith(SmithItemEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || e.getCurrentItem() == null) return;
        Location loc = e.getInventory().getLocation() != null ? e.getInventory().getLocation() : p.getLocation();
        watch(p, e.getCurrentItem().getType(), "Ferraria", loc, "feito na mesa de ferraria");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTrade(InventoryClickEvent e) {
        if (!(e.getInventory() instanceof MerchantInventory trade) || e.getRawSlot() != 2) return;
        ItemStack result = e.getCurrentItem();
        if (!(e.getWhoClicked() instanceof Player p) || result == null || result.getType().isAir()) return;
        StringJoiner paid = new StringJoiner(" + ");
        MerchantRecipe recipe = trade.getSelectedRecipe();
        if (recipe != null) {
            for (ItemStack i : recipe.getIngredients()) {
                if (!i.getType().isAir()) paid.add(i.getAmount() + "x " + name(i.getType()));
            }
        }
        Location loc = p.getLocation();
        String who = "comerciante";
        if (trade.getMerchant() instanceof Villager v) {
            who = "villager " + v.getProfession().getKey().getKey() + " nv " + v.getVillagerLevel();
            loc = v.getLocation();
        }
        watch(p, result.getType(), "Comprado", loc, who + " | preço base: " + paid);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFurnace(FurnaceExtractEvent e) {
        Player p = e.getPlayer();
        origins.log(p.getUniqueId(), e.getItemType().name(), Origins.now("Fornalha", p,
                e.getBlock().getLocation(), "retirado da fornalha", e.getItemAmount()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCreative(InventoryCreativeEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        ItemStack item = e.getCursor();
        if (item.getType().isAir() || !origins.history(item).isEmpty()) return;
        origins.record(p, item, Origins.now("Criativo", p, p.getLocation(),
                "pego ou movido no modo criativo", item.getAmount()));
        e.setCursor(item);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGive(PlayerCommandPreprocessEvent e) {
        String[] a = e.getMessage().substring(1).split(" ");
        if (a.length < 3 || !(a[0].equalsIgnoreCase("give") || a[0].equalsIgnoreCase("minecraft:give"))) return;
        Player target = a[1].equals("@s") || a[1].equals("@p") ? e.getPlayer() : Bukkit.getPlayerExact(a[1]);
        Material m = Material.matchMaterial(a[2].split("[\\[{]")[0]);
        if (target == null || m == null) return;
        watch(target, m, "Comando /give", target.getLocation(), "dado por " + e.getPlayer().getName());
    }

    /** Item dropado por um jogador e pego por outro: registra a passagem. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player p) || e.getItem().getThrower() == null) return;
        if (e.getItem().getThrower().equals(p.getUniqueId())) return;
        String from = Bukkit.getOfflinePlayer(e.getItem().getThrower()).getName();
        if (from == null) return; // jogado por mob ou dispensador
        ItemStack item = e.getItem().getItemStack();
        origins.record(p, item, Origins.now("Recebido", p, p.getLocation(), "dropado por " + from, item.getAmount()));
        e.getItem().setItemStack(item);
    }

    /** Compara o inventario antes e depois para achar o item recem-criado (funciona com shift-click). */
    private void watch(Player p, Material m, String type, Location loc, String detail) {
        List<ItemStack> before = new ArrayList<>();
        int count = 0;
        for (ItemStack i : owned(p, m)) {
            before.add(i.clone());
            count += i.getAmount();
        }
        int had = count;
        Bukkit.getScheduler().runTask(plugin, () -> {
            int total = 0;
            for (ItemStack i : owned(p, m)) {
                total += i.getAmount();
                if (Origins.unique(i) && !before.remove(i)) origins.tag(i, Origins.now(type, p, loc, detail, 1));
            }
            if (total > had) {
                origins.log(p.getUniqueId(), m.name(), Origins.now(type, p, loc, detail, total - had));
            }
        });
    }

    private static List<ItemStack> owned(Player p, Material m) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack i : p.getInventory().getContents()) if (i != null && i.getType() == m) out.add(i);
        ItemStack cursor = p.getItemOnCursor();
        if (cursor.getType() == m) out.add(cursor);
        return out;
    }
}
