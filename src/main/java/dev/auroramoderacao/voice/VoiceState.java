package dev.auroramoderacao.voice;

import dev.auroramoderacao.AuroraModeracao;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Estado do voicechat (sem dependencia de classes do voicechat). */
public final class VoiceState {

    private final AuroraModeracao plugin;
    private volatile boolean muteAll;
    private volatile UUID broadcaster;
    private volatile boolean available;
    private final Map<UUID, long[]> muteCache = new ConcurrentHashMap<>(); // {flag, timestamp}

    public VoiceState(AuroraModeracao plugin) {
        this.plugin = plugin;
    }

    public boolean available() {
        return available;
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }

    public boolean isMuteAll() {
        return muteAll;
    }

    public void setMuteAll(boolean muteAll) {
        this.muteAll = muteAll;
    }

    public UUID broadcaster() {
        return broadcaster;
    }

    public void setBroadcaster(UUID broadcaster) {
        this.broadcaster = broadcaster;
    }

    /** Mutado manualmente no voice, ou mutado no chat (se a opcao estiver ligada). */
    public boolean isMuted(UUID uuid) {
        if (plugin.data().voiceMuted.contains(uuid)) return true;
        if (!plugin.getConfig().getBoolean("voice.follow-chat-mute", true)) return false;
        long now = System.currentTimeMillis();
        long[] c = muteCache.get(uuid);
        if (c != null && now - c[1] < 2000) return c[0] == 1;
        boolean muted = plugin.punishments().isMuted(uuid);
        muteCache.put(uuid, new long[]{muted ? 1 : 0, now});
        return muted;
    }

    public void setMuted(UUID uuid, boolean muted) {
        if (muted) {
            plugin.data().voiceMuted.add(uuid);
        } else {
            plugin.data().voiceMuted.remove(uuid);
        }
        plugin.data().markDirty();
    }

    public void forget(UUID uuid) {
        muteCache.remove(uuid);
    }
}
