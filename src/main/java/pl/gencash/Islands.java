package pl.gencash;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.*;
import org.bukkit.generator.ChunkGenerator;

import java.util.*;

final class Islands implements TabExecutor, Listener {
    private static final String WORLD = "gencash_wyspy";
    private static final int SPACING = 400, HALF = 75, PER_ROW = 100, Y = 100;

    private final GenCash plugin;
    private final World world;
    private final Map<UUID, String> invites = new HashMap<>();

    Islands(GenCash plugin) {
        this.plugin = plugin;
        world = new WorldCreator(WORLD).generator(new ChunkGenerator() { }).createWorld();
    }

    private ConfigurationSection all() {
        ConfigurationSection s = plugin.data.islands.getConfigurationSection("wyspy");
        return s != null ? s : plugin.data.islands.createSection("wyspy");
    }

    private ConfigurationSection island(String id) { return all().getConfigurationSection(id); }

    String idOf(UUID p) {
        for (String id : all().getKeys(false))
            if (p.toString().equals(all().getString(id + ".lider"))
                    || all().getStringList(id + ".czlonkowie").contains(p.toString())) return id;
        return null;
    }

    String idAt(Location l) {
        if (!l.getWorld().equals(world)) return null;
        int gx = Math.floorDiv(l.getBlockX() + SPACING / 2, SPACING);
        int gz = Math.floorDiv(l.getBlockZ() + SPACING / 2, SPACING);
        if (Math.abs(l.getBlockX() - gx * SPACING) > HALF || Math.abs(l.getBlockZ() - gz * SPACING) > HALF) return null;
        if (gx < 0 || gx >= PER_ROW || gz < 0) return null;
        String id = String.valueOf(gz * PER_ROW + gx);
        return all().contains(id) ? id : null;
    }

    boolean isMemberAt(Player p, Location l) {
        String at = idAt(l);
        return at != null && at.equals(idOf(p.getUniqueId()));
    }

    /** Poza światem wysp nie ingerujemy (spawn chroń np. WorldGuardem). */
    boolean canBuild(Player p, Location l) {
        return !l.getWorld().equals(world) || p.hasPermission("gencash.admin") || isMemberAt(p, l);
    }

    private Location center(int n) {
        return new Location(world, (n % PER_ROW) * SPACING + 0.5, Y + 1, (n / PER_ROW) * SPACING + 0.5);
    }

    private Location home(String id) {
        Location l = island(id).getLocation("dom");
        return l != null ? l : center(Integer.parseInt(id));
    }

    private void build(Location c) {
        int cx = c.getBlockX(), cz = c.getBlockZ();
        for (int x = -4; x <= 4; x++)
            for (int z = -4; z <= 4; z++) {
                if (Math.abs(x) + Math.abs(z) > 6) continue;
                world.getBlockAt(cx + x, Y, cz + z).setType(Material.GRASS_BLOCK);
                world.getBlockAt(cx + x, Y - 1, cz + z).setType(Material.DIRT);
            }
        world.getBlockAt(cx + 3, Y + 1, cz + 3).setType(Material.CHEST);
        world.getBlockAt(cx, Y - 2, cz).setType(Material.BEDROCK);
    }

    private void create(Player p) {
        int n = plugin.data.islands.getInt("nastepna");
        plugin.data.islands.set("nastepna", n + 1);
        ConfigurationSection s = all().createSection(String.valueOf(n));
        s.set("lider", p.getUniqueId().toString());
        s.set("czlonkowie", new ArrayList<String>());
        s.set("zamknieta", false);
        build(center(n));
        p.teleport(center(n));
        Txt.give(p, plugin.gens.generatorItem(plugin.getConfig().getConfigurationSection("generatory")
                .getKeys(false).iterator().next(), 3));
        plugin.data.saveAll();
        Txt.send(p, "<green>Wyspa utworzona! Dostajesz 3 generatory na start.");
    }

    private void menu(Player p) {
        String id = idOf(p.getUniqueId());
        Menu m = new Menu(3, "<dark_green><bold>Twoja wyspa");
        if (id == null) m.set(13, Txt.icon(Material.GRASS_BLOCK, "<green><bold>Stwórz wyspę"), () -> {
            p.closeInventory();
            if (idOf(p.getUniqueId()) == null) create(p);
        });
        else m.set(11, Txt.icon(Material.RED_BED, "<green>Teleport do domu"), () -> {
                    p.closeInventory();
                    String now = idOf(p.getUniqueId());
                    if (now != null) p.teleport(home(now));
                })
                .set(13, Txt.icon(Material.SPAWNER, "<aqua>Generatory"), () -> plugin.gens.shop(p))
                .set(15, Txt.icon(Material.BOOK, "<yellow>Informacje"), () -> { p.closeInventory(); info(p, id); });
        m.open(p);
    }

    private void info(CommandSender s, String id) {
        if (island(id) == null) return;
        List<String> names = island(id).getStringList("czlonkowie").stream()
                .map(u -> plugin.data.name(UUID.fromString(u))).toList();
        Txt.send(s, "Wyspa #" + id + " <dark_gray>| <gray>lider: <white>"
                + plugin.data.name(UUID.fromString(island(id).getString("lider")))
                + "<gray>, członkowie: <white>" + (names.isEmpty() ? "brak" : String.join(", ", names)));
    }

    private void evict(String id) {
        for (Player p : world.getPlayers())
            if (id.equals(idAt(p.getLocation())) && !isMemberAt(p, p.getLocation()) && !p.hasPermission("gencash.admin"))
                p.teleport(plugin.mapa.spawn());
    }

    private void delete(String id) {
        plugin.gens.removeFromIsland(id, null);
        List<Player> inside = world.getPlayers().stream().filter(x -> id.equals(idAt(x.getLocation()))).toList();
        all().set(id, null);
        inside.forEach(x -> x.teleport(plugin.mapa.spawn()));
        plugin.data.saveAll();
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (!(s instanceof Player p)) { Txt.error(s, "Tylko dla graczy."); return true; }
        if (a.length == 0) { menu(p); return true; }
        String sub = a[0].toLowerCase(), id = idOf(p.getUniqueId());
        String uuid = p.getUniqueId().toString();
        switch (sub) {
            case "stworz" -> { if (id != null) Txt.error(p, "Masz już wyspę."); else create(p); return true; }
            case "akceptuj" -> {
                String inv = invites.remove(p.getUniqueId());
                if (id != null || inv == null || island(inv) == null) Txt.error(p, "Brak zaproszenia lub masz już wyspę.");
                else {
                    List<String> list = island(inv).getStringList("czlonkowie");
                    list.add(uuid);
                    island(inv).set("czlonkowie", list);
                    p.teleport(home(inv));
                    Txt.send(p, "<green>Dołączono do wyspy!");
                }
                return true;
            }
            case "odwiedz" -> {
                UUID t = a.length > 1 ? plugin.data.find(a[1]) : null;
                String other = t == null ? null : idOf(t);
                if (other == null) Txt.error(p, "Ten gracz nie ma wyspy.");
                else if (island(other).getBoolean("zamknieta") && !other.equals(id) && !p.hasPermission("gencash.admin"))
                    Txt.error(p, "Wyspa jest zamknięta.");
                else p.teleport(home(other));
                return true;
            }
            case "top" -> {
                Txt.send(s, "<gold><bold>Top wysp (liczba generatorów):");
                Map<String, Integer> n = new HashMap<>();
                for (String k : plugin.data.gens.getKeys(false)) {
                    String[] x = k.split(";");
                    if (!x[0].equals(WORLD)) continue;
                    String at = idAt(new Location(world, Integer.parseInt(x[1]), Y, Integer.parseInt(x[3])));
                    if (at != null) n.merge(at, 1, Integer::sum);
                }
                n.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(10)
                        .forEach(e -> p.sendMessage(Txt.mm("<yellow>" + plugin.data.name(
                                UUID.fromString(island(e.getKey()).getString("lider"))) + " <gray>- " + e.getValue())));
                return true;
            }
            default -> { }
        }
        if (id == null) { Txt.error(p, "Nie masz wyspy. Wpisz /is stworz"); return true; }
        boolean leader = uuid.equals(island(id).getString("lider"));
        switch (sub) {
            case "dom" -> p.teleport(home(id));
            case "info" -> info(p, id);
            case "opusc" -> {
                if (leader) Txt.error(p, "Lider może tylko usunąć wyspę: /is usun potwierdz");
                else {
                    plugin.gens.removeFromIsland(id, p.getUniqueId());
                    List<String> list = island(id).getStringList("czlonkowie");
                    list.remove(uuid);
                    island(id).set("czlonkowie", list);
                    p.teleport(plugin.mapa.spawn());
                    Txt.send(p, "Opuściłeś wyspę.");
                }
            }
            case "ustawdom", "zapros", "wyrzuc", "zamknij", "usun" -> {
                if (!leader) { Txt.error(p, "Tylko lider wyspy."); return true; }
                switch (sub) {
                    case "ustawdom" -> {
                        if (!id.equals(idAt(p.getLocation()))) Txt.error(p, "Stań na swojej wyspie.");
                        else { island(id).set("dom", p.getLocation()); Txt.send(p, "Ustawiono dom."); }
                    }
                    case "zapros" -> {
                        Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : null;
                        if (t == null || t == p) Txt.error(p, "Zły gracz.");
                        else if (island(id).getStringList("czlonkowie").size() >= 5) Txt.error(p, "Limit 5 członków.");
                        else {
                            invites.put(t.getUniqueId(), id);
                            Txt.send(p, "Zaproszono " + t.getName());
                            Txt.send(t, p.getName() + " zaprasza cię na wyspę: <yellow>/is akceptuj");
                        }
                    }
                    case "wyrzuc" -> {
                        UUID t = a.length > 1 ? plugin.data.find(a[1]) : null;
                        List<String> list = island(id).getStringList("czlonkowie");
                        if (t == null || !list.remove(t.toString())) Txt.error(p, "To nie jest członek wyspy.");
                        else {
                            plugin.gens.removeFromIsland(id, t);
                            island(id).set("czlonkowie", list);
                            evict(id);
                            Txt.send(p, "Wyrzucono gracza.");
                        }
                    }
                    case "zamknij" -> {
                        boolean now = !island(id).getBoolean("zamknieta");
                        island(id).set("zamknieta", now);
                        if (now) evict(id);
                        Txt.send(p, now ? "Wyspa <red>zamknięta" : "Wyspa <green>otwarta");
                    }
                    default -> {
                        if (a.length < 2 || !a[1].equalsIgnoreCase("potwierdz"))
                            Txt.error(p, "To nieodwracalne! Wpisz /is usun potwierdz");
                        else { delete(id); Txt.send(p, "Wyspa usunięta."); }
                    }
                }
            }
            default -> Txt.error(p, "/is stworz|dom|ustawdom|zapros|akceptuj|wyrzuc|opusc|odwiedz|zamknij|info|top|usun");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 1) return Txt.filter(List.of("stworz", "dom", "ustawdom", "zapros", "akceptuj",
                "wyrzuc", "opusc", "odwiedz", "zamknij", "info", "top", "usun"), a[0]);
        return a.length == 2 ? Txt.online(a[1]) : List.of();
    }

    // ---- ochrona wysp ----

    private void guard(org.bukkit.event.Cancellable e, Player p, Block b) {
        if (!canBuild(p, b.getLocation())) {
            e.setCancelled(true);
            p.sendActionBar(Txt.mm("<red>To nie twoja wyspa!"));
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void breaking(BlockBreakEvent e) { guard(e, e.getPlayer(), e.getBlock()); }

    @EventHandler(priority = EventPriority.LOW)
    public void placing(BlockPlaceEvent e) { guard(e, e.getPlayer(), e.getBlock()); }

    @EventHandler(priority = EventPriority.LOW)
    public void fill(PlayerBucketFillEvent e) { guard(e, e.getPlayer(), e.getBlock()); }

    @EventHandler(priority = EventPriority.LOW)
    public void empty(PlayerBucketEmptyEvent e) { guard(e, e.getPlayer(), e.getBlock()); }

    @EventHandler(priority = EventPriority.LOW)
    public void interact(PlayerInteractEvent e) {
        if (e.getClickedBlock() != null) guard(e, e.getPlayer(), e.getClickedBlock());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void entity(PlayerInteractEntityEvent e) { guard(e, e.getPlayer(), e.getRightClicked().getLocation().getBlock()); }

    @EventHandler(priority = EventPriority.LOW)
    public void pickup(PlayerAttemptPickupItemEvent e) { guard(e, e.getPlayer(), e.getItem().getLocation().getBlock()); }

    @EventHandler(priority = EventPriority.LOW)
    public void hit(EntityDamageByEntityEvent e) {
        Entity d = e.getDamager();
        if (d instanceof Projectile pr && pr.getShooter() instanceof Player shooter) d = shooter;
        if (!(d instanceof Player p) || !e.getEntity().getWorld().equals(world)) return;
        if (e.getEntity() instanceof Player) e.setCancelled(true);
        else if (!(e.getEntity() instanceof Monster)) guard(e, p, e.getEntity().getLocation().getBlock());
    }

    @EventHandler(ignoreCancelled = true)
    public void flow(BlockFromToEvent e) {
        if (e.getBlock().getWorld().equals(world)
                && !Objects.equals(idAt(e.getBlock().getLocation()), idAt(e.getToBlock().getLocation()))) e.setCancelled(true);
    }

    @EventHandler
    public void fall(EntityDamageEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.VOID || !(e.getEntity() instanceof Player p)
                || !p.getWorld().equals(world)) return;
        e.setCancelled(true);
        p.setFallDistance(0);
        String id = idOf(p.getUniqueId());
        p.teleport(id != null ? home(id) : plugin.mapa.spawn());
    }
}
