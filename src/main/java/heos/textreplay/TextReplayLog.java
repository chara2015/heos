package heos.textreplay;

import heos.storage.StoragePaths;
import heos.utils.HeosLogger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.Deflater;

/**
 * Append-only per-player TextReplay storage. Each event is an individually
 * compressed binary frame, so a segment can be rotated by its real on-disk
 * size without rewriting earlier records.
 */
final class TextReplayLog {
    private static final byte[] HEADER = new byte[]{'H', 'E', 'O', 'S', 'A', 'U', 'D', 1};
    private static final byte CONTAINER_EVENT = 1;
    private static final Map<UUID, Set<String>> KNOWN_ITEM_DEFINITIONS = new HashMap<>();

    private TextReplayLog() {
    }

    static synchronized void appendContainer(ContainerEvent event, int maxSegmentBytes) {
        try {
            Path playerRoot = StoragePaths.root().resolve("textreplay").resolve("players").resolve(event.playerId().toString());
            writeProfile(playerRoot, event.playerName());
            writeItemDefinitions(playerRoot, event.playerId(), event.itemDefinitions());
            byte[] frame = frame(encodeContainer(event));
            Path dailyRoot = playerRoot.resolve(LocalDate.ofInstant(Instant.ofEpochMilli(event.time()), ZoneId.systemDefault()).toString());
            Files.createDirectories(dailyRoot);
            Path segment = segmentFor(dailyRoot, frame.length, Math.max(65_536, maxSegmentBytes));
            if (!Files.exists(segment)) {
                Files.write(segment, HEADER, StandardOpenOption.CREATE_NEW);
            }
            Files.write(segment, frame, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
        } catch (Exception exception) {
            HeosLogger.error("Failed to append player audit event", exception);
        }
    }

    static ItemRef itemRef(ItemStack stack) {
        if (stack.isEmpty()) {
            return ItemRef.EMPTY;
        }
        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        String definition = componentDefinition(stack);
        return definition.isEmpty()
                ? new ItemRef(itemId, "", "")
                : new ItemRef(itemId, sha256(definition), definition);
    }

    private static String componentDefinition(ItemStack stack) {
        //? if >= 1.20.5 {
        if (stack.getComponentsPatch().isEmpty()) {
            return "";
        }
        //?} else {
        /*if (!stack.hasTag()) {
            return "";
        }
        *///?}
        // A count-independent vanilla representation includes every component
        // (or legacy NBT) and is only written once per fingerprint.
        return stack.copyWithCount(1).toString();
    }

    private static byte[] encodeContainer(ContainerEvent event) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(256);
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeByte(CONTAINER_EVENT);
            output.writeLong(event.time());
            writeString(output, event.playerName());
            output.writeByte(event.executorKind().ordinal());
            writeString(output, event.targetKind());
            writeString(output, event.targetId());
            writePosition(output, event.targetPosition());
            writeString(output, event.hitFace());
            output.writeInt(event.hitX16());
            output.writeInt(event.hitY16());
            output.writeInt(event.hitZ16());
            writeItem(output, event.usedItem());
            output.writeBoolean(!event.inventoryOwnerId().isEmpty());
            if (!event.inventoryOwnerId().isEmpty()) {
                writeString(output, event.inventoryOwnerId());
                writeString(output, event.inventoryOwnerName());
                output.writeByte(event.inventoryOwnerKind().ordinal());
            }
            writeString(output, event.world());
            output.writeInt(event.playerX16());
            output.writeInt(event.playerY16());
            output.writeInt(event.playerZ16());
            writePosition(output, event.position());
            writeString(output, event.containerType());
            output.writeBoolean(event.machineContainer());
            if (event.machineContainer()) {
                output.writeInt(event.slotChanges().size());
                for (SlotChange change : event.slotChanges()) {
                    output.writeInt(change.slot());
                    writeItem(output, change.before());
                    writeItem(output, change.after());
                }
            } else {
                output.writeInt(event.deltas().size());
                for (ItemDelta delta : event.deltas()) {
                    writeItem(output, delta.item());
                    output.writeInt(delta.amount());
                }
            }
        }
        return bytes.toByteArray();
    }

    private static byte[] frame(byte[] payload) throws IOException {
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION, true);
        deflater.setInput(payload);
        deflater.finish();
        byte[] buffer = new byte[8_192];
        ByteArrayOutputStream compressed = new ByteArrayOutputStream(payload.length / 2);
        while (!deflater.finished()) {
            int written = deflater.deflate(buffer);
            if (written == 0 && !deflater.finished()) {
                throw new IOException("Audit event compression stalled");
            }
            compressed.write(buffer, 0, written);
        }
        deflater.end();
        byte[] compressedBytes = compressed.toByteArray();
        ByteArrayOutputStream framed = new ByteArrayOutputStream(compressedBytes.length + Integer.BYTES);
        try (DataOutputStream output = new DataOutputStream(framed)) {
            output.writeInt(compressedBytes.length);
            output.write(compressedBytes);
        }
        return framed.toByteArray();
    }

    private static Path segmentFor(Path dailyRoot, int nextFrameSize, int maxBytes) throws IOException {
        int index = 1;
        while (true) {
            Path candidate = dailyRoot.resolve("events-%06d.textreplay".formatted(index));
            long currentSize = Files.exists(candidate) ? Files.size(candidate) : HEADER.length;
            if (currentSize == HEADER.length || currentSize + nextFrameSize <= maxBytes) {
                return candidate;
            }
            index++;
        }
    }

    private static void writeItemDefinitions(Path playerRoot, UUID playerId, List<ItemRef> definitions) throws IOException {
        if (definitions.isEmpty()) {
            return;
        }
        Files.createDirectories(playerRoot);
        Path dictionary = playerRoot.resolve("items.heosdict");
        Set<String> known = KNOWN_ITEM_DEFINITIONS.computeIfAbsent(playerId, ignored -> loadKnownDefinitions(dictionary));
        try (DataOutputStream output = new DataOutputStream(Files.newOutputStream(dictionary,
                StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND))) {
            for (ItemRef definition : definitions) {
                if (definition.fingerprint().isEmpty() || !known.add(definition.fingerprint())) {
                    continue;
                }
                writeString(output, definition.fingerprint());
                writeString(output, definition.itemId());
                writeString(output, definition.definition());
            }
        }
    }

    private static Set<String> loadKnownDefinitions(Path dictionary) {
        Set<String> known = new HashSet<>();
        if (!Files.isRegularFile(dictionary)) {
            return known;
        }
        try (DataInputStream input = new DataInputStream(Files.newInputStream(dictionary))) {
            while (true) {
                known.add(readString(input));
                readString(input);
                readString(input);
            }
        } catch (EOFException ignored) {
            return known;
        } catch (IOException exception) {
            HeosLogger.warn("Failed to read audit item dictionary " + dictionary);
            return known;
        }
    }

    private static void writeProfile(Path playerRoot, String playerName) throws IOException {
        Files.createDirectories(playerRoot);
        Path profile = playerRoot.resolve("profile.txt");
        String current = Files.isRegularFile(profile) ? Files.readString(profile, StandardCharsets.UTF_8) : "";
        if (!current.contains("name=" + playerName + "\n")) {
            Files.writeString(profile, "name=" + playerName + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
        }
    }

    private static void writePosition(DataOutputStream output, BlockPos position) throws IOException {
        output.writeInt(position.getX());
        output.writeInt(position.getY());
        output.writeInt(position.getZ());
    }

    private static void writeItem(DataOutputStream output, ItemRef item) throws IOException {
        writeString(output, item.itemId());
        writeString(output, item.fingerprint());
    }

    private static void writeString(DataOutputStream output, String value) throws IOException {
        byte[] data = value.getBytes(StandardCharsets.UTF_8);
        output.writeInt(data.length);
        output.write(data);
    }

    private static String readString(DataInputStream input) throws IOException {
        int length = input.readInt();
        if (length < 0 || length > 16 * 1024 * 1024) {
            throw new IOException("Invalid audit string length: " + length);
        }
        byte[] data = input.readNBytes(length);
        if (data.length != length) {
            throw new EOFException();
        }
        return new String(data, StandardCharsets.UTF_8);
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte current : digest) {
                result.append(String.format("%02x", current));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    record ItemRef(String itemId, String fingerprint, String definition) {
        static final ItemRef EMPTY = new ItemRef("minecraft:air", "", "");
    }

    record ItemDelta(ItemRef item, int amount) {
    }

    record SlotChange(int slot, ItemRef before, ItemRef after) {
    }

    record ContainerEvent(UUID playerId, String playerName, TextReplayActor.Kind executorKind,
                          String targetKind, String targetId, BlockPos targetPosition, String hitFace,
                          int hitX16, int hitY16, int hitZ16, ItemRef usedItem,
                          String inventoryOwnerId, String inventoryOwnerName, TextReplayActor.Kind inventoryOwnerKind,
                          long time, String world,
                          int playerX16, int playerY16, int playerZ16, BlockPos position,
                          String containerType, boolean machineContainer,
                          List<ItemDelta> deltas, List<SlotChange> slotChanges,
                          List<ItemRef> itemDefinitions) {
    }
}
