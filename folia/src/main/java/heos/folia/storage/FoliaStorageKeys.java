package heos.folia.storage;

import java.util.Locale;

/** Canonical and legacy key formats used by the player-data table. */
final class FoliaStorageKeys {
    private FoliaStorageKeys() { }

    static String canonical(String username) {
        return username.toLowerCase(Locale.ENGLISH);
    }

    static String legacy(String username, boolean onlineAccount) {
        return (onlineAccount ? "online:" : "offline:") + canonical(username);
    }

    static String keyFor(FoliaPlayerData data) {
        if (data.storageKey == null || data.storageKey.isEmpty()) data.storageKey = canonical(data.username);
        return data.storageKey;
    }
}
