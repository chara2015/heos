package heos.mixin;

import heos.utils.AuthPlayers;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Covers target assignments that do not pass through TargetingConditions,
 * such as retaliation and owner/anger-driven mob behaviour.
 */
@Mixin(Mob.class)
public abstract class MobTargetMixin {
    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void heos$rejectProtectedPlayerTarget(LivingEntity target, CallbackInfo ci) {
        if (AuthPlayers.isRealPlayerWaitingForAuth(target)) {
            ci.cancel();
        }
    }
}
