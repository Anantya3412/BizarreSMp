package dev.bizarre.bizarresmp.abilities;

import org.bukkit.entity.Horse;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

/**
 * Lightweight Flow bubble upkeep task.
 * The original task refreshed CoastTrim's fake-water surface every server tick,
 * which could cause movement/jump stutter. Refreshing every five ticks keeps the
 * visual upkeep while reducing repeated block updates by 80%.
 *
 * The constructor descriptor intentionally matches the original compiled caller:
 * (FlowTrim, Horse, Player).
 */
final class FlowTrim$1 extends BukkitRunnable {
    private final Horse horse;
    private final Player player;
    private int ticks;

    FlowTrim$1(FlowTrim owner, Horse horse, Player player) {
        this.horse = horse;
        this.player = player;
    }

    @Override
    public void run() {
        if (!horse.isValid() || horse.isDead() || !player.isOnline()) {
            cancel();
            return;
        }

        if (ticks++ % 5 == 0) {
            CoastTrim.water(player);
        }
    }
}
