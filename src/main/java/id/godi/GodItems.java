package id.godi;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class GodItems extends JavaPlugin implements TabExecutor {

    public static final List<String> IDS = List.of("spear", "mace", "helmet", "chestplate", "leggings", "boots");

    private NamespacedKey idKey;
    private File dataFile;
    private YamlConfiguration data;
    private final List<NamespacedKey> recipeKeys = new ArrayList<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        idKey = new NamespacedKey(this, "god_item");
        dataFile = new File(getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
        registerRecipes();
        Bukkit.getPluginManager().registerEvents(new GodListener(this), this);
        getCommand("goditems").setExecutor(this);
        getCommand("goditems").setTabCompleter(this);
    }

    @Override
    public void onDisable() {
        for (NamespacedKey k : recipeKeys) Bukkit.removeRecipe(k);
    }

    public String idOf(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
    }

    public ItemStack create(String id) {
        return switch (id) {
            case "spear" -> enchant(build(id, Material.TRIDENT, "§6§lGod Spear",
                    "§7Right click: §eGod Dash", "§7Dash forward and smash through enemies"),
                    Enchantment.SHARPNESS, 10);
            case "mace" -> enchant(build(id, Material.MACE, "§6§lGod Mace",
                    "§7Right click: §eEarthquake Slam", "§7Leap up, dive down and shake the ground"),
                    Enchantment.DENSITY, 10);
            case "helmet" -> enchant(build(id, Material.NETHERITE_HELMET, "§6§lGod Helmet",
                    "§7Wear all 4 God pieces for the set bonus:", "§7Resistance II, Fire Resistance,", "§7Regeneration I and Speed I"),
                    Enchantment.PROTECTION, 8);
            case "chestplate" -> enchant(build(id, Material.NETHERITE_CHESTPLATE, "§6§lGod Chestplate",
                    "§7Wear all 4 God pieces for the set bonus:", "§7Resistance II, Fire Resistance,", "§7Regeneration I and Speed I"),
                    Enchantment.PROTECTION, 8);
            case "leggings" -> enchant(build(id, Material.NETHERITE_LEGGINGS, "§6§lGod Leggings",
                    "§7Wear all 4 God pieces for the set bonus:", "§7Resistance II, Fire Resistance,", "§7Regeneration I and Speed I"),
                    Enchantment.PROTECTION, 8);
            case "boots" -> enchant(enchant(build(id, Material.NETHERITE_BOOTS, "§6§lGod Boots",
                    "§7Wear all 4 God pieces for the set bonus:", "§7Resistance II, Fire Resistance,", "§7Regeneration I and Speed I"),
                    Enchantment.PROTECTION, 8), Enchantment.FEATHER_FALLING, 10);
            default -> null;
        };
    }

    private ItemStack build(String id, Material m, String name, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(name);
        List<String> l = new ArrayList<>(Arrays.asList(lore));
        l.add("");
        l.add("§8Only one exists on this server");
        meta.setLore(l);
        meta.setUnbreakable(true);
        meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, id);
        it.setItemMeta(meta);
        return it;
    }

    private ItemStack enchant(ItemStack it, Enchantment e, int level) {
        it.addUnsafeEnchantment(e, level);
        return it;
    }

    public boolean isCrafted(String id) {
        return data.contains("crafted." + id);
    }

    public void markCrafted(String id, String by) {
        data.set("crafted." + id, by);
        saveData();
    }

    private void resetCrafted(String id) {
        data.set("crafted." + id, null);
        saveData();
    }

    private void saveData() {
        try {
            data.save(dataFile);
        } catch (IOException e) {
            getLogger().warning("Could not save data.yml: " + e.getMessage());
        }
    }

    private void registerRecipes() {
        for (String id : IDS) {
            ConfigurationSection s = getConfig().getConfigurationSection("recipes." + id);
            if (s == null) continue;
            try {
                NamespacedKey key = new NamespacedKey(this, "god_" + id);
                ShapedRecipe r = new ShapedRecipe(key, create(id));
                r.shape(s.getStringList("shape").toArray(new String[0]));
                ConfigurationSection ing = s.getConfigurationSection("ingredients");
                for (String k : ing.getKeys(false)) {
                    Material m = Material.matchMaterial(ing.getString(k, ""));
                    if (m == null) throw new IllegalArgumentException("unknown material " + ing.getString(k));
                    r.setIngredient(k.charAt(0), m);
                }
                Bukkit.addRecipe(r);
                recipeKeys.add(key);
            } catch (Exception e) {
                getLogger().warning("Could not register recipe '" + id + "': " + e.getMessage());
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (!s.hasPermission("goditems.admin")) {
            s.sendMessage("§cYou don't have permission.");
            return true;
        }
        String sub = a.length == 0 ? "status" : a[0].toLowerCase();
        switch (sub) {
            case "status" -> {
                s.sendMessage("§6God items:");
                for (String id : IDS)
                    s.sendMessage(" §e" + id + "§7: " + (isCrafted(id) ? "§ccrafted by " + data.getString("crafted." + id) : "§aavailable"));
            }
            case "give" -> {
                if (a.length < 2 || !IDS.contains(a[1].toLowerCase())) {
                    s.sendMessage("§e/gi give <" + String.join("|", IDS) + "> [player]");
                    return true;
                }
                Player t = a.length > 2 ? Bukkit.getPlayerExact(a[2]) : (s instanceof Player pl ? pl : null);
                if (t == null) {
                    s.sendMessage("§cPlayer not found.");
                    return true;
                }
                t.getInventory().addItem(create(a[1].toLowerCase()))
                        .values().forEach(x -> t.getWorld().dropItem(t.getLocation(), x));
                s.sendMessage("§aGiven. §7(Admin copies don't count as crafted.)");
            }
            case "reset" -> {
                if (a.length < 2 || !IDS.contains(a[1].toLowerCase())) {
                    s.sendMessage("§e/gi reset <" + String.join("|", IDS) + ">");
                    return true;
                }
                resetCrafted(a[1].toLowerCase());
                s.sendMessage("§a" + a[1].toLowerCase() + " can be crafted again.");
            }
            default -> s.sendMessage("§e/gi <status|give|reset>");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (!s.hasPermission("goditems.admin")) return out;
        if (a.length == 1) out.addAll(List.of("status", "give", "reset"));
        else if (a.length == 2 && (a[0].equalsIgnoreCase("give") || a[0].equalsIgnoreCase("reset"))) out.addAll(IDS);
        String prefix = a[a.length - 1].toLowerCase();
        out.removeIf(o -> !o.startsWith(prefix));
        return out;
    }
          }
