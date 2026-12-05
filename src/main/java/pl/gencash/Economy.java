package pl.gencash;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** kasa = waluta z generatorów, portfel = vPLN na rangi. */
final class Economy implements TabExecutor {
    private final GenCash plugin;

    Economy(GenCash plugin) { this.plugin = plugin; }

    double get(UUID id, String key) { return plugin.data.player(id).getDouble(key); }

    void add(UUID id, String key, double v) {
        plugin.data.player(id).set(key, Math.max(0, get(id, key) + v));
    }

    boolean take(UUID id, String key, double v) {
        if (v < 0 || get(id, key) < v) return false;
        add(id, key, -v);
        return true;
    }

    /** Losowy drop vPLN z dziennym limitem na gracza. */
    void rollVpln(Player p, double chance, double amountPerDrop) {
        var cfg = plugin.getConfig();
        if (java.util.concurrent.ThreadLocalRandom.current().nextDouble()
                >= chance) return;
        var d = plugin.data.player(p.getUniqueId());
        String today = java.time.LocalDate.now().toString();
        if (!today.equals(d.getString("drop.dzien"))) {
            d.set("drop.dzien", today);
            d.set("drop.suma", 0.0);
        }
        double v = Math.min(amountPerDrop,
                cfg.getDouble("vpln-drop.limit-dzienny") - d.getDouble("drop.suma"));
        if (v < 0.001) return;
        d.set("drop.suma", d.getDouble("drop.suma") + v);
        add(p.getUniqueId(), "portfel", v);
        plugin.data.saveAll();
        String amount = String.format("%.2f", v);
        p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.5f);
        Bukkit.broadcast(Txt.mm(Txt.PREFIX + "<gold><bold>DROP! <white>" + p.getName()
                + " <gray>znalazł <gold>" + amount + " vPLN"));
    }

    void walletMenu(Player p) {
        UUID id = p.getUniqueId();
        Menu menu = new Menu(3, "<dark_green><bold>Twój Portfel")
                .set(10, Txt.icon(Material.EMERALD, "<green><bold>Kasa",
                        "<gray>Stan: <green>" + Txt.money(get(id, "kasa")) + "$",
                        "<dark_gray>Zarabiasz na generatorach"), null)
                .set(12, Txt.icon(Material.SUNFLOWER, "<gold><bold>Portfel vPLN",
                        "<gray>Stan: <gold>" + String.format("%.2f", get(id, "portfel")) + " vPLN",
                        "<gray>Doładowanie: <yellow>" + plugin.getConfig().getString("sklep-www")), null)
                .set(14, Txt.icon(Material.NETHER_STAR, "<light_purple><bold>Sklep z rangami",
                        "<gray>Twoja ranga: " + plugin.ranks.display(id),
                        "", "<yellow>▶ Kliknij, aby przeglądać"), () -> plugin.ranks.shop(p))
                .set(16, Txt.icon(Material.SPAWNER, "<aqua><bold>Generatory",
                        "<yellow>▶ Kliknij, aby kupować"), () -> plugin.gens.shop(p));
        if (p.hasPermission("gencash.admin"))
            menu.set(22, Txt.icon(Material.COMMAND_BLOCK, "<red><bold>Panel admina",
                    "<gray>Dodawanie i zabieranie vPLN"), () -> new AdminWallet(plugin).players(p, 0));
        menu.open(p);
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        switch (c.getName()) {
            case "portfel" -> {
                if (s instanceof Player p) walletMenu(p);
                else Txt.error(s, "Tylko dla graczy.");
            }
            case "kasa" -> {
                UUID id = a.length > 0 ? plugin.data.find(a[0]) : s instanceof Player p ? p.getUniqueId() : null;
                if (id == null) Txt.error(s, "Nie znaleziono gracza.");
                else Txt.send(s, "Kasa gracza <white>" + plugin.data.name(id) + "<gray>: <green>"
                        + Txt.money(get(id, "kasa")) + "$");
            }
            case "przelej" -> {
                if (!(s instanceof Player p)) return true;
                if (a.length != 2) return false;
                Player t = Bukkit.getPlayerExact(a[0]);
                double v = Txt.amount(a[1]);
                if (t == null || t == p) Txt.error(p, "Zły odbiorca.");
                else if (v < 1) Txt.error(p, "Zła kwota (minimum 1).");
                else if (!take(p.getUniqueId(), "kasa", v)) Txt.error(p, "Nie masz tyle kasy.");
                else {
                    add(t.getUniqueId(), "kasa", v);
                    Txt.send(p, "Przelano <green>" + Txt.money(v) + "$ <gray>do " + t.getName());
                    Txt.send(t, p.getName() + " przelał ci <green>" + Txt.money(v) + "$");
                }
            }
            case "topka" -> {
                Txt.send(s, "<gold><bold>Najbogatsi gracze:");
                List<String> top = plugin.data.players.getKeys(false).stream()
                        .sorted(Comparator.comparingDouble(
                                (String k) -> plugin.data.players.getDouble(k + ".kasa")).reversed())
                        .limit(10).toList();
                int i = 1;
                for (String k : top)
                    s.sendMessage(Txt.mm("<yellow>" + i++ + ". <white>" + plugin.data.name(UUID.fromString(k))
                            + " <green>" + Txt.money(plugin.data.players.getDouble(k + ".kasa")) + "$"));
            }
            case "portfeladm", "ekoadm" -> {
                String key = c.getName().equals("ekoadm") ? "kasa" : "portfel";
                if (a.length != 3) return false;
                UUID id = plugin.data.find(a[1]);
                double v = a[2].equals("0") ? 0 : Txt.amount(a[2]);
                if (id == null) { Txt.error(s, "Ten gracz nigdy nie był na serwerze."); return true; }
                if (v < 0) { Txt.error(s, "Zła kwota."); return true; }
                switch (a[0].toLowerCase()) {
                    case "dodaj" -> add(id, key, v);
                    case "zabierz" -> add(id, key, -v);
                    case "ustaw" -> plugin.data.player(id).set(key, v);
                    default -> { return false; }
                }
                plugin.data.saveAll();
                plugin.getLogger().info(s.getName() + ": " + c.getName() + " " + String.join(" ", a));
                Txt.send(s, "Nowy stan (" + key + "): <white>" + Txt.money(get(id, key)));
                Player t = Bukkit.getPlayer(id);
                if (t != null) Txt.send(t, "Twój stan konta (" + key + ") został zaktualizowany.");
            }
            default -> { return false; }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (c.getName().endsWith("adm")) {
            if (a.length == 1) return Txt.filter(List.of("dodaj", "zabierz", "ustaw"), a[0]);
            if (a.length == 2) return Txt.online(a[1]);
            return List.of();
        }
        return a.length == 1 ? Txt.online(a[0]) : List.of();
    }
}
