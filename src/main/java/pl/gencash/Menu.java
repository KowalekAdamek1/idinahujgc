package pl.gencash;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;

final class Menu implements InventoryHolder {
    private final Inventory inv;
    private final Map<Integer, Runnable> actions = new HashMap<>();

    Menu(int rows, String title) {
        inv = Bukkit.createInventory(this, rows * 9, Txt.mm(title));
        ItemStack pane = Txt.icon(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < rows * 9; i++) inv.setItem(i, pane);
    }

    Menu set(int slot, ItemStack item, Runnable action) {
        inv.setItem(slot, item);
        if (action != null) actions.put(slot, action);
        return this;
    }

    void open(Player p) { p.openInventory(inv); }

    @Override
    public Inventory getInventory() { return inv; }

    static final class Events implements Listener {
        @EventHandler
        public void click(InventoryClickEvent e) {
            if (!(e.getView().getTopInventory().getHolder() instanceof Menu m)) return;
            e.setCancelled(true);
            if (e.getClickedInventory() != m.inv) return;
            Runnable r = m.actions.get(e.getSlot());
            // akcja w następnym ticku, bo nie wolno otwierać GUI w trakcie kliknięcia
            if (r != null) Bukkit.getScheduler().runTask(JavaPlugin.getPlugin(GenCash.class), () -> {
                if (e.getWhoClicked().getOpenInventory().getTopInventory().getHolder() == m) r.run();
            });
        }

        @EventHandler
        public void drag(InventoryDragEvent e) {
            if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
        }
    }
}
