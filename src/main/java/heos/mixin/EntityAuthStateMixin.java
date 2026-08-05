package heos.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import heos.utils.AuthPlayers;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Applies pre-login visibility and damage protection to players carrying Heos auth state.
 */
@Mixin(Entity.class)
public abstract class EntityAuthStateMixin {
    @ModifyReturnValue(method = "isInvisible()Z", at = @At("RETURN"))
    private boolean heos$includeAuthenticationCloak(boolean original) {
        return original || AuthPlayers.isRealPlayerWaitingForAuth(this);
    }

    @ModifyReturnValue(method = "isInvulnerable()Z", at = @At("RETURN"))
    private boolean heos$includeAuthenticationShield(boolean original) {
        return original || AuthPlayers.isRealPlayerWaitingForAuth(this);
    }
}
