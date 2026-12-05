package pl.gencash;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

public final class GenCash extends JavaPlugin {
    Data data;
    Ranks ranks;
    Economy eco;
    Islands islands;
    Generators gens;
    Moderation mod;
    Extras extras;
    Mapa mapa;
    Farming farming;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        data = new Data(this);
        ranks = new Ranks(this);
        eco = new Economy(this);
        islands = new Islands(this);
        gens = new Generators(this);
        mod = new Moderation(this);
        extras = new Extras(this);
        mapa = new Mapa(this);
        farming = new Farming(this);

        for (Listener l : new Listener[]{new Menu.Events(), ranks, islands, gens, mod, extras, mapa, farming})
            getServer().getPluginManager().registerEvents(l, this);

        bind(ranks, "rangi", "rangiadm");
        bind(eco, "portfel", "portfeladm", "kasa", "przelej", "topka", "ekoadm");
        bind(farming, "farmy", "motyki", "poziom", "motykaadm");
        bind(new DropAdmin(this), "dropadm");
        bind(islands, "is");
        bind(gens, "generatory", "genadm", "sprzedaj", "autosprzedaz");
        bind(mod, "ban", "tempban", "unban", "kick", "mute", "unmute", "warn", "historia");
        bind(extras, "podloz", "spawn", "setspawn", "latanie", "wb", "ec", "ulecz", "nakarm", "czapka",
                "kit", "dzienna", "pomoc", "gencash");

        Bukkit.getScheduler().runTaskTimer(this, gens::tick, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, extras::tick, 40L, 40L);
        Bukkit.getScheduler().runTaskTimer(this, data::saveAll, 1200L, 1200L);
        Bukkit.getOnlinePlayers().forEach(ranks::apply);
    }

    @Override
    public void onDisable() {
        Bukkit.getOnlinePlayers().forEach(p -> { p.closeInventory(); ranks.remove(p); });
        if (data != null) data.saveAll();
    }

    private void bind(TabExecutor ex, String... names) {
        for (String n : names) {
            PluginCommand c = getCommand(n);
            if (c == null) { getLogger().severe("Brak komendy w plugin.yml: " + n); continue; }
            c.setExecutor(ex);
            c.setTabCompleter(ex);
        }
    }
}
