package heos.event;

import heos.interfaces.PlayerAuth;
import heos.rules.RuleAgreementService;
import heos.utils.AuthPlayers;
import net.minecraft.network.protocol.Packet;
//? if >= 1.20.5 {
import net.minecraft.network.protocol.common.ServerboundClientInformationPacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
//?}
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;

/** Central policy for all actions attempted before authentication. */
public final class AuthEventHandler {
    private AuthEventHandler() { }

    public static boolean isAllowedPacket(Packet<?> packet) {
        return packet instanceof ServerboundKeepAlivePacket || packet instanceof ServerboundResourcePackPacket
                || packet instanceof ServerboundAcceptTeleportationPacket || packet instanceof ServerboundClientCommandPacket
                || packet instanceof ServerboundPongPacket || packet instanceof ServerboundClientInformationPacket
                //? if >= 1.20.5 {
                || packet instanceof ServerboundChunkBatchReceivedPacket || packet instanceof ServerboundConfigurationAcknowledgedPacket
                //?}
                || packet instanceof ServerboundChatSessionUpdatePacket || packet instanceof ServerboundCommandSuggestionPacket
                || packet instanceof ServerboundChatCommandPacket
                //? if >= 1.21.2 {
                || packet instanceof ServerboundClientTickEndPacket
                //?}
                || packet instanceof ServerboundMovePlayerPacket || packet instanceof ServerboundMoveVehiclePacket
                || packet instanceof ServerboundPlayerInputPacket;
    }

    public static InteractionResult onPlayerMove(ServerPlayer player, ServerboundMovePlayerPacket packet) {
        if (!locked(player)) return InteractionResult.PASS;
        double x = packet.getX(player.getX()), y = packet.getY(player.getY()), z = packet.getZ(player.getZ());
        float oldYaw = player.getYRot(), oldPitch = player.getXRot();
        float yaw = packet.getYRot(oldYaw), pitch = packet.getXRot(oldPitch);
        boolean positionChanged = x != player.getX() || y != player.getY() || z != player.getZ();
        boolean viewChanged = yaw != oldYaw || pitch != oldPitch;
        if (!positionChanged && !viewChanged) return InteractionResult.PASS;
        if (RuleAgreementService.isPending(player)) {
            RuleAgreementService.reopenBook(player);
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), oldYaw, oldPitch);
            return InteractionResult.FAIL;
        }
        player.setYRot(yaw); player.setXRot(pitch); player.setYHeadRot(yaw);
        if (!positionChanged) return InteractionResult.PASS;
        player.connection.teleport(player.getX(), player.getY(), player.getZ(), yaw, pitch);
        return InteractionResult.FAIL;
    }

    public static InteractionResult onPlayerChat(ServerPlayer player) { return rejectIfLocked(player); }
    public static boolean onBreakBlock(Player player) { return rejectIfLocked(player) != InteractionResult.FAIL; }
    public static InteractionResult onUseBlock(Player player) { return rejectIfLocked(player); }
    public static InteractionResult onUseItem(Player player) { return rejectIfLocked(player); }
    public static InteractionResult onTakeItem(ServerPlayer player) { return rejectIfLocked(player); }
    public static InteractionResult onInventoryAction(ServerPlayer player) { return rejectIfLocked(player); }
    public static InteractionResult onHotbarChange(ServerPlayer player) { return rejectIfLocked(player); }
    public static InteractionResult onDropItem(ServerPlayer player) { return rejectIfLocked(player); }
    public static InteractionResult onAttackEntity(Player player) { return rejectIfLocked(player); }
    public static InteractionResult onUseEntity(Player player) { return rejectIfLocked(player); }

    public static InteractionResult onPlayerCommand(ServerPlayer player, String command) {
        String root = command.trim().toLowerCase(java.util.Locale.ROOT);
        if (root.startsWith("login ") || root.startsWith("register ") || root.startsWith("l ") || root.startsWith("reg ") || root.equals("rules agree") || root.equals("rules decline") || root.equals("rules done")) return InteractionResult.PASS;
        return rejectIfLocked(player);
    }

    private static InteractionResult rejectIfLocked(Player player) {
        if (!locked(player)) return InteractionResult.PASS;
        ((PlayerAuth) player).heos$sendAuthMessage();
        return InteractionResult.FAIL;
    }

    private static boolean locked(Player player) {
        return player.getClass() == ServerPlayer.class && AuthPlayers.isRealPlayerWaitingForAuth(player);
    }
}
