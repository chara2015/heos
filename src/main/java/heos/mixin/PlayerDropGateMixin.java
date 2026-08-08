package heos.mixin;

import heos.utils.AuthPlayers;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Prevents every server-side player-drop path while the session is protected. */
@Mixin(ServerPlayer.class)
public abstract class PlayerDropGateMixin {
    @Inject(method = "drop(Z)V", at = @At("HEAD"), cancellable = true)
    private void heos$preventDropBeforeAuthentication(boolean dropAll, CallbackInfo ci) {
        if (AuthPlayers.isRealPlayerWaitingForAuth(this)) {
            ci.cancel();
        }
    }
}
