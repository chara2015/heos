package heos.folia.event;

import heos.folia.storage.FoliaPlayerData;

/** Mutable state for one connected player, owned by {@link FoliaAuthService}. */
final class FoliaAuthSession {
    final FoliaPlayerData data;
    volatile boolean authenticated;
    volatile String ip = "";

    FoliaAuthSession(FoliaPlayerData data, boolean authenticated) {
        this.data = data;
        this.authenticated = authenticated;
    }
}
