package pl.gencash;

import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

final class Moderation implements TabExecutor, Listener {
    private record Punishment(long until, String reason) {
        boolean active() { return until == 0 || until > System.currentTimeMillis(); }
    }

    private final GenCash plugin;
    // kopie w pamięci: logowanie i czat działają poza głównym wątkiem
    private final Map<String, Punishment> bans = new ConcurrentHashMap<>(), mutes = new ConcurrentHashMap<>();

    Moderation(GenCash plugin) {
        this.plugin = plugin;
        load("bany", bans);
        load("wyciszenia", mutes);
    }

    private void load(String section, Map<String, Punishment> into) {
        var s = plugin.data.bans.getConfigurationSection(section);
        if (s == null) return;
        for (String k : s.getKeys(false))
            into.put(k, new Punishment(s.getLong(k + ".do"), s.getString(k + ".powod", "")));
    }

    private void store(String section, Map<String, Punishment> map, String name, Punishment p) {
        if (p == null) map.remove(name); else map.put(name, p);
        plugin.data.bans.set(section + "." + name, null);
        if (p != null) {
            plugin.data.bans.set(section + "." + name + ".do", p.until());
            plugin.data.bans.set(section + "." + name + ".powod", p.reason());
        }
    }

    private void log(String name, String text) {
        List<String> h = plugin.data.bans.getStringList("historia." + name);
        h.add(new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date()) + " " + text);
        plugin.data.bans.set("historia." + name, h);
        plugin.data.saveAll();
    }

    private static String screen(Punishment p) {
        return "<red><bold>ZOSTAŁEŚ ZBANOWANY</bold>\n\n<gray>Powód: <white>" + Txt.safe(p.reason())
                + "\n<gray>Pozostało: <white>" + (p.until() == 0 ? "na zawsze" : Txt.left(p.until() - System.currentTimeMillis()));
    }

    private boolean protectedTarget(CommandSender by, String name) {
        if (!(by instanceof Player p)) return false;
        if (p.getName().equalsIgnoreCase(name)) return true;
        if (p.isOp()) return false;
        UUID id = plugin.data.find(name);
        if (id == null) return false;
        if (Bukkit.getOfflinePlayer(id).isOp()) return true;
        return plugin.ranks.info(id).getInt("waga") >= 50
                && plugin.ranks.info(id).getInt("waga") >= plugin.ranks.info(p.getUniqueId()).getInt("waga");
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (a.length < 1 || !a[0].matches("[A-Za-z0-9_]{2,16}")) return false;
        String cmd = c.getName(), name = a[0].toLowerCase(Locale.ROOT);
        if (cmd.equals("historia")) {
            Txt.send(s, "Historia " + a[0] + ":");
            plugin.data.bans.getStringList("historia." + name)
                    .forEach(l -> s.sendMessage(Txt.mm("<gray>• " + Txt.safe(l))));
            return true;
        }
        if (cmd.equals("unban") || cmd.equals("unmute")) {
            boolean ban = cmd.equals("unban");
            if (!(ban ? bans : mutes).containsKey(name)) { Txt.error(s, "Gracz nie ma takiej kary."); return true; }
            store(ban ? "bany" : "wyciszenia", ban ? bans : mutes, name, null);
            log(name, cmd + " przez " + s.getName());
            Txt.send(s, "Zdjęto karę z " + a[0]);
            return true;
        }
        if (protectedTarget(s, a[0])) { Txt.error(s, "Nie możesz ukarać tego gracza."); return true; }
        long until = 0;
        int from = 1;
        if (cmd.equals("tempban") || (cmd.equals("mute") && a.length > 1 && Txt.duration(a[1]) > 0)) {
            long d = a.length > 1 ? Txt.duration(a[1]) : -1;
            if (d < 0) { Txt.error(s, "Podaj czas, np. 7d, 12h, 30m."); return true; }
            until = System.currentTimeMillis() + d;
            from = 2;
        }
        String reason = a.length > from ? String.join(" ", Arrays.copyOfRange(a, from, a.length)) : "Łamanie regulaminu";
        Punishment pun = new Punishment(until, reason);
        Player t = Bukkit.getPlayerExact(a[0]);
        switch (cmd) {
            case "ban", "tempban" -> {
                store("bany", bans, name, pun);
                if (t != null) t.kick(Txt.mm(screen(pun)));
            }
            case "mute" -> store("wyciszenia", mutes, name, pun);
            case "kick" -> {
                if (t == null) { Txt.error(s, "Gracz offline."); return true; }
                t.kick(Txt.mm("<red>Wyrzucono: <white>" + Txt.safe(reason)));
            }
            case "warn" -> {
                if (t != null) t.showTitle(net.kyori.adventure.title.Title.title(
                        Txt.mm("<red><bold>OSTRZEŻENIE"), Txt.mm("<white>" + Txt.safe(reason))));
            }
            default -> { return false; }
        }
        log(name, cmd + " przez " + s.getName() + (until > 0 ? " na " + a[1] : "") + ": " + reason);
        Bukkit.broadcast(Txt.mm(Txt.PREFIX + "<white>" + a[0] + " <red>otrzymał: " + cmd + " <gray>(" + Txt.safe(reason) + ")"));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 1) return Txt.online(a[0]);
        if (a.length == 2 && (c.getName().equals("tempban") || c.getName().equals("mute")))
            return Txt.filter(List.of("10m", "1h", "1d", "7d", "30d"), a[1]);
        return List.of();
    }

    @EventHandler
    public void login(AsyncPlayerPreLoginEvent e) {
        Punishment p = bans.get(e.getName().toLowerCase(Locale.ROOT));
        if (p != null && p.active())
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, Txt.mm(screen(p)));
    }

    private boolean muted(Player pl) {
        Punishment p = mutes.get(pl.getName().toLowerCase(Locale.ROOT));
        if (p == null || !p.active()) return false;
        Txt.error(pl, "Jesteś wyciszony: " + Txt.safe(p.reason()));
        return true;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void chat(AsyncChatEvent e) { if (muted(e.getPlayer())) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void command(PlayerCommandPreprocessEvent e) {
        String c = e.getMessage().substring(1).split(" ")[0].toLowerCase(Locale.ROOT);
        c = c.substring(c.indexOf(':') + 1);
        if (Set.of("msg", "tell", "w", "me", "r", "say", "teammsg", "tm").contains(c) && muted(e.getPlayer()))
            e.setCancelled(true);
    }

    @EventHandler
    public void join(PlayerJoinEvent e) {
        Punishment p = mutes.get(e.getPlayer().getName().toLowerCase(Locale.ROOT));
        if (p != null && p.active()) muted(e.getPlayer());
    }
}
