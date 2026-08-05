package heos.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import heos.Heos;
import heos.integrations.Permissions;
import heos.interfaces.PlayerAuth;
import heos.storage.PlayerData;
import heos.utils.HeosLogger;
import heos.utils.Messages;
import heos.utils.PasswordHasher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Creates the password record used by offline accounts. */
public final class RegisterCommand {
    private RegisterCommand() { }

    public static void registerCommand(CommandDispatcher<CommandSourceStack> dispatcher) { register(dispatcher); }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("register")
                .requires(Permissions.require("heos.commands.register", true))
                .then(Commands.argument("password", StringArgumentType.string())
                        .then(Commands.argument("confirmPassword", StringArgumentType.string()).executes(RegisterCommand::fromCommand)))
                .executes(context -> hint(context.getSource())));
        dispatcher.register(Commands.literal("reg")
                .requires(Permissions.require("heos.commands.register", true))
                .redirect(dispatcher.getRoot().getChild("register")));
    }

    private static int fromCommand(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return createAccount(context.getSource().getPlayerOrException(), StringArgumentType.getString(context, "password"), StringArgumentType.getString(context, "confirmPassword"));
    }

    public static int execute(ServerPlayer player, String password, String confirmation) { return createAccount(player, password, confirmation); }

    public static int createAccount(ServerPlayer player, String password, String confirmation) {
        PlayerAuth state = (PlayerAuth) player;
        if (state.heos$isAuthenticated()) return reply(player, Messages.alreadyLoggedIn(player));
        if (state.heos$canSkipAuth()) return reply(player, Messages.premiumNoRegister(player));
        PlayerData account = state.heos$getPlayerData();
        if (account == null) return reply(player, Messages.registerFailed(player));
        if (account.isRegistered()) return reply(player, Messages.alreadyRegistered(player));
        String issue = passwordIssue(player, password, confirmation);
        if (issue != null) return reply(player, issue);

        String hash = PasswordHasher.hashPassword(password);
        if (hash == null) {
            HeosLogger.error("Unable to hash registration password for " + player.getName().getString());
            return reply(player, Messages.registerFailed(player));
        }
        long now = System.currentTimeMillis();
        account.passwordHash = hash;
        account.lastIp = state.heos$getIpAddress();
        account.uuid = player.getUUID();
        account.registeredTime = now;
        account.lastLoginTime = now;
        account.save();
        state.heos$setAuthenticated(true);
        player.sendSystemMessage(Component.literal(Messages.registerSuccess(player)), false);
        player.sendSystemMessage(Component.literal(Messages.keepPasswordSafe(player)), false);
        HeosLogger.info("Local account registered: " + player.getName().getString());
        return 1;
    }

    private static String passwordIssue(ServerPlayer player, String password, String confirmation) {
        if (!password.equals(confirmation)) return Messages.passwordMismatch(player);
        if (password.length() < Heos.getConfig().minPasswordLength) return Messages.passwordTooShort(player);
        if (password.length() > Heos.getConfig().maxPasswordLength) return Messages.passwordTooLong(player);
        return null;
    }

    private static int hint(CommandSourceStack source) {
        source.sendSystemMessage(Component.literal(Messages.registerInputHint(source.getPlayer())));
        return 0;
    }

    private static int reply(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text), false);
        return 0;
    }
}
