package heos.folia;

import heos.folia.commands.FoliaAdminCommands;
import heos.folia.commands.FoliaAuthCommands;
import heos.folia.commands.FoliaBanCommands;
import heos.folia.commands.FoliaMigrationCommands;
import heos.folia.event.FoliaAuthService;
import heos.folia.storage.FoliaStorage;
import heos.folia.storage.FoliaWhitelistData;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.Plugin;

/** Registers Bukkit commands from one place; command implementations remain feature-owned. */
final class FoliaCommandRegistry {
    private FoliaCommandRegistry() { }

    static void register(
            Plugin plugin,
            FoliaAuthService authService,
            FoliaStorage storage,
            FoliaWhitelistData whitelistData,
            FoliaBanCommands banCommands,
            FoliaMigrationCommands migrationCommands
    ) {
        FoliaAuthCommands authCommands = new FoliaAuthCommands(authService);
        for (String command : new String[] {"login", "register", "changepassword"}) bind(plugin, command, authCommands);
        for (String command : new String[] {"ban", "ban-ip", "unban", "unban-ip", "banlist"}) bind(plugin, command, banCommands);
        bind(plugin, "heos", new FoliaAdminCommands(plugin, storage, whitelistData, migrationCommands, authService, banCommands));
    }

    private static void bind(Plugin plugin, String name, CommandExecutor executor) {
        PluginCommand command = plugin.getServer().getPluginCommand(name);
        if (command == null) {
            plugin.getLogger().warning("Command is missing from plugin.yml: " + name);
            return;
        }
        command.setExecutor(executor);
        if (executor instanceof org.bukkit.command.TabCompleter completer) command.setTabCompleter(completer);
    }
}
