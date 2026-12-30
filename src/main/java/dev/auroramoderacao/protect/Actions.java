package dev.auroramoderacao.protect;

import java.util.Set;

/** Codigos de acao gravados na coluna "action" dos blocos. */
public final class Actions {

    public static final int BREAK = 0;
    public static final int PLACE = 1;
    public static final int EXPLODE = 2;
    public static final int BURN = 3;
    public static final int BUCKET_EMPTY = 4;
    public static final int BUCKET_FILL = 5;

    /** Acoes em que o bloco some (ou perde liquido). */
    public static final Set<Integer> REMOVALS = Set.of(BREAK, EXPLODE, BURN, BUCKET_FILL);
    /** Acoes em que algo e colocado. */
    public static final Set<Integer> PLACEMENTS = Set.of(PLACE, BUCKET_EMPTY);

    private Actions() {
    }

    public static String verb(int action) {
        return switch (action) {
            case BREAK -> "quebrou";
            case PLACE -> "colocou";
            case EXPLODE -> "explodiu";
            case BURN -> "queimou";
            case BUCKET_EMPTY -> "despejou";
            case BUCKET_FILL -> "coletou";
            default -> "alterou";
        };
    }
}
