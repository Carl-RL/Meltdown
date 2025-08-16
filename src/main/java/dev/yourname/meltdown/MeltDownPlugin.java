package dev.yourname.meltdown;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.BlastingRecipe;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.stream.Collectors;

public class MeltDownPlugin extends JavaPlugin {
    private RecipeBook recipeBook;
    private Settings settings;

    @Override public void onEnable() {
        saveDefaultConfig();
        reloadAll();

        Objects.requireNonNull(getCommand("melt")).setExecutor(new MeltCommand(this));

        // Register minimal recipes so furnaces accept inputs, then use events to inject real outputs
        registerSmeltRecipes();
        getServer().getPluginManager().registerEvents(new FurnaceHooks(this), this);

        getLogger().info("MeltDown enabled with " + recipeBook.size() + " recipes.");
    }

    public void reloadAll() {
        reloadConfig();
        FileConfiguration cfg = getConfig();
        this.settings = Settings.fromConfig(cfg);
        this.recipeBook = RecipeBook.fromConfig(cfg.getConfigurationSection("recipes"));
    }

    public RecipeBook recipes() { return recipeBook; }
    public Settings settings() { return settings; }

    private void registerSmeltRecipes() {
        for (Map.Entry<Material, Map<Material, Integer>> entry : this.recipeBook.all().entrySet()) {
            Material input = entry.getKey();
            Map<Material, Integer> outs = entry.getValue();
            if (outs.isEmpty()) continue;

            Material primaryOut = outs.keySet().iterator().next();

            // Furnace: 200 ticks (10s)
            NamespacedKey keyF = new NamespacedKey(this, "melt_" + input.name().toLowerCase());
            FurnaceRecipe fr = new FurnaceRecipe(keyF,
                    new ItemStack(primaryOut, 1),
                    new RecipeChoice.MaterialChoice(input),
                    0f, 200);
            getServer().addRecipe(fr);

            // Blast furnace: 100 ticks (5s)
            NamespacedKey keyB = new NamespacedKey(this, "blast_" + input.name().toLowerCase());
            BlastingRecipe br = new BlastingRecipe(keyB,
                    new ItemStack(primaryOut, 1),
                    new RecipeChoice.MaterialChoice(input),
                    0f, 100);
            getServer().addRecipe(br);
        }
    }

    public static class Settings {
        public final boolean durabilityScaling;
        public final int minimumYield;
        public final boolean dropIfFull;
        public final Set<Material> blacklist;

        private Settings(boolean ds, int min, boolean drop, Set<Material> bl) {
            this.durabilityScaling = ds;
            this.minimumYield = min;
            this.dropIfFull = drop;
            this.blacklist = bl;
        }

        public static Settings fromConfig(FileConfiguration cfg) {
            boolean ds = cfg.getBoolean("durability-scaling", true);
            int min = cfg.getInt("minimum-yield", 0);
            boolean drop = cfg.getBoolean("drop-if-full", true);

            Set<Material> bl = cfg.getStringList("blacklist").stream()
                    .map(String::toUpperCase)
                    .map(s -> {
                        try { return Material.valueOf(s); } catch (IllegalArgumentException e) { return null; }
                    })
                    .filter(Objects::nonNull)
                    .collect(Collectors.toCollection(() -> EnumSet.noneOf(Material.class)));

            return new Settings(ds, min, drop, bl);
        }
    }

    public static class RecipeBook {
        private final Map<Material, Map<Material, Integer>> map = new EnumMap<>(Material.class);

        public static RecipeBook fromConfig(ConfigurationSection sec) {
            RecipeBook rb = new RecipeBook();
            if (sec == null) return rb;
            for (String key : sec.getKeys(false)) {
                Material in;
                try { in = Material.valueOf(key.toUpperCase()); }
                catch (IllegalArgumentException e) { continue; }
                ConfigurationSection outSec = sec.getConfigurationSection(key);
                if (outSec == null) continue;
                Map<Material, Integer> outs = new EnumMap<>(Material.class);
                for (String outKey : outSec.getKeys(false)) {
                    try {
                        Material m = Material.valueOf(outKey.toUpperCase());
                        int amt = outSec.getInt(outKey, 0);
                        if (amt > 0) outs.put(m, amt);
                    } catch (IllegalArgumentException ignored) {}
                }
                if (!outs.isEmpty()) rb.map.put(in, outs);
            }
            return rb;
        }

        public boolean has(Material m) { return map.containsKey(m); }
        public Map<Material, Integer> outputsFor(Material m) { return map.get(m); }
        public int size() { return map.size(); }

        public Map<Material, Map<Material, Integer>> all() { return map; }
    }

    public static int scaledAmount(ItemStack in, int baseAmount, boolean durabilityScaling, int minYield) {
        if (!durabilityScaling) return baseAmount;

        int max = in.getType().getMaxDurability(); // 0 if not damageable
        if (max <= 0) return baseAmount;

        int damage = 0;
        if (in.hasItemMeta() && in.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable d) {
            damage = d.getDamage();
        }
        int remaining = Math.max(0, max - damage);
        double ratio = ((double) remaining) / ((double) max);
        int scaled = (int) Math.floor(baseAmount * ratio);
        return Math.max(minYield, scaled);
    }
}