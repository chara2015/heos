package heos.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import heos.integrations.Permissions;
import heos.interfaces.PlayerAuth;
import heos.storage.PlayerData;
import heos.utils.HeosLogger;
import heos.utils.LoginFailureTracker;
import heos.utils.Messages;
import heos.utils.PasswordHasher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Command endpoint for completing a local-account login. */
public final class LoginCommand {
    private LoginCommand() { }

    public static void registerCommand(CommandDispatcher<CommandSourceStack> dispatcher) { register(dispatcher); }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("login")
                .requires(Permissions.require("heos.commands.login", true))
                .then(Commands.argument("password", StringArgumentType.string()).executes(LoginCommand::fromCommand))
                .executes(context -> hint(context.getSource())));
        dispatcher.register(Commands.literal("l")
                .requires(Permissions.require("heos.commands.login", true))
                .redirect(dispatcher.getRoot().getChild("login")));
    }

    private static int fromCommand(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return authenticate(context.getSource().getPlayerOrException(), StringArgumentType.getString(context, "password"));
    }

    public static int execute(ServerPlayer player, String password) { return authenticate(player, password); }

    public static int authenticate(ServerPlayer player, String password) {
        PlayerAuth state = (PlayerAuth) player;
        String name = player.getName().getString();
        String address = state.heos$getIpAddress();
        if (LoginFailureTracker.isBlocked(name, address)) return disconnect(player, LoginFailureTracker.blockMessage(player, name, address));
        if (state.heos$isAuthenticated()) return message(player, Messages.alreadyLoggedIn(player), 0);
        if (state.heos$canSkipAuth()) return message(player, Messages.premiumNoLogin(player), 0);

        PlayerData account = state.heos$getPlayerData();
        if (account == null || !account.isRegistered()) return message(player, Messages.notRegistered(player), 0);
        if (!PasswordHasher.verifyPassword(password, account.passwordHash)) return failedAttempt(player, name, address);

        LoginFailureTracker.reset(name, address);
        if (PasswordHasher.needsRehash(account.passwordHash)) {
            String replacement = PasswordHasher.hashPassword(password);
            if (replacement != null) account.passwordHash = replacement;
        }
        account.lastIp = address;
        account.lastLoginTime = System.currentTimeMillis();
        account.save();
        state.heos$setAuthenticated(true);
        HeosLogger.info("Local account logged in: " + name);
        return message(player, Messages.loginSuccess(player), 1);
    }

    private static int failedAttempt(ServerPlayer player, String name, String address) {
        HeosLogger.warn("Rejected incorrect password for " + name);
        if (LoginFailureTracker.recordFailure(name, address)) return disconnect(player, LoginFailureTracker.blockMessage(player, name, address));
        return message(player, Messages.wrongPassword(player), 0);
    }

    private static int hint(CommandSourceStack source) {
        source.sendSystemMessage(Component.literal(Messages.loginInputHint(source.getPlayer())));
        return 0;
    }

    private static int message(ServerPlayer player, String text, int result) {
        player.sendSystemMessage(Component.literal(text), false);
        return result;
    }

    private static int disconnect(ServerPlayer player, String text) {
        player.connection.disconnect(Component.literal(text));
        return 0;
    }
}
