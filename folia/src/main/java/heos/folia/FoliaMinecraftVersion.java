package heos.folia;

final class FoliaMinecraftVersion {
    private FoliaMinecraftVersion() { }

    static boolean isAtLeast(String current, String minimum) {
        String[] currentParts = current.split("\\.");
        String[] minimumParts = minimum.split("\\.");
        for (int index = 0; index < Math.max(currentParts.length, minimumParts.length); index++) {
            int comparison = Integer.compare(part(currentParts, index), part(minimumParts, index));
            if (comparison != 0) return comparison > 0;
        }
        return true;
    }

    private static int part(String[] parts, int index) {
        if (index >= parts.length) return 0;
        try { return Integer.parseInt(parts[index]); } catch (NumberFormatException ignored) { return 0; }
    }
}
