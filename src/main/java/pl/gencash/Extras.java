package pl.gencash;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.event.block.BlockPlaceEvent;

import java.util.List;
import java.util.UUID;

final class Extras implements TabExecutor, Listener {
    private final GenCash plugin;

    Extras(GenCash plugin) { this.plugin = plugin; }

    private int ticks;

    void tick() {
        boolean minute = ++ticks % 30 == 0; // tick co 2 s
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (minute && plugin.gens.count(p.getUniqueId()) > 0) plugin.eco.rollVpln(p,
                    plugin.getConfig().getDouble("vpln-drop.generator-szansa"),
                    plugin.getConfig().getDouble("vpln-drop.kwota"));
            plugin.ranks.checkExpiry(p);
            plugin.gens.autoSell(p);
            board(p);
        }
    }

    private void board(Player p) {
        UUID id = p.getUniqueId();
        Scoreboard b = p.getScoreboard();
        Objective o = b.getObjective("gencash");
        if (o == null) { // tworzymy raz, potem tylko podmieniamy tekst (bez migania)
            b = Bukkit.getScoreboardManager().getNewScoreboard();
            o = b.registerNewObjective("gencash", Criteria.DUMMY,
                    Txt.mm("<gradient:#00ff87:#ffd700><bold>GENCASH"));
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            p.setScoreboard(b);
        }
        List<String> lines = List.of(" ",
                "<gray>Ranga: " + plugin.ranks.display(id),
                "<gray>Poziom: <aqua>" + plugin.farming.level(id),
                "<gray>Kasa: <green>" + Txt.money(plugin.eco.get(id, "kasa")) + "$",
                "<gray>vPLN: <gold>" + String.format("%.2f", plugin.eco.get(id, "portfel")),
                "<gray>Generatory: <aqua>" + plugin.gens.count(id) + "/"
                        + plugin.ranks.info(id).getInt("limit-generatorow"),
                "<gray>Online: <white>" + Bukkit.getOnlinePlayers().size(),
                "  ",
                "<yellow>" + plugin.getConfig().getString("sklep-www"));
        for (int i = 0; i < lines.size(); i++) {
            var score = o.getScore("linia" + i);
            Component text = Txt.mm(lines.get(i));
            score.customName(text);
            score.setScore(lines.size() - i);
        }
    }

    private boolean cooldown(Player p, String key, long ms) {
        long next = plugin.data.player(p.getUniqueId()).getLong("cd." + key);
        if (next > System.currentTimeMillis()) {
            Txt.error(p, "Poczekaj jeszcze " + Txt.left(next - System.currentTimeMillis()));
            return true;
        }
        plugin.data.player(p.getUniqueId()).set("cd." + key, System.currentTimeMillis() + ms);
        return false;
    }

    /** Stawia blok z ręki pod nogami gracza. */
    private void underlay(Player p) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        Block target = p.getLocation().getBlock().getRelative(BlockFace.DOWN);
        Material m = hand.getType();
        if (!m.isBlock() || !m.isSolid() || !m.isOccluding() || plugin.gens.isPluginItem(hand) || hand.hasItemMeta()) {
            Txt.error(p, "Trzymaj w ręce zwykły pełny blok.");
            return;
        }
        if (!target.isReplaceable()) { Txt.error(p, "Pod tobą już coś jest."); return; }
        if (!plugin.islands.canBuild(p, target.getLocation())) { Txt.error(p, "Nie możesz tu budować."); return; }
        var before = target.getState();
        target.setType(m);
        // zdarzenie, żeby pluginy ochronne (np. WorldGuard) mogły zablokować
        BlockPlaceEvent e = new BlockPlaceEvent(target, before, target.getRelative(BlockFace.DOWN),
                hand, p, true, EquipmentSlot.HAND);
        Bukkit.getPluginManager().callEvent(e);
        if (e.isCancelled() || !e.canBuild()) { before.update(true, false); return; }
        if (p.getGameMode() != GameMode.CREATIVE) hand.setAmount(hand.getAmount() - 1);
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (c.getName().equals("gencash")) {
            if (a.length != 1) return false;
            if (a[0].equalsIgnoreCase("reload")) {
                plugin.reloadConfig();
                Bukkit.getOnlinePlayers().forEach(plugin.ranks::apply);
                Txt.send(s, "<green>Przeładowano config.");
            } else if (a[0].equalsIgnoreCase("zapisz")) {
                plugin.data.saveAll();
                Txt.send(s, "<green>Zapisano dane.");
            } else if (a[0].equalsIgnoreCase("mapa")) {
                plugin.mapa.build();
                Txt.send(s, "<green>Zbudowano mapę spawnu. Wpisz /spawn");
            } else return false;
            return true;
        }
        if (c.getName().equals("pomoc")) {
            for (String l : List.of("<gold><bold>✦ Komendy GenCash ✦",
                    "<yellow>/is <gray>wyspa  <yellow>/generatory <gray>sklep  <yellow>/sprzedaj <gray>urobek",
                    "<yellow>/portfel /rangi <gray>vPLN i rangi",
                    "<yellow>/kasa /przelej /topka /dzienna",
                    "<yellow>/farmy /motyki /poziom <gray>farmienie",
                    "<yellow>/podloz <gray>blok pod nogi  <yellow>/spawn",
                    "<light_purple>Rangi: /wb /ec /czapka /kit /nakarm /ulecz /autosprzedaz /latanie"))
                s.sendMessage(Txt.mm(l));
            return true;
        }
        if (!(s instanceof Player p)) { Txt.error(s, "Tylko dla graczy."); return true; }
        switch (c.getName()) {
            case "podloz" -> underlay(p);
            case "spawn" -> {
                p.teleport(plugin.mapa.spawn());
            }
            case "setspawn" -> {
                plugin.getConfig().set("spawn", p.getLocation());
                plugin.saveConfig();
                Txt.send(p, "Ustawiono spawn.");
            }
            case "latanie" -> {
                boolean on = !p.getAllowFlight();
                p.setAllowFlight(on);
                if (!on) p.setFlying(false);
                Txt.send(p, "Latanie: " + (on ? "<green>włączone" : "<red>wyłączone"));
            }
            case "wb" -> p.openWorkbench(null, true);
            case "ec" -> p.openInventory(p.getEnderChest());
            case "ulecz" -> {
                if (cooldown(p, "ulecz", 120_000)) return true;
                p.setHealth(p.getMaxHealth());
                p.setFireTicks(0);
                Txt.send(p, "Uleczono.");
            }
            case "nakarm" -> {
                if (cooldown(p, "nakarm", 60_000)) return true;
                p.setFoodLevel(20);
                p.setSaturation(20);
                Txt.send(p, "Nakarmiono.");
            }
            case "czapka" -> {
                ItemStack hand = p.getInventory().getItemInMainHand();
                ItemStack head = p.getInventory().getHelmet();
                if (hand.getType().isAir() || hand.getAmount() != 1) { Txt.error(p, "Weź jeden przedmiot do ręki."); return true; }
                if (head != null && head.containsEnchantment(org.bukkit.enchantments.Enchantment.BINDING_CURSE)) return true;
                p.getInventory().setHelmet(hand);
                p.getInventory().setItemInMainHand(head);
            }
            case "kit" -> {
                if (cooldown(p, "kit", 86_400_000L)) return true;
                Txt.give(p, new ItemStack(Material.COOKED_BEEF, 32));
                Txt.give(p, new ItemStack(Material.IRON_PICKAXE));
                Txt.give(p, new ItemStack(Material.OAK_LOG, 32));
                Txt.send(p, "Odebrano kit.");
            }
            case "dzienna" -> {
                if (cooldown(p, "dzienna", 86_400_000L)) return true;
                double v = plugin.ranks.info(p.getUniqueId()).getDouble("dzienna");
                plugin.eco.add(p.getUniqueId(), "kasa", v);
                Txt.send(p, "Nagroda dzienna: <green>" + Txt.money(v) + "$");
            }
            default -> { return false; }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        return c.getName().equals("gencash") && a.length == 1 ? Txt.filter(List.of("reload", "zapisz", "mapa"), a[0]) : List.of();
    }
}
