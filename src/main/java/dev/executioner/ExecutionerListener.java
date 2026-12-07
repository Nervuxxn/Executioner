package dev.executioner;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class ExecutionerListener implements Listener {

    private static final double TRUE_DAMAGE = 4.0;        // 2 hearts
    private static final int STUN_TICKS = 6 * 20;         // 6 seconds
    private static final long COOLDOWN_MS = 15_000L;      // 15 seconds
    private static final int STUN_RANGE = 15;             // blocks

    private record Stun(LivingEntity entity, boolean hadAi, BukkitTask task) {}

    private final ExecutionerPlugin plugin;
    private final ExecutionerItem item;
    private final Map<UUID, Stun> stuns = new HashMap<>();
    private final Map<UUID, Long> cooldowns = new HashMap<>();

    public ExecutionerListener(ExecutionerPlugin plugin, ExecutionerItem item) {
        this.plugin = plugin;
        this.item = item;
    }

    // ---------------------------------------------------------------- lightning

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (e.getCause() != DamageCause.ENTITY_ATTACK) return;                 // not sweep / projectile
        if (!(e.getDamager() instanceof Player attacker)) return;
        if (!(e.getEntity() instanceof LivingEntity victim) || victim instanceof ArmorStand) return;
        if (!e.isCritical()) return;                                            // true crits only
        if (!plugin.isAllowed(attacker)) return;
        if (!item.isExecutioner(attacker.getInventory().getItemInMainHand())) return;

        victim.getWorld().strikeLightningEffect(victim.getLocation());          // visual + sound only

        // Run next tick so the sword's normal damage is applied first.
        Bukkit.getScheduler().runTask(plugin, () -> applyTrueDamage(attacker, victim));
    }

    private void applyTrueDamage(Player attacker, LivingEntity victim) {
        if (!victim.isValid() || victim.isDead()) return;
        if (victim instanceof Player p && (p.getGameMode() == GameMode.CREATIVE
                || p.getGameMode() == GameMode.SPECTATOR)) return;

        double hp = victim.getHealth();
        if (hp > TRUE_DAMAGE) {
            victim.setHealth(hp - TRUE_DAMAGE);                                  // ignores armor/absorption
        } else {
            DamageSource source = DamageSource.builder(DamageType.MAGIC)
                    .withCausingEntity(attacker)
                    .withDirectEntity(attacker)
                    .build();
            victim.setNoDamageTicks(0);
            victim.damage(10_000.0, source);                                     // lethal, credits the attacker
        }
    }

    // --------------------------------------------------------------------- stun

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent e) {
        if (!e.isSneaking()) return;
        Player player = e.getPlayer();
        if (!plugin.isAllowed(player)) return;
        if (!item.isExecutioner(player.getInventory().getItemInMainHand())) return;

        long now = System.currentTimeMillis();
        Long ready = cooldowns.get(player.getUniqueId());
        if (ready != null && ready > now) {
            long secs = (ready - now + 999) / 1000;
            player.sendActionBar(Component.text("Stun on cooldown: " + secs + "s", NamedTextColor.RED));
            return;
        }

        Entity looked = player.getTargetEntity(STUN_RANGE);
        if (!(looked instanceof LivingEntity target) || target instanceof ArmorStand || target.equals(player)) {
            player.sendActionBar(Component.text("No target in sight", NamedTextColor.GRAY));
            return;
        }

        cooldowns.put(player.getUniqueId(), now + COOLDOWN_MS);
        stun(target);
        player.sendActionBar(Component.text("Target stunned for 6s!", NamedTextColor.AQUA));
    }

    private void stun(LivingEntity target) {
        UUID id = target.getUniqueId();
        boolean hadAi = true;
        Stun old = stuns.remove(id);
        if (old != null) {
            old.task().cancel();
            hadAi = old.hadAi();
        } else if (target instanceof Mob mob) {
            hadAi = mob.hasAI();
        }
        if (target instanceof Mob mob) mob.setAI(false);

        BukkitTask task = new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (!target.isValid() || ticks >= STUN_TICKS) {
                    release(id);
                    return;
                }
                if (ticks % 4 == 0) {
                    target.getWorld().spawnParticle(Particle.SNOWFLAKE,
                            target.getLocation().add(0, 1, 0), 8, 0.3, 0.5, 0.3, 0.01);
                }
                ticks++;
            }
        }.runTaskTimer(plugin, 0L, 1L);

        stuns.put(id, new Stun(target, hadAi, task));

        if (target instanceof Player victim) {
            victim.sendActionBar(Component.text("You have been stunned!", NamedTextColor.AQUA));
        }
    }

    private void release(UUID id) {
        Stun stun = stuns.remove(id);
        if (stun == null) return;
        stun.task().cancel();
        if (stun.entity() instanceof Mob mob && stun.hadAi() && mob.isValid()) mob.setAI(true);
    }

    public void releaseAll() {
        for (UUID id : new ArrayList<>(stuns.keySet())) release(id);
    }

    /** Freeze position of stunned players; they can still look around. */
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!stuns.containsKey(e.getPlayer().getUniqueId())) return;
        Location from = e.getFrom();
        Location to = e.getTo();
        if (to == null) return;
        if (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ()) {
            Location fixed = from.clone();
            fixed.setYaw(to.getYaw());
            fixed.setPitch(to.getPitch());
            e.setTo(fixed);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        release(e.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------ access control

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && !plugin.isAllowed(p)
                && item.isExecutioner(e.getItem().getItemStack())) {
            e.setCancelled(true);
        }
    }

    // ---------------------------------------------------------------------- menu

    @EventHandler
    public void onMenuClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof EnchantMenu menu)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) return;
        if (!plugin.isAllowed(player)) {
            player.closeInventory();
            return;
        }
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        menu.click(player, e.getRawSlot(), e.getClick());
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof EnchantMenu) e.setCancelled(true);
    }
}
