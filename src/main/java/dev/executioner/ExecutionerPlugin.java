package dev.executioner;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;
import java.util.Set;

public final class ExecutionerPlugin extends JavaPlugin {

    /** Only these player names (case-insensitive) may obtain / use the sword. */
    private static final Set<String> ALLOWED = Set.of("xnervuv", "akari_inazuma");

    private ExecutionerItem item;
    private ExecutionerListener listener;

    @Override
    public void onEnable() {
        this.item = new ExecutionerItem(this);
        this.listener = new ExecutionerListener(this, item);
        getServer().getPluginManager().registerEvents(listener, this);
    }

    @Override
    public void onDisable() {
        if (listener != null) listener.releaseAll();
    }

    public boolean isAllowed(Player player) {
        return ALLOWED.contains(player.getName().toLowerCase(Locale.ROOT));
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Players only.");
            return true;
        }
        if (!isAllowed(player)) {
            player.sendMessage(Component.text("You are not allowed to use this command.", NamedTextColor.RED));
            return true;
        }
        new EnchantMenu(item).open(player);
        return true;
    }
}
