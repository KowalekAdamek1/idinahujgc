package pl.gencash;

import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Zmiana dropów z gry, bez edytowania plików. */
final class DropAdmin implements TabExecutor {
    private static final List<String> VPLN = List.of("farma-szansa", "generator-szansa", "kwota", "limit-dzienny");
    private static final List<String> FIELDS = List.of("drop", "wartosc", "cena", "czas");
    private final GenCash plugin;

    DropAdmin(GenCash plugin) { this.plugin = plugin; }

    private List<String> tiers() {
        return new ArrayList<>(plugin.getConfig().getConfigurationSection("generatory").getKeys(false));
    }

    private static double number(String s) {
        if (!s.matches("\\d{1,12}([.,]\\d{1,6})?")) return -1;
        return Double.parseDouble(s.replace(',', '.'));
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        var cfg = plugin.getConfig();
        if (a.length == 1 && a[0].equalsIgnoreCase("lista")) {
            for (String k : VPLN) Txt.send(s, "vpln " + k + ": <white>" + cfg.getDouble("vpln-drop." + k));
            Txt.send(s, "farma (kasa za zbiór): <white>" + cfg.getDouble("farma-zaplata"));
            for (String t : tiers()) {
                String p = "generatory." + t + ".";
                Txt.send(s, t + ": <white>" + cfg.getString(p + "drop") + " <gray>wartość <white>"
                        + cfg.getDouble(p + "wartosc") + " <gray>cena <white>" + cfg.getDouble(p + "cena")
                        + " <gray>co <white>" + cfg.getInt(p + "czas") + "s");
            }
            return true;
        }
        if (a.length == 4 && a[0].equalsIgnoreCase("motyka")) {
            double v = number(a[3]);
            if (!cfg.contains("motyki." + a[1]) || !List.of("szansa", "kwota", "cena", "poziom").contains(a[2])
                    || v < 0 || (a[2].equals("szansa") && v > 1)) {
                Txt.error(s, "Użycie: /dropadm motyka <3|5|7|9> <szansa|kwota|cena|poziom> <wartość>");
                return true;
            }
            String path = "motyki." + a[1] + "." + a[2];
            if (a[2].equals("poziom")) cfg.set(path, (int) v);
            else cfg.set(path, v);
        } else if (a.length == 2 && a[0].equalsIgnoreCase("farma")) {
            double v = number(a[1]);
            if (v < 0) { Txt.error(s, "Zła liczba."); return true; }
            cfg.set("farma-zaplata", v);
        } else if (a.length == 3 && a[0].equalsIgnoreCase("vpln")) {
            double v = number(a[2]);
            if (!VPLN.contains(a[1]) || v < 0 || (a[1].endsWith("szansa") && v > 1)) {
                Txt.error(s, "Zły parametr. Szansa od 0 do 1 (0.01 = 1%).");
                return true;
            }
            cfg.set("vpln-drop." + a[1], v);
        } else if (a.length == 4 && a[0].equalsIgnoreCase("generator")) {
            if (!tiers().contains(a[1]) || !FIELDS.contains(a[2])) { Txt.error(s, "Zły typ lub pole."); return true; }
            String path = "generatory." + a[1] + "." + a[2];
            if (a[2].equals("drop")) {
                Material m = Material.matchMaterial(a[3]);
                if (m == null || !m.isItem() || m.isAir()) { Txt.error(s, "Nie ma takiego przedmiotu."); return true; }
                cfg.set(path, m.name());
            } else {
                double v = number(a[3]);
                if (v < 0 || (a[2].equals("czas") && (v < 1 || v > 3600))) { Txt.error(s, "Zła liczba."); return true; }
                if (a[2].equals("czas")) cfg.set(path, (int) v);
                else cfg.set(path, v);
            }
        } else return false;
        plugin.saveConfig();
        plugin.getLogger().info(s.getName() + ": dropadm " + String.join(" ", a));
        Txt.send(s, "<green>Zapisano. Zmiana działa od razu.");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 1) return Txt.filter(List.of("lista", "generator", "vpln", "farma", "motyka"), a[0]);
        if (a.length == 2 && a[0].equals("motyka")) return Txt.filter(List.of("3", "5", "7", "9"), a[1]);
        if (a.length == 3 && a[0].equals("motyka")) return Txt.filter(List.of("szansa", "kwota", "cena", "poziom"), a[2]);
        if (a.length == 2 && a[0].equals("vpln")) return Txt.filter(VPLN, a[1]);
        if (a.length == 2 && a[0].equals("generator")) return Txt.filter(tiers(), a[1]);
        if (a.length == 3 && a[0].equals("generator")) return Txt.filter(FIELDS, a[2]);
        if (a.length == 4 && a[2].equals("drop")) {
            String typed = a[3].toUpperCase(Locale.ROOT);
            return java.util.Arrays.stream(Material.values()).filter(Material::isItem).map(Material::name)
                    .filter(n -> n.startsWith(typed)).limit(30).toList();
        }
        return List.of();
    }
}
