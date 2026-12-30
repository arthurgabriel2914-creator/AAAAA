package dev.auroramoderacao.voice;

import de.maxhenkel.voicechat.api.BukkitVoicechatService;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.packets.StaticSoundPacket;
import dev.auroramoderacao.AuroraModeracao;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Integracao com o Simple Voice Chat: mute por jogador, mute global e broadcast por voz. */
public final class VoiceHook implements VoicechatPlugin {

    private final AuroraModeracao plugin;
    private final VoiceState state;
    private final Map<UUID, Long> lastNotice = new ConcurrentHashMap<>();
    private VoicechatServerApi serverApi;

    private VoiceHook(AuroraModeracao plugin, VoiceState state) {
        this.plugin = plugin;
        this.state = state;
    }

    /** Registra no Simple Voice Chat. Retorna false se o servico nao existir. */
    public static boolean register(AuroraModeracao plugin, VoiceState state) {
        BukkitVoicechatService service = plugin.getServer().getServicesManager().load(BukkitVoicechatService.class);
        if (service == null) return false;
        service.registerPlugin(new VoiceHook(plugin, state));
        return true;
    }

    @Override
    public String getPluginId() {
        return "auroramoderacao";
    }

    @Override
    public void initialize(VoicechatApi api) {
        // nada a fazer
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, this::onServerStarted);
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophonePacket);
    }

    private void onServerStarted(VoicechatServerStartedEvent event) {
        this.serverApi = event.getVoicechat();
    }

    private void onMicrophonePacket(MicrophonePacketEvent event) {
        if (event.getSenderConnection() == null) return;
        UUID sender = event.getSenderConnection().getPlayer().getUuid();
        Player player = Bukkit.getPlayer(sender);
        if (player == null) return;

        UUID broadcaster = state.broadcaster();

        // quem esta transmitindo: o audio vai para todos (sem distancia)
        if (broadcaster != null && broadcaster.equals(sender)) {
            if (serverApi != null) {
                event.cancel();
                StaticSoundPacket packet = event.getPacket().staticSoundPacketBuilder().channelId(sender).build();
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (p.getUniqueId().equals(sender)) continue;
                    VoicechatConnection conn = serverApi.getConnectionOf(p.getUniqueId());
                    if (conn != null) {
                        serverApi.sendStaticSoundPacketTo(conn, packet);
                    }
                }
            }
            return;
        }

        boolean mute = broadcaster != null || state.isMuteAll() || state.isMuted(sender);
        if (mute && player.hasPermission("aurora.voice.bypass")) mute = false;

        if (mute) {
            event.cancel();
            long now = System.currentTimeMillis();
            Long last = lastNotice.get(sender);
            if (last == null || now - last > 1500) {
                lastNotice.put(sender, now);
                String key = broadcaster != null ? "voice-broadcast-actionbar-others" : "voice-muted-actionbar";
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline()) player.sendActionBar(plugin.messages().get(key));
                });
            }
        }
    }
}
