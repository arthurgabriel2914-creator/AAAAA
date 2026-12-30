package dev.auroramoderacao.restore;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.gui.RestoreCategoryMenu;
import dev.auroramoderacao.gui.RestoreListMenu;
import dev.auroramoderacao.gui.RestorePreviewMenu;
import dev.auroramoderacao.manager.PunishmentManager;
import dev.auroramoderacao.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.ShulkerBox;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Level;

/** AuroraRestore: backups automaticos e manuais de inventario / bau do fim, com restauracao pelo menu. */
public final class AuroraRestore {

    public enum Mode { REPLACE, MERGE }

    private final AuroraModeracao plugin;
    private RestoreDatabase db;
    private boolean enabled;
    private boolean skipUnchanged;
    private final Map<String, Integer> lastAuto = new ConcurrentHashMap<>();
    private final Set<String> knownNames = ConcurrentHashMap.newKeySet();
    private BukkitTask autoTask;

    public AuroraRestore(AuroraModeracao plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ ciclo de vida

    public void start() {
        refresh();
        if (!plugin.getConfig().getBoolean("aurorarestore.enabled", true)) {
            plugin.getLogger().info("AuroraRestore desligado no config.yml");
            return;
        }
        db = new RestoreDatabase(this, new File(plugin.getDataFolder(), "aurorarestore.db"));
        if (!db.open()) {
            db = null;
            return;
        }
        enabled = true;
        plugin.getServer().getPluginManager().registerEvents(new RestoreListener(this), plugin);

        if (plugin.getConfig().getBoolean("aurorarestore.automatic-backup.enabled", true)) {
            long ticks = Math.max(1L, plugin.getConfig().getLong("aurorarestore.automatic-backup.seconds", 180L)) * 20L;
            autoTask = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
                for (Player p : Bukkit.getOnlinePlayers()) save(p, RestoreReason.AUTOMATIC, null, false);
            }, ticks, ticks);
        }
        db.submit(db::names).thenAccept(knownNames::addAll);
        cleanup(null);
    }

    public void shutdown() {
        if (autoTask != null) autoTask.cancel();
        enabled = false;
        if (db != null) db.close();
    }

    public void refresh() {
        skipUnchanged = plugin.getConfig().getBoolean("aurorarestore.skip-unchanged-automatic", true);
    }

    public AuroraModeracao plugin() {
        return plugin;
    }

    public RestoreDatabase db() {
        return db;
    }

    public boolean enabled() {
        return enabled && db != null;
    }

    public Set<String> knownNames() {
        return knownNames;
    }

    public void sync(Runnable r) {
        if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, r);
    }

    // ------------------------------------------------------------------ salvar

    private boolean reasonEnabled(RestoreReason r) {
        return switch (r) {
            case MANUAL, PRE_RESTORE -> true;
            case AUTOMATIC -> plugin.getConfig().getBoolean("aurorarestore.automatic-backup.enabled", true);
            default -> plugin.getConfig().getBoolean("aurorarestore.enabled-backups." + r.configKey, true);
        };
    }

    /** Salva o inventario (ou bau do fim) do jogador. force = ignora config/permissao dontsave. */
    public boolean save(Player p, RestoreReason reason, String cause, boolean force) {
        // no modo staff o inventario sao so ferramentas
        if (reason != RestoreReason.ENDER_CHEST && plugin.staffMode() != null && plugin.staffMode().isActive(p)) return false;
        if (!enabled()) return false;
        if (!force) {
            if (!reasonEnabled(reason)) return false;
            if (p.hasPermission("aurora.restore.dontsave")) return false;
        }
        ItemStack[] contents = reason == RestoreReason.ENDER_CHEST
                ? p.getEnderChest().getContents() : p.getInventory().getContents();
        int count = 0;
        ItemStack[] copy = new ItemStack[contents.length];
        for (int i = 0; i < contents.length; i++) {
            ItemStack it = contents[i];
            if (it == null || it.getType().isAir()) {
                copy[i] = new ItemStack(Material.AIR);
            } else {
                copy[i] = it.clone();
                count++;
            }
        }
        if (count == 0 && (reason == RestoreReason.AUTOMATIC || reason == RestoreReason.ENDER_CHEST)) return false;
        byte[] bytes;
        try {
            bytes = ItemStack.serializeItemsAsBytes(copy);
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "AuroraRestore: falha ao serializar o inventario de " + p.getName(), ex);
            return false;
        }
        if (!force && skipUnchanged && (reason == RestoreReason.AUTOMATIC || reason == RestoreReason.ENDER_CHEST)) {
            int h = Arrays.hashCode(bytes);
            Integer last = lastAuto.put(p.getUniqueId() + ":" + reason.name(), h);
            if (last != null && last == h) return false;
        }
        Location l = p.getLocation();
        int rLimit = plugin.getConfig().getInt("aurorarestore.save-limits." + reason.configKey, -1);
        int tLimit = plugin.getConfig().getInt("aurorarestore.save-limits.total", -1);
        db.insert(p.getUniqueId(), p.getName(), reason.name(), System.currentTimeMillis(),
                l.getWorld() == null ? null : l.getWorld().getName(), l.getBlockX(), l.getBlockY(), l.getBlockZ(),
                cause, count, bytes, rLimit, tLimit);
        knownNames.add(p.getName());
        return true;
    }

    /** Salva inventario + bau do fim (usado no manual). */
    public void saveBoth(Player p, RestoreReason reason, String cause, boolean force) {
        save(p, reason, cause, force);
        save(p, RestoreReason.ENDER_CHEST, cause, force);
    }

    // ------------------------------------------------------------------ resolver jogador

    public record Target(UUID uuid, String name) {
    }

    public void resolve(String name, Consumer<Target> callback) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            callback.accept(new Target(online.getUniqueId(), online.getName()));
            return;
        }
        db.submit(() -> db.findByName(name)).whenComplete((k, err) -> sync(() ->
                callback.accept(k == null ? null : new Target(k.uuid(), k.name()))));
    }

    // ------------------------------------------------------------------ menus (carregam async, abrem sync)

    public void openCategories(Player viewer, UUID id, String name) {
        db.submit(() -> db.counts(id)).whenComplete((counts, err) -> sync(() -> {
            if (err != null) {
                plugin.getLogger().log(Level.WARNING, "AuroraRestore: falha ao carregar categorias", err);
                plugin.messages().send(viewer, "restore-error");
                return;
            }
            new RestoreCategoryMenu(plugin, id, name, counts).open(viewer);
        }));
    }

    /** reason null = todos. */
    public void openList(Player viewer, UUID id, String name, RestoreReason reason, int page) {
        int limit = Math.max(50, plugin.getConfig().getInt("aurorarestore.list-limit", 500));
        db.submit(() -> db.list(id, reason == null ? null : reason.name(), limit)).whenComplete((list, err) -> sync(() -> {
            if (err != null) {
                plugin.getLogger().log(Level.WARNING, "AuroraRestore: falha ao listar backups", err);
                plugin.messages().send(viewer, "restore-error");
                return;
            }
            new RestoreListMenu(plugin, id, name, reason, list, page).open(viewer);
        }));
    }

    public void openPreview(Player viewer, BackupInfo info, Runnable back) {
        loadItems(info, items -> {
            if (items == null) {
                plugin.messages().send(viewer, "restore-error");
                return;
            }
            new RestorePreviewMenu(plugin, info, items, back).open(viewer);
        });
    }

    /** Carrega e desserializa os itens (callback na thread principal; null em caso de erro). */
    public void loadItems(BackupInfo info, Consumer<ItemStack[]> callback) {
        db.submit(() -> db.items(info.id())).whenComplete((bytes, err) -> sync(() -> {
            if (err != null || bytes == null) {
                callback.accept(null);
                return;
            }
            try {
                callback.accept(ItemStack.deserializeItemsFromBytes(bytes));
            } catch (Exception ex) {
                plugin.getLogger().log(Level.WARNING, "AuroraRestore: backup #" + info.id() + " corrompido", ex);
                callback.accept(null);
            }
        }));
    }

    // ------------------------------------------------------------------ restaurar

    /** Aplica o backup no jogador (precisa estar online). Salva um backup "antes de restaurar" primeiro. */
    public void restore(CommandSender staff, Player target, BackupInfo info, ItemStack[] items, Mode mode) {
        save(target, info.isEnderChest() ? RestoreReason.ENDER_CHEST : RestoreReason.PRE_RESTORE,
                "antes da restauração por " + PunishmentManager.staffName(staff), true);
        if (info.isEnderChest()) {
            Inventory ec = target.getEnderChest();
            if (mode == Mode.REPLACE) {
                ec.clear();
                for (int i = 0; i < items.length && i < ec.getSize(); i++) {
                    ec.setItem(i, isEmpty(items[i]) ? null : items[i].clone());
                }
            } else {
                give(target, ec, items);
            }
        } else {
            var inv = target.getInventory();
            if (mode == Mode.REPLACE) {
                ItemStack[] arr = new ItemStack[inv.getSize()];
                for (int i = 0; i < items.length && i < arr.length; i++) {
                    arr[i] = isEmpty(items[i]) ? null : items[i].clone();
                }
                inv.setContents(arr);
            } else {
                give(target, inv, items);
            }
            target.updateInventory();
        }
        String modeName = mode == Mode.REPLACE ? "substituído" : "adicionado";
        plugin.messages().send(staff, "restore-done", "player", target.getName(), "mode", modeName,
                "date", Text.formatDate(info.time()));
        if (staff != target) plugin.messages().send(target, "restore-target-notice");
        plugin.protection().alertStaff("notify-restore", "staff", PunishmentManager.staffName(staff),
                "player", target.getName(), "reason", info.reasonEnum() == null ? info.reason() : info.reasonEnum().label);
    }

    private static boolean isEmpty(ItemStack it) {
        return it == null || it.getType().isAir();
    }

    /** Adiciona sem apagar nada; o que nao couber cai aos pes do jogador. */
    private static void give(Player target, Inventory inv, ItemStack[] items) {
        for (ItemStack it : items) {
            if (isEmpty(it)) continue;
            for (ItemStack left : inv.addItem(it.clone()).values()) {
                target.getWorld().dropItem(target.getLocation(), left);
            }
        }
    }

    /** Entrega o backup ao staff em shulkers. Retorna quantas shulkers foram entregues. */
    public int export(Player viewer, BackupInfo info, ItemStack[] items) {
        List<ItemStack> flat = new ArrayList<>();
        List<ItemStack> boxes = new ArrayList<>();
        for (ItemStack it : items) {
            if (isEmpty(it)) continue;
            if (it.getType().name().endsWith("SHULKER_BOX")) boxes.add(it.clone());
            else flat.add(it.clone());
        }
        List<ItemStack> out = new ArrayList<>(boxes);
        for (int from = 0; from < flat.size(); from += 27) {
            ItemStack box = new ItemStack(Material.SHULKER_BOX);
            BlockStateMeta meta = (BlockStateMeta) box.getItemMeta();
            ShulkerBox state = (ShulkerBox) meta.getBlockState();
            for (ItemStack it : flat.subList(from, Math.min(flat.size(), from + 27))) state.getInventory().addItem(it);
            meta.setBlockState(state);
            meta.displayName(Text.mm("<#f0abfc>Backup de " + Text.MM.escapeTags(info.name())));
            meta.lore(List.of(Text.mm("<!italic><#a1a1aa>" + Text.formatDate(info.time())),
                    Text.mm("<!italic><#a1a1aa>" + Text.MM.escapeTags(info.readableLocation()))));
            box.setItemMeta(meta);
            out.add(box);
        }
        for (ItemStack it : out) {
            for (ItemStack left : viewer.getInventory().addItem(it).values()) {
                viewer.getWorld().dropItem(viewer.getLocation(), left);
            }
        }
        return out.size();
    }

    public boolean teleport(Player viewer, BackupInfo info) {
        World w = info.world() == null ? null : Bukkit.getWorld(info.world());
        if (w == null) return false;
        viewer.teleport(new Location(w, info.x() + 0.5, info.y(), info.z() + 0.5));
        return true;
    }

    // ------------------------------------------------------------------ limpeza

    public void cleanup(CommandSender who) {
        int days = plugin.getConfig().getInt("aurorarestore.cleanup-after-days", 14);
        if (days <= 0 || !enabled()) return;
        long before = System.currentTimeMillis() - days * 86_400_000L;
        db.submit(() -> db.cleanup(before)).whenComplete((n, err) -> sync(() -> {
            if (err != null) {
                plugin.getLogger().log(Level.WARNING, "AuroraRestore: falha na limpeza", err);
                return;
            }
            if (who != null) plugin.messages().send(who, "restore-cleanup-done", "count", n);
            else if (n > 0) plugin.getLogger().info("AuroraRestore: " + n + " backups antigos removidos");
        }));
    }
}
