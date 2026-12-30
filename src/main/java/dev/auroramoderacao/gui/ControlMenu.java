package dev.auroramoderacao.gui;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.util.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Painel de protecao e voicechat. */
public final class ControlMenu extends Menu {

    private static final int[] SLOW_STEPS = {0, 3, 5, 10, 30};

    public ControlMenu(AuroraModeracao plugin) {
        super(plugin, 5, "proteção e voz");
    }

    @Override
    protected void build(Player viewer) {
        var pr = plugin.protection();

        set(10, toggleItem(Material.IRON_DOOR, Material.OAK_DOOR, pr.isLockdown(), "Lockdown",
                        MUTED + "Bloqueia a entrada de novos", MUTED + "jogadores (staff entra)."),
                e -> {
                    pr.setLockdown(!pr.isLockdown());
                    plugin.messages().send(viewer, pr.isLockdown() ? "lockdown-on" : "lockdown-off");
                    render(viewer);
                });

        set(11, toggleItem(Material.SHIELD, Material.GRAY_DYE, pr.antiBotEnabled(), "Anti-bot",
                        MUTED + "Detecta ondas de logins e", MUTED + "barra contas novas.",
                        pr.isUnderAttack() ? BAD + "⚠ Ataque em andamento" : OK + "Sem ataque"),
                e -> {
                    pr.setAntiBot(!pr.antiBotEnabled());
                    pr.clearAttack();
                    render(viewer);
                });

        set(12, toggleItem(Material.WRITABLE_BOOK, Material.BOOK, pr.chatFilterEnabled(), "Filtro de chat",
                        MUTED + "Flood, repetição, CAPS, links", MUTED + "e palavras bloqueadas."),
                e -> {
                    pr.setChatFilter(!pr.chatFilterEnabled());
                    render(viewer);
                });

        set(13, toggleItem(Material.COMPASS, Material.GRAY_DYE, pr.antiVpnEnabled(), "Anti-VPN",
                        MUTED + "Bloqueia VPN/proxy (consulta", MUTED + "ip-api.com, falha liberando)."),
                e -> {
                    pr.setAntiVpn(!pr.antiVpnEnabled());
                    render(viewer);
                });

        set(14, toggleItem(Material.IRON_BARS, Material.LIGHT_GRAY_DYE, pr.isChatLocked(), "Chat bloqueado",
                        MUTED + "Só quem tem bypass fala."),
                e -> {
                    pr.setChatLocked(!pr.isChatLocked());
                    plugin.messages().send(viewer, pr.isChatLocked() ? "chat-lock-on" : "chat-lock-off");
                    render(viewer);
                });

        int slow = pr.slowSeconds();
        set(15, new ItemBuilder(Material.CLOCK)
                        .name(gradient("Modo lento", false) + " " + (slow > 0 ? OK + slow + "s" : BAD + "○ desligado"))
                        .lore(MUTED + "Intervalo entre mensagens.", "", ACCENT + "Clique " + MUTED + "para alternar")
                        .glow(slow > 0).build(),
                e -> {
                    int next = SLOW_STEPS[0];
                    for (int i = 0; i < SLOW_STEPS.length; i++) {
                        if (SLOW_STEPS[i] == slow) {
                            next = SLOW_STEPS[(i + 1) % SLOW_STEPS.length];
                            break;
                        }
                    }
                    pr.setSlowSeconds(next);
                    render(viewer);
                });

        set(16, new ItemBuilder(Material.HOPPER).name(gradient("Limpar chat", false))
                        .lore(MUTED + "Apaga o chat de todos.", "", ACCENT + "Clique " + MUTED + "para limpar").build(),
                e -> {
                    if (!need(viewer, "aurora.chat.clear")) return;
                    plugin.clearChat(viewer);
                });

        // voz
        var voice = plugin.voice();
        String vState = voice.available() ? "" : BAD + "Simple Voice Chat não detectado";
        set(20, toggleItem(Material.NOTE_BLOCK, Material.JUKEBOX, voice.isMuteAll(), "Voz: mutar todos",
                        MUTED + "Silencia o voicechat de todos", MUTED + "(staff com bypass fala).", vState),
                e -> {
                    if (!need(viewer, "aurora.voice.muteall")) return;
                    voice.setMuteAll(!voice.isMuteAll());
                    plugin.messages().send(viewer, voice.isMuteAll() ? "voice-muteall-on" : "voice-muteall-off");
                    render(viewer);
                });

        boolean broadcasting = viewer.getUniqueId().equals(voice.broadcaster());
        set(21, toggleItem(Material.BELL, Material.BELL, broadcasting, "Voz: broadcast",
                        MUTED + "Todos ouvem só você, sem", MUTED + "distância; os outros ficam mudos.", vState),
                e -> {
                    if (!need(viewer, "aurora.voice.broadcast")) return;
                    plugin.toggleVoiceBroadcast(viewer);
                    render(viewer);
                });

        set(36, backButton(), e -> new MainMenu(plugin).open(viewer));
        set(40, new ItemBuilder(Material.BARRIER).name(BAD + "Fechar").build(), e -> viewer.closeInventory());
    }
}
