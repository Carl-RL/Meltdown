package dev.yourname.meltdown;

import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.block.Furnace;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.FurnaceSmeltEvent;
import org.bukkit.inventory.FurnaceInventory;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;

public class FurnaceHooks implements Listener {
    private final MeltDownPlugin plugin;

    public FurnaceHooks(MeltDownPlugin plugin) {
        this.plugin = plugin;
    }

    // Fires when smelting completes in Furnace/Blast Furnace
    @EventHandler(ignoreCancelled = true)
    public void onFurnaceSmelt(FurnaceSmeltEvent e) {
        ItemStack source = e.getSource();
        if (source == null) return;

        Material in = source.getType();
        if (plugin.settings().blacklist.contains(in)) return;
        if (!plugin.recipes().has(in)) return;

        Map<Material, Integer> base = plugin.recipes().outputsFor(in);
        if (base == null || base.isEmpty()) return;

        boolean scaled = plugin.settings().durabilityScaling;

        // Primary output = first entry
        Map.Entry<Material, Integer> primary = base.entrySet().iterator().next();
        int primaryAmt = MeltDownPlugin.scaledAmount(source, primary.getValue(), scaled, plugin.settings().minimumYield);

        // Put the primary into the result slot (at least 1 so it always smelts)
        int primaryOut = Math.max(1, primaryAmt);
        e.setResult(new ItemStack(primary.getKey(), primaryOut));

        // Inject remaining outputs into the furnace inventory (or drop if full)
        BlockState state = e.getBlock().getState();
        if (!(state instanceof Furnace furnaceState)) return;
        FurnaceInventory inv = furnaceState.getInventory();

        for (Map.Entry<Material, Integer> out : base.entrySet()) {
            Material mat = out.getKey();
            int amt = MeltDownPlugin.scaledAmount(source, out.getValue(), scaled, plugin.settings().minimumYield);

            // Avoid double-counting primary items
            if (mat == primary.getKey()) {
                amt = Math.max(0, amt - primaryOut);
            }

            while (amt > 0) {
                int give = Math.min(amt, mat.getMaxStackSize());
                amt -= give;
                HashMap<Integer, ItemStack> leftover = inv.addItem(new ItemStack(mat, give));
                if (!leftover.isEmpty() && plugin.settings().dropIfFull) {
                    leftover.values().forEach(it ->
                        furnaceState.getWorld().dropItemNaturally(
                            furnaceState.getLocation().add(0.5, 1.0, 0.5), it));
                }
            }
        }
    }
}