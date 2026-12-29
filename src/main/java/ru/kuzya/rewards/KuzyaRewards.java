package ru.kuzya.rewards;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Statistic;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

/** Награды за время на сервере: 1, 2, 5, 10, 20, 50, 100, 200, 500, 1000 часов. */
public final class KuzyaRewards extends JavaPlugin implements Listener, CommandExecutor {
    private static final class Holder implements InventoryHolder {
        final List<String> ids = new ArrayList<>();
        Inventory inv;

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final Map<UUID, Set<String>> claimed = new HashMap<>();
    private final Set<UUID> notified = new HashSet<>();
    private File file;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        file = new File(getDataFolder(), "claimed.yml");
        load();
        Bukkit.getPluginManager().registerEvents(this, this);
        if (getCommand("rewards") != null) getCommand("rewards").setExecutor(this);
        Bukkit.getScheduler().runTaskTimer(this, this::notifyTick, 20L * 60, 20L * 60);
        getLogger().info("KuzyaRewards включён.");
    }

    @Override
    public void onDisable() {
        save();
    }

    private double hours(Player p) {
        return p.getStatistic(Statistic.PLAY_ONE_MINUTE) / 72000.0;
    }

    private ConfigurationSection tiers() {
        return getConfig().getConfigurationSection("tiers");
    }

    private void notifyTick() {
        ConfigurationSection ts = tiers();
        if (ts == null) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (notified.contains(p.getUniqueId())) continue;
            double h = hours(p);
            Set<String> got = claimed.getOrDefault(p.getUniqueId(), Set.of());
            for (String id : ts.getKeys(false)) {
                if (!got.contains(id) && h >= ts.getDouble(id + ".hours")) {
                    notified.add(p.getUniqueId());
                    p.sendMessage(T.m("&6&l🎁 &fТебе доступна награда за время на сервере! ")
                            .append(T.m("&a&l[ЗАБРАТЬ]").clickEvent(ClickEvent.runCommand("/rewards"))));
                    break;
                }
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        notified.remove(e.getPlayer().getUniqueId());
    }

    // ---------- Меню ----------

    private ItemStack item(Material m, String name, List<String> lore) {
        ItemStack i = new ItemStack(m);
        ItemMeta mt = i.getItemMeta();
        mt.displayName(T.c(name));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(T.c(s));
        mt.lore(l);
        i.setItemMeta(mt);
        return i;
    }

    private void open(Player p) {
        ConfigurationSection ts = tiers();
        Holder h = new Holder();
        Inventory inv = Bukkit.createInventory(h, 36, T.m("&8Награды за время игры"));
        h.inv = inv;
        for (int i = 0; i < 36; i++) inv.setItem(i, item(Material.GRAY_STAINED_GLASS_PANE, " ", List.of()));
        double hrs = hours(p);
        Set<String> got = claimed.getOrDefault(p.getUniqueId(), Set.of());
        int[] slots = {10, 11, 12, 13, 14, 19, 20, 21, 22, 23, 15, 16, 24, 25};
        int idx = 0;
        if (ts != null) {
            for (String id : ts.getKeys(false)) {
                if (idx >= slots.length) break;
                double need = ts.getDouble(id + ".hours");
                Material m = Material.matchMaterial(ts.getString(id + ".icon", "CHEST"));
                if (m == null) m = Material.CHEST;
                List<String> lore = new ArrayList<>();
                for (String d : ts.getStringList(id + ".desc")) lore.add("&7" + d);
                lore.add("");
                String name = ts.getString(id + ".name", id);
                ItemStack it;
                if (got.contains(id)) {
                    lore.add("&8Получено");
                    it = item(Material.MINECART, "&8" + name + " &7(получено)", lore);
                } else if (hrs >= need) {
                    lore.add("&aДоступно! &eКлик — забрать");
                    it = item(m, "&a" + name, lore);
                    ItemMeta mt = it.getItemMeta();
                    mt.setEnchantmentGlintOverride(true);
                    it.setItemMeta(mt);
                } else {
                    lore.add("&cЕщё играть: &f" + String.format(java.util.Locale.US, "%.1f", need - hrs) + " ч");
                    it = item(Material.BARRIER, "&c" + name, lore);
                }
                h.ids.add(id);
                inv.setItem(slots[idx++], it);
            }
        }
        inv.setItem(31, item(Material.CLOCK, "&eТвоё время на сервере", List.of("&f" + String.format(java.util.Locale.US, "%.1f", hrs) + " ч")));
        p.openInventory(inv);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        int[] slots = {10, 11, 12, 13, 14, 19, 20, 21, 22, 23, 15, 16, 24, 25};
        int idx = -1;
        for (int i = 0; i < slots.length; i++) if (slots[i] == e.getRawSlot()) idx = i;
        if (idx < 0 || idx >= h.ids.size()) return;
        claim(p, h.ids.get(idx));
        open(p);
    }

    private void claim(Player p, String id) {
        ConfigurationSection ts = tiers();
        if (ts == null || !ts.contains(id)) return;
        Set<String> got = claimed.computeIfAbsent(p.getUniqueId(), k -> new HashSet<>());
        if (got.contains(id)) return;
        if (hours(p) < ts.getDouble(id + ".hours")) {
            p.sendMessage(T.m("&cЕщё рано."));
            return;
        }
        got.add(id);
        save();
        for (String c : ts.getStringList(id + ".commands")) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c.replace("%player%", p.getName()));
        }
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        p.sendMessage(T.m("&a&l🎁 Награда получена: &f" + ts.getString(id + ".name", id)));
        if (ts.getBoolean(id + ".broadcast", false)) {
            Bukkit.broadcast(T.m("&6&l★ &e" + p.getName() + " &fнаиграл &d" + ts.getString(id + ".name", id) + " &fи получил особый приз!"));
        }
    }

    // ---------- Файл ----------

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("claimed");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            try {
                claimed.put(UUID.fromString(k), new HashSet<>(s.getStringList(k)));
            } catch (IllegalArgumentException ignored) {
                // пропускаем
            }
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, Set<String>> e : claimed.entrySet()) y.set("claimed." + e.getKey(), new ArrayList<>(e.getValue()));
        try {
            getDataFolder().mkdirs();
            y.save(file);
        } catch (IOException ex) {
            getLogger().severe("Не удалось сохранить claimed.yml: " + ex.getMessage());
        }
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) {
            s.sendMessage("Только для игроков.");
            return true;
        }
        open(p);
        return true;
    }
}
