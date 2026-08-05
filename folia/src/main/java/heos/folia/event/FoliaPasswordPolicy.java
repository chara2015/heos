package heos.folia.event;

import org.bukkit.configuration.file.FileConfiguration;

/** Centralizes password length rules so registration and password changes cannot drift. */
final class FoliaPasswordPolicy {
    private final int minimumLength;
    private final int maximumLength;

    private FoliaPasswordPolicy(int minimumLength, int maximumLength) {
        this.minimumLength = minimumLength;
        this.maximumLength = Math.max(minimumLength, maximumLength);
    }

    static FoliaPasswordPolicy from(FileConfiguration config) {
        return new FoliaPasswordPolicy(
                Math.max(1, config.getInt("minPasswordLength", 4)),
                config.getInt("maxPasswordLength", 32));
    }

    Violation validate(String password) {
        if (password.length() < minimumLength) return Violation.TOO_SHORT;
        return password.length() > maximumLength ? Violation.TOO_LONG : null;
    }

    int minimumLength() { return minimumLength; }
    int maximumLength() { return maximumLength; }

    enum Violation { TOO_SHORT, TOO_LONG }
}
