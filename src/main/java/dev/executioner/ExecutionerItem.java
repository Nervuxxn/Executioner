package dev.executioner;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;
import java.util.Map;

public final class ExecutionerItem {

    private final NamespacedKey key;

    public ExecutionerItem(ExecutionerPlugin plugin) {
        this.key = new NamespacedKey(plugin, "executioner");
    }

    /** Non-italic text helper. */
    public static Component text(String s, TextColor color) {
        return Component.text(s, color).decoration(TextDecoration.ITALIC, false);
    }

    public ItemStack create(Map<Enchantment, Integer> enchants) {
        ItemStack sword = new ItemStack(Material.NETHERITE_SWORD);
        ItemMeta meta = sword.getItemMeta();

        meta.displayName(text("Executioner", NamedTextColor.DARK_RED).decorate(TextDecoration.BOLD));
        meta.lore(List.of(
                text("Critical hit: lightning strike (2 hearts true damage)", NamedTextColor.YELLOW),
                text("Sneak: stun your target for 6s (15s cooldown)", NamedTextColor.AQUA)
        ));
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);

        enchants.forEach((ench, lvl) -> {
            if (lvl > 0) meta.addEnchant(ench, lvl, true);
        });

        sword.setItemMeta(meta);
        return sword;
    }

    public boolean isExecutioner(ItemStack stack) {
        if (stack == null || stack.getType() != Material.NETHERITE_SWORD || !stack.hasItemMeta()) return false;
        return stack.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }
}
