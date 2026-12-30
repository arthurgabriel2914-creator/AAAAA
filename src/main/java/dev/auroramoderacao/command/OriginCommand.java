package dev.auroramoderacao.command;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.gui.OriginMenu;
import dev.auroramoderacao.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** /origem [jogador] [material] */
public final class OriginCommand implements CommandExecutor {

    private final AuroraModeracao plugin;

    public OriginCommand(AuroraModeracao plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player staff)) {
            sender.sendMessage("Use o comando dentro do jogo.");
            return true;
        }
        OfflinePlayer target = staff;
        if (args.length > 0) {
            target = Bukkit.getPlayerExact(args[0]);
            if (target == null) target = Bukkit.getOfflinePlayerIfCached(args[0]);
            if (target == null) {
                error(staff, "Jogador não encontrado.");
                return true;
            }
        }
        if (args.length > 1) {
            Material m = Material.matchMaterial(args[1]);
            if (m == null) error(staff, "Material inválido.");
            else openLog(staff, target, m.name());
            return true;
        }
        Player online = target.getPlayer();
        ItemStack hand = online == null ? null : online.getInventory().getItemInMainHand();
        if (hand != null && !hand.getType().isAir()) {
            new OriginMenu(plugin, target, hand, java.util.List.of()).open(staff);
        } else {
            openLog(staff, target, null);
        }
        return true;
    }

    private void openLog(Player staff, OfflinePlayer target, String material) {
        OfflinePlayer t = target;
        plugin.origins().search(t.getUniqueId(), material,
                rows -> new OriginMenu(plugin, t, null, rows).open(staff));
    }

    private void error(Player p, String msg) {
        p.sendMessage(Text.mm("<gradient:#a855f7:#f472b6><b>AuroraModeração</b></gradient> <#fca5a5>" + msg));
    }
}
