package pl.gencash;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Txt {
    static final String PREFIX = "<gradient:#00ff87:#ffd700><bold>GenCash</bold></gradient> <dark_gray>» <gray>";

    static Component mm(String s) { return MiniMessage.miniMessage().deserialize(s); }
    static Component item(String s) { return mm(s).decoration(TextDecoration.ITALIC, false); }
    static void send(CommandSender to, String s) { to.sendMessage(mm(PREFIX + s)); }
    static void error(CommandSender to, String s) { send(to, "<red>" + s); }
    static String safe(String s) { return MiniMessage.miniMessage().escapeTags(s); }

    static ItemStack icon(Material m, String name, String... lore) {
        ItemStack i = new ItemStack(m);
        ItemMeta meta = i.getItemMeta();
        meta.displayName(item(name));
        List<Component> lines = Arrays.stream(lore).map(Txt::item).toList();
        meta.lore(lines);
        i.setItemMeta(meta);
        return i;
    }

    static String money(double v) {
        String[] units = {"", "k", "M", "B", "T"};
        int u = 0;
        while (Math.abs(v) >= 1000 && u < units.length - 1) { v /= 1000; u++; }
        return String.format(Locale.US, u == 0 ? "%.0f%s" : "%.2f%s", v, units[u]);
    }

    /** Dodatnia liczba z opcjonalnym k/m/b; -1 gdy błędna. */
    static double amount(String s) {
        s = s.toLowerCase(Locale.ROOT).replace(',', '.');
        double mul = 1;
        if (s.endsWith("k")) mul = 1e3;
        else if (s.endsWith("m")) mul = 1e6;
        else if (s.endsWith("b")) mul = 1e9;
        if (mul != 1) s = s.substring(0, s.length() - 1);
        if (!s.matches("\\d{1,12}(\\.\\d{1,2})?")) return -1;
        double v = Double.parseDouble(s) * mul;
        return v > 0 ? v : -1;
    }

    private static final Pattern TIME = Pattern.compile("(\\d{1,5})([smhdw])");

    /** np. 1d12h -> milisekundy; -1 gdy błędne. */
    static long duration(String s) {
        Matcher m = TIME.matcher(s.toLowerCase(Locale.ROOT));
        long total = 0;
        int end = 0;
        while (m.find()) {
            if (m.start() != end) return -1;
            end = m.end();
            long n = Long.parseLong(m.group(1));
            long unit = switch (m.group(2)) {
                case "s" -> 1000L;
                case "m" -> 60_000L;
                case "h" -> 3_600_000L;
                case "d" -> 86_400_000L;
                default -> 604_800_000L;
            };
            total += n * unit;
        }
        return end == s.length() && total > 0 ? total : -1;
    }

    static String left(long ms) {
        long s = Math.max(0, ms / 1000);
        long d = s / 86400, h = s % 86400 / 3600, min = s % 3600 / 60;
        if (d > 0) return d + "d " + h + "h";
        if (h > 0) return h + "h " + min + "m";
        return min + "m " + s % 60 + "s";
    }

    static void give(Player p, ItemStack item) {
        p.getInventory().addItem(item).values()
                .forEach(rest -> p.getWorld().dropItem(p.getLocation(), rest));
    }

    static List<String> filter(List<String> options, String typed) {
        String t = typed.toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(t)).toList();
    }

    static List<String> online(String typed) {
        return filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), typed);
    }
}
