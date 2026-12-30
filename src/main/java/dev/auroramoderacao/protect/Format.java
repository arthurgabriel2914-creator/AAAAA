package dev.auroramoderacao.protect;

import dev.auroramoderacao.util.Text;
import org.bukkit.Material;

/** Textos e icones dos resultados. */
public final class Format {

    private Format() {
    }

    /** "minecraft:oak_log[axis=y]" -> "oak log". */
    public static String pretty(String data) {
        if (data == null) return "?";
        int br = data.indexOf('[');
        String key = br < 0 ? data : data.substring(0, br);
        if (key.startsWith("minecraft:")) key = key.substring(10);
        return key.replace('_', ' ');
    }

    public static Material material(String data) {
        if (data == null) return Material.PAPER;
        int br = data.indexOf('[');
        Material m = Material.matchMaterial(br < 0 ? data : data.substring(0, br));
        return m == null || m.isAir() || !m.isItem() ? Material.PAPER : m;
    }

    /** Frase da acao, sem o nome do usuario. */
    public static String what(Result r) {
        return switch (r.cat()) {
            case BLOCK -> Actions.verb(r.action()) + " " + pretty(Actions.PLACEMENTS.contains(r.action()) ? r.b() : r.a());
            case CONTAINER -> (r.action() == 1 ? "guardou " : "retirou ") + r.amount() + "x " + pretty(r.a());
            case KILL -> "matou " + (r.a() == null ? "?" : r.a());
            case CHAT -> "disse: " + (r.a() == null ? "" : r.a());
            case COMMAND -> "executou /" + (r.a() == null ? "" : r.a());
            case SESSION -> r.action() == 1 ? "entrou" : "saiu";
        };
    }

    public static Material icon(Result r) {
        return switch (r.cat()) {
            case BLOCK -> material(Actions.PLACEMENTS.contains(r.action()) ? r.b() : r.a());
            case CONTAINER -> {
                Material m = Material.matchMaterial(r.a() == null ? "" : r.a());
                yield m == null ? Material.CHEST : m;
            }
            case KILL -> Material.IRON_SWORD;
            case CHAT -> Material.PAPER;
            case COMMAND -> Material.COMMAND_BLOCK;
            case SESSION -> r.action() == 1 ? Material.LIME_DYE : Material.RED_DYE;
        };
    }

    public static String ago(long time) {
        return Text.formatDuration(Math.max(1000L, System.currentTimeMillis() - time));
    }
}
