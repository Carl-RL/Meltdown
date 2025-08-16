package dev.yourname.meltdown;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Map;

public class MeltCommand implements CommandExecutor {
    private final MeltDownPlugin plugin;

    public MeltCommand(MeltDownPlugin plugin) { this.plugin = plugin; }

    @Override public boolean onCommand(CommandSender sender, Command cmd, String lbl, String[] args) {
        if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }

        boolean all = args.length > 0 && args[0].equalsIgnoreCase("all");
        if (all) {
            int melted = 0;
            var inv = p.getInventory();
            for (int i = 0; i < inv.getSize(); i++) {
                ItemStack it = inv.getItem(i);
                if (tryMelt(p, it)) melted++;
            }
            p.sendMessage(Component.text("Melted " + melted + " stack(s)."));
        } else {
            ItemStack inHand = p.getInventory().getItemInMainHand();
            if (!tryMelt(p, inHand)) {
                p.sendMessage(Component.text("That item can't be melted (or no recipe)."));
            }
        }
        return true;
    }

    private boolean tryMelt(Player p, ItemStack stack) {
        if (stack == null || stack.getType() == Material.AIR) return false;
        Material inMat = stack.getType();

        if (plugin.settings().blacklist.contains(inMat)) return false;
        if (!plugin.recipes().has(inMat)) return false;

        Map<Material, Integer> outs = plugin.recipes().outputsFor(inMat);
        if (outs == null || outs.isEmpty()) return false;

        int count = stack.getAmount();
        boolean scaled = plugin.settings().durabilityScaling;

        // For damageable items, melt one at a time so scaling matches each items durability.
        if (inMat.getMaxDurability() > 0) { count = 1; }

        // Remove the item(s)
        stack.setAmount(stack.getAmount() - count);

        // Give outputs
        for (Map.Entry<Material, Integer> e : outs.entrySet()) {
            Material mat = e.getKey();
            int base = e.getValue();

            int per = MeltDownPlugin.scaledAmount(stack, base, scaled, plugin.settings().minimumYield);
            int total = Math.max(0, per * count);

            while (total > 0) {
                int give = Math.min(total, mat.getMaxStackSize());
                total -= give;
                var leftover = p.getInventory().addItem(new ItemStack(mat, give));

                if (!leftover.isEmpty() && plugin.settings().dropIfFull) {
                    for (ItemStack left : leftover.values()) {
                        p.getWorld().dropItemNaturally(p.getLocation(), left);
                    }
                }
            }
        }

        p.sendMessage(Component.text("Melted " + pretty(inMat) + " into base ingredients."));
        return true;
    }

    private String pretty(Material m) { return m.name().toLowerCase().replace('_', ' '); }
}