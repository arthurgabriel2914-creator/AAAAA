package dev.auroramoderacao;

import dev.auroramoderacao.command.Commands;
import dev.auroramoderacao.command.ProtectCommand;
import dev.auroramoderacao.command.RestoreCommand;
import dev.auroramoderacao.restore.AuroraRestore;
import dev.auroramoderacao.protect.AuroraProtect;
import dev.auroramoderacao.data.DataStore;
import dev.auroramoderacao.gui.InvseeMenu;
import dev.auroramoderacao.gui.ReadOnlyHolder;
import dev.auroramoderacao.listener.FreezeListener;
import dev.auroramoderacao.listener.GuiListener;
import dev.auroramoderacao.listener.ProtectionListener;
import dev.auroramoderacao.listener.PunishListener;
import dev.auroramoderacao.listener.VanishListener;
import dev.auroramoderacao.manager.FreezeManager;
import dev.auroramoderacao.manager.PromptManager;
import dev.auroramoderacao.manager.PunishmentManager;
import dev.auroramoderacao.manager.ProtectionManager;
import dev.auroramoderacao.manager.VanishManager;
import dev.auroramoderacao.staff.Discord;
import dev.auroramoderacao.staff.Notes;
import dev.auroramoderacao.staff.StaffChat;
import dev.auroramoderacao.staff.StaffCommands;
import dev.auroramoderacao.staff.StaffMode;
import dev.auroramoderacao.util.Messages;
import dev.auroramoderacao.util.Text;
import dev.auroramoderacao.voice.VoiceHook;
import dev.auroramoderacao.voice.VoiceState;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;

/** AuroraModeração: moderacao, vanish, freeze, invsee, protecao e voicechat. */
public final class AuroraModeracao extends JavaPlugin {

    private static final List<String> COMMANDS = List.of(
            "aurora", "ban", "ipban", "unban", "kick", "mute", "unmute", "warn", "history", "banlist",
            "vanish", "freeze", "unfreeze", "invsee", "endersee", "broadcast", "vbroadcast",
            "vmute", "vunmute", "vmuteall", "vunmuteall", "lockdown", "chat");

    private dev.auroramoderacao.suporte.SuporteManager suporte;
    private Discord discord;
    private Notes notes;
    private StaffChat staffChat;
    private StaffMode staffMode;
    private DataStore data;
    private Messages messages;
    private PunishmentManager punishments;
    private VanishManager vanish;
    private FreezeManager freeze;
    private ProtectionManager protection;
    private PromptManager prompts;
    private VoiceState voice;
    private AuroraProtect auroraProtect;
    private AuroraRestore auroraRestore;
    private dev.auroramoderacao.origin.Origins origins;

    /** Na primeira vez, traz config, punicoes e bancos da pasta antiga (AuroraModeracao). */
    private void migrarPasta() {
        java.io.File nova = getDataFolder();
        java.io.File antiga = new java.io.File(nova.getParentFile(), "AuroraBoreal");
        if (!antiga.isDirectory()) return;
        String[] jaExiste = nova.list();
        if (jaExiste != null && jaExiste.length > 0) return;
        if (jaExiste != null && !nova.delete()) return;
        if (!antiga.renameTo(nova)) {
            throw new IllegalStateException("Renomeie plugins/AuroraBoreal para plugins/AuroraModeracao e reinicie.");
        }
        getLogger().info("Dados do AuroraModeracao migrados para " + nova.getName());
    }

    @Override
    public void onEnable() {
        migrarPasta();
        saveDefaultConfig();
        data = new DataStore(this);
        data.load();
        messages = new Messages(this);
        punishments = new PunishmentManager(this);
        vanish = new VanishManager(this);
        freeze = new FreezeManager(this);
        protection = new ProtectionManager(this);
        prompts = new PromptManager(this);
        voice = new VoiceState(this);
        discord = new Discord(this);
        notes = new Notes(this);
        staffChat = new StaffChat(this);
        staffMode = new StaffMode(this);

        var pm = getServer().getPluginManager();
        pm.registerEvents(new GuiListener(this), this);
        pm.registerEvents(new PunishListener(this), this);
        pm.registerEvents(new VanishListener(this), this);
        pm.registerEvents(new FreezeListener(this), this);
        pm.registerEvents(new ProtectionListener(this), this);

        // depois do GuiListener: prompts de menu tem prioridade sobre o staff chat
        pm.registerEvents(staffChat, this);
        pm.registerEvents(staffMode, this);
        StaffCommands staffCommands = new StaffCommands(this);
        for (String name : List.of("staffchat", "staff", "note", "alts")) {
            PluginCommand cmd = getCommand(name);
            if (cmd == null) continue;
            cmd.setExecutor(staffCommands);
            cmd.setTabCompleter(staffCommands);
        }

        Commands commands = new Commands(this);
        for (String name : COMMANDS) {
            PluginCommand cmd = getCommand(name);
            if (cmd == null) {
                getLogger().warning("Comando ausente no plugin.yml: " + name);
                continue;
            }
            cmd.setExecutor(commands);
            cmd.setTabCompleter(commands);
        }

        auroraProtect = new AuroraProtect(this);
        auroraProtect.start();
        PluginCommand protectCmd = getCommand("auroraprotect");
        if (protectCmd != null) {
            ProtectCommand protectExecutor = new ProtectCommand(this);
            protectCmd.setExecutor(protectExecutor);
            protectCmd.setTabCompleter(protectExecutor);
        }

        auroraRestore = new AuroraRestore(this);
        auroraRestore.start();
        PluginCommand restoreCmd = getCommand("aurorarestore");
        if (restoreCmd != null) {
            RestoreCommand restoreExecutor = new RestoreCommand(this);
            restoreCmd.setExecutor(restoreExecutor);
            restoreCmd.setTabCompleter(restoreExecutor);
        }

        origins = new dev.auroramoderacao.origin.Origins(this);
        origins.start();
        pm.registerEvents(new dev.auroramoderacao.origin.OriginListener(this), this);
        PluginCommand originCmd = getCommand("origem");
        if (originCmd != null) originCmd.setExecutor(new dev.auroramoderacao.command.OriginCommand(this));

        suporte = new dev.auroramoderacao.suporte.SuporteManager(this);
        pm.registerEvents(suporte, this);
        var suporteCommand = new dev.auroramoderacao.suporte.SuporteCommand(this);
        for (String name : List.of("suporte", "suporteadmin")) {
            PluginCommand cmd = getCommand(name);
            if (cmd == null) continue;
            cmd.setExecutor(suporteCommand);
            cmd.setTabCompleter(suporteCommand);
        }

        var modCommands = new dev.auroramoderacao.staff.ModCommands(this);
        pm.registerEvents(modCommands, this);
        for (String name : dev.auroramoderacao.staff.ModCommands.NAMES) {
            PluginCommand cmd = getCommand(name);
            if (cmd == null) continue;
            cmd.setExecutor(modCommands);
            cmd.setTabCompleter(modCommands);
        }

        vanish.start();
        freeze.start();
        setupVoice();

        getServer().getScheduler().runTaskTimer(this, data::saveAsyncIfDirty, 600L, 600L);
        getServer().getScheduler().runTaskTimer(this, protection::cleanup, 6000L, 6000L);
        getServer().getScheduler().runTaskTimer(this, this::voiceTick, 20L, 20L);

        for (Player p : Bukkit.getOnlinePlayers()) protection.onJoin(p);

        for (String line : List.of(
                "",
                "  <gradient:#9333ea:#f472b6><b>ᴀᴜʀᴏʀᴀ ʙᴏʀᴇᴀʟ</b></gradient> <#52525b>v" + getPluginMeta().getVersion(),
                "  <#71717a>ᴄʀɪᴀᴅᴏ ᴘᴏʀ <gradient:#a855f7:#f472b6><b>oiVoid</b></gradient>",
                "  <#71717a>ᴠᴏᴢ: " + (voice.available() ? "<#86efac>ɪɴᴛᴇɢʀᴀᴅᴀ" : "<#fca5a5>ɴᴀᴏ ᴅᴇᴛᴇᴄᴛᴀᴅᴀ"),
                "")) {
            Bukkit.getConsoleSender().sendMessage(Text.mm(line));
        }
        getLogger().info("AuroraModeração " + getPluginMeta().getVersion() + " ativo"
                + (voice.available() ? " (voicechat integrado)" : " (voicechat nao detectado)"));
    }

    @Override
    public void onDisable() {
        if (staffMode != null) staffMode.shutdown();
        if (auroraProtect != null) auroraProtect.shutdown();
        if (auroraRestore != null) auroraRestore.shutdown();
        if (origins != null) origins.shutdown();
        if (vanish != null) vanish.shutdown();
        if (freeze != null) freeze.shutdown();
        if (data != null) data.saveNow();
        if (discord != null) discord.shutdown();
    }

    private void setupVoice() {
        if (getServer().getPluginManager().getPlugin("voicechat") == null) return;
        try {
            voice.setAvailable(VoiceHook.register(this, voice));
        } catch (Throwable t) {
            getLogger().log(Level.WARNING, "Nao foi possivel integrar com o Simple Voice Chat", t);
        }
    }

    private void voiceTick() {
        UUID id = voice.broadcaster();
        if (id == null) return;
        Player p = Bukkit.getPlayer(id);
        if (p == null) {
            voice.setBroadcaster(null);
            return;
        }
        p.sendActionBar(messages.get("voice-broadcasting-actionbar"));
    }

    public void reloadAll() {
        reloadConfig();
        messages.reload();
        if (auroraProtect != null) auroraProtect.refresh();
        if (auroraRestore != null) auroraRestore.refresh();
    }

    // ---------------------------------------------------------------- acessores

    public dev.auroramoderacao.origin.Origins origins() {
        return origins;
    }

    public AuroraRestore auroraRestore() {
        return auroraRestore;
    }

    public AuroraProtect auroraProtect() {
        return auroraProtect;
    }

    public dev.auroramoderacao.suporte.SuporteManager suporte() {
        return suporte;
    }

    public Discord discord() {
        return discord;
    }

    public Notes notes() {
        return notes;
    }

    public StaffChat staffChat() {
        return staffChat;
    }

    public StaffMode staffMode() {
        return staffMode;
    }

    public DataStore data() {
        return data;
    }

    public Messages messages() {
        return messages;
    }

    public PunishmentManager punishments() {
        return punishments;
    }

    public VanishManager vanish() {
        return vanish;
    }

    public FreezeManager freeze() {
        return freeze;
    }

    public ProtectionManager protection() {
        return protection;
    }

    public PromptManager prompts() {
        return prompts;
    }

    public VoiceState voice() {
        return voice;
    }

    // ------------------------------------------------------------ acoes compartilhadas

    /** Liga/desliga o vanish de um jogador e avisa. */
    public void toggleVanish(Player p) {
        if (vanish.isVanished(p.getUniqueId())) {
            vanish.disable(p);
            messages.send(p, "vanish-off");
        } else {
            vanish.enable(p, false);
            messages.send(p, "vanish-on");
        }
    }

    public void toggleFreeze(CommandSender staff, UUID targetId) {
        Player t = Bukkit.getPlayer(targetId);
        String name = t != null ? t.getName() : Bukkit.getOfflinePlayer(targetId).getName();
        if (name == null) name = "?";
        String staffName = PunishmentManager.staffName(staff);

        if (freeze.isFrozen(targetId)) {
            freeze.unfreeze(targetId);
            protection.alertStaff("notify-unfreeze", "staff", staffName, "player", name);
            return;
        }
        if (t == null) {
            messages.send(staff, "player-offline", "player", name);
            return;
        }
        if (t.hasPermission("aurora.freeze.bypass")) {
            messages.send(staff, "target-exempt", "player", name);
            return;
        }
        if (!dev.auroramoderacao.staff.Cargos.podeAgir(this, staff, targetId, t)) {
            messages.send(staff, "target-exempt", "player", name);
            return;
        }
        freeze.freeze(t, staffName);
        protection.alertStaff("notify-freeze", "staff", staffName, "player", name);
    }

    public void openInvsee(Player viewer, Player target) {
        if (target.hasPermission("aurora.invsee.exempt") && !viewer.hasPermission("aurora.admin")) {
            messages.send(viewer, "target-exempt", "player", target.getName());
            return;
        }
        new InvseeMenu(this, target, viewer.hasPermission("aurora.invsee.edit")).open(viewer);
    }

    public void openEnderChest(Player viewer, Player target) {
        if (target.hasPermission("aurora.invsee.exempt") && !viewer.hasPermission("aurora.admin")) {
            messages.send(viewer, "target-exempt", "player", target.getName());
            return;
        }
        if (viewer.hasPermission("aurora.enderchest.edit")) {
            viewer.openInventory(target.getEnderChest());
            return;
        }
        Inventory real = target.getEnderChest();
        ReadOnlyHolder holder = new ReadOnlyHolder(real.getSize(),
                Text.mm(dev.auroramoderacao.gui.Menu.gradient(Text.small("baú do fim · " + target.getName()), true)));
        holder.getInventory().setContents(real.getContents());
        viewer.openInventory(holder.getInventory());
    }

    /** mode: chat, title, actionbar ou all. */
    public void broadcast(CommandSender sender, String mode, String text) {
        boolean mini = getConfig().getBoolean("broadcast.allow-minimessage", true);
        Component body = mini ? Text.mm(text) : Component.text(text);
        Component line = messages.getWith("broadcast-format",
                Placeholder.component("message", body), "sender", PunishmentManager.staffName(sender));
        boolean chat = mode.equals("chat") || mode.equals("all");
        boolean title = mode.equals("title") || mode.equals("all");
        boolean bar = mode.equals("actionbar");

        Title t = Title.title(messages.get("broadcast-title"), body,
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofMillis(600)));
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (chat) p.sendMessage(line);
            if (title) p.showTitle(t);
            if (bar) p.sendActionBar(body);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.2f);
        }
        Bukkit.getConsoleSender().sendMessage(line);
    }

    public void clearChat(CommandSender staff) {
        Component blank = Component.text(" ");
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.hasPermission("aurora.protection.bypass")) continue;
            for (int i = 0; i < 100; i++) p.sendMessage(blank);
        }
        Bukkit.broadcast(messages.get("chat-cleared", "staff", PunishmentManager.staffName(staff)));
    }

    public void toggleVoiceBroadcast(Player p) {
        if (!voice.available()) {
            messages.send(p, "voice-unavailable");
            return;
        }
        if (p.getUniqueId().equals(voice.broadcaster())) {
            voice.setBroadcaster(null);
            messages.send(p, "voice-broadcast-ended");
        } else {
            voice.setBroadcaster(p.getUniqueId());
            messages.send(p, "voice-broadcast-started");
        }
    }
}
