package heos;

import heos.commands.BanCommands;
import heos.commands.ChangePasswordCommand;
import heos.commands.HeosAdminCommand;
import heos.commands.LoginCommand;
import heos.commands.RulesCommand;
import heos.commands.RegisterCommand;
import heos.event.AuthEventHandler;
import heos.textreplay.TextReplayContainerService;
import heos.integrations.RecipeSyncFeature;
import heos.integrations.ViaVersionDetailsFeature;
import heos.utils.HeosLogger;
import heos.utils.LogFilterService;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.loader.api.FabricLoader;
//? if < 1.21.2 {
/*import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.ItemStack;
*///?}
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;

/**
 * Fabric entrypoint for Heos.
 */
public class HeosFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        Heos.gameDirectory = FabricLoader.getInstance().getGameDir();

        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) {
            HeosLogger.info("Initialized Heos client compatibility features");
            return;
        }

        initializeServerFeatures();
        registerCommands();
        registerLifecycleHooks();
        registerPlayerGuards();
    }

    private void initializeServerFeatures() {
        RecipeSyncFeature.initialize();
        ViaVersionDetailsFeature.initialize();
        LogFilterService.installConfiguredFilters();
    }

    private void registerCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            LoginCommand.register(dispatcher);
            RegisterCommand.register(dispatcher);
            ChangePasswordCommand.register(dispatcher);
            HeosAdminCommand.register(dispatcher);
            BanCommands.register(dispatcher);
            RulesCommand.register(dispatcher);
        });
    }

    private void registerLifecycleHooks() {
        ServerLifecycleEvents.SERVER_STARTED.register(Heos::onStartServer);
        ServerLifecycleEvents.SERVER_STOPPED.register(Heos::onStopServer);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> TextReplayContainerService.closeContainer(handler.player));
    }

    private void registerPlayerGuards() {
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> AuthEventHandler.onBreakBlock(player));
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            InteractionResult result = AuthEventHandler.onUseBlock(player);
            if (result == InteractionResult.PASS && player instanceof ServerPlayer serverPlayer) {
                TextReplayContainerService.onUseBlock(serverPlayer, world, hitResult, player.getItemInHand(hand));
            }
            return result;
        });
        registerItemGuard();
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> AuthEventHandler.onAttackEntity(player));
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            InteractionResult result = AuthEventHandler.onUseEntity(player);
            if (result == InteractionResult.PASS && player instanceof ServerPlayer serverPlayer) {
                TextReplayContainerService.onUseEntity(serverPlayer, entity, player.getItemInHand(hand));
            }
            return result;
        });
    }

    private void registerItemGuard() {
        //? if >= 1.21.2 {
        UseItemCallback.EVENT.register((player, world, hand) -> AuthEventHandler.onUseItem(player));
        //?} else {
        /*UseItemCallback.EVENT.register((player, world, hand) -> {
            InteractionResult result = AuthEventHandler.onUseItem(player);
            if (result == InteractionResult.FAIL) {
                return InteractionResultHolder.fail(ItemStack.EMPTY);
            }
            if (result == InteractionResult.SUCCESS) {
                return InteractionResultHolder.success(ItemStack.EMPTY);
            }
            return InteractionResultHolder.pass(ItemStack.EMPTY);
        });
        *///?}
    }
}
