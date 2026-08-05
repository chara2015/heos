package heos.folia.event;

import heos.folia.commands.FoliaBanCommands;
import heos.folia.commands.FoliaMigrationCommands;
import heos.folia.rules.FoliaRuleAgreementService;
import heos.folia.utils.FoliaMessages;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.ServerCommandEvent;

import java.util.Arrays;
import java.util.Locale;

public final class FoliaCommandInterceptor implements Listener {
    private final FoliaAuthService authService;
    private final FoliaAuthCommandDispatcher authCommands;
    private final FoliaRuleAgreementService rulesService;
    private final FoliaBanCommands banCommands;
    private final FoliaMigrationCommands migrationCommands;

    public FoliaCommandInterceptor(FoliaAuthService authService, FoliaRuleAgreementService rulesService, FoliaBanCommands banCommands, FoliaMigrationCommands migrationCommands) {
        this.authService = authService;
        this.authCommands = new FoliaAuthCommandDispatcher(authService);
        this.rulesService = rulesService;
        this.banCommands = banCommands;
        this.migrationCommands = migrationCommands;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    void onPlayerCommand(PlayerCommandPreprocessEvent event) {
        ParsedCommand parsed = parse(event.getMessage());
        if (parsed == null || !execute(event.getPlayer(), parsed.root, parsed.args)) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    void onServerCommand(ServerCommandEvent event) {
        ParsedCommand parsed = parse(event.getCommand());
        if (parsed == null || !execute(event.getSender(), parsed.root, parsed.args)) {
            return;
        }
        event.setCancelled(true);
    }

    private boolean execute(CommandSender sender, String root, String[] args) {
        return switch (root) {
            case "login", "l", "register", "reg", "changepassword", "changepw" -> authCommands.handle(sender, root, args);
            case "rules" -> rules(sender, args);
            case "heos-internal-migration" -> internalMigration(sender, args);
            case "ban", "ban-ip", "unban", "unban-ip", "banlist" -> banCommands.onSubcommand(sender, root, args);
            case "pardon" -> banCommands.onSubcommand(sender, "unban", args);
            case "pardon-ip" -> banCommands.onSubcommand(sender, "unban-ip", args);
            default -> false;
        };
    }

    private boolean internalMigration(CommandSender sender, String[] args) {
        if (sender instanceof Player player && args.length == 2) {
            migrationCommands.handleInternalAction(player, args[0], args[1]);
        }
        return true;
    }

    private boolean rules(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player) || args.length != 1) return true;
        return switch (args[0].toLowerCase(Locale.ROOT)) {
            case "agree" -> {
                if (rulesService.agree(player, authService.playerData(player))) {
                    authService.sendAuthPrompt(player);
                }
                yield true;
            }
            case "decline" -> {
                rulesService.decline(player);
                yield true;
            }
            case "done" -> rulesService.complete(player, authService.playerData(player));
            default -> true;
        };
    }

    private static ParsedCommand parse(String commandLine) {
        String normalized = commandLine.startsWith("/") ? commandLine.substring(1) : commandLine;
        normalized = normalized.trim();
        if (normalized.isEmpty()) {
            return null;
        }
        String[] split = normalized.split("\\s+");
        String root = split[0].toLowerCase(Locale.ROOT);
        String[] args = split.length == 1 ? new String[0] : Arrays.copyOfRange(split, 1, split.length);
        return new ParsedCommand(root, args);
    }

    private record ParsedCommand(String root, String[] args) {
    }
}
