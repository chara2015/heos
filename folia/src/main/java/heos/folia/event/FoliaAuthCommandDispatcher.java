package heos.folia.event;

import heos.folia.utils.FoliaMessages;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Locale;

/** Shared command-line dispatch for authentication commands intercepted before Bukkit routing. */
final class FoliaAuthCommandDispatcher {
    private final FoliaAuthService authService;

    FoliaAuthCommandDispatcher(FoliaAuthService authService) {
        this.authService = authService;
    }

    boolean handle(CommandSender sender, String root, String[] args) {
        return switch (root.toLowerCase(Locale.ROOT)) {
            case "login", "l" -> login(sender, args);
            case "register", "reg" -> register(sender, args);
            case "changepassword", "changepw" -> changePassword(sender, args);
            default -> false;
        };
    }

    private boolean login(CommandSender sender, String[] args) {
        Player player = player(sender);
        if (player == null) return true;
        if (args.length != 1) return usage(sender, "text.heos.usageLogin");
        authService.login(player, args[0]);
        return true;
    }

    private boolean register(CommandSender sender, String[] args) {
        Player player = player(sender);
        if (player == null) return true;
        if (args.length != 2) return usage(sender, "text.heos.usageRegister");
        authService.register(player, args[0], args[1]);
        return true;
    }

    private boolean changePassword(CommandSender sender, String[] args) {
        Player player = player(sender);
        if (player == null) return true;
        if (args.length != 2) return usage(sender, "text.heos.usageChangePassword");
        authService.changePassword(player, args[0], args[1]);
        return true;
    }

    private static Player player(CommandSender sender) {
        if (sender instanceof Player player) return player;
        sender.sendMessage(ChatColor.RED + FoliaMessages.text(sender, "text.heos.playerOnlyCommand"));
        return null;
    }

    private static boolean usage(CommandSender sender, String messageKey) {
        sender.sendMessage(ChatColor.RED + FoliaMessages.text(sender, messageKey));
        return true;
    }
}
