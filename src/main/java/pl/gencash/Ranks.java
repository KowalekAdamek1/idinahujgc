package pl.gencash;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.permissions.PermissionAttachment;

import java.util.*;

final class Ranks implements TabExecutor, Listener {
    private final GenCash plugin;
    private final Map<UUID, PermissionAttachment> attached = new HashMap<>();

    Ranks(GenCash plugin) { this.plugin = plugin; }

    private ConfigurationSection all() { return plugin.getConfig().getConfigurationSection("rangi"); }

    String of(UUID id) {
        ConfigurationSection d = plugin.data.player(id);
        String r = d.getString("ranga", "gracz");
        long until = d.getLong("ranga-do", 0);
        if (!all().contains(r) || (until > 0 && until < System.currentTimeMillis())) {
            d.set("ranga", "gracz");
            d.set("ranga-do", 0);
            return "gracz";
        }
        return r;
    }

    ConfigurationSection info(UUID id) { return all().getConfigurationSection(of(id)); }
    String display(UUID id) { return info(id).getString("nazwa", of(id)); }

    private void collect(String rank, Set<String> out, Set<String> seen) {
        ConfigurationSection r = all().getConfigurationSection(rank);
        if (r == null || !seen.add(rank)) return;
        out.addAll(r.getStringList("uprawnienia"));
        String parent = r.getString("dziedziczy");
        if (parent != null) collect(parent, out, seen);
    }

    void remove(Player p) {
        PermissionAttachment a = attached.remove(p.getUniqueId());
        if (a != null) p.removeAttachment(a);
    }

    void apply(Player p) {
        remove(p);
        plugin.data.player(p.getUniqueId()).set("nick", p.getName());
        PermissionAttachment a = p.addAttachment(plugin);
        Set<String> perms = new HashSet<>();
        collect(of(p.getUniqueId()), perms, new HashSet<>());
        perms.forEach(x -> a.setPermission(x, true));
        attached.put(p.getUniqueId(), a);
        p.recalculatePermissions();
        p.updateCommands();
        p.playerListName(Txt.mm(info(p.getUniqueId()).getString("prefix", "") + p.getName()));
        if (p.getAllowFlight() && !p.hasPermission("gencash.latanie")
                && p.getGameMode() == org.bukkit.GameMode.SURVIVAL) {
            p.setFlying(false);
            p.setAllowFlight(false);
        }
    }

    void set(UUID id, String rank, long until) {
        plugin.data.player(id).set("ranga", rank);
        plugin.data.player(id).set("ranga-do", until);
        plugin.data.saveAll();
        Player p = Bukkit.getPlayer(id);
        if (p != null) apply(p);
    }

    /** Wywoływane cyklicznie: zdejmuje wygasłe rangi. */
    void checkExpiry(Player p) {
        long until = plugin.data.player(p.getUniqueId()).getLong("ranga-do", 0);
        if (until > 0 && until < System.currentTimeMillis()) {
            of(p.getUniqueId());
            apply(p);
            Txt.send(p, "<red>Twoja ranga wygasła. Odnów ją w <white>/rangi");
        }
    }

    void shop(Player p) {
        Menu m = new Menu(3, "<gradient:#ff00cc:#ffd700><bold>Sklep z rangami");
        int slot = 10;
        for (String key : all().getKeys(false)) {
            ConfigurationSection r = all().getConfigurationSection(key);
            if (r.getDouble("cena-30dni") <= 0 || slot > 16) continue;
            List<String> lore = new ArrayList<>(r.getStringList("opis"));
            lore.add("");
            lore.add("<gray>30 dni: <gold>" + r.getDouble("cena-30dni") + " vPLN");
            lore.add("<gray>Na zawsze: <gold>" + r.getDouble("cena-zawsze") + " vPLN");
            lore.add("<yellow>▶ Kliknij, aby wybrać");
            m.set(slot++, Txt.icon(Material.valueOf(r.getString("ikona", "PAPER")),
                    r.getString("nazwa"), lore.toArray(String[]::new)), () -> choose(p, key));
        }
        m.set(22, Txt.icon(Material.SUNFLOWER, "<gold>Portfel: "
                + String.format("%.2f", plugin.eco.get(p.getUniqueId(), "portfel")) + " vPLN",
                "<gray>« Powrót"), () -> plugin.eco.walletMenu(p));
        m.open(p);
    }

    private void choose(Player p, String key) {
        ConfigurationSection r = all().getConfigurationSection(key);
        new Menu(3, "<dark_gray>Wybierz okres")
                .set(11, Txt.icon(Material.CLOCK, r.getString("nazwa") + " <gray>(30 dni)",
                        "<gold>" + r.getDouble("cena-30dni") + " vPLN", "<green>Kliknij = kupujesz"),
                        () -> buy(p, key, false))
                .set(15, Txt.icon(Material.NETHER_STAR, r.getString("nazwa") + " <gray>(na zawsze)",
                        "<gold>" + r.getDouble("cena-zawsze") + " vPLN", "<green>Kliknij = kupujesz"),
                        () -> buy(p, key, true))
                .set(22, Txt.icon(Material.BARRIER, "<red>Anuluj"), () -> shop(p))
                .open(p);
    }

    private void buy(Player p, String key, boolean forever) {
        p.closeInventory();
        UUID id = p.getUniqueId();
        ConfigurationSection r = all().getConfigurationSection(key);
        String current = of(id);
        long until = plugin.data.player(id).getLong("ranga-do", 0);
        int have = info(id).getInt("waga"), want = r.getInt("waga");
        if (want < have) { Txt.error(p, "Masz już wyższą rangę."); return; }
        if (current.equals(key) && until == 0) { Txt.error(p, "Masz tę rangę na zawsze."); return; }
        double price = r.getDouble(forever ? "cena-zawsze" : "cena-30dni");
        if (!plugin.eco.take(id, "portfel", price)) {
            Txt.error(p, "Za mało vPLN. Doładuj portfel: <white>" + plugin.getConfig().getString("sklep-www"));
            return;
        }
        long base = current.equals(key) ? Math.max(until, System.currentTimeMillis()) : System.currentTimeMillis();
        set(id, key, forever ? 0 : base + 30L * 86_400_000L);
        plugin.getLogger().info(p.getName() + " kupił rangę " + key + (forever ? " (zawsze) " : " (30d) ") + price);
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        for (String line : plugin.getConfig().getStringList("ogloszenie-zakupu"))
            Bukkit.broadcast(Txt.mm(line.replace("{gracz}", p.getName()).replace("{ranga}", r.getString("nazwa"))));
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (c.getName().equals("rangi")) {
            if (s instanceof Player p) shop(p);
            return true;
        }
        if (a.length == 1 && a[0].equalsIgnoreCase("lista")) {
            Txt.send(s, "Rangi: <white>" + String.join(", ", all().getKeys(false)));
            return true;
        }
        if (a.length < 2) return false;
        UUID id = plugin.data.find(a[1]);
        if (id == null) { Txt.error(s, "Ten gracz nigdy nie był na serwerze."); return true; }
        switch (a[0].toLowerCase()) {
            case "info" -> {
                String r = of(id);
                long until = plugin.data.player(id).getLong("ranga-do", 0);
                Txt.send(s, plugin.data.name(id) + ": " + display(id) + " <gray>("
                        + r + ", " + (until == 0 ? "bezterminowo" : Txt.left(until - System.currentTimeMillis())) + ")");
            }
            case "zabierz" -> {
                set(id, "gracz", 0);
                Txt.send(s, "Zabrano rangę.");
            }
            case "nadaj" -> {
                if (a.length < 3 || !all().contains(a[2])) { Txt.error(s, "Nie ma takiej rangi."); return true; }
                long time = 0;
                if (a.length > 3) {
                    time = Txt.duration(a[3]);
                    if (time < 0) { Txt.error(s, "Zły czas, np. 30d lub 12h."); return true; }
                }
                set(id, a[2], time == 0 ? 0 : System.currentTimeMillis() + time);
                Txt.send(s, "Nadano rangę <white>" + a[2] + "<gray> graczowi " + plugin.data.name(id));
            }
            default -> { return false; }
        }
        plugin.getLogger().info(s.getName() + ": rangiadm " + String.join(" ", a));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (!c.getName().equals("rangiadm")) return List.of();
        if (a.length == 1) return Txt.filter(List.of("nadaj", "zabierz", "info", "lista"), a[0]);
        if (a.length == 2) return Txt.online(a[1]);
        if (a.length == 3) return Txt.filter(new ArrayList<>(all().getKeys(false)), a[2]);
        if (a.length == 4) return Txt.filter(List.of("7d", "30d", "90d"), a[3]);
        return List.of();
    }

    @EventHandler(priority = EventPriority.LOW)
    public void join(PlayerJoinEvent e) {
        apply(e.getPlayer());
        for (String line : plugin.getConfig().getStringList("powitanie"))
            e.getPlayer().sendMessage(Txt.mm(line.replace("{gracz}", e.getPlayer().getName())));
    }

    @EventHandler
    public void quit(PlayerQuitEvent e) { remove(e.getPlayer()); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void chat(AsyncChatEvent e) {
        // odczyt danych z nazwy na liście graczy, bo czat działa poza głównym wątkiem
        e.renderer((source, name, message, viewer) -> source.playerListName()
                .append(Txt.mm(" <dark_gray>» <white>"))
                .append((Component) message));
    }
}
