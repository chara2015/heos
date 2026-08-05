package heos.folia.utils;

import org.bukkit.plugin.Plugin;
import org.bukkit.entity.Player;

import java.util.Locale;
public final class FoliaLoginFailureTracker {
    private final Plugin plugin;
    private final FoliaFailureWindow usernameFailures = new FoliaFailureWindow();
    private final FoliaFailureWindow ipFailures = new FoliaFailureWindow();

    public FoliaLoginFailureTracker(Plugin plugin) {
        this.plugin = plugin;
    }

    public boolean isBlocked(String username, String ip) {
        return isUsernameBlocked(username) || isIpBlocked(ip);
    }

    public String blockMessage(String username, String ip) {
        return blockMessage(null, username, ip);
    }

    public String blockMessage(Player player, String username, String ip) {
        long usernameRemaining = usernameFailures.remainingSeconds(normalize(username));
        long ipRemaining = ipFailures.remainingSeconds(normalize(ip));
        long remaining = Math.max(usernameRemaining, ipRemaining);
        return player == null
                ? FoliaMessages.loginFailureLock(Math.max(1L, remaining))
                : FoliaMessages.loginFailureLock(player, Math.max(1L, remaining));
    }

    public boolean recordFailure(String username, String ip) {
        boolean usernameBlocked = false;
        boolean ipBlocked = false;
        if (plugin.getConfig().getBoolean("enableUsernameLoginFailureLock", false)) {
            usernameBlocked = usernameFailures.record(
                    normalize(username),
                    Math.max(1, plugin.getConfig().getInt("usernameLoginFailureLimit", 5)),
                    Math.max(1, plugin.getConfig().getInt("usernameLoginFailureLockSeconds", 30))
            );
        }
        if (plugin.getConfig().getBoolean("enableIpLoginFailureLock", false) && ip != null && !ip.isEmpty()) {
            ipBlocked = ipFailures.record(
                    normalize(ip),
                    Math.max(1, plugin.getConfig().getInt("ipLoginFailureLimit", 10)),
                    Math.max(1, plugin.getConfig().getInt("ipLoginFailureLockSeconds", 30))
            );
        }
        return usernameBlocked || ipBlocked;
    }

    public void reset(String username, String ip) {
        usernameFailures.reset(normalize(username));
        if (ip != null && !ip.isEmpty()) {
            ipFailures.reset(normalize(ip));
        }
    }

    private boolean isUsernameBlocked(String username) {
        return plugin.getConfig().getBoolean("enableUsernameLoginFailureLock", false) && usernameFailures.isBlocked(normalize(username));
    }

    private boolean isIpBlocked(String ip) {
        return plugin.getConfig().getBoolean("enableIpLoginFailureLock", false) && ip != null && !ip.isEmpty() && ipFailures.isBlocked(normalize(ip));
    }

    private static String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ENGLISH);
    }

}
