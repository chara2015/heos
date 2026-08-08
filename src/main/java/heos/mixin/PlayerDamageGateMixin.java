package heos.mixin;

import heos.utils.AuthPlayers;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Blocks health loss while a player is still waiting for login or registration.
 */
@Mixin(Player.class)
public abstract class PlayerDamageGateMixin extends LivingEntity {
    protected PlayerDamageGateMixin(EntityType<? extends LivingEntity> type, Level level) {
        super(type, level);
    }

    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void heos$cancelDamageForLockedSession(ServerLevel serverLevel, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!AuthPlayers.isRealPlayerWaitingForAuth(this)) {
            return;
        }
        // Stop at the server damage entry point, before hurt animation,
        // retaliation hooks, enchantments, or third-party healing mechanics
        // can react to the attempted damage and consume their resources.
        cir.setReturnValue(false);
    }
}
