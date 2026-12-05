package pl.gencash;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

final class Data {
    private final GenCash plugin;
    final YamlConfiguration players, gens, islands, bans;

    Data(GenCash plugin) {
        this.plugin = plugin;
        players = load("gracze.yml");
        gens = load("generatory.yml");
        islands = load("wyspy.yml");
        bans = load("kary.yml");
    }

    private YamlConfiguration load(String name) {
        File f = new File(plugin.getDataFolder(), name);
        YamlConfiguration y = new YamlConfiguration();
        if (!f.exists()) return y;
        try {
            y.load(f);
        } catch (Exception e) {
            // nie startujemy z pustymi danymi, żeby ich nie nadpisać
            throw new IllegalStateException("Uszkodzony plik " + name, e);
        }
        return y;
    }

    void saveAll() {
        save(players, "gracze.yml");
        save(gens, "generatory.yml");
        save(islands, "wyspy.yml");
        save(bans, "kary.yml");
    }

    private void save(YamlConfiguration y, String name) {
        try {
            File tmp = new File(plugin.getDataFolder(), name + ".tmp");
            y.save(tmp);
            Files.move(tmp.toPath(), new File(plugin.getDataFolder(), name).toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            plugin.getLogger().severe("Nie zapisano " + name + ": " + e.getMessage());
        }
    }

    ConfigurationSection player(UUID id) {
        ConfigurationSection s = players.getConfigurationSection(id.toString());
        if (s == null) {
            s = players.createSection(id.toString());
            s.set("kasa", plugin.getConfig().getDouble("startowa-kasa"));
            s.set("portfel", 0.0);
        }
        return s;
    }

    UUID find(String name) {
        for (String key : players.getKeys(false))
            if (name.equalsIgnoreCase(players.getString(key + ".nick"))) return UUID.fromString(key);
        return null;
    }

    String name(UUID id) { return players.getString(id + ".nick", "?"); }
}
