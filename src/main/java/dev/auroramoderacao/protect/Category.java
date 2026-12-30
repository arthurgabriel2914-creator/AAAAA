package dev.auroramoderacao.protect;

/** Tipos de registro do AuroraProtect (cada um tem sua tabela). */
public enum Category {
    BLOCK("blocos", "vp_block"),
    CONTAINER("containers", "vp_item"),
    KILL("mortes", "vp_kill"),
    CHAT("chat", "vp_chat"),
    COMMAND("comandos", "vp_command"),
    SESSION("sessões", "vp_session");

    public final String label;
    public final String table;

    Category(String label, String table) {
        this.label = label;
        this.table = table;
    }
}
