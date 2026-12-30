package dev.auroramoderacao.restore;

import java.util.UUID;

/** Um backup salvo (sem os itens; eles sao carregados so ao abrir). */
public record BackupInfo(long id, UUID uuid, String name, String reason, long time, String world,
                         int x, int y, int z, String cause, int itemCount) {

    public RestoreReason reasonEnum() {
        return RestoreReason.of(reason);
    }

    public boolean isEnderChest() {
        return RestoreReason.ENDER_CHEST.name().equals(reason);
    }

    public String readableLocation() {
        return (world == null ? "?" : world) + " " + x + " " + y + " " + z;
    }
}
