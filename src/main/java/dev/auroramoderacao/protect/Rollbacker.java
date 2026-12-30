package dev.auroramoderacao.protect;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.manager.PunishmentManager;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.logging.Level;

/**
 * Rollback / restore. Busca no banco em segundo plano, carrega chunks de forma assincrona
 * e aplica as mudancas dentro de um orcamento de milissegundos por tick (nao trava o servidor).
 */
public final class Rollbacker {

    /** Guardado para o /vp undo. */
    public record UndoOp(boolean restore, List<Long> blockIds, List<Long> itemIds) {
    }

    private record Pos(String world, int x, int y, int z) {
    }

    private record ChunkKey(String world, int cx, int cz) {
    }

    private record BlockOp(Pos pos, String data) {
    }

    private record Plan(List<Result> blocks, List<Result> items) {
    }

    private final AuroraModeracao plugin;
    private final AuroraProtect vp;
    private volatile boolean running;

    public Rollbacker(AuroraModeracao plugin, AuroraProtect vp) {
        this.plugin = plugin;
        this.vp = vp;
    }

    public boolean running() {
        return running;
    }

    /** Conta quantos registros seriam afetados (sem aplicar nada). */
    public void dryRun(CommandSender who, Query base, boolean restore) {
        Query q = base.copy();
        q.rolled = restore ? 1 : 0;
        vp.db().submit(() -> {
            int blocks = q.category == null || q.category == Category.BLOCK ? vp.db().count(q, Category.BLOCK) : 0;
            int items = q.category == null || q.category == Category.CONTAINER ? vp.db().count(q, Category.CONTAINER) : 0;
            return new int[]{blocks, items};
        }).whenComplete((arr, err) -> vp.sync(() -> {
            if (err != null || arr == null) {
                plugin.messages().send(who, "protect-error");
                return;
            }
            plugin.messages().send(who, "protect-dry-run", "blocks", arr[0], "items", arr[1]);
        }));
    }

    public void run(CommandSender who, Query base, boolean restore) {
        if (running) {
            plugin.messages().send(who, "protect-rollback-busy");
            return;
        }
        running = true;
        long t0 = System.currentTimeMillis();
        Query q = base.copy();
        q.rolled = restore ? 1 : 0;
        int maxRows = Math.max(1000, plugin.getConfig().getInt("auroraprotect.rollback.max-rows", 500_000));

        vp.db().submit(() -> {
            List<Result> blocks = q.category == null || q.category == Category.BLOCK
                    ? vp.db().search(q, Category.BLOCK, maxRows, false) : List.of();
            List<Result> items = q.category == null || q.category == Category.CONTAINER
                    ? vp.db().search(q, Category.CONTAINER, maxRows, true) : List.of();
            return new Plan(blocks, items);
        }).whenComplete((plan, err) -> vp.sync(() -> {
            if (err != null || plan == null) {
                running = false;
                plugin.getLogger().log(Level.WARNING, "AuroraProtect: falha ao buscar registros do rollback", err);
                plugin.messages().send(who, "protect-error");
                return;
            }
            if (plan.blocks().isEmpty() && plan.items().isEmpty()) {
                running = false;
                plugin.messages().send(who, "protect-rollback-empty");
                return;
            }
            plugin.messages().send(who, "protect-rollback-start",
                    "mode", restore ? "restore" : "rollback",
                    "rows", plan.blocks().size() + plan.items().size());
            apply(who, q, restore, plan, t0);
        }));
    }

    // ------------------------------------------------------------------ aplicacao

    private void apply(CommandSender who, Query q, boolean restore, Plan plan, long t0) {
        // blocos: so o estado final de cada posicao importa
        List<Result> blockRows = new ArrayList<>(plan.blocks());
        if (restore) Collections.reverse(blockRows);
        Map<Pos, String> finals = new LinkedHashMap<>();
        for (Result r : blockRows) {
            finals.put(new Pos(r.world(), r.x(), r.y(), r.z()), restore ? r.b() : r.a());
        }
        Map<ChunkKey, List<BlockOp>> blockGroups = new LinkedHashMap<>();
        finals.forEach((p, data) -> blockGroups
                .computeIfAbsent(new ChunkKey(p.world(), p.x() >> 4, p.z() >> 4), k -> new ArrayList<>())
                .add(new BlockOp(p, data)));

        List<Result> itemRows = new ArrayList<>(plan.items());
        if (restore) Collections.reverse(itemRows);
        Map<ChunkKey, List<Result>> itemGroups = new LinkedHashMap<>();
        for (Result r : itemRows) {
            itemGroups.computeIfAbsent(new ChunkKey(r.world(), r.x() >> 4, r.z() >> 4), k -> new ArrayList<>()).add(r);
        }

        AtomicInteger blocks = new AtomicInteger();
        AtomicInteger items = new AtomicInteger();
        AtomicInteger skipped = new AtomicInteger();

        BiConsumer<ChunkKey, List<BlockOp>> blockHandler = (key, ops) -> {
            World w = Bukkit.getWorld(key.world());
            if (w == null) {
                skipped.addAndGet(ops.size());
                return;
            }
            for (BlockOp op : ops) {
                BlockData bd;
                try {
                    bd = Bukkit.createBlockData(op.data());
                } catch (IllegalArgumentException ex) {
                    skipped.incrementAndGet();
                    continue;
                }
                Block b = w.getBlockAt(op.pos().x(), op.pos().y(), op.pos().z());
                if (!b.getBlockData().equals(bd)) {
                    b.setBlockData(bd, false);
                    blocks.incrementAndGet();
                }
            }
        };

        BiConsumer<ChunkKey, List<Result>> itemHandler = (key, rows) -> {
            World w = Bukkit.getWorld(key.world());
            if (w == null) {
                skipped.addAndGet(rows.size());
                return;
            }
            for (Result r : rows) {
                if (r.item() == null) {
                    skipped.incrementAndGet();
                    continue;
                }
                BlockState state = w.getBlockAt(r.x(), r.y(), r.z()).getState();
                if (!(state instanceof org.bukkit.block.Container container)) {
                    skipped.incrementAndGet();
                    continue;
                }
                ItemStack stack;
                try {
                    stack = ItemStack.deserializeBytes(r.item());
                } catch (Exception ex) {
                    skipped.incrementAndGet();
                    continue;
                }
                Inventory inv = container.getInventory();
                boolean addBack = restore ? r.action() == 1 : r.action() == 0;
                int left = r.amount();
                int max = Math.max(1, stack.getMaxStackSize());
                while (left > 0) {
                    ItemStack part = stack.clone();
                    part.setAmount(Math.min(max, left));
                    left -= part.getAmount();
                    if (addBack) {
                        Map<Integer, ItemStack> over = inv.addItem(part);
                        if (!over.isEmpty()) skipped.addAndGet(1);
                    } else {
                        inv.removeItem(part);
                    }
                }
                items.addAndGet(r.amount());
            }
        };

        new Job<>(blockGroups, blockHandler, () ->
                new Job<>(itemGroups, itemHandler, () -> finish(who, q, restore, plan, blocks.get(), items.get(), skipped.get(), t0)).start()
        ).start();
    }

    private void finish(CommandSender who, Query q, boolean restore, Plan plan, int blocks, int items, int skipped, long t0) {
        List<Long> blockIds = new ArrayList<>();
        for (Result r : plan.blocks()) blockIds.add(r.id());
        List<Long> itemIds = new ArrayList<>();
        for (Result r : plan.items()) itemIds.add(r.id());
        int value = restore ? 0 : 1;

        vp.db().submit(() -> {
            if (!blockIds.isEmpty()) vp.db().markRolled(Category.BLOCK, blockIds, value);
            if (!itemIds.isEmpty()) vp.db().markRolled(Category.CONTAINER, itemIds, value);
            return null;
        }).whenComplete((v, err) -> vp.sync(() -> {
            running = false;
            if (err != null) {
                plugin.getLogger().log(Level.WARNING, "AuroraProtect: falha ao marcar registros revertidos", err);
            }
            if (blockIds.size() + itemIds.size() <= 50_000) {
                vp.undo().put(AuroraProtect.senderKey(who), new UndoOp(restore, blockIds, itemIds));
            }
            long ms = System.currentTimeMillis() - t0;
            plugin.messages().send(who, "protect-rollback-done",
                    "mode", restore ? "restore" : "rollback",
                    "blocks", blocks, "items", items, "skipped", skipped,
                    "seconds", String.format(java.util.Locale.ROOT, "%.1f", ms / 1000.0));
            plugin.protection().alertStaff("notify-protect-rollback",
                    "staff", PunishmentManager.staffName(who),
                    "mode", restore ? "restore" : "rollback",
                    "blocks", blocks, "items", items,
                    "filter", q.blockIds != null || q.itemIds != null ? "undo" : q.describe());
        }));
    }

    // ------------------------------------------------------------------ job por chunk

    /** Carrega chunks em paralelo (async) e aplica cada grupo dentro do orcamento de ms por tick. */
    private final class Job<T> implements Runnable {
        private final Deque<Map.Entry<ChunkKey, List<T>>> pending = new ArrayDeque<>();
        private final Deque<Map.Entry<ChunkKey, List<T>>> ready = new ConcurrentLinkedDeque<>();
        private final AtomicInteger inFlight = new AtomicInteger();
        private final BiConsumer<ChunkKey, List<T>> handler;
        private final Runnable done;
        private BukkitTask task;
        private final long budgetNanos;

        Job(Map<ChunkKey, List<T>> groups, BiConsumer<ChunkKey, List<T>> handler, Runnable done) {
            this.pending.addAll(groups.entrySet());
            this.handler = handler;
            this.done = done;
            this.budgetNanos = Math.max(5, plugin.getConfig().getLong("auroraprotect.rollback.ms-per-tick", 20L)) * 1_000_000L;
        }

        void start() {
            if (pending.isEmpty()) {
                done.run();
                return;
            }
            task = Bukkit.getScheduler().runTaskTimer(plugin, this, 1L, 1L);
        }

        @Override
        public void run() {
            while (inFlight.get() < 8 && !pending.isEmpty()) {
                Map.Entry<ChunkKey, List<T>> en = pending.poll();
                ChunkKey k = en.getKey();
                World w = Bukkit.getWorld(k.world());
                if (w == null) {
                    ready.add(en);
                    continue;
                }
                inFlight.incrementAndGet();
                w.addPluginChunkTicket(k.cx(), k.cz(), plugin);
                w.getChunkAtAsync(k.cx(), k.cz()).whenComplete((Chunk c, Throwable err) -> {
                    inFlight.decrementAndGet();
                    ready.add(en);
                });
            }
            long end = System.nanoTime() + budgetNanos;
            while (!ready.isEmpty() && System.nanoTime() < end) {
                Map.Entry<ChunkKey, List<T>> en = ready.poll();
                try {
                    handler.accept(en.getKey(), en.getValue());
                } catch (Exception ex) {
                    plugin.getLogger().log(Level.WARNING, "AuroraProtect: erro ao aplicar chunk " + en.getKey(), ex);
                } finally {
                    World w = Bukkit.getWorld(en.getKey().world());
                    if (w != null) w.removePluginChunkTicket(en.getKey().cx(), en.getKey().cz(), plugin);
                }
            }
            if (pending.isEmpty() && ready.isEmpty() && inFlight.get() == 0) {
                task.cancel();
                done.run();
            }
        }
    }
}
