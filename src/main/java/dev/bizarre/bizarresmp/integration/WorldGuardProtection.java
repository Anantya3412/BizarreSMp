package dev.bizarre.bizarresmp.integration;

import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import org.bukkit.entity.Player;

/** WorldGuard integration isolated so the plugin can load without WorldGuard. */
public final class WorldGuardProtection {
    private WorldGuardProtection() {}

    /** True when WorldGuard denies BUILD for this player at their current location. */
    public static boolean isBuildProtected(Player player) {
        try {
            var localPlayer = WorldGuardPlugin.inst().wrapPlayer(player);
            var world = BukkitAdapter.adapt(player.getWorld());
            if (WorldGuard.getInstance().getPlatform().getSessionManager().hasBypass(localPlayer, world)) {
                return false;
            }
            var location = BukkitAdapter.adapt(player.getLocation());
            RegionQuery query = WorldGuard.getInstance()
                    .getPlatform()
                    .getRegionContainer()
                    .createQuery();
            // testState handles BUILD's implicit membership-based protection:
            // members/owners are allowed, non-members are denied in protected regions.
            return !query.testState(location, localPlayer, Flags.BUILD);
        } catch (Throwable ignored) {
            // Fail open if WorldGuard is unavailable or shutting down.
            return false;
        }
    }
}
