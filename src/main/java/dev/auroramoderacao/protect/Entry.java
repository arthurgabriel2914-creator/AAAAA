package dev.auroramoderacao.protect;

import java.util.UUID;

/** Um registro esperando para ser gravado no banco. */
public interface Entry {

    long time();

    String user();

    UUID uuid();

    String world();

    int x();

    int y();

    int z();

    record BlockLog(long time, String user, UUID uuid, String world, int x, int y, int z,
                    int action, String oldData, String newData) implements Entry {
    }

    /** action: 0 = retirou, 1 = guardou. */
    record ItemLog(long time, String user, UUID uuid, String world, int x, int y, int z,
                   int action, String material, int amount, byte[] item) implements Entry {
    }

    record KillLog(long time, String user, UUID uuid, String world, int x, int y, int z,
                   String victim, String detail) implements Entry {
    }

    record ChatLog(long time, String user, UUID uuid, String world, int x, int y, int z,
                   String message) implements Entry {
    }

    record CommandLog(long time, String user, UUID uuid, String world, int x, int y, int z,
                      String command) implements Entry {
    }

    /** action: 1 = entrou, 0 = saiu. */
    record SessionLog(long time, String user, UUID uuid, String world, int x, int y, int z,
                      int action, String ip) implements Entry {
    }
}
