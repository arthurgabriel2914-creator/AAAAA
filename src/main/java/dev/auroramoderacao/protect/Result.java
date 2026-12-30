package dev.auroramoderacao.protect;

/**
 * Linha de resultado de uma busca.
 * BLOCK: a = dado antigo, b = dado novo | CONTAINER: a = material, amount, item
 * KILL: a = vitima, b = detalhe | CHAT: a = mensagem | COMMAND: a = comando | SESSION: a = ip
 */
public record Result(Category cat, long id, long time, String user, String world, int x, int y, int z,
                     int action, String a, String b, int amount, byte[] item, boolean rolled) {
}
