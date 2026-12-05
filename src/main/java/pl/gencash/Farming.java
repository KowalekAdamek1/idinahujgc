package pl.gencash;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Farmy, motyki obszarowe, doświadczenie i poziomy. */
final class Farming implements TabExecutor, Listener {
    private final GenCash plugin;
    private final NamespacedKey hoeKey;

    Farming(GenCash plugin) {
        this.plugin = plugin;
        hoeKey = new NamespacedKey(plugin, "motyka");
    }

    private ConfigurationSection farms() { return plugin.getConfig().getConfigurationSection("farmy"); }
    private ConfigurationSection hoes() { return plugin.getConfig().getConfigurationSection("motyki"); }

    double xp(UUID id) { return plugin.data.player(id).getDouble("xp"); }

    /** Przejście z poziomu n na n+1 kosztuje n * xp-na-poziom. */
    private double needed(int level) { return level * Math.max(1, plugin.getConfig().getDouble("xp-na-poziom")); }

    int level(UUID id) {
        double left = xp(id);
        int level = 1;
        while (level < 100 && left >= needed(level)) left -= needed(level++);
        return level;
    }

    private String progress(UUID id) {
        double left = xp(id);
        for (int l = 1; l < level(id); l++) left -= needed(l);
        return level(id) >= 100 ? "MAX" : (int) left + "/" + (int) needed(level(id)) + " xp";
    }

    private void addXp(Player p, double v) {
        int before = level(p.getUniqueId());
        plugin.data.player(p.getUniqueId()).set("xp", xp(p.getUniqueId()) + v);
        int after = level(p.getUniqueId());
        if (after == before) return;
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        Txt.send(p, "<green><bold>AWANS! <gray>Masz poziom <white>" + after);
        for (String k : farms().getKeys(false)) {
            int req = farms().getInt(k + ".poziom");
            if (req > before && req <= after)
                Txt.send(p, "Odblokowano: " + farms().getString(k + ".nazwa") + " <gray>(/farmy)");
        }
    }

    int hoeSize(ItemStack i) {
        if (i == null || !i.hasItemMeta()) return 0;
        Integer v = i.getItemMeta().getPersistentDataContainer().get(hoeKey, PersistentDataType.INTEGER);
        return v == null ? 0 : v;
    }

    private ItemStack hoe(int size) {
        ConfigurationSection h = hoes().getConfigurationSection(String.valueOf(size));
        ItemStack i = Txt.icon(Material.valueOf(h.getString("material")), h.getString("nazwa"),
                "<gray>Zbiera obszar <white>" + size + "x" + size,
                "<gray>Szansa na vPLN przy zamachu: <gold>" + Math.round(h.getDouble("szansa") * 100) + "%",
                "<gray>Wymagany poziom: <white>" + h.getInt("poziom"));
        ItemMeta m = i.getItemMeta();
        m.setUnbreakable(true);
        m.getPersistentDataContainer().set(hoeKey, PersistentDataType.INTEGER, size);
        i.setItemMeta(m);
        return i;
    }

    /** Klucz farmy, na której leży blok, albo null. */
    private String farmAt(Block b) {
        if (!b.getWorld().getName().equals(Mapa.WORLD)) return null;
        for (String k : farms().getKeys(false))
            if (Math.abs(b.getX() - farms().getInt(k + ".x")) <= 10
                    && Math.abs(b.getZ() - farms().getInt(k + ".z")) <= 10) return k;
        return null;
    }

    @EventHandler
    public void harvest(BlockBreakEvent e) {
        Block start = e.getBlock();
        String farm = farmAt(start);
        Player p = e.getPlayer();
        if (farm == null || !(start.getBlockData() instanceof Ageable) || p.getGameMode() == GameMode.CREATIVE) return;
        e.setCancelled(true);
        ConfigurationSection f = farms().getConfigurationSection(farm);
        UUID id = p.getUniqueId();
        if (level(id) < f.getInt("poziom")) {
            p.sendActionBar(Txt.mm("<red>Ta farma wymaga poziomu " + f.getInt("poziom")));
            return;
        }
        int size = hoeSize(p.getInventory().getItemInMainHand());
        ConfigurationSection h = size == 0 ? null : hoes().getConfigurationSection(String.valueOf(size));
        if (h != null && level(id) < h.getInt("poziom")) {
            p.sendActionBar(Txt.mm("<red>Ta motyka wymaga poziomu " + h.getInt("poziom")));
            return;
        }
        int r = h == null ? 0 : size / 2, cut = 0;
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                Block b = start.getRelative(dx, 0, dz);
                if (!farm.equals(farmAt(b)) || !(b.getBlockData() instanceof Ageable crop)
                        || crop.getAge() < crop.getMaximumAge()) continue;
                crop.setAge(0);
                b.setBlockData(crop);
                regrow(b, b.getType());
                cut++;
            }
        if (cut == 0) return;
        double money = cut * plugin.getConfig().getDouble("farma-zaplata") * f.getDouble("mnoznik")
                * plugin.ranks.info(id).getDouble("mnoznik", 1);
        double gained = cut * f.getDouble("xp");
        plugin.eco.add(id, "kasa", money);
        p.giveExp((int) Math.ceil(cut * plugin.getConfig().getDouble("farma-exp-minecraft")));
        addXp(p, gained);
        p.sendActionBar(Txt.mm("<green>+" + Txt.money(money) + "$  <aqua>+" + (int) gained
                + " xp  <gray>poziom " + level(id) + " (" + progress(id) + ")"));
        // jedno losowanie vPLN na zamach, nie na każdą roślinę
        if (h == null) plugin.eco.rollVpln(p, plugin.getConfig().getDouble("vpln-drop.farma-szansa"),
                plugin.getConfig().getDouble("vpln-drop.kwota"));
        else plugin.eco.rollVpln(p, h.getDouble("szansa"), h.getDouble("kwota"));
    }

    private void regrow(Block b, Material type) {
        long delay = Math.max(1, plugin.getConfig().getLong("farma-odrost-sekundy")) * 20;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (b.getType() == type && b.getBlockData() instanceof Ageable crop) {
                crop.setAge(crop.getMaximumAge());
                b.setBlockData(crop, false);
            }
        }, delay);
    }

    private void farmMenu(Player p) {
        int level = level(p.getUniqueId());
        Menu m = new Menu(3, "<dark_green><bold>Farmy <dark_gray>(poziom " + level + ")");
        int slot = 11;
        for (String k : farms().getKeys(false)) {
            if (slot > 17) break;
            ConfigurationSection f = farms().getConfigurationSection(k);
            boolean open = level >= f.getInt("poziom");
            m.set(slot++, Txt.icon(open ? Material.valueOf(f.getString("ikona")) : Material.BARRIER,
                    f.getString("nazwa"),
                    "<gray>Wymagany poziom: <white>" + f.getInt("poziom"),
                    "<gray>XP za roślinę: <aqua>" + f.getDouble("xp"),
                    "<gray>Zarobek: <green>x" + f.getDouble("mnoznik"),
                    open ? "<yellow>▶ Kliknij, aby się przenieść" : "<red>Zablokowana"), !open ? null : () -> {
                World w = Bukkit.getWorld(Mapa.WORLD);
                p.closeInventory();
                if (w != null) p.teleport(new Location(w, f.getInt("x") + 0.5, 101, f.getInt("z") + 0.5));
            });
        }
        m.set(22, Txt.icon(Material.EXPERIENCE_BOTTLE, "<aqua>Twój poziom: " + level,
                "<gray>" + progress(p.getUniqueId())), null);
        m.open(p);
    }

    private void hoeMenu(Player p) {
        Menu m = new Menu(3, "<gold><bold>Sklep z motykami");
        int slot = 10;
        for (String k : hoes().getKeys(false)) {
            if (slot > 16) break;
            int size = Integer.parseInt(k);
            ConfigurationSection h = hoes().getConfigurationSection(k);
            ItemStack icon = hoe(size);
            ItemMeta meta = icon.getItemMeta();
            List<net.kyori.adventure.text.Component> lore = new ArrayList<>(meta.lore());
            lore.add(Txt.item("<gray>Cena: <green>" + Txt.money(h.getDouble("cena")) + "$"));
            meta.lore(lore);
            icon.setItemMeta(meta);
            m.set(slot, icon, () -> {
                UUID id = p.getUniqueId();
                if (level(id) < h.getInt("poziom")) Txt.error(p, "Wymagany poziom " + h.getInt("poziom"));
                else if (!plugin.eco.take(id, "kasa", h.getDouble("cena"))) Txt.error(p, "Za mało kasy.");
                else {
                    Txt.give(p, hoe(size));
                    plugin.data.saveAll();
                    Txt.send(p, "Kupiono: " + h.getString("nazwa"));
                }
            });
            slot += 2;
        }
        m.open(p);
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (c.getName().equals("motykaadm")) {
            Player t = a.length == 2 ? Bukkit.getPlayerExact(a[0]) : null;
            if (t == null || !hoes().contains(a[1])) return false;
            Txt.give(t, hoe(Integer.parseInt(a[1])));
            Txt.send(s, "Dano motykę.");
            return true;
        }
        if (!(s instanceof Player p)) { Txt.error(s, "Tylko dla graczy."); return true; }
        switch (c.getName()) {
            case "farmy" -> farmMenu(p);
            case "motyki" -> hoeMenu(p);
            case "poziom" -> Txt.send(p, "Poziom <white>" + level(p.getUniqueId()) + " <gray>("
                    + progress(p.getUniqueId()) + ")");
            default -> { return false; }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (!c.getName().equals("motykaadm")) return List.of();
        if (a.length == 1) return Txt.online(a[0]);
        return a.length == 2 ? Txt.filter(new ArrayList<>(hoes().getKeys(false)), a[1]) : List.of();
    }
}
