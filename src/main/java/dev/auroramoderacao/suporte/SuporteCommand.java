package dev.auroramoderacao.suporte;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.gui.SuporteMenu;
import dev.auroramoderacao.gui.TicketMenu;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;

/** /suporte (jogador) e /suporteadmin (staff). */
public final class SuporteCommand implements TabExecutor {

    private static final List<String> ADMIN = List.of(
            "ver", "assumir", "liberar", "tp", "puxar", "perguntar", "fechar", "historico", "logs");

    private final AuroraModeracao plugin;

    public SuporteCommand(AuroraModeracao plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Apenas jogadores.");
            return true;
        }
        SuporteManager s = plugin.suporte();
        if (cmd.getName().equals("suporte")) {
            if (!p.hasPermission("aurora.suporte")) s.msg(p, "Sem permissão.");
            else if (args.length == 0) {
                Ticket t = s.openOf(p.getUniqueId());
                s.msg(p, t == null ? "Use /suporte <motivo> para chamar a staff."
                        : "Chamado #" + t.id + " aberto. /suporte responder <msg> ou /suporte cancelar");
            } else if (args[0].equalsIgnoreCase("cancelar") && args.length == 1) s.cancel(p);
            else if (args[0].equalsIgnoreCase("responder")) {
                if (args.length < 2) s.msg(p, "Use /suporte responder <mensagem>.");
                else s.reply(p, join(args, 1));
            } else s.create(p, join(args, 0));
            return true;
        }

        if (!p.hasPermission("aurora.suporte.admin")) {
            s.msg(p, "Sem permissão.");
            return true;
        }
        if (args.length == 0) {
            new SuporteMenu(plugin, false, 0).open(p);
            return true;
        }
        String sub = args[0].toLowerCase();
        if (sub.equals("logs")) {
            if (p.hasPermission("aurora.suporte.logs")) new SuporteMenu(plugin, true, 0).open(p);
            else s.msg(p, "Sem permissão.");
            return true;
        }
        Ticket t = null;
        if (args.length > 1) {
            try {
                t = s.get(Integer.parseInt(args[1].replace("#", "")));
            } catch (NumberFormatException ignored) {
                // id invalido: tratado abaixo
            }
        }
        if (t == null || !ADMIN.contains(sub)) {
            s.msg(p, "Use /suporteadmin [" + String.join("|", ADMIN) + "] <id>");
            return true;
        }
        String rest = args.length > 2 ? join(args, 2) : "";
        switch (sub) {
            case "ver" -> new TicketMenu(plugin, t).open(p);
            case "assumir" -> s.claim(p, t);
            case "liberar" -> s.release(p, t);
            case "tp" -> s.teleport(p, t, false);
            case "puxar" -> s.teleport(p, t, true);
            case "fechar" -> s.close(p, t, rest);
            case "perguntar" -> {
                if (rest.isEmpty()) s.msg(p, "Use /suporteadmin perguntar <id> <mensagem>.");
                else s.ask(p, t, rest);
            }
            case "historico" -> {
                if (p.hasPermission("aurora.suporte.logs")) s.showLog(p, t);
                else s.msg(p, "Sem permissão.");
            }
            default -> { }
        }
        return true;
    }

    private static String join(String[] args, int from) {
        return String.join(" ", Arrays.copyOfRange(args, from, args.length));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        boolean admin = cmd.getName().equals("suporteadmin");
        if (admin && !sender.hasPermission("aurora.suporte.admin")) return List.of();
        if (args.length == 1) {
            return (admin ? ADMIN : List.of("responder", "cancelar")).stream()
                    .filter(x -> x.startsWith(args[0].toLowerCase())).toList();
        }
        if (admin && args.length == 2) {
            return plugin.suporte().list(false).stream().map(t -> String.valueOf(t.id))
                    .filter(x -> x.startsWith(args[1])).toList();
        }
        return List.of();
    }
}
