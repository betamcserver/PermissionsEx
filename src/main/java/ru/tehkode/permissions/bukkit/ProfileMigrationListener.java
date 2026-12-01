package ru.tehkode.permissions.bukkit;

import com.legacyminecraft.poseidon.event.profile.PlayerProfileIdChangedEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import ru.tehkode.permissions.PermissionBackend;
import ru.tehkode.permissions.PermissionBackend.UserMigrationResult;
import ru.tehkode.permissions.PermissionManager;

import java.util.UUID;
import java.util.logging.Logger;

/**
 * Moves a user's permissions, groups, options, prefix and suffix to their new
 * UUID when it changes. Changes are batched and saved once on the next tick.
 */
public class ProfileMigrationListener implements Listener {

    private static final Logger logger = Logger.getLogger("Minecraft");

    private final PermissionsEx plugin;

    private boolean flushScheduled;
    private int migrated;
    private int skipped;
    private int failed;

    public ProfileMigrationListener(PermissionsEx plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onProfileIdChanged(PlayerProfileIdChangedEvent event) {
        UUID oldId = event.getOldId();
        UUID newId = event.getNewId();
        if (oldId.equals(newId)) return;

        PermissionManager manager = PermissionsEx.getPermissionManager();
        UserMigrationResult result = manager.getBackend().migrateUser(oldId, newId);
        switch (result) {
            case MIGRATED:
                manager.resetUser(oldId);
                manager.resetUser(newId);
                migrated++;
                break;
            case TARGET_EXISTS:
                logger.warning("[PermissionsEx] Not migrating user " + event.getProfile().getName() + " from "
                        + oldId + " to " + newId + ": the new UUID already has permission data");
                skipped++;
                break;
            case FAILED:
                logger.severe("[PermissionsEx] Failed to migrate user " + event.getProfile().getName() + " from "
                        + oldId + " to " + newId);
                failed++;
                break;
            case UNSUPPORTED:
                logger.severe("[PermissionsEx] Cannot migrate user " + event.getProfile().getName() + " from "
                        + oldId + " to " + newId + ": the backend does not support user migration");
                failed++;
                break;
            default:
                return;
        }
        scheduleFlush();
    }

    private void scheduleFlush() {
        if (flushScheduled) return;
        flushScheduled = true;
        plugin.getServer().getScheduler().scheduleSyncDelayedTask(plugin, this::flush, 1L);
    }

    private void flush() {
        flushScheduled = false;
        if (migrated > 0) {
            PermissionBackend backend = PermissionsEx.getPermissionManager().getBackend();
            backend.saveMigratedUsers();
        }
        logger.info("[PermissionsEx] Profile migration: " + migrated + " users migrated, " + skipped
                + " skipped, " + failed + " failed");
        migrated = 0;
        skipped = 0;
        failed = 0;
    }
}
