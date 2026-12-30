package dev.auroramoderacao.staff;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.gui.PlayerMenu;
import dev.auroramoderacao.util.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

/**
 * Modo staff: guarda o inventario, liga o vanish e o voo e entrega ferramentas.
 * O inventario guardado vai para staffmode.yml antes de ser limpo, para sobreviver a quedas.
 */
public final class StaffMode implements Listener {

    private final AuroraModeracao plugin;
    private final File file;
    private final YamlConfiguration saved;
    private final Set<UUID> active = new HashSet<>();

    public StaffMode(AuroraModeracao plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "staffmode.yml");
        this.saved = YamlConfiguration.loadConfiguration(file);
    }

    public boolean isActive(Player p) {
        return active.contains(p.getUniqueId());
    }

    public void toggle(Player p) {
        if (isActive(p)) {
            exit(p, false);
            plugin.messages().send(p, "staffmode-off");
        } else {
            enter(p);
        }
    }

    private void enter(Player p) {
        p.closeInventory(); // devolve o item que estiver no cursor
        String k = p.getUniqueId().toString();
        saved.set(k + ".items", Arrays.asList(p.getInventory().getContents()));
        saved.set(k + ".slot", p.getInventory().getHeldItemSlot());
        saved.set(k + ".flight", p.getAllowFlight());
        saved.set(k + ".vanished", plugin.vanish().isVanished(p.getUniqueId()));
        if (!write()) {
            saved.set(k, null);
            plugin.messages().send(p, "staffmode-error");
            return;
        }
        active.add(p.getUniqueId());
        p.getInventory().clear();
        p.getInventory().setItem(0, tool(Material.COMPASS, "Teleporte aleatório"));
        p.getInventory().setItem(1, tool(Material.PACKED_ICE, "Congelar (clique no jogador)"));
        p.getInventory().setItem(2, tool(Material.CHEST, "Inventário (clique no jogador)"));
        p.getInventory().setItem(3, tool(Material.BOOK, "Painel do jogador (clique nele)"));
        p.getInventory().setItem(7, tool(Material.ENDER_EYE, "Vanish"));
        p.getInventory().setItem(8, tool(Material.BARRIER, "Sair do modo staff"));
        p.getInventory().setHeldItemSlot(0);
        p.setAllowFlight(true);
        if (p.hasPermission("aurora.vanish") && !plugin.vanish().isVanished(p.getUniqueId())) {
            plugin.vanish().enable(p, false);
        }
        plugin.messages().send(p, "staffmode-on");
    }

    /** leaving = saindo do servidor ou plugin desligando. */
    private void exit(Player p, boolean leaving) {
        active.remove(p.getUniqueId());
        restore(p, leaving);
    }

    private void restore(Player p, boolean leaving) {
        String k = p.getUniqueId().toString();
        ConfigurationSection s = saved.getConfigurationSection(k);
        if (s == null) return;
        p.closeInventory();
        List<?> raw = s.getList("items", new ArrayList<>());
        ItemStack[] items = new ItemStack[p.getInventory().getContents().length];
        for (int i = 0; i < items.length && i < raw.size(); i++) {
            if (raw.get(i) instanceof ItemStack it) items[i] = it;
        }
        p.getInventory().setContents(items);
        p.getInventory().setHeldItemSlot(s.getInt("slot"));
        boolean creative = p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR;
        if (!creative) {
            boolean flight = s.getBoolean("flight");
            if (!flight) p.setFlying(false);
            p.setAllowFlight(flight);
            p.setFallDistance(0);
        }
        if (!s.getBoolean("vanished")) {
            // ao sair do servidor so grava o estado, para nao vazar a mensagem de saida
            if (leaving) plugin.vanish().state(p.getUniqueId()).on = false;
            else if (plugin.vanish().isVanished(p.getUniqueId())) plugin.vanish().disable(p);
            plugin.data().markDirty();
        }
        saved.set(k, null);
        write();
    }

    public void shutdown() {
        for (UUID id : new ArrayList<>(active)) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) exit(p, true);
        }
    }

    private boolean write() {
        try {
            saved.save(file);
            return true;
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Falha ao salvar staffmode.yml", e);
            return false;
        }
    }

    private static ItemStack tool(Material m, String name) {
        return new ItemBuilder(m).name("<#c084fc>" + name).glow(true).build();
    }

    // ---------------------------------------------------------------- eventos

    // LOWEST: devolve o inventario antes dos backups do AuroraRestore
    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent e) {
        if (isActive(e.getPlayer())) exit(e.getPlayer(), true);
    }

    /** Sobrou registro (queda do servidor): devolve o inventario. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        restore(e.getPlayer(), true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!isActive(p)) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() == Action.PHYSICAL) return;
        switch (p.getInventory().getItemInMainHand().getType()) {
            case COMPASS -> randomTeleport(p);
            case ENDER_EYE -> {
                if (p.hasPermission("aurora.vanish")) plugin.toggleVanish(p);
            }
            case BARRIER -> toggle(p);
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        Player p = e.getPlayer();
        if (!isActive(p)) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND || !(e.getRightClicked() instanceof Player t)) return;
        switch (p.getInventory().getItemInMainHand().getType()) {
            case PACKED_ICE -> {
                if (p.hasPermission("aurora.freeze")) plugin.toggleFreeze(p, t.getUniqueId());
            }
            case CHEST -> {
                if (p.hasPermission("aurora.invsee")) plugin.openInvsee(p, t);
            }
            case BOOK -> {
                if (p.hasPermission("aurora.menu")) new PlayerMenu(plugin, t.getUniqueId(), t.getName()).open(p);
            }
            default -> {
            }
        }
    }

    private void randomTeleport(Player p) {
        List<Player> others = new ArrayList<>(Bukkit.getOnlinePlayers());
        others.remove(p);
        others.removeIf(o -> o.hasPermission("aurora.staff"));
        if (others.isEmpty()) {
            plugin.messages().send(p, "staffmode-nobody");
            return;
        }
        Player t = others.get(ThreadLocalRandom.current().nextInt(others.size()));
        p.teleport(t.getLocation());
        plugin.messages().send(p, "staffmode-teleport", "player", t.getName());
    }

    // nenhum item entra ou sai do inventario no modo staff (os menus continuam clicaveis)
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p && isActive(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        if (e.getWhoClicked() instanceof Player p && isActive(p)) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (isActive(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (isActive(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && isActive(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBreak(BlockBreakEvent e) {
        if (isActive(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPlace(BlockPlaceEvent e) {
        if (isActive(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && isActive(p)) e.setCancelled(true);
    }

    @EventHandler
    public void onAttack(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Player p && isActive(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent e) {
        if (!isActive(e.getPlayer())) return;
        e.setKeepInventory(true);
        e.getDrops().clear();
    }
}
