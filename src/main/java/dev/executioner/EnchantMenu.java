package dev.executioner;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static dev.executioner.ExecutionerItem.text;

public final class EnchantMenu implements InventoryHolder {

    public static final int MAX_LEVEL = 8;
    private static final int SIZE = 36;
    private static final int SLOT_RESET = 30;
    private static final int SLOT_PREVIEW = 31;
    private static final int SLOT_CONFIRM = 32;

    private final ExecutionerItem itemFactory;
    private final Inventory inventory;
    private final List<Enchantment> enchants = new ArrayList<>();
    private final Map<Enchantment, Integer> levels = new LinkedHashMap<>();

    public EnchantMenu(ExecutionerItem itemFactory) {
        this.itemFactory = itemFactory;
        this.inventory = Bukkit.createInventory(this, SIZE, Component.text("Executioner - Choose Enchants"));

        ItemStack probe = new ItemStack(Material.NETHERITE_SWORD);
        for (Enchantment e : Registry.ENCHANTMENT) {
            if (e.getKey().getKey().endsWith("curse")) continue; // skip curses
            if (e.canEnchantItem(probe)) enchants.add(e);          // sword-only enchants
        }
        enchants.sort(Comparator.comparing(e -> e.getKey().getKey()));
        if (enchants.size() > 27) enchants.subList(27, enchants.size()).clear();
        enchants.forEach(e -> levels.put(e, 0));

        render();
    }

    public void open(Player player) {
        player.openInventory(inventory);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public void click(Player player, int slot, ClickType click) {
        if (slot >= 0 && slot < enchants.size()) {
            Enchantment e = enchants.get(slot);
            int lvl = levels.get(e);
            if (click == ClickType.LEFT || click == ClickType.SHIFT_LEFT) lvl = Math.min(MAX_LEVEL, lvl + 1);
            else if (click == ClickType.RIGHT || click == ClickType.SHIFT_RIGHT) lvl = Math.max(0, lvl - 1);
            else return;
            levels.put(e, lvl);
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
            render();
        } else if (slot == SLOT_RESET) {
            levels.replaceAll((k, v) -> 0);
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 0.8f);
            render();
        } else if (slot == SLOT_CONFIRM) {
            giveSword(player);
        }
    }

    private void giveSword(Player player) {
        ItemStack sword = itemFactory.create(levels);
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(sword);
        leftover.values().forEach(i -> player.getWorld().dropItemNaturally(player.getLocation(), i));
        player.closeInventory();
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        player.sendMessage(Component.text("You received the Executioner.", NamedTextColor.DARK_RED));
    }

    private void render() {
        inventory.clear();

        for (int i = 0; i < enchants.size(); i++) {
            Enchantment e = enchants.get(i);
            int lvl = levels.get(e);

            ItemStack book = new ItemStack(Material.ENCHANTED_BOOK, Math.max(1, lvl));
            ItemMeta meta = book.getItemMeta();
            meta.displayName(Component.translatable(e.translationKey())
                    .color(lvl > 0 ? NamedTextColor.GREEN : NamedTextColor.GRAY)
                    .decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    text("Level: " + lvl + " / " + MAX_LEVEL, NamedTextColor.YELLOW),
                    text("Left-click: +1", NamedTextColor.DARK_GRAY),
                    text("Right-click: -1", NamedTextColor.DARK_GRAY)
            ));
            if (lvl > 0) meta.setEnchantmentGlintOverride(true);
            book.setItemMeta(meta);
            inventory.setItem(i, book);
        }

        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta fm = filler.getItemMeta();
        fm.displayName(Component.empty());
        filler.setItemMeta(fm);
        for (int i = 27; i < SIZE; i++) inventory.setItem(i, filler);

        inventory.setItem(SLOT_RESET, button(Material.BARRIER, "Reset all", NamedTextColor.RED));
        inventory.setItem(SLOT_PREVIEW, itemFactory.create(levels));
        inventory.setItem(SLOT_CONFIRM, button(Material.EMERALD, "Confirm & get sword", NamedTextColor.GREEN));
    }

    private static ItemStack button(Material mat, String name, NamedTextColor color) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(text(name, color));
        stack.setItemMeta(meta);
        return stack;
    }
}
