package dev.bizarre.bizarresmp.listeners;

import dev.bizarre.bizarresmp.BizarreSMP;
import dev.bizarre.bizarresmp.CooldownManager;
import dev.bizarre.bizarresmp.abilities.AbilityManager;
import dev.bizarre.bizarresmp.abilities.FlowTrim;
import dev.bizarre.bizarresmp.integration.WorldGuardProtection;
import dev.bizarre.bizarresmp.abilities.SnoutTrim;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.vehicle.VehicleExitEvent;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Replacement listener with separate ability-cooldowns.yml settings. */
public final class AbilityListener implements Listener {
    private final BizarreSMP plugin;
    private final AbilityManager abilityManager;
    private final FileConfiguration cooldownConfig;

    private final Map<UUID, Integer> boltCharges = new HashMap<>();
    private final Map<UUID, Long> boltRefillAt = new HashMap<>();
    private final Map<UUID, Integer> snoutAxesThrown = new HashMap<>();
    private final Map<UUID, Long> snoutCooldownUntil = new HashMap<>();
    private final Map<UUID, Long> flowMountedAt = new HashMap<>();

    public AbilityListener(BizarreSMP plugin, AbilityManager abilityManager) {
        this.plugin = plugin;
        this.abilityManager = abilityManager;
        this.cooldownConfig = loadCooldownConfig();
    }

    private FileConfiguration loadCooldownConfig() {
        if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
        File file = new File(plugin.getDataFolder(), "ability-cooldowns.yml");
        if (!file.exists()) {
            YamlConfiguration defaults = new YamlConfiguration();
            defaults.set("bolt.charges", 3);
            defaults.set("bolt.refill-seconds", 30);
            defaults.set("snout.cooldown-after-both-axes-seconds", 10);
            defaults.set("flow.dismount-grace-seconds", 4);
            defaults.set("flow.cooldown-after-dismount-seconds", 20);
            try { defaults.save(file); }
            catch (IOException ex) { plugin.getLogger().severe("Could not create ability-cooldowns.yml: " + ex.getMessage()); }
        }
        return YamlConfiguration.loadConfiguration(file);
    }

    private int boltMaxCharges() { return Math.max(1, cooldownConfig.getInt("bolt.charges", 3)); }
    private long boltRefillMs() { return Math.max(1, cooldownConfig.getLong("bolt.refill-seconds", 30)) * 1000L; }
    private long snoutCooldownMs() { return Math.max(1, cooldownConfig.getLong("snout.cooldown-after-both-axes-seconds", 10)) * 1000L; }
    private long flowGraceMs() { return Math.max(0, cooldownConfig.getLong("flow.dismount-grace-seconds", 4)) * 1000L; }
    private double flowCooldownSeconds() { return Math.max(1, cooldownConfig.getDouble("flow.cooldown-after-dismount-seconds", 20)); }

    private String activationMethod() {
        return plugin.getConfig().getString("ability-activation.method", "SHIFT_RIGHT_CLICK").trim().toUpperCase(Locale.ROOT);
    }

    private boolean requireEmptyHand() {
        return plugin.getConfig().getBoolean("ability-activation.require-empty-hand", true);
    }

    private boolean handAllowed(Player player) {
        return !requireEmptyHand() || player.getInventory().getItemInMainHand().getType().isAir();
    }

    private void activate(Player player) {
        if (abilitiesBlockedInProtectedRegion(player)) return;
        if (!handAllowed(player)) return;
        UUID id = player.getUniqueId();
        String trim = abilityManager.getFullSetTrim(player);

        if ("minecraft:flow".equals(trim)) {
            boolean mounted = FlowTrim.activeBubbles.containsKey(id);
            if (mounted) {
                player.sendMessage("§ePress Shift to leave the Flow bubble (after the short mount delay).");
                return;
            }
            if (CooldownManager.isOnCooldown(id, "flow_mount")) {
                long left = (long) Math.ceil(CooldownManager.getCooldownTimeLeft(id, "flow_mount"));
                player.sendMessage("§cFlow Trim is on cooldown for " + left + "s.");
                return;
            }
            abilityManager.onUseAbility(player);
            if (FlowTrim.activeBubbles.containsKey(id)) {
                flowMountedAt.put(id, System.currentTimeMillis());
                player.sendMessage("§aFlow bubble mounted. §7You can Shift to dismount after " + (flowGraceMs() / 1000) + " seconds.");
            }
            return;
        }

        if ("minecraft:bolt".equals(trim) && !useBoltCharge(player)) return;
        if ("minecraft:snout".equals(trim) && !useSnoutCharge(player)) return;
        abilityManager.onUseAbility(player);
    }

    private boolean abilitiesBlockedInProtectedRegion(Player player) {
        if (!plugin.getConfig().getBoolean("protected-regions.enabled", true)) return false;

        String bypassPermission = plugin.getConfig().getString(
                "protected-regions.bypass-permission", "bizarresmp.admin"
        );
        if (bypassPermission != null && !bypassPermission.isBlank()
                && player.hasPermission(bypassPermission)) return false;

        if (!plugin.getServer().getPluginManager().isPluginEnabled("WorldGuard")) return false;
        if (!WorldGuardProtection.isBuildProtected(player)) return false;

        String message = plugin.getConfig().getString(
                "protected-regions.message",
                "&cAbilities are disabled in protected regions."
        );
        player.sendMessage(org.bukkit.ChatColor.translateAlternateColorCodes('&', message));
        return true;
    }

    private boolean useBoltCharge(Player player) {
        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();
        int max = boltMaxCharges();
        int charges = boltCharges.getOrDefault(id, max);
        Long refillAt = boltRefillAt.get(id);
        if (refillAt != null && now >= refillAt) {
            charges = max;
            boltCharges.put(id, charges);
            boltRefillAt.remove(id);
        }
        if (charges <= 0) {
            long left = Math.max(1, (long) Math.ceil((boltRefillAt.getOrDefault(id, now + boltRefillMs()) - now) / 1000.0));
            player.sendMessage("§cBolt Trim is recharging. §7" + left + "s remaining.");
            return false;
        }
        charges--;
        boltCharges.put(id, charges);
        if (charges == 0) {
            boltRefillAt.put(id, now + boltRefillMs());
            player.sendMessage("§eBolt charges used. §7All " + max + " charges refill in " + (boltRefillMs() / 1000) + " seconds.");
        } else {
            player.sendMessage("§aBolt charges: §f" + charges + "/" + max);
        }
        return true;
    }

    private boolean useSnoutCharge(Player player) {
        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();
        Long until = snoutCooldownUntil.get(id);
        if (until != null && now < until) {
            long left = Math.max(1, (long) Math.ceil((until - now) / 1000.0));
            player.sendMessage("§cSnout Trim is on cooldown for " + left + "s.");
            return false;
        }
        SnoutTrim snout = abilityManager.getSnoutTrim();
        boolean rightHome = snout != null && snout.isRightAxeHome(player);
        boolean leftHome = snout != null && snout.isLeftAxeHome(player);
        if (!rightHome && !leftHome) return true; // The original ability will handle the unavailable axes.
        int thrown = snoutAxesThrown.getOrDefault(id, 0);
        if (rightHome && (thrown & 1) == 0) thrown |= 1;
        else if (leftHome && (thrown & 2) == 0) thrown |= 2;
        else if (rightHome) thrown |= 1;
        else thrown |= 2;
        snoutAxesThrown.put(id, thrown);
        if (thrown == 3) {
            snoutAxesThrown.remove(id);
            snoutCooldownUntil.put(id, now + snoutCooldownMs());
            player.sendMessage("§eBoth Snout axes thrown. §7Cooldown: " + (snoutCooldownMs() / 1000) + " seconds.");
        }
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() == null || event.getHand().name().equals("OFF_HAND")) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        String method = activationMethod();
        Player player = event.getPlayer();
        if (method.equals("RIGHT_CLICK") || (method.equals("SHIFT_RIGHT_CLICK") && player.isSneaking())) activate(player);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        String method = activationMethod();
        Player player = event.getPlayer();
        boolean flowShiftSwap = player.isSneaking() && "minecraft:flow".equals(abilityManager.getFullSetTrim(player));
        if (flowShiftSwap || method.equals("SWAP") || (method.equals("SHIFT_SWAP") && player.isSneaking())) {
            event.setCancelled(true);
            activate(player);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onFlowBubbleExit(VehicleExitEvent event) {
        if (!(event.getExited() instanceof Player player) || !(event.getVehicle() instanceof Horse horse)) return;
        if (!horse.hasMetadata("flow_bubble") || horse.isDead()) return;
        UUID id = player.getUniqueId();
        if (!FlowTrim.activeBubbles.containsKey(id)) return;
        if (player.isSneaking()) {
            long mountedAt = flowMountedAt.getOrDefault(id, System.currentTimeMillis());
            long elapsed = System.currentTimeMillis() - mountedAt;
            if (elapsed < flowGraceMs()) {
                event.setCancelled(true);
                return;
            }
            // FlowTrim's own dismount handler clears the active bubble. Start the cooldown
            // one tick later so it begins only after the exit is accepted.
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                flowMountedAt.remove(id);
                CooldownManager.setCooldown(id, "flow_mount", flowCooldownSeconds());
                player.sendMessage("§aFlow bubble dismounted. §7Cooldown: " + (long) flowCooldownSeconds() + " seconds.");
            });
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onFallDamage(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player player)) return;
        if ("minecraft:tide".equals(abilityManager.getFullSetTrim(player))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        flowMountedAt.remove(id);
        abilityManager.onPlayerQuit(event.getPlayer());
    }
}
