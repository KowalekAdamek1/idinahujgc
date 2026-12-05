package pl.gencash;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

final class Generators implements TabExecutor, Listener {
    private final GenCash plugin;
    private final NamespacedKey genKey, dropKey;
    private long seconds;
    private double boost = 1;
    private long boostUntil;

    Generators(GenCash plugin) {
        this.plugin = plugin;
        genKey = new NamespacedKey(plugin, "generator");
        dropKey = new NamespacedKey(plugin, "drop");
    }

    private ConfigurationSection tiers() { return plugin.getConfig().getConfigurationSection("generatory"); }
    private ConfigurationSection tier(String id) { return tiers().getConfigurationSection(id); }
    private List<String> ids() { return new ArrayList<>(tiers().getKeys(false)); }

    private static String key(Block b) {
        return b.getWorld().getName() + ";" + b.getX() + ";" + b.getY() + ";" + b.getZ();
    }

    boolean isGenerator(Block b) { return plugin.data.gens.contains(key(b)); }

    private static String tag(ItemStack i, NamespacedKey k) {
        if (i == null || !i.hasItemMeta()) return null;
        return i.getItemMeta().getPersistentDataContainer().get(k, PersistentDataType.STRING);
    }

    boolean isPluginItem(ItemStack i) { return tag(i, genKey) != null || tag(i, dropKey) != null || plugin.farming.hoeSize(i) > 0; }

    private static ItemStack mark(ItemStack i, NamespacedKey k, String value) {
        ItemMeta m = i.getItemMeta();
        m.getPersistentDataContainer().set(k, PersistentDataType.STRING, value);
        i.setItemMeta(m);
        return i;
    }

    ItemStack generatorItem(String id, int amount) {
        ConfigurationSection t = tier(id);
        ItemStack i = Txt.icon(Material.valueOf(t.getString("blok")), t.getString("nazwa") + " generator",
                "<gray>Drop co <white>" + t.getInt("czas") + "s",
                "<gray>Wartość dropu: <green>" + Txt.money(t.getDouble("wartosc")) + "$",
                "", "<yellow>Postaw na wyspie", "<dark_gray>Shift+PPM ulepsz • Shift+LPM zabierz");
        i.setAmount(amount);
        return mark(i, genKey, id);
    }

    private ItemStack dropItem(String id) {
        ConfigurationSection t = tier(id);
        return mark(Txt.icon(Material.valueOf(t.getString("drop")), t.getString("nazwa") + " urobek",
                "<gray>Sprzedaj: <yellow>/sprzedaj"), dropKey, id);
    }

    /** Oddaje generator właścicielowi; offline dostanie go przy wejściu. */
    private void giveBack(UUID owner, String id) {
        if (tier(id) == null) return;
        Player p = Bukkit.getPlayer(owner);
        if (p != null) { Txt.give(p, generatorItem(id, 1)); return; }
        List<String> list = plugin.data.player(owner).getStringList("zwrot");
        list.add(id);
        plugin.data.player(owner).set("zwrot", list);
    }

    int count(UUID owner) {
        int n = 0;
        for (String k : plugin.data.gens.getKeys(false))
            if (owner.toString().equals(plugin.data.gens.getString(k + ".wlasciciel"))) n++;
        return n;
    }

    /** Usuwa generatory z wyspy; only == null oznacza wszystkich właścicieli. */
    void removeFromIsland(String island, UUID only) {
        for (String k : new ArrayList<>(plugin.data.gens.getKeys(false))) {
            Location l = parse(k);
            if (l == null || !island.equals(plugin.islands.idAt(l))) continue;
            UUID owner = UUID.fromString(plugin.data.gens.getString(k + ".wlasciciel"));
            if (only != null && !only.equals(owner)) continue;
            giveBack(owner, plugin.data.gens.getString(k + ".typ"));
            l.getBlock().setType(Material.AIR);
            plugin.data.gens.set(k, null);
        }
        plugin.data.saveAll();
    }

    private Location parse(String k) {
        String[] s = k.split(";");
        World w = Bukkit.getWorld(s[0]);
        return w == null ? null : new Location(w, Integer.parseInt(s[1]), Integer.parseInt(s[2]), Integer.parseInt(s[3]));
    }

    void tick() {
        seconds++;
        for (String k : plugin.data.gens.getKeys(false)) {
            String id = plugin.data.gens.getString(k + ".typ");
            ConfigurationSection t = id == null ? null : tier(id);
            if (t == null || seconds % Math.max(1, t.getInt("czas")) != 0) continue;
            if (Bukkit.getPlayer(UUID.fromString(plugin.data.gens.getString(k + ".wlasciciel"))) == null) continue;
            Location l = parse(k);
            if (l == null || !l.getWorld().isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)) continue;
            Location top = l.clone().add(0.5, 1.2, 0.5);
            int lying = top.getNearbyEntitiesByType(Item.class, 1.0).stream()
                    .mapToInt(i -> i.getItemStack().getAmount()).sum();
            if (lying >= plugin.getConfig().getInt("max-przedmiotow-pod-generatorem")) continue;
            Item item = l.getWorld().dropItem(top, dropItem(id));
            item.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
        }
    }

    double sell(Player p, boolean handOnly) {
        double total = 0;
        ItemStack[] inv = p.getInventory().getStorageContents();
        int held = p.getInventory().getHeldItemSlot();
        for (int i = 0; i < inv.length; i++) {
            if (handOnly && i != held) continue;
            String id = tag(inv[i], dropKey);
            if (id == null || tier(id) == null) continue;
            total += tier(id).getDouble("wartosc") * inv[i].getAmount();
            inv[i] = null;
        }
        if (total == 0) return 0;
        p.getInventory().setStorageContents(inv);
        total *= plugin.ranks.info(p.getUniqueId()).getDouble("mnoznik", 1)
                * (System.currentTimeMillis() < boostUntil ? boost : 1);
        plugin.eco.add(p.getUniqueId(), "kasa", total);
        p.sendActionBar(Txt.mm("<green><bold>+" + Txt.money(total) + "$"));
        return total;
    }

    void autoSell(Player p) {
        if (plugin.data.player(p.getUniqueId()).getBoolean("autosprzedaz")
                && p.hasPermission("gencash.autosprzedaz")) sell(p, false);
    }

    void shop(Player p) {
        Menu m = new Menu(4, "<dark_aqua><bold>Sklep z generatorami");
        int slot = 9;
        for (String id : ids()) {
            if (slot > 26) break;
            ConfigurationSection t = tier(id);
            m.set(slot++, Txt.icon(Material.valueOf(t.getString("blok")), t.getString("nazwa") + " generator",
                    "<gray>Cena: <green>" + Txt.money(t.getDouble("cena")) + "$",
                    "<gray>Drop: <white>" + Txt.money(t.getDouble("wartosc")) + "$ co " + t.getInt("czas") + "s",
                    "<yellow>▶ Kup 1 sztukę"), () -> {
                if (!plugin.eco.take(p.getUniqueId(), "kasa", t.getDouble("cena"))) Txt.error(p, "Za mało kasy.");
                else {
                    Txt.give(p, generatorItem(id, 1));
                    Txt.send(p, "Kupiono: " + t.getString("nazwa") + " generator");
                    shop(p);
                }
            });
        }
        m.set(31, Txt.icon(Material.BOOK, "<yellow>Twoje generatory",
                "<white>" + count(p.getUniqueId()) + "<gray> / "
                        + plugin.ranks.info(p.getUniqueId()).getInt("limit-generatorow"),
                "<gray>Kasa: <green>" + Txt.money(plugin.eco.get(p.getUniqueId(), "kasa")) + "$"), null);
        m.open(p);
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (c.getName().equals("genadm")) {
            if (a.length >= 3 && a[0].equalsIgnoreCase("daj")) {
                Player t = Bukkit.getPlayerExact(a[1]);
                if (t == null || !tiers().contains(a[2])) { Txt.error(s, "Zły gracz lub typ."); return true; }
                int n = a.length > 3 && a[3].matches("\\d{1,3}") ? Math.max(1, Integer.parseInt(a[3])) : 1;
                Txt.give(t, generatorItem(a[2], n));
                Txt.send(s, "Dano " + n + "x " + a[2]);
            } else if (a.length == 3 && a[0].equalsIgnoreCase("event")) {
                double v = Txt.amount(a[1]);
                long time = Txt.duration(a[2]);
                if (v < 1 || v > 10 || time < 0) { Txt.error(s, "Użycie: /genadm event <1-10> <czas>"); return true; }
                boost = v;
                boostUntil = System.currentTimeMillis() + time;
                Bukkit.broadcast(Txt.mm(Txt.PREFIX + "<gold><bold>EVENT! Sprzedaż x" + v + " przez " + Txt.left(time)));
            } else if (a.length == 2 && a[0].equalsIgnoreCase("wyczysc")) {
                UUID id = plugin.data.find(a[1]);
                if (id == null) { Txt.error(s, "Nie znaleziono gracza."); return true; }
                int n = 0;
                for (String k : new ArrayList<>(plugin.data.gens.getKeys(false))) {
                    if (!id.toString().equals(plugin.data.gens.getString(k + ".wlasciciel"))) continue;
                    Location l = parse(k);
                    if (l != null) l.getBlock().setType(Material.AIR);
                    giveBack(id, plugin.data.gens.getString(k + ".typ"));
                    plugin.data.gens.set(k, null);
                    n++;
                }
                plugin.data.saveAll();
                Txt.send(s, "Zdjęto i zwrócono generatorów: " + n);
            } else return false;
            return true;
        }
        if (!(s instanceof Player p)) { Txt.error(s, "Tylko dla graczy."); return true; }
        switch (c.getName()) {
            case "generatory" -> shop(p);
            case "sprzedaj" -> {
                double got = sell(p, a.length > 0 && a[0].equalsIgnoreCase("reka"));
                if (got == 0) Txt.error(p, "Nie masz urobku z generatorów.");
                else Txt.send(p, "Sprzedano za <green>" + Txt.money(got) + "$");
            }
            case "autosprzedaz" -> {
                boolean on = !plugin.data.player(p.getUniqueId()).getBoolean("autosprzedaz");
                plugin.data.player(p.getUniqueId()).set("autosprzedaz", on);
                Txt.send(p, "Autosprzedaż: " + (on ? "<green>włączona" : "<red>wyłączona"));
            }
            default -> { return false; }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (c.getName().equals("sprzedaj")) return a.length == 1 ? Txt.filter(List.of("reka", "wszystko"), a[0]) : List.of();
        if (!c.getName().equals("genadm")) return List.of();
        if (a.length == 1) return Txt.filter(List.of("daj", "event", "wyczysc"), a[0]);
        if (a.length == 2 && !a[0].equals("event")) return Txt.online(a[1]);
        if (a.length == 3 && a[0].equals("daj")) return Txt.filter(ids(), a[2]);
        return List.of();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void place(BlockPlaceEvent e) {
        ItemStack hand = e.getItemInHand();
        if (tag(hand, dropKey) != null) { e.setCancelled(true); return; }
        String id = tag(hand, genKey);
        if (id == null) return;
        Player p = e.getPlayer();
        if (tier(id) == null) { e.setCancelled(true); return; }
        if (plugin.getConfig().getBoolean("generatory-tylko-na-wyspie")
                && !plugin.islands.isMemberAt(p, e.getBlock().getLocation())) {
            e.setCancelled(true);
            Txt.error(p, "Generator postawisz tylko na swojej wyspie.");
            return;
        }
        if (count(p.getUniqueId()) >= plugin.ranks.info(p.getUniqueId()).getInt("limit-generatorow")) {
            e.setCancelled(true);
            Txt.error(p, "Limit generatorów! Wyższa ranga = większy limit: <white>/rangi");
            return;
        }
        plugin.data.gens.set(key(e.getBlock()) + ".wlasciciel", p.getUniqueId().toString());
        plugin.data.gens.set(key(e.getBlock()) + ".typ", id);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void broken(BlockBreakEvent e) {
        if (!isGenerator(e.getBlock())) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        String k = key(e.getBlock());
        if (!p.getUniqueId().toString().equals(plugin.data.gens.getString(k + ".wlasciciel"))
                && !p.hasPermission("gencash.admin")) { Txt.error(p, "To nie twój generator."); return; }
        if (!p.isSneaking()) { Txt.send(p, "Kucnij i zniszcz, aby zabrać generator."); return; }
        giveBack(UUID.fromString(plugin.data.gens.getString(k + ".wlasciciel")), plugin.data.gens.getString(k + ".typ"));
        plugin.data.gens.set(k, null);
        e.getBlock().setType(Material.AIR);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void upgrade(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND) return;
        Block b = e.getClickedBlock();
        if (b == null || !isGenerator(b) || !e.getPlayer().isSneaking()) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        String k = key(b);
        if (!p.getUniqueId().toString().equals(plugin.data.gens.getString(k + ".wlasciciel"))) {
            Txt.error(p, "To nie twój generator.");
            return;
        }
        List<String> ids = ids();
        int at = ids.indexOf(plugin.data.gens.getString(k + ".typ"));
        if (at < 0 || at + 1 >= ids.size()) { Txt.send(p, "To już maksymalny poziom."); return; }
        String next = ids.get(at + 1);
        double cost = Math.max(0, tier(next).getDouble("cena") - tier(ids.get(at)).getDouble("cena"));
        if (!plugin.eco.take(p.getUniqueId(), "kasa", cost)) {
            Txt.error(p, "Ulepszenie kosztuje <white>" + Txt.money(cost) + "$");
            return;
        }
        plugin.data.gens.set(k + ".typ", next);
        b.setType(Material.valueOf(tier(next).getString("blok")));
        p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 0.7f, 1.4f);
        Txt.send(p, "Ulepszono na " + tier(next).getString("nazwa") + " <gray>za <green>" + Txt.money(cost) + "$");
    }

    @EventHandler
    public void join(PlayerJoinEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        List<String> back = plugin.data.player(id).getStringList("zwrot");
        plugin.data.player(id).set("zwrot", null);
        for (String g : back) if (tier(g) != null) Txt.give(e.getPlayer(), generatorItem(g, 1));
    }

    @EventHandler(ignoreCancelled = true)
    public void piston(BlockPistonExtendEvent e) {
        if (e.getBlocks().stream().anyMatch(this::isGenerator)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void retract(BlockPistonRetractEvent e) {
        if (e.getBlocks().stream().anyMatch(this::isGenerator)) e.setCancelled(true);
    }

    @EventHandler
    public void boom(EntityExplodeEvent e) { e.blockList().removeIf(this::isGenerator); }

    @EventHandler
    public void boom(BlockExplodeEvent e) { e.blockList().removeIf(this::isGenerator); }

    @EventHandler(ignoreCancelled = true)
    public void change(EntityChangeBlockEvent e) {
        if (isGenerator(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler
    public void craft(PrepareItemCraftEvent e) {
        for (ItemStack i : e.getInventory().getMatrix())
            if (isPluginItem(i)) { e.getInventory().setResult(null); return; }
    }
}
