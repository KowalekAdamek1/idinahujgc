package pl.gencash;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.generator.ChunkGenerator;

/** Autorska mapa: latająca wyspa-spawn "Skarbiec", budowana kodem w osobnym świecie. */
final class Mapa implements Listener {
    static final String WORLD = "gencash_spawn";
    private static final int Y = 100, R = 36;
    private final GenCash plugin;
    private World world;

    Mapa(GenCash plugin) {
        this.plugin = plugin;
        world = new WorldCreator(WORLD).generator(new ChunkGenerator() { }).createWorld();
    }

    Location spawn() {
        Location l = plugin.getConfig().getLocation("spawn");
        return l != null ? l : Bukkit.getWorlds().get(0).getSpawnLocation();
    }

    private void set(int x, int y, int z, Material m) {
        world.getBlockAt(x, y, z).setType(m, false);
    }

    void build() {
        // wyspa: okrągły plac z pierścieniami i skalnym spodem
        for (int x = -R; x <= R; x++)
            for (int z = -R; z <= R; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > R) continue;
                Material top;
                if (d <= 3) top = Material.GOLD_BLOCK;
                else if (d <= 14) top = ((int) d % 4 == 0) ? Material.CHISELED_STONE_BRICKS : Material.POLISHED_ANDESITE;
                else if (d <= 16) top = Material.EMERALD_BLOCK;
                else if (Math.abs(x) <= 2 || Math.abs(z) <= 2) top = Material.SMOOTH_SANDSTONE;
                else if (d >= R - 2) top = Material.DEEPSLATE_BRICKS;
                else top = Material.GRASS_BLOCK;
                set(x, Y, z, top);
                int depth = (int) ((R - d) * 0.7) + 2 + Math.floorMod(x * 31 + z * 17, 3);
                for (int i = 1; i <= depth; i++)
                    set(x, Y - i, z, i < 3 ? Material.DIRT
                            : Math.floorMod(x * 7 + i * 13 + z * 11, 29) == 0 ? Material.GOLD_ORE : Material.STONE);
                if (d >= R - 1 && Math.abs(x) > 2 && Math.abs(z) > 2) set(x, Y + 1, z, Material.DEEPSLATE_BRICK_WALL);
            }
        // monumentalna moneta na północy
        for (int x = -7; x <= 7; x++)
            for (int y = -7; y <= 7; y++) {
                double d = Math.sqrt(x * x + y * y);
                if (d > 7.3) continue;
                boolean mark = (Math.abs(x) <= 3 && (y == 4 || y == 0 || y == -4))
                        || (x == -3 && y > 0 && y < 4) || (x == 3 && y < 0 && y > -4) || x == 0 && Math.abs(y) <= 5;
                set(x, Y + 10 + y, -28, mark ? Material.EMERALD_BLOCK : d > 5.8 ? Material.RAW_GOLD_BLOCK : Material.GOLD_BLOCK);
            }
        for (int y = 1; y <= 2; y++) for (int x = -2; x <= 2; x++) set(x, Y + y, -28, Material.QUARTZ_BLOCK);
        // kolumny z latarniami
        for (int i = 0; i < 8; i++) {
            double ang = Math.PI * 2 * i / 8 + Math.PI / 8;
            int x = (int) Math.round(Math.cos(ang) * 18), z = (int) Math.round(Math.sin(ang) * 18);
            for (int y = 1; y <= 6; y++) set(x, Y + y, z, Material.QUARTZ_PILLAR);
            set(x, Y + 7, z, Material.SEA_LANTERN);
            set(x, Y + 8, z, Material.GOLD_BLOCK);
        }
        // drzewa na trawnikach
        for (int sx : new int[]{-1, 1})
            for (int sz : new int[]{-1, 1}) {
                int x = sx * 20, z = sz * 20;
                for (int dx = -3; dx <= 3; dx++)
                    for (int dy = -2; dy <= 3; dy++)
                        for (int dz = -3; dz <= 3; dz++)
                            if (dx * dx + dy * dy + dz * dz <= 10)
                                world.getBlockAt(x + dx, Y + 6 + dy, z + dz)
                                        .setBlockData(Bukkit.createBlockData("minecraft:cherry_leaves[persistent=true]"), false);
                for (int y = 1; y <= 6; y++) set(x, Y + y, z, Material.CHERRY_LOG);
            }
        // napisy (stare usuwamy, żeby się nie dublowały)
        world.getChunkAt(0, 0).load();
        for (int cx = -5; cx <= 5; cx++) for (int cz = -5; cz <= 5; cz++) world.getChunkAt(cx, cz).load();
        world.getEntitiesByClass(TextDisplay.class).stream()
                .filter(t -> t.getScoreboardTags().contains("gencash")).forEach(TextDisplay::remove);
        label(0.5, 6, -9, "<gradient:#00ff87:#ffd700><bold>GENCASH</bold></gradient>\n<gray>Witaj w Skarbcu!", 3f);
        label(10.5, 3, 0.5, "<green><bold>START</bold>\n<yellow>/is stworz", 1.5f);
        label(-9.5, 3, 0.5, "<aqua><bold>ZAROBEK</bold>\n<yellow>/generatory\n/sprzedaj", 1.5f);
        label(0.5, 3, 10.5, "<light_purple><bold>RANGI</bold>\n<yellow>/portfel", 1.5f);

        farm(62, 0, "wheat", 7, "<yellow><bold>FARMA PSZENICY");
        farm(-62, 0, "carrots", 7, "<gold><bold>FARMA MARCHEWEK");
        farm(0, 62, "potatoes", 7, "<#d9b26f><bold>FARMA ZIEMNIAKÓW");
        farm(0, -62, "beetroots", 3, "<red><bold>FARMA BURAKÓW");

        farm(62, 62, "nether_wart", 3, "<dark_red><bold>FARMA BRODAWEK");

        try { // te stałe są oznaczone w nowych wersjach jako do usunięcia
            world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
            world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
            world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        } catch (LinkageError e) {
            plugin.getLogger().warning("Ustaw ręcznie reguły świata spawnu (/gamerule).");
        }
        world.setTime(6000);
        Location s = new Location(world, 0.5, Y + 1, 8.5, 180f, -10f);
        world.setSpawnLocation(s);
        plugin.getConfig().set("spawn", s);
        plugin.saveConfig();
    }

    /** Wyspa 21x21 z uprawami i mostem do głównego placu. */
    private void farm(int ox, int oz, String crop, int age, String title) {
        for (int dx = -10; dx <= 10; dx++)
            for (int dz = -10; dz <= 10; dz++) {
                int x = ox + dx, z = oz + dz;
                for (int i = 1; i <= 4; i++) set(x, Y - i, z, i < 3 ? Material.DIRT : Material.STONE);
                boolean path = Math.abs(dx) <= 1 || Math.abs(dz) <= 1 || Math.abs(dx) >= 9 || Math.abs(dz) >= 9;
                if (path) set(x, Y, z, Material.SMOOTH_SANDSTONE);
                else if (crop.equals("nether_wart")) {
                    set(x, Y, z, Material.SOUL_SAND);
                    world.getBlockAt(x, Y + 1, z).setBlockData(
                            Bukkit.createBlockData("minecraft:nether_wart[age=" + age + "]"), false);
                }
                else if (Math.abs(dz) == 5) set(x, Y, z, Material.WATER);
                else {
                    world.getBlockAt(x, Y, z).setBlockData(
                            Bukkit.createBlockData("minecraft:farmland[moisture=7]"), false);
                    world.getBlockAt(x, Y + 1, z).setBlockData(
                            Bukkit.createBlockData("minecraft:" + crop + "[age=" + age + "]"), false);
                }
                boolean edge = Math.abs(dx) == 10 || Math.abs(dz) == 10;
                if (edge && Math.abs(dx) > 2 && Math.abs(dz) > 2) set(x, Y + 1, z, Material.OAK_FENCE);
            }
        if (ox == 0 || oz == 0) for (int step = R - 1; step <= 52; step++)
            for (int side = -2; side <= 2; side++) {
                int x = Integer.signum(ox) * step + (ox == 0 ? side : 0);
                int z = Integer.signum(oz) * step + (oz == 0 ? side : 0);
                set(x, Y, z, Material.SPRUCE_PLANKS);
                if (Math.abs(side) == 2) set(x, Y + 1, z, Material.SPRUCE_FENCE);
            }
        label(ox + 0.5, 4, oz + 0.5, title + "\n<gray>Zbieraj i zdobywaj poziomy: /farmy", 1.5f);
    }

    @EventHandler
    public void trample(PlayerInteractEvent e) {
        if (e.getAction() == Action.PHYSICAL && e.getClickedBlock() != null
                && e.getClickedBlock().getWorld().equals(world)) e.setCancelled(true);
    }

    private void label(double x, double y, double z, String text, float scale) {
        world.spawn(new Location(world, x, Y + y, z), TextDisplay.class, t -> {
            t.text(Txt.mm(text));
            t.setBillboard(Display.Billboard.CENTER);
            var tr = t.getTransformation();
            tr.getScale().set(scale, scale, scale);
            t.setTransformation(tr);
            t.addScoreboardTag("gencash");
        });
    }

    private void guard(Cancellable e, Player p, Block b) {
        if (b.getWorld().equals(world) && !p.hasPermission("gencash.admin")) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void breaking(BlockBreakEvent e) { guard(e, e.getPlayer(), e.getBlock()); }

    @EventHandler(priority = EventPriority.LOW)
    public void placing(BlockPlaceEvent e) { guard(e, e.getPlayer(), e.getBlock()); }

    @EventHandler(priority = EventPriority.LOW)
    public void fill(PlayerBucketFillEvent e) { guard(e, e.getPlayer(), e.getBlock()); }

    @EventHandler(priority = EventPriority.LOW)
    public void empty(PlayerBucketEmptyEvent e) { guard(e, e.getPlayer(), e.getBlock()); }

    @EventHandler
    public void damage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !p.getWorld().equals(world)) return;
        e.setCancelled(true);
        if (e.getCause() == EntityDamageEvent.DamageCause.VOID) {
            p.setFallDistance(0);
            p.teleport(spawn());
        }
    }

    @EventHandler
    public void boom(EntityExplodeEvent e) {
        if (e.getLocation().getWorld().equals(world)) e.blockList().clear();
    }

    @EventHandler
    public void mobs(CreatureSpawnEvent e) {
        if (e.getLocation().getWorld().equals(world)
                && e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.NATURAL) e.setCancelled(true);
    }
}
