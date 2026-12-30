package dev.auroramoderacao.staff;

import dev.auroramoderacao.AuroraModeracao;
import dev.auroramoderacao.util.Text;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;

/** Notas internas da staff sobre jogadores (notes.yml). */
public final class Notes {

    private final AuroraModeracao plugin;
    private final File file;
    private final YamlConfiguration yaml;

    public Notes(AuroraModeracao plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "notes.yml");
        this.yaml = YamlConfiguration.loadConfiguration(file);
    }

    public List<String> list(UUID id) {
        return new ArrayList<>(yaml.getStringList(id.toString()));
    }

    public void add(UUID id, String staff, String text) {
        List<String> l = list(id);
        l.add(Text.formatDate(System.currentTimeMillis()) + " · " + staff + ": " + text);
        set(id, l);
    }

    /** number comeca em 1. */
    public boolean remove(UUID id, int number) {
        List<String> l = list(id);
        if (number < 1 || number > l.size()) return false;
        l.remove(number - 1);
        set(id, l);
        return true;
    }

    private void set(UUID id, List<String> l) {
        yaml.set(id.toString(), l.isEmpty() ? null : l);
        try {
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Falha ao salvar notes.yml", e);
        }
    }
}
