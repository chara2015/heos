package heos.textreplay;

import heos.Heos;
import heos.config.HeosConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Accumulates each player's container changes in memory and emits one compact
 * event when the container session closes. It never attributes another
 * player's changes to the current player.
 */
public final class TextReplayContainerService {
    private static final long PENDING_TARGET_TTL_MILLIS = 5_000L;
    private static final Map<UUID, PendingContainer> PENDING = new HashMap<>();
    private static final Map<UUID, ContainerSession> SESSIONS = new HashMap<>();
    private static String cachedRegionText = null;
    private static List<TextReplayRegion> cachedRegions = List.of();

    private TextReplayContainerService() {
    }

    public static synchronized void onUseBlock(ServerPlayer player, Level world, BlockHitResult hitResult, ItemStack usedItem) {
        if (!containersEnabled()) {
            return;
        }
        BlockPos position = hitResult.getBlockPos();
        if (!(world.getBlockEntity(position) instanceof Container)) {
            return;
        }
        //? if >= 1.21.11 {
        String worldId = world.dimension().identifier().toString();
        //?} else {
        /*String worldId = world.dimension().location().toString();
        *///?}
        if (!isAllowedRegion(worldId, position)) {
            PENDING.remove(player.getUUID());
            return;
        }
        String containerType = BuiltInRegistries.BLOCK.getKey(world.getBlockState(position).getBlock()).toString();
        PENDING.put(player.getUUID(), new PendingContainer(
                worldId,
                position.immutable(),
                containerType,
                isMachineContainer(containerType),
                "", "", TextReplayActor.Kind.REAL_CLIENT,
                "block", containerType, position.immutable(), hitResult.getDirection().getSerializedName(),
                fixed16(hitResult.getLocation().x), fixed16(hitResult.getLocation().y), fixed16(hitResult.getLocation().z), TextReplayLog.itemRef(usedItem),
                System.currentTimeMillis()
        ));
    }

    /** Binds a directly interacted fake player to the next inventory menu. */
    public static synchronized void onUseEntity(ServerPlayer player, Entity target, ItemStack usedItem) {
        if (!containersEnabled() || !(target instanceof ServerPlayer inventoryOwner)) {
            return;
        }
        TextReplayActor.Kind ownerKind = TextReplayActor.classify(inventoryOwner);
        if (ownerKind == TextReplayActor.Kind.REAL_CLIENT) {
            return;
        }
        PENDING.put(player.getUUID(), fakeInventoryTarget(inventoryOwner, ownerKind, TextReplayLog.itemRef(usedItem)));
    }

    public static synchronized void beforeContainerClick(ServerPlayer player) {
        if (!containersEnabled()) {
            return;
        }
        ContainerSession session = sessionFor(player);
        if (session != null) {
            session.beforeClick = snapshotContainerSlots(player);
        }
    }

    public static synchronized void afterContainerClick(ServerPlayer player) {
        ContainerSession session = SESSIONS.get(player.getUUID());
        if (session == null || session.beforeClick == null) {
            return;
        }
        session.apply(player, session.beforeClick, snapshotContainerSlots(player));
        session.beforeClick = null;
    }

    public static synchronized void closeContainer(ServerPlayer player) {
        ContainerSession session = SESSIONS.remove(player.getUUID());
        if (session != null) {
            session.write(player);
        }
        PENDING.remove(player.getUUID());
    }

    public static synchronized void closeAll() {
        List<ContainerSession> sessions = new ArrayList<>(SESSIONS.values());
        SESSIONS.clear();
        PENDING.clear();
        for (ContainerSession session : sessions) {
            session.write(session.player);
        }
    }

    private static ContainerSession sessionFor(ServerPlayer player) {
        UUID playerId = player.getUUID();
        AbstractContainerMenu menu = player.containerMenu;
        ContainerSession existing = SESSIONS.get(playerId);
        if (existing != null && existing.menuId == menu.containerId) {
            return existing;
        }
        if (existing != null) {
            SESSIONS.remove(playerId);
            existing.write(player);
        }

        PendingContainer pending = PENDING.get(playerId);
        if (pending == null) {
            pending = findOpenFakeInventory(player);
        }
        if (pending == null || System.currentTimeMillis() - pending.createdAt > PENDING_TARGET_TTL_MILLIS
                || menu == player.inventoryMenu) {
            return null;
        }
        PENDING.remove(playerId);
        ContainerSession created = new ContainerSession(player, menu.containerId, pending);
        SESSIONS.put(playerId, created);
        return created;
    }

    private static PendingContainer findOpenFakeInventory(ServerPlayer actor) {
        AbstractContainerMenu menu = actor.containerMenu;
        for (ServerPlayer candidate : actor.level().getServer().getPlayerList().getPlayers()) {
            if (candidate == actor) {
                continue;
            }
            TextReplayActor.Kind kind = TextReplayActor.classify(candidate);
            if (kind == TextReplayActor.Kind.REAL_CLIENT) {
                continue;
            }
            boolean present = menu.slots.stream().anyMatch(slot -> slot.container == candidate.getInventory());
            if (present) {
                return fakeInventoryTarget(candidate, kind, TextReplayLog.ItemRef.EMPTY);
            }
        }
        return null;
    }

    private static PendingContainer fakeInventoryTarget(ServerPlayer inventoryOwner, TextReplayActor.Kind ownerKind, TextReplayLog.ItemRef usedItem) {
        return new PendingContainer(
                inventoryOwner.level().dimension()
                        //? if >= 1.21.11 {
                        .identifier().toString(),
                        //?} else {
                        /*.location().toString(),
                        *///?}
                inventoryOwner.blockPosition().immutable(),
                "heos:fake_player_inventory",
                false,
                inventoryOwner.getUUID().toString(),
                inventoryOwner.getName().getString(),
                ownerKind,
                "entity", BuiltInRegistries.ENTITY_TYPE.getKey(inventoryOwner.getType()).toString(), inventoryOwner.blockPosition().immutable(), "",
                fixed16(inventoryOwner.getX()), fixed16(inventoryOwner.getY()), fixed16(inventoryOwner.getZ()), usedItem,
                System.currentTimeMillis()
        );
    }

    private static List<SlotSnapshot> snapshotContainerSlots(ServerPlayer player) {
        List<SlotSnapshot> snapshots = new ArrayList<>();
        for (int menuSlot = 0; menuSlot < player.containerMenu.slots.size(); menuSlot++) {
            Slot slot = player.containerMenu.slots.get(menuSlot);
            if (slot.container == player.getInventory()) {
                continue;
            }
            ItemStack item = slot.getItem();
            snapshots.add(new SlotSnapshot(menuSlot, slot.getContainerSlot(), TextReplayLog.itemRef(item), item.getCount()));
        }
        return snapshots;
    }

    private static boolean containersEnabled() {
        HeosConfig config = Heos.getConfig();
        return config.enableTextReplay && config.textReplayContainerInteractions;
    }

    private static boolean isAllowedRegion(String world, BlockPos position) {
        HeosConfig config = Heos.getConfig();
        if (!config.textReplayContainersOnlyInRegions) {
            return true;
        }
        if (!config.textReplayContainerRegions.equals(cachedRegionText)) {
            cachedRegionText = config.textReplayContainerRegions;
            cachedRegions = TextReplayRegion.parse(cachedRegionText);
        }
        return cachedRegions.stream().anyMatch(region -> region.contains(world, position));
    }

    private static boolean isMachineContainer(String blockId) {
        return switch (blockId) {
            case "minecraft:hopper", "minecraft:dispenser", "minecraft:dropper",
                 "minecraft:furnace", "minecraft:blast_furnace", "minecraft:smoker",
                 "minecraft:brewing_stand", "minecraft:crafter" -> true;
            default -> false;
        };
    }

    private static int fixed16(double value) {
        return (int) Math.round(value * 16.0D);
    }

    private static final class ContainerSession {
        private final ServerPlayer player;
        private final int menuId;
        private final PendingContainer container;
        private final long openedAt = System.currentTimeMillis();
        private final Map<TextReplayLog.ItemRef, Integer> deltas = new LinkedHashMap<>();
        private final Map<Integer, SlotState> slotChanges = new HashMap<>();
        private List<SlotSnapshot> beforeClick;

        private ContainerSession(ServerPlayer player, int menuId, PendingContainer container) {
            this.player = player;
            this.menuId = menuId;
            this.container = container;
        }

        private void apply(ServerPlayer player, List<SlotSnapshot> before, List<SlotSnapshot> after) {
            Map<Integer, SlotSnapshot> afterByMenuSlot = new HashMap<>();
            for (SlotSnapshot snapshot : after) {
                afterByMenuSlot.put(snapshot.menuSlot, snapshot);
            }
            for (SlotSnapshot oldState : before) {
                SlotSnapshot newState = afterByMenuSlot.get(oldState.menuSlot);
                if (newState == null || oldState.sameAs(newState)) {
                    continue;
                }
                if (container.machineContainer) {
                    SlotState accumulated = slotChanges.get(oldState.containerSlot);
                    if (accumulated == null) {
                        accumulated = new SlotState(oldState, newState);
                        slotChanges.put(oldState.containerSlot, accumulated);
                    } else {
                        accumulated.after = newState;
                    }
                    if (accumulated.before.sameAs(accumulated.after)) {
                        slotChanges.remove(oldState.containerSlot);
                    }
                } else {
                    addDelta(oldState.item, -oldState.count);
                    addDelta(newState.item, newState.count);
                }
            }
        }

        private void addDelta(TextReplayLog.ItemRef item, int amount) {
            if (item == TextReplayLog.ItemRef.EMPTY || amount == 0) {
                return;
            }
            int total = deltas.getOrDefault(item, 0) + amount;
            if (total == 0) {
                deltas.remove(item);
            } else {
                deltas.put(item, total);
            }
        }

        private void write(ServerPlayer player) {
            if (container.machineContainer ? slotChanges.isEmpty() : deltas.isEmpty()) {
                return;
            }
            List<TextReplayLog.ItemDelta> writtenDeltas = deltas.entrySet().stream()
                    .sorted(Comparator.comparing(entry -> entry.getKey().itemId()))
                    .map(entry -> new TextReplayLog.ItemDelta(entry.getKey(), entry.getValue()))
                    .toList();
            List<TextReplayLog.SlotChange> writtenSlots = slotChanges.entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .map(entry -> new TextReplayLog.SlotChange(entry.getKey(), entry.getValue().before.item, entry.getValue().after.item))
                    .toList();
            List<TextReplayLog.ItemRef> definitions = new ArrayList<>();
            for (TextReplayLog.ItemDelta delta : writtenDeltas) addDefinition(definitions, delta.item());
            addDefinition(definitions, container.usedItem);
            for (TextReplayLog.SlotChange change : writtenSlots) {
                addDefinition(definitions, change.before());
                addDefinition(definitions, change.after());
            }
            TextReplayLog.appendContainer(new TextReplayLog.ContainerEvent(
                    player.getUUID(), player.getName().getString(), TextReplayActor.classify(player),
                    container.targetKind, container.targetId, container.targetPosition, container.hitFace,
                    container.hitX16, container.hitY16, container.hitZ16, container.usedItem,
                    container.inventoryOwnerId, container.inventoryOwnerName, container.inventoryOwnerKind, openedAt,
                    container.world, (int) Math.round(player.getX() * 16), (int) Math.round(player.getY() * 16), (int) Math.round(player.getZ() * 16),
                    container.position, container.containerType, container.machineContainer,
                    writtenDeltas, writtenSlots, definitions
            ), Heos.getConfig().textReplaySegmentMaxBytes);
        }

        private static void addDefinition(List<TextReplayLog.ItemRef> definitions, TextReplayLog.ItemRef item) {
            if (!item.fingerprint().isEmpty() && definitions.stream().noneMatch(existing -> existing.fingerprint().equals(item.fingerprint()))) {
                definitions.add(item);
            }
        }
    }

    private record PendingContainer(String world, BlockPos position, String containerType,
                                    boolean machineContainer, String inventoryOwnerId,
                                    String inventoryOwnerName, TextReplayActor.Kind inventoryOwnerKind,
                                    String targetKind, String targetId, BlockPos targetPosition, String hitFace,
                                    int hitX16, int hitY16, int hitZ16, TextReplayLog.ItemRef usedItem,
                                    long createdAt) {
    }

    private record SlotSnapshot(int menuSlot, int containerSlot, TextReplayLog.ItemRef item, int count) {
        private boolean sameAs(SlotSnapshot other) {
            return count == other.count && item.equals(other.item);
        }
    }

    private static final class SlotState {
        private final SlotSnapshot before;
        private SlotSnapshot after;

        private SlotState(SlotSnapshot before, SlotSnapshot after) {
            this.before = before;
            this.after = after;
        }
    }
}
