package heos.folia;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.Map;

/** Keeps legacy flat configuration keys working while the public config uses sections. */
final class FoliaConfigMigration {
    private static final Map<String, String> LEGACY_ALIASES = Map.ofEntries(
            Map.entry("enableAuthentication", "auth.enabled"), Map.entry("language", "auth.language"),
            Map.entry("allowOfflinePlayers", "offline.allow-players"), Map.entry("allowMoreOfflineUsernameCharacters", "offline.allow-more-username-characters"),
            Map.entry("allowUnicodeOfflineUsernameCharacters", "offline.allow-unicode-username-characters"), Map.entry("loginTimeout", "login.timeout-seconds"),
            Map.entry("loginReminderSeconds", "login.reminder-seconds"), Map.entry("minPasswordLength", "login.min-password-length"),
            Map.entry("maxPasswordLength", "login.max-password-length"), Map.entry("maxConcurrentSessionsPerIp", "security.max-sessions-per-ip"),
            Map.entry("sessionLimitKickMessage", "security.session-limit-kick-message"), Map.entry("enableUsernameLoginFailureLock", "security.username-failure-lock"),
            Map.entry("usernameLoginFailureLimit", "security.username-failure-limit"), Map.entry("usernameLoginFailureLockSeconds", "security.username-failure-lock-seconds"),
            Map.entry("enableIpLoginFailureLock", "security.ip-failure-lock"), Map.entry("ipLoginFailureLimit", "security.ip-failure-limit"),
            Map.entry("ipLoginFailureLockSeconds", "security.ip-failure-lock-seconds"), Map.entry("enableWhitelist", "features.whitelist"),
            Map.entry("enableCustomBan", "features.custom-ban"), Map.entry("enablePlayerDataMigration", "features.player-data-migration"),
            Map.entry("migrationBanSeconds", "features.migration-ban-seconds"), Map.entry("enableAutoLogTps", "integrations.tps-footer"),
            Map.entry("autoLogTpsDelayTicks", "integrations.tps-footer-delay-ticks"), Map.entry("enableLogFilter", "integrations.log-filter"),
            Map.entry("enableRecipeViewerSync", "integrations.recipe-viewer-sync"));

    private FoliaConfigMigration() { }

    static void apply(FileConfiguration config) {
        LEGACY_ALIASES.forEach((legacyKey, nestedKey) -> {
            if (!config.contains(legacyKey) && config.contains(nestedKey)) {
                config.set(legacyKey, config.get(nestedKey));
            }
        });
    }
}
