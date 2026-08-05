package heos.textreplay;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

/** A configured inclusive cuboid used to limit container auditing. */
final class TextReplayRegion {
    private final String world;
    private final int minX;
    private final int minY;
    private final int minZ;
    private final int maxX;
    private final int maxY;
    private final int maxZ;

    private TextReplayRegion(String world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        this.world = world;
        this.minX = Math.min(minX, maxX);
        this.minY = Math.min(minY, maxY);
        this.minZ = Math.min(minZ, maxZ);
        this.maxX = Math.max(minX, maxX);
        this.maxY = Math.max(minY, maxY);
        this.maxZ = Math.max(minZ, maxZ);
    }

    static List<TextReplayRegion> parse(String configuredRegions) {
        List<TextReplayRegion> regions = new ArrayList<>();
        if (configuredRegions == null || configuredRegions.isBlank()) {
            return regions;
        }
        for (String rawRegion : configuredRegions.split(";")) {
            String region = rawRegion.trim();
            // Dimension identifiers contain a namespace colon themselves
            // (for example minecraft:overworld), so the final colon begins
            // the coordinate list.
            int separator = region.lastIndexOf(':');
            if (separator <= 0 || separator == region.length() - 1) {
                continue;
            }
            String[] coordinates = region.substring(separator + 1).split(",");
            if (coordinates.length != 6) {
                continue;
            }
            try {
                regions.add(new TextReplayRegion(
                        region.substring(0, separator).trim(),
                        Integer.parseInt(coordinates[0].trim()),
                        Integer.parseInt(coordinates[1].trim()),
                        Integer.parseInt(coordinates[2].trim()),
                        Integer.parseInt(coordinates[3].trim()),
                        Integer.parseInt(coordinates[4].trim()),
                        Integer.parseInt(coordinates[5].trim())
                ));
            } catch (NumberFormatException ignored) {
                // Invalid entries are ignored so one typo does not disable the audit log.
            }
        }
        return regions;
    }

    boolean contains(String world, BlockPos position) {
        return this.world.equals(world)
                && position.getX() >= minX && position.getX() <= maxX
                && position.getY() >= minY && position.getY() <= maxY
                && position.getZ() >= minZ && position.getZ() <= maxZ;
    }
}
