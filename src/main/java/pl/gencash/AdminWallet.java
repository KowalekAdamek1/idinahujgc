package pl.gencash;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Panel admina w /portfel: dodawanie vPLN sobie i graczom online. */
final class AdminWallet {
    private final GenCash plugin;

    AdminWallet(GenCash plugin) { this.plugin = plugin; }

    void players(Player admin, int page) {
        if (!admin.hasPermission("gencash.admin")) return;
        List<Player> list = new ArrayList<>(Bukkit.getOnlinePlayers());
        list.remove(admin);
        list.add(0, admin);
        int at = Math.max(0, Math.min(page, (list.size() - 1) / 45));
        Menu m = new Menu(6, "<red><bold>Admin: wybierz gracza");
        for (int i = 0; i < 45 && at * 45 + i < list.size(); i++) {
            Player t = list.get(at * 45 + i);
            ItemStack head = Txt.icon(Material.PLAYER_HEAD, "<yellow>" + t.getName(),
                    "<gray>vPLN: <gold>" + String.format("%.2f", plugin.eco.get(t.getUniqueId(), "portfel")));
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            meta.setOwningPlayer(t);
            head.setItemMeta(meta);
            UUID id = t.getUniqueId();
            m.set(i, head, () -> amounts(admin, id));
        }
        if (at > 0) m.set(45, Txt.icon(Material.ARROW, "<gray>Poprzednia"), () -> players(admin, at - 1));
        if ((at + 1) * 45 < list.size()) m.set(53, Txt.icon(Material.ARROW, "<gray>Następna"), () -> players(admin, at + 1));
        m.set(49, Txt.icon(Material.BARRIER, "<gray>« Powrót"), () -> plugin.eco.walletMenu(admin));
        m.open(admin);
    }

    private void amounts(Player admin, UUID id) {
        if (!admin.hasPermission("gencash.admin")) return;
        Menu m = new Menu(4, "<red>vPLN: " + plugin.data.name(id));
        double[] values = {1, 5, 10, 25, 50, 100, 500};
        for (int i = 0; i < values.length; i++) {
            double v = values[i];
            m.set(10 + i, Txt.icon(Material.LIME_DYE, "<green>+" + (int) v + " vPLN"), () -> change(admin, id, v));
            m.set(19 + i, Txt.icon(Material.RED_DYE, "<red>-" + (int) v + " vPLN"), () -> change(admin, id, -v));
        }
        m.set(4, Txt.icon(Material.SUNFLOWER, "<gold>" + String.format("%.2f", plugin.eco.get(id, "portfel")) + " vPLN"), null);
        m.set(31, Txt.icon(Material.BARRIER, "<gray>« Powrót"), () -> players(admin, 0));
        m.open(admin);
    }

    private void change(Player admin, UUID id, double v) {
        if (!admin.hasPermission("gencash.admin")) return;
        plugin.eco.add(id, "portfel", v);
        plugin.data.saveAll();
        plugin.getLogger().info(admin.getName() + " zmienił vPLN gracza " + plugin.data.name(id) + " o " + v);
        amounts(admin, id);
    }
}
