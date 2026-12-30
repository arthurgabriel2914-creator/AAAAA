package dev.auroramoderacao.staff;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** Comandos rapidos da staff: heal, feed, fly, god, speed, gm, tphere e ping. */
public final class ModCommands implements TabExecutor, Listener {

    public static final List<String> NAMES = List.of("heal", "feed", "fly", "god", "speed", "gm", "tphere", "ping",
            "seen", "whois", "near", "flyspeed", "walkspeed");

    private final AuroraModeracao plugin;
    private final Set<UUID> god = new HashSet<>();

    public ModCommands(AuroraModeracao plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String name = cmd.getName();
        if (!sender.hasPermission("aurora.cmd." + name)) {
            msg(sender, "Sem permissão.");
            return true;
        }

        if (name.equals("seen")) {
            seen(sender, args);
            return true;
        }
        if (name.equals("near")) {
            near(sender);
            return true;
        }

        // /speed <1-10> [jogador] e /gm <modo> [jogador]: o primeiro argumento e o valor
        int first = name.endsWith("speed") || name.equals("gm") ? 1 : 0;
        if (args.length < first) {
            msg(sender, name.equals("gm") ? "Use /gm <0|1|2|3> [jogador]" : "Use /" + name + " <1-10> [jogador]");
            return true;
        }
        Player target;
        if (args.length > first) target = Bukkit.getPlayerExact(args[first]);
        else target = sender instanceof Player p && !name.equals("tphere") ? p : null;
        if (target == null || (sender instanceof Player viewer && !viewer.canSee(target))) {
            msg(sender, "Informe um jogador online.");
            return true;
        }

        boolean other = !target.equals(sender);
        if (other && !name.equals("ping") && !name.equals("whois")) {
            if (!name.equals("tphere") && !sender.hasPermission("aurora.cmd.others")) {
                msg(sender, "Você só pode usar em si mesmo.");
                return true;
            }
            if (!Cargos.podeAgir(plugin, sender, target.getUniqueId(), target)) {
                msg(sender, "Você não pode agir nesse cargo.");
                return true;
            }
        }

        String done;
        switch (name) {
            case "heal" -> {
                if (target.isDead()) {
                    msg(sender, "O jogador está morto.");
                    return true;
                }
                var max = target.getAttribute(Attribute.MAX_HEALTH);
                target.setHealth(max == null ? 20 : max.getValue());
                target.setFoodLevel(20);
                target.setSaturation(20);
                target.setFireTicks(0);
                done = "curado";
            }
            case "feed" -> {
                target.setFoodLevel(20);
                target.setSaturation(20);
                done = "alimentado";
            }
            case "fly" -> {
                boolean on = !target.getAllowFlight();
                target.setAllowFlight(on);
                if (!on) target.setFlying(false);
                done = "voo " + (on ? "ligado" : "desligado");
            }
            case "god" -> {
                boolean on = god.add(target.getUniqueId());
                if (!on) god.remove(target.getUniqueId());
                done = "god " + (on ? "ligado" : "desligado");
            }
            case "speed", "flyspeed", "walkspeed" -> {
                int v;
                try {
                    v = Integer.parseInt(args[0]);
                } catch (NumberFormatException e) {
                    v = 0;
                }
                if (v < 1 || v > 10) {
                    msg(sender, "Use um número de 1 a 10 (2 é o normal).");
                    return true;
                }
                if (name.equals("flyspeed") || name.equals("speed") && target.isFlying()) target.setFlySpeed(v / 10f);
                else target.setWalkSpeed(v / 10f);
                done = name + " " + v;
            }
            case "gm" -> {
                GameMode mode = switch (args[0].toLowerCase(Locale.ROOT)) {
                    case "0", "s", "survival" -> GameMode.SURVIVAL;
                    case "1", "c", "creative" -> GameMode.CREATIVE;
                    case "2", "a", "adventure" -> GameMode.ADVENTURE;
                    case "3", "sp", "spectator" -> GameMode.SPECTATOR;
                    default -> null;
                };
                if (mode == null) {
                    msg(sender, "Use /gm <0|1|2|3> [jogador]");
                    return true;
                }
                target.setGameMode(mode);
                done = "modo " + mode.name().toLowerCase(Locale.ROOT);
            }
            case "tphere" -> {
                if (!(sender instanceof Player p) || !other) {
                    msg(sender, "Use /tphere <jogador> dentro do jogo.");
                    return true;
                }
                target.teleportAsync(p.getLocation());
                done = "puxado até você";
            }
            case "whois" -> {
                var l = target.getLocation();
                long played = target.getStatistic(Statistic.PLAY_ONE_MINUTE) * 50L;
                done = target.getGameMode().name().toLowerCase(Locale.ROOT)
                        + " | vida " + (int) target.getHealth() + " | ping " + target.getPing() + "ms"
                        + " | " + l.getWorld().getName() + " " + l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ()
                        + " | jogou " + Text.formatDuration(played);
            }
            default -> done = "ping " + target.getPing() + "ms";
        }
        msg(sender, target.getName() + ": " + done);
        if (!name.equals("ping") && !name.equals("whois")) {
            plugin.getLogger().info(sender.getName() + " usou /" + name + " " + String.join(" ", Arrays.asList(args)));
        }
        return true;
    }

    private void seen(CommandSender sender, String[] args) {
        OfflinePlayer p = args.length == 0 ? null : Bukkit.getOfflinePlayerIfCached(args[0]);
        if (p == null) {
            msg(sender, args.length == 0 ? "Use /seen <jogador>" : "Esse jogador nunca entrou aqui.");
            return;
        }
        Player online = p.getPlayer();
        if (online != null && (!(sender instanceof Player v) || v.canSee(online))) {
            msg(sender, online.getName() + " está online.");
            return;
        }
        // em vanish aparece so como offline, sem revelar que esta no servidor
        long last = p.getLastSeen();
        if (online != null || last <= 0) msg(sender, args[0] + " está offline.");
        else msg(sender, p.getName() + " está offline há " + Text.formatDuration(System.currentTimeMillis() - last)
                + " (visto em " + Text.formatDate(last) + ").");
    }

    private void near(CommandSender sender) {
        if (!(sender instanceof Player p)) {
            msg(sender, "Apenas jogadores.");
            return;
        }
        List<String> found = p.getWorld().getPlayers().stream()
                .filter(o -> o != p && p.canSee(o) && o.getLocation().distance(p.getLocation()) <= 100)
                .map(o -> o.getName() + " (" + (int) o.getLocation().distance(p.getLocation()) + "m)")
                .toList();
        msg(sender, found.isEmpty() ? "Ninguém em 100 blocos." : String.join(", ", found));
    }

    private void msg(CommandSender to, String text) {
        to.sendMessage(Text.mm("<gradient:#a855f7:#f472b6><b>Aurora</b></gradient> <#52525b>» ")
                .append(Component.text(text, TextColor.color(0xfae8ff))));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (!sender.hasPermission("aurora.cmd." + cmd.getName())) return List.of();
        if (args.length == 1 && cmd.getName().equals("gm")) return List.of("0", "1", "2", "3");
        if (args.length == 1 && cmd.getName().equals("speed")) return List.of("2", "5", "10");
        if (args.length == 1 && cmd.getName().endsWith("speed")) return List.of("1", "5", "10");
        return null; // nomes de jogadores
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (god.contains(e.getEntity().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent e) {
        if (god.contains(e.getEntity().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        god.remove(e.getPlayer().getUniqueId());
        e.getPlayer().setWalkSpeed(0.2f);
        e.getPlayer().setFlySpeed(0.1f);
    }
}
