package org.acornmc.drsleep;

import org.acornmc.drsleep.configuration.Config;
import org.acornmc.drsleep.configuration.Lang;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.Listener;
import org.bukkit.scheduler.BukkitRunnable;
import static org.acornmc.drsleep.DrSleep.plugin;

public class EventPlayerBedEnter implements Listener {

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerBedEnter(final PlayerBedEnterEvent event) {
        if (!event.getBedEnterResult().toString().equals("OK")) return;
        Player player = event.getPlayer();
        Util.processPlayerRemoval(player);
        World w = player.getWorld();
        ManagedWorld m = Util.getManagedWorld(w);
        if (m == null) {
            Debug.log("managed world was null");
            Debug.log(ManagedWorld.managedWorlds.size() + " is the size of managed worlds");
            Debug.log(ManagedWorld.managedWorlds.toString());
            return;
        }
        if (!m.preventingSleep.isEmpty()) {
            Lang.send(player, Lang.CANNOT_SKIP);
            return;
        }

        if (Config.SMOOTH_TRANSITION_TICKS <= 1) {
            w.setTime(0L);
            nightSkipped(w, player);
            return;
        }
        if (m.transitionLeader == null) {
            m.transitionLeader = player;
        }
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!m.preventingSleep.isEmpty()) {
                    Lang.send(player, Lang.CANNOT_SKIP);
                    // Paper ignores teleports of sleeping players, so wake the player first
                    if (player.isSleeping()) {
                        player.wakeup(false);
                    }
                    player.teleport(event.getBed().getLocation());
                    stop();
                    return;
                }
                if (!player.isSleeping()) {
                    boolean wasLeader = m.transitionLeader == player;
                    stop();
                    // The server may have skipped the rest of the night itself and woken everyone up
                    if (wasLeader && w.getTime() < 12542) {
                        nightSkipped(w, player);
                    }
                    return;
                }
                if (m.transitionLeader == null) {
                    if (w.getTime() < 12542) {
                        // Another sleeping player already finished skipping this night
                        cancel();
                        return;
                    }
                    m.transitionLeader = player;
                }
                // Only one sleeping player at a time moves time forward
                if (m.transitionLeader != player) return;

                long addedTime = w.getTime() + Config.SMOOTH_TRANSITION_TICKS;
                // 23400 is the time when the day resets to 0
                w.setTime(addedTime > 23400 ? 0L : addedTime);
                // 12542 is the time when night starts
                if (w.getTime() < 12542) {
                    stop();
                    nightSkipped(w, player);
                }
            }

            private void stop() {
                cancel();
                if (m.transitionLeader == player) {
                    m.transitionLeader = null;
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void nightSkipped(World w, Player player) {
        if (w.isThundering()) {
            w.setThundering(false);
        }
        if (w.hasStorm()) {
            w.setStorm(false);
        }
        String msg = Lang.SKIPPED_NIGHT;
        msg = msg.replace("%PLAYER%", player.getName());
        for (Player p : w.getPlayers()) {
            Lang.send(p, msg);
        }
    }
}