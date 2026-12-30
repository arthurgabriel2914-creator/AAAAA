package dev.auroramoderacao.restore;

import org.bukkit.Material;

import java.util.Locale;

/** Motivos (categorias) de backup de inventario. */
public enum RestoreReason {
    DEATH("Morte", Material.SKELETON_SKULL, "death"),
    JOIN("Entrada", Material.LIME_DYE, "join"),
    QUIT("Saída", Material.RED_DYE, "quit"),
    WORLD_CHANGE("Troca de mundo", Material.COMPASS, "world-change"),
    GAMEMODE_CHANGE("Troca de modo de jogo", Material.COMPARATOR, "gamemode-change"),
    ENDER_CHEST("Baú do Fim", Material.ENDER_CHEST, "ender-chest"),
    MANUAL("Manual", Material.WRITABLE_BOOK, "manual"),
    AUTOMATIC("Automático", Material.CLOCK, "automatic"),
    PRE_RESTORE("Antes de restaurar", Material.PISTON, "pre-restore");

    public final String label;
    public final Material icon;
    public final String configKey;

    RestoreReason(String label, Material icon, String configKey) {
        this.label = label;
        this.icon = icon;
        this.configKey = configKey;
    }

    /** Aceita o nome do enum ou a chave do config (death, world-change...). */
    public static RestoreReason of(String s) {
        if (s == null) return null;
        String k = s.toUpperCase(Locale.ROOT).replace('-', '_');
        for (RestoreReason r : values()) {
            if (r.name().equals(k)) return r;
        }
        return null;
    }
}
