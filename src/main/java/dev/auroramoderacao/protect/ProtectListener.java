package dev.auroramoderacao.protect;

import dev.auroramoderacao.AuroraModeracao;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.ShulkerBox;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Door;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Captura os eventos do jogo e entrega ao AuroraProtect. */
public final class ProtectListener implements Listener {

    private record Snapshot(Location loc, Map<ItemStack, Integer> counts) {
    }

    private final AuroraModeracao plugin;
    private final AuroraProtect vp;
    private final Map<UUID, Snapshot> open = new HashMap<>();
    private final Map<UUID, Long> inspectCooldown = new HashMap<>();

    public ProtectListener(AuroraModeracao plugin, AuroraProtect vp) {
        this.plugin = plugin;
        this.vp = vp;
    }

    // ------------------------------------------------------------------ inspetor

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInspect(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!vp.inspecting().contains(p.getUniqueId())) return;
        Action a = e.getAction();
        if (a != Action.LEFT_CLICK_BLOCK && a != Action.RIGHT_CLICK_BLOCK) return;
        if (e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null) return;
        e.setCancelled(true);
        if (!p.hasPermission("aurora.protect.inspect")) {
            vp.inspecting().remove(p.getUniqueId());
            return;
        }
        long now = System.currentTimeMillis();
        Long last = inspectCooldown.get(p.getUniqueId());
        if (last != null && now - last < 300) return;
        inspectCooldown.put(p.getUniqueId(), now);

        Block clicked = e.getClickedBlock();
        Block target = clicked;
        if (a == Action.RIGHT_CLICK_BLOCK && !(clicked.getState() instanceof org.bukkit.block.Container)) {
            target = clicked.getRelative(e.getBlockFace());
        }
        vp.inspect(p, target);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInspectBreak(BlockBreakEvent e) {
        if (vp.inspecting().contains(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInspectPlace(BlockPlaceEvent e) {
        if (vp.inspecting().contains(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ blocos

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (!vp.logBlocks()) return;
        Player p = e.getPlayer();
        Block b = e.getBlock();
        if (vp.skip(b.getWorld(), p.getName())) return;
        String user = p.getName();
        UUID id = p.getUniqueId();

        vp.block(user, id, b.getLocation(), Actions.BREAK, b.getBlockData().getAsString(), AuroraProtect.AIR);
        logContainerContents(user, id, b, true);
        for (Block extra : companions(b)) {
            vp.block(user, id, extra.getLocation(), Actions.BREAK, extra.getBlockData().getAsString(), AuroraProtect.AIR);
        }
        watchNeighbors(b, user, id);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!vp.logBlocks()) return;
        Player p = e.getPlayer();
        Block b = e.getBlock();
        if (vp.skip(b.getWorld(), p.getName())) return;
        String replaced = e.getBlockReplacedState().getBlockData().getAsString();
        vp.block(p.getName(), p.getUniqueId(), b.getLocation(), Actions.PLACE, replaced, b.getBlockData().getAsString());
        for (Block extra : companions(b)) {
            vp.block(p.getName(), p.getUniqueId(), extra.getLocation(), Actions.PLACE, AuroraProtect.AIR,
                    extra.getBlockData().getAsString());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        if (!vp.logExplosions() || e.blockList().isEmpty()) return;
        Entity en = e.getEntity();
        String user;
        UUID id = null;
        if (en instanceof TNTPrimed tnt && tnt.getSource() instanceof Player pl) {
            user = pl.getName();
            id = pl.getUniqueId();
        } else {
            user = "#" + en.getType().name().toLowerCase(Locale.ROOT);
        }
        for (Block b : e.blockList()) logExplodedBlock(user, id, b);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (!vp.logExplosions() || e.blockList().isEmpty()) return;
        for (Block b : e.blockList()) logExplodedBlock("#explosao", null, b);
    }

    private void logExplodedBlock(String user, UUID id, Block b) {
        if (b.getType().isAir()) return;
        vp.block(user, id, b.getLocation(), Actions.EXPLODE, b.getBlockData().getAsString(), AuroraProtect.AIR);
        logContainerContents(user, id, b, true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (!vp.logFire()) return;
        Block b = e.getBlock();
        vp.block("#fogo", null, b.getLocation(), Actions.BURN, b.getBlockData().getAsString(), AuroraProtect.AIR);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (!vp.logFire() || e.getPlayer() == null) return;
        Player p = e.getPlayer();
        Block b = e.getBlock();
        vp.block(p.getName(), p.getUniqueId(), b.getLocation(), Actions.PLACE,
                b.getBlockData().getAsString(), Bukkit.createBlockData(Material.FIRE).getAsString());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (!vp.logBuckets()) return;
        Block b = e.getBlock();
        BlockData old = b.getBlockData();
        String bucket = e.getBucket().name();
        Material liquid = bucket.contains("LAVA") ? Material.LAVA
                : bucket.contains("POWDER_SNOW") ? Material.POWDER_SNOW : Material.WATER;
        BlockData now;
        if (liquid == Material.WATER && old instanceof Waterlogged wl) {
            Waterlogged copy = (Waterlogged) wl.clone();
            copy.setWaterlogged(true);
            now = copy;
        } else {
            now = Bukkit.createBlockData(liquid);
        }
        vp.block(e.getPlayer().getName(), e.getPlayer().getUniqueId(), b.getLocation(), Actions.BUCKET_EMPTY,
                old.getAsString(), now.getAsString());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (!vp.logBuckets()) return;
        Block b = e.getBlock();
        BlockData old = b.getBlockData();
        BlockData now;
        if (old instanceof Waterlogged wl && wl.isWaterlogged()) {
            Waterlogged copy = (Waterlogged) wl.clone();
            copy.setWaterlogged(false);
            now = copy;
        } else {
            now = Bukkit.createBlockData(Material.AIR);
        }
        vp.block(e.getPlayer().getName(), e.getPlayer().getUniqueId(), b.getLocation(), Actions.BUCKET_FILL,
                old.getAsString(), now.getAsString());
    }

    /** Partes extras de blocos de 2 pecas (portas, camas, plantas altas). */
    private static List<Block> companions(Block b) {
        List<Block> out = new ArrayList<>(1);
        BlockData d = b.getBlockData();
        if (d instanceof Bed bed) {
            out.add(b.getRelative(bed.getPart() == Bed.Part.FOOT ? bed.getFacing() : bed.getFacing().getOppositeFace()));
        } else if (d instanceof Bisected bis && (d instanceof Door || isTallPlant(b.getType()))) {
            out.add(b.getRelative(bis.getHalf() == Bisected.Half.BOTTOM
                    ? org.bukkit.block.BlockFace.UP : org.bukkit.block.BlockFace.DOWN));
        }
        return out;
    }

    private static boolean isTallPlant(Material m) {
        return switch (m) {
            case TALL_GRASS, LARGE_FERN, SUNFLOWER, LILAC, ROSE_BUSH, PEONY, TALL_SEAGRASS -> true;
            default -> false;
        };
    }

    /**
     * Blocos que dependem do quebrado (tochas, placas, botoes...) somem 1-2 ticks depois:
     * guardamos o estado agora e registramos o que virou ar.
     */
    private void watchNeighbors(Block origin, String user, UUID id) {
        Map<Block, String> before = new HashMap<>();
        for (org.bukkit.block.BlockFace face : new org.bukkit.block.BlockFace[]{
                org.bukkit.block.BlockFace.UP, org.bukkit.block.BlockFace.NORTH, org.bukkit.block.BlockFace.SOUTH,
                org.bukkit.block.BlockFace.EAST, org.bukkit.block.BlockFace.WEST}) {
            Block n = origin.getRelative(face);
            Material m = n.getType();
            if (m.isAir() || n.isLiquid() || m.hasGravity() || m.isSolid()) continue;
            before.put(n, n.getBlockData().getAsString());
        }
        if (before.isEmpty()) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> before.forEach((n, old) -> {
            if (n.getType().isAir()) {
                vp.block(user, id, n.getLocation(), Actions.BREAK, old, AuroraProtect.AIR);
            }
        }), 2L);
    }

    // ------------------------------------------------------------------ containers

    private void logContainerContents(String user, UUID id, Block b, boolean removed) {
        if (!vp.logContainers()) return;
        BlockState st = b.getState();
        if (!(st instanceof org.bukkit.block.Container c) || st instanceof ShulkerBox) return;
        Inventory inv = c instanceof Chest chest ? chest.getBlockInventory() : c.getInventory();
        Map<ItemStack, Integer> counts = count(inv.getContents());
        counts.forEach((stack, amount) -> vp.item(user, id, b.getLocation(), removed ? 0 : 1,
                stack.getType().getKey().toString(), amount, stack.serializeAsBytes()));
    }

    private static Map<ItemStack, Integer> count(ItemStack[] contents) {
        Map<ItemStack, Integer> map = new HashMap<>();
        for (ItemStack s : contents) {
            if (s == null || s.getType().isAir()) continue;
            map.merge(s.asOne(), s.getAmount(), Integer::sum);
        }
        return map;
    }

    private static Location containerLocation(Inventory inv) {
        switch (inv.getType()) {
            case CHEST, BARREL, SHULKER_BOX, HOPPER, DISPENSER, DROPPER, FURNACE, BLAST_FURNACE, SMOKER, BREWING -> {
            }
            default -> {
                return null;
            }
        }
        InventoryHolder h = inv.getHolder();
        if (h instanceof DoubleChest dc) {
            InventoryHolder left = dc.getLeftSide();
            if (left instanceof BlockState bs) return bs.getLocation();
            return null;
        }
        if (h instanceof BlockState bs) return bs.getLocation();
        return null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent e) {
        if (!vp.logContainers() || !(e.getPlayer() instanceof Player p)) return;
        Location loc = containerLocation(e.getInventory());
        if (loc == null) return;
        open.put(p.getUniqueId(), new Snapshot(loc, count(e.getInventory().getContents())));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player p)) return;
        Snapshot snap = open.remove(p.getUniqueId());
        if (snap == null) return;
        Map<ItemStack, Integer> after = count(e.getInventory().getContents());
        Set<ItemStack> keys = new HashSet<>(snap.counts().keySet());
        keys.addAll(after.keySet());
        for (ItemStack key : keys) {
            int delta = after.getOrDefault(key, 0) - snap.counts().getOrDefault(key, 0);
            if (delta == 0) continue;
            vp.item(p.getName(), p.getUniqueId(), snap.loc(), delta > 0 ? 1 : 0,
                    key.getType().getKey().toString(), Math.abs(delta), key.serializeAsBytes());
        }
    }

    // ------------------------------------------------------------------ mortes

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent e) {
        if (!vp.logKills()) return;
        LivingEntity victim = e.getEntity();
        Location loc = victim.getLocation();
        if (victim instanceof Player pv) {
            String user;
            UUID id = null;
            String detail = "";
            Player killer = pv.getKiller();
            var last = pv.getLastDamageCause();
            if (killer != null) {
                user = killer.getName();
                id = killer.getUniqueId();
                detail = killer.getInventory().getItemInMainHand().getType().name().toLowerCase(Locale.ROOT);
            } else if (last instanceof EntityDamageByEntityEvent byEntity) {
                Entity damager = byEntity.getDamager();
                if (damager instanceof Projectile pr && pr.getShooter() instanceof Entity shooter) damager = shooter;
                user = "#" + damager.getType().name().toLowerCase(Locale.ROOT);
            } else {
                user = "#" + (last == null ? "desconhecido" : last.getCause().name().toLowerCase(Locale.ROOT));
            }
            vp.kill(user, id, loc, pv.getName(), detail);
            return;
        }
        Player killer = victim.getKiller();
        if (killer == null || !vp.logMobKills()) return;
        String name = victim.customName() != null
                ? PlainTextComponentSerializer.plainText().serialize(victim.customName())
                : victim.getType().name().toLowerCase(Locale.ROOT);
        vp.kill(killer.getName(), killer.getUniqueId(), loc, name,
                killer.getInventory().getItemInMainHand().getType().name().toLowerCase(Locale.ROOT));
    }

    // ------------------------------------------------------------------ chat / comandos / sessoes

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        if (!vp.logChat()) return;
        String msg = PlainTextComponentSerializer.plainText().serialize(e.message());
        if (msg.length() > 256) msg = msg.substring(0, 256);
        vp.chat(e.getPlayer(), msg);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!vp.logCommands()) return;
        String raw = e.getMessage();
        String body = raw.startsWith("/") ? raw.substring(1) : raw;
        String first = body.split(" ", 2)[0];
        if (first.isEmpty() || vp.commandIgnored(first)) return;
        if (body.length() > 256) body = body.substring(0, 256);
        vp.command(e.getPlayer(), body);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        if (!vp.logSessions()) return;
        var addr = e.getPlayer().getAddress();
        vp.session(e.getPlayer(), 1, addr == null || addr.getAddress() == null ? null : addr.getAddress().getHostAddress());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        open.remove(p.getUniqueId());
        inspectCooldown.remove(p.getUniqueId());
        vp.inspecting().remove(p.getUniqueId());
        if (!vp.logSessions()) return;
        var addr = p.getAddress();
        vp.session(p, 0, addr == null || addr.getAddress() == null ? null : addr.getAddress().getHostAddress());
    }
}
