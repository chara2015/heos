package heos.textreplay;

import heos.interfaces.PlayerAuth;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;

/** Classifies the executor using the same synthetic-player rule as login. */
final class TextReplayActor {
    private TextReplayActor() {
    }

    static Kind classify(ServerPlayer player) {
        if (player.getClass() == ServerPlayer.class) {
            return Kind.REAL_CLIENT;
        }
        Connection connection = null;
        try {
            connection = ((PlayerAuth) (Object) player).heos$getConnection();
        } catch (ClassCastException ignored) {
            // A non-standard player that bypassed the auth mixin is still
            // auditable, but must not be mistaken for a real client.
        }
        return connection != null && connection.isMemoryConnection()
                ? Kind.SYNTHETIC_PLAYER
                : Kind.UNKNOWN_AUTOMATED_PLAYER;
    }

    enum Kind {
        REAL_CLIENT,
        SYNTHETIC_PLAYER,
        UNKNOWN_AUTOMATED_PLAYER
    }
}
