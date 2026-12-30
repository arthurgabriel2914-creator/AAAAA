package dev.auroramoderacao.suporte;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Um chamado de suporte e o seu historico. */
public final class Ticket {
    public final int id;
    public final UUID player;
    public final String name;
    public final String reason;
    public final long created;
    public UUID staff;
    public String staffName;
    public boolean closed;
    public final List<String> log = new ArrayList<>();

    Ticket(int id, UUID player, String name, String reason, long created) {
        this.id = id;
        this.player = player;
        this.name = name;
        this.reason = reason;
        this.created = created;
    }
}
