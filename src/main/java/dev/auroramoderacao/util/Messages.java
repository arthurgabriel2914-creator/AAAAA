package dev.auroramoderacao.util;

import dev.auroramoderacao.AuroraModeracao;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Carrega messages.yml (MiniMessage) e envia mensagens com placeholders seguros. */
public final class Messages {

    private final AuroraModeracao plugin;
    private YamlConfiguration yaml = new YamlConfiguration();

    public Messages(AuroraModeracao plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        yaml = YamlConfiguration.loadConfiguration(file);
        try (Reader reader = new InputStreamReader(plugin.getResource("messages.yml"), StandardCharsets.UTF_8)) {
            yaml.setDefaults(YamlConfiguration.loadConfiguration(reader));
        } catch (Exception ignored) {
            // sem defaults: usa apenas o arquivo do usuario
        }
    }

    public String raw(String key) {
        String s = yaml.getString(key);
        return s == null ? "<red>[msg faltando: " + key + "]" : s;
    }

    public List<String> rawList(String key) {
        List<String> l = yaml.getStringList(key);
        return l == null ? new ArrayList<>() : l;
    }

    /** pairs: nome1, valor1, nome2, valor2... Valores sao tratados como texto (sem tags). */
    private TagResolver resolver(Object... pairs) {
        TagResolver.Builder b = TagResolver.builder();
        b.resolver(Placeholder.parsed("prefix", yaml.getString("prefix", "")));
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            b.resolver(Placeholder.unparsed(String.valueOf(pairs[i]), String.valueOf(pairs[i + 1])));
        }
        return b.build();
    }

    private String styled(String s) {
        return plugin.getConfig().getBoolean("style.small-caps", true) ? Text.smallMm(s) : s;
    }

    public Component get(String key, Object... pairs) {
        return Text.mm(styled(raw(key)), resolver(pairs));
    }

    /** Texto sem cores, sem small caps e sem prefixo (para o Discord). */
    public String plain(String key, Object... pairs) {
        String s = raw(key).replace("<prefix>", "");
        return Text.toPlain(Text.mm(s, resolver(pairs))).trim();
    }

    /** Como get(), mas com um resolver extra (ex.: Placeholder.component). */
    public Component getWith(String key, TagResolver extra, Object... pairs) {
        return Text.mm(styled(raw(key)), TagResolver.resolver(resolver(pairs), extra));
    }

    public List<Component> getList(String key, Object... pairs) {
        List<Component> out = new ArrayList<>();
        TagResolver r = resolver(pairs);
        for (String line : rawList(key)) {
            out.add(Text.mm(styled(line), r));
        }
        return out;
    }

    public void send(CommandSender to, String key, Object... pairs) {
        to.sendMessage(get(key, pairs));
    }

    public Component prefix() {
        return Text.mm(yaml.getString("prefix", ""));
    }
}
