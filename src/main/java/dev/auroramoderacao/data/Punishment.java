package dev.auroramoderacao.data;

import org.bukkit.configuration.ConfigurationSection;

import java.util.UUID;

/** Uma punicao registrada (ban, ipban, mute, warn, kick). */
public final class Punishment {

    public enum Type {
        BAN, IPBAN, MUTE, WARN, KICK;

        public boolean isBan() {
            return this == BAN || this == IPBAN;
        }
    }

    public final int id;
    public final Type type;
    public final UUID target;      // pode ser null em IPBAN direto por IP
    public final String targetName;
    public final String ip;        // usado em IPBAN
    public final String reason;
    public final String staff;
    public final long created;
    public final long expires;     // 0 = permanente
    public volatile boolean active;
    public String removedBy;
    public long removedAt;

    public Punishment(int id, Type type, UUID target, String targetName, String ip, String reason,
                      String staff, long created, long expires, boolean active) {
        this.id = id;
        this.type = type;
        this.target = target;
        this.targetName = targetName;
        this.ip = ip;
        this.reason = reason;
        this.staff = staff;
        this.created = created;
        this.expires = expires;
        this.active = active;
    }

    public boolean isExpired() {
        return expires > 0 && System.currentTimeMillis() >= expires;
    }

    /** Ativa e ainda nao expirada. */
    public boolean isInForce() {
        return active && !isExpired();
    }

    public long remainingMs() {
        return expires <= 0 ? 0 : Math.max(0, expires - System.currentTimeMillis());
    }

    public void save(ConfigurationSection s) {
        s.set("type", type.name());
        s.set("target", target == null ? null : target.toString());
        s.set("name", targetName);
        s.set("ip", ip);
        s.set("reason", reason);
        s.set("staff", staff);
        s.set("created", created);
        s.set("expires", expires);
        s.set("active", active);
        s.set("removedBy", removedBy);
        s.set("removedAt", removedAt);
    }

    public static Punishment load(int id, ConfigurationSection s) {
        try {
            String t = s.getString("target");
            Punishment p = new Punishment(
                    id,
                    Type.valueOf(s.getString("type", "WARN")),
                    t == null ? null : UUID.fromString(t),
                    s.getString("name", "?"),
                    s.getString("ip"),
                    s.getString("reason", "-"),
                    s.getString("staff", "Console"),
                    s.getLong("created"),
                    s.getLong("expires"),
                    s.getBoolean("active", true));
            p.removedBy = s.getString("removedBy");
            p.removedAt = s.getLong("removedAt");
            return p;
        } catch (Exception e) {
            return null;
        }
    }
}
