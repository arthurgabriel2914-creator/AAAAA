package dev.auroramoderacao.staff;

import dev.auroramoderacao.AuroraModeracao;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.UUID;

/** Hierarquia da staff: ninguem age contra cargo igual ou maior. Console e OP passam. */
public final class Cargos {

    private static final String[] NOMES = {"ajudante", "moderador", "smod", "admin"};

    private Cargos() {
    }

    /** 0 = jogador comum; 1 a 4 = ajudante ate admin. */
    public static int peso(Player p) {
        for (int i = NOMES.length; i > 0; i--) {
            // isPermissionSet: evita que OP ou "*" contem como cargo sem querer
            String perm = "aurora.peso." + NOMES[i - 1];
            if (p.isPermissionSet(perm) && p.hasPermission(perm)) return i;
        }
        return 0;
    }

    public static boolean podeAgir(AuroraModeracao plugin, CommandSender staff, UUID alvo, Player online) {
        if (!(staff instanceof Player sp) || sp.isOp()) return true;
        int alvoPeso = online != null ? peso(online) : plugin.data().pesos.getOrDefault(alvo, 0);
        return alvoPeso == 0 || peso(sp) > alvoPeso;
    }
}
