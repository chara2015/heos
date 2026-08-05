package heos.folia;

import heos.folia.event.FoliaAuthListener;
import heos.folia.event.FoliaAuthService;
import heos.folia.commands.FoliaBanCommands;
import heos.folia.storage.FoliaBanData;
import heos.folia.commands.FoliaMigrationCommands;
import heos.folia.event.FoliaCommandInterceptor;
import heos.folia.integrations.FoliaRecipeSyncService;
import heos.folia.rules.FoliaRuleAgreementService;
import heos.folia.storage.FoliaStorage;
import heos.folia.storage.FoliaWhitelistData;
import heos.folia.utils.FoliaLoginUsernameValidationBypassService;
import heos.folia.utils.FoliaTpsDisplayService;
import org.bukkit.plugin.java.JavaPlugin;

public final class HeosFoliaPlugin extends JavaPlugin {
    private static final String MOD_AUTHOR = "chara201x, chatgpt, claude";

    private FoliaAuthService authService;
    private FoliaStorage storage;
    private FoliaBanData banData;
    private FoliaWhitelistData whitelistData;
    private FoliaTpsDisplayService tpsDisplayService;
    private FoliaRecipeSyncService recipeSyncService;
    private FoliaLoginUsernameValidationBypassService usernameValidationBypassService;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        applyConfigAliases();
        heos.folia.utils.FoliaMessages.init(this);
        heos.folia.utils.FoliaLogFilterService.installConfiguredFilters(this);
        this.storage = new FoliaStorage(getDataFolder().toPath());
        storage.initialize();
        FoliaRuleAgreementService rulesService = new FoliaRuleAgreementService(this, storage);
        if (getConfig().getBoolean("rules.update", false)) {
            int cleared = storage.clearRuleAgreements();
            getConfig().set("rules.update", false);
            saveConfig();
            getLogger().info("Rules updated; cleared " + cleared + " player rule agreements");
        }
        this.banData = FoliaBanData.load(getDataFolder().toPath(), getLogger());
        this.whitelistData = FoliaWhitelistData.load(getDataFolder().toPath(), getLogger());
        this.tpsDisplayService = new FoliaTpsDisplayService(this);
        this.usernameValidationBypassService = new FoliaLoginUsernameValidationBypassService(this, banData, whitelistData);
        usernameValidationBypassService.install();

        this.authService = new FoliaAuthService(this, storage, tpsDisplayService);
        authService.setRulesService(rulesService);
        FoliaBanCommands banCommands = new FoliaBanCommands(banData, storage);
        FoliaMigrationCommands migrationCommands = new FoliaMigrationCommands(this, storage, banData);
        getServer().getPluginManager().registerEvents(new FoliaCommandInterceptor(authService, rulesService, banCommands, migrationCommands), this);
        getServer().getPluginManager().registerEvents(new FoliaAuthListener(this, authService, rulesService, banData, whitelistData), this);
        FoliaCommandRegistry.register(this, authService, storage, whitelistData, banCommands, migrationCommands);
        boolean recipeViewerSyncEnabled = isRecipeViewerSyncEnabled();
        if (recipeViewerSyncEnabled) {
            this.recipeSyncService = new FoliaRecipeSyncService(this);
        }

        logStartupBanner();
    }

    private void logStartupBanner() {
        getLogger().info("=================================");
        getLogger().info("  _   _ _____    ___  ____  ");
        getLogger().info(" | | | | ____|  / _ \\/ ___| ");
        getLogger().info(" | |_| |  _|   | | | \\___ \\ ");
        getLogger().info(" |  _  | |___  | |_| |___) |");
        getLogger().info(" |_| |_|_____|  \\___/|____/ ");
        getLogger().info("=================================");
        getLogger().info("Mod id: " + getDescription().getName().toLowerCase());
        getLogger().info("Mod version: " + getDescription().getVersion());
        getLogger().info("Mod author: " + MOD_AUTHOR);
        getLogger().info("Minecraft version: " + minecraftVersion());
    }

    private void applyConfigAliases() {
        FoliaConfigMigration.apply(getConfig());
    }

    @Override
    public void onDisable() {
        if (authService != null) {
            authService.close();
        }
        if (tpsDisplayService != null) {
            tpsDisplayService.close();
        }
        if (recipeSyncService != null) {
            recipeSyncService.close();
        }
        if (usernameValidationBypassService != null) {
            usernameValidationBypassService.close();
        }
    }

    private boolean isRecipeViewerSyncEnabled() {
        return getConfig().getBoolean("enableRecipeViewerSync", false)
                && FoliaMinecraftVersion.isAtLeast(minecraftVersion(), "1.21.2");
    }

    private String minecraftVersion() {
        return getServer().getBukkitVersion().split("-", 2)[0];
    }

}
