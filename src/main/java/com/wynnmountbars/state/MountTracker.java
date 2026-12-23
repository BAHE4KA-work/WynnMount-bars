package com.wynnmountbars.state;

import com.wynnmountbars.config.ModConfig;
import com.wynnmountbars.model.MountData;
import com.wynnmountbars.model.MountStat;
import com.wynnmountbars.model.MountType;
import com.wynnmountbars.model.StatProgress;
import com.wynnmountbars.parser.MountLoreParser;
import com.wynnmountbars.parser.MountSettingsParser;
import com.wynnmountbars.parser.PowerupTextParser;
import com.wynnmountbars.parser.PowerupTextParser.ParsedStatEvent;
import com.wynnmountbars.parser.TextSanitizer;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class MountTracker {
    private static final int SUMMON_MEMORY_TICKS = 40;
    private static final int FORCE_REFRESH_INTERVAL_TICKS = 20; // Auto-refresh once per second
    private static final int LAST_STAT_MEMORY_TICKS = 200; // 10 seconds
    private static final int PICKUP_CORRELATION_TICKS = 16;
    private static final double ENTITY_SCAN_RADIUS_SQ = 16.0 * 16.0;
    private static final double POWERUP_PICKUP_RADIUS_SQ = 14.0 * 14.0;
    private static final double GENERIC_PICKUP_RADIUS_SQ = 6.0 * 6.0;

    private static final MountData PREVIEW_MOUNT = new MountData(
            "Horse (Preview)",
            MountType.HORSE,
            true,
            550,
            184,
            240,
            List.of(
                    new StatProgress(MountStat.SPEED, 7, 15, 25, 0.45f),
                    new StatProgress(MountStat.ACCELERATION, 11, 15, 20, 0.0f),
                    new StatProgress(MountStat.JUMP_HEIGHT, 12, 12, 15, 0.0f),
                    new StatProgress(MountStat.ENERGY, 4, 10, 18, 0.0f),
                    new StatProgress(MountStat.HANDLING, 16, 18, 22, 0.0f),
                    new StatProgress(MountStat.TOUGHNESS, 10, 10, 14, 0.0f),
                    new StatProgress(MountStat.BOOST, 2, 12, 16, 0.0f),
                    new StatProgress(MountStat.TRAINING, 15, 15, 15, 0.0f)));

    private final ModConfig config;
    private final SilentInventorySync silentSync;

    private boolean ridingMount;
    private boolean previewMode;
    private boolean debugMode;

    private int lastSummonSlot = -1;
    private String lastSummonIdentity;
    private int lastSummonTick = -1000;

    private int activeMountSlot = -1;
    private String activeMountIdentity;
    private MountData authoritativeMountData;
    private MountData effectiveMountData;
    private MountData lastInventoryBaseline;
    private boolean hasSilentSyncOverride;
    private int ticksSinceForceRefresh;

    // Training completion sound tracking (fires vanilla PLAYER_LEVELUP when training reaches current limit)
    private String soundTrackedMountIdentity;
    private final Set<MountStat> unfilledDuringSession = EnumSet.noneOf(MountStat.class);
    private boolean fullCompletionSoundPlayed;

    // Live optimistic updates applied between server inventory syncs (e.g. on PowerUP pickups)
    private final Map<MountStat, Integer> liveLevelOverrides = new EnumMap<>(MountStat.class);
    private final Map<MountStat, Float> liveSubProgress = new EnumMap<>(MountStat.class);
    private MountStat lastTrainedStat;
    private int lastTrainedStatTick = -1000;
    private int lastPowerupPickupTick = -1000;

    // EXP bar tracking (Wynncraft 2.2.6 displays active mount stat training progress on EXP bar)
    private boolean hasExpSnapshot;
    private float prevExpProgress;
    private int prevExpLevel;
    private int lastExpChangeTick = -1000;

    // World entity tracking for PowerUP pickups & floating popups
    private final Map<Integer, String> seenTextEntities = new HashMap<>();
    private final Map<Integer, TrackedPowerup> trackedPowerups = new HashMap<>();

    // Cache parsed mount data per inventory slot
    private final Map<Integer, SlotSnapshot> slotSnapshots = new HashMap<>();

    private record SlotSnapshot(ItemStack stackRef, Object loreRef, MountData parsed) {
    }

    private record TrackedPowerup(MountStat stat, double lastDistSq, int lastSeenTick) {
    }

    public MountTracker(ModConfig config) {
        this.config = config;
        this.silentSync = new SilentInventorySync(this);
    }

    public ModConfig config() {
        return config;
    }

    public SilentInventorySync silentSync() {
        return silentSync;
    }

    public boolean isRidingMount() {
        return ridingMount;
    }

    public boolean isPreviewMode() {
        return previewMode;
    }

    public boolean togglePreviewMode() {
        this.previewMode = !this.previewMode;
        return this.previewMode;
    }

    public boolean isDebugMode() {
        return debugMode;
    }

    public boolean toggleDebugMode() {
        this.debugMode = !this.debugMode;
        return this.debugMode;
    }

    public Optional<MountData> activeMountData() {
        return Optional.ofNullable(effectiveMountData);
    }

    public MountData previewMountData() {
        return PREVIEW_MOUNT;
    }

    public boolean shouldRenderHud() {
        if (!config.modEnabled) {
            return false;
        }
        if (previewMode) {
            return true;
        }
        return ridingMount
                && config.mountTrainingEnabled
                && effectiveMountData != null
                && effectiveMountData.hasUnfilledStats();
    }

    public Optional<MountData> displayMountData() {
        if (previewMode) {
            if (ridingMount && effectiveMountData != null && effectiveMountData.hasUnfilledStats()) {
                return Optional.of(effectiveMountData);
            }
            return Optional.of(PREVIEW_MOUNT);
        }
        if (ridingMount
                && config.mountTrainingEnabled
                && effectiveMountData != null
                && effectiveMountData.hasUnfilledStats()) {
            return Optional.of(effectiveMountData);
        }
        return Optional.empty();
    }

    public void onPotentialSummonItemUse(LocalPlayer player, ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty()) {
            return;
        }
        MountLoreParser.parse(stack).ifPresent(data -> {
            if (data.summonItem()) {
                this.lastSummonSlot = player.getInventory().getSelectedSlot();
                this.lastSummonIdentity = data.identityKey();
                this.lastSummonTick = player.tickCount;
            }
        });
    }

    /**
     * Called from Fabric message events (Chat, ActionBar, Title, Subtitle) to catch
     * live mount training stat increases / powerup pickups immediately.
     */
    public void onIncomingTextEvent(Minecraft client, String sourceTag, Component message) {
        if (!ridingMount || !config.mountTrainingEnabled || message == null || client.player == null) {
            return;
        }
        String raw = message.getString();
        if (raw == null || raw.isEmpty()) {
            return;
        }
        Optional<ParsedStatEvent> parsed = PowerupTextParser.parse(raw);
        if (parsed.isPresent()) {
            applyParsedStatEvent(client, sourceTag, parsed.get(), raw);
        } else if (debugMode && !"ActionBar".equals(sourceTag)) {
            String plain = TextSanitizer.stripToPlain(raw);
            if (!plain.isEmpty() && plain.length() <= 100) {
                debugLog(client, sourceTag + " raw: " + plain);
            }
        }
    }

    public void onClientTick(Minecraft client) {
        LocalPlayer player = client.player;
        ClientLevel level = client.level;
        if (player == null || level == null) {
            resetTransientState();
            return;
        }

        // 1. Auto-detect Mount Training toggle whenever Mount Settings container is open
        Screen currentScreen = client.gui.screen();
        if (currentScreen instanceof AbstractContainerScreen<?> containerScreen) {
            MountSettingsParser.detectTrainingToggle(containerScreen.getMenu()).ifPresent(enabled -> {
                if (!config.mountTrainingSynced || config.mountTrainingEnabled != enabled) {
                    config.mountTrainingEnabled = enabled;
                    config.mountTrainingSynced = true;
                    config.save();
                }
            });
        }

        // 2. Track riding state (excluding boats and minecarts)
        Entity vehicle = player.getVehicle();
        boolean nowRiding = vehicle != null && !(vehicle instanceof VehicleEntity);

        if (!nowRiding) {
            if (ridingMount) {
                clearRidingState(client);
            }
            silentSync.onClientTick(client, false, false);
            return;
        }

        boolean justMounted = !ridingMount;
        ridingMount = true;
        if (justMounted) {
            ticksSinceForceRefresh = FORCE_REFRESH_INTERVAL_TICKS;
            hasExpSnapshot = true;
            prevExpProgress = player.experienceProgress;
            prevExpLevel = player.experienceLevel;
            seenTextEntities.clear();
            trackedPowerups.clear();
            silentSync.onMountStarted(player.tickCount);
        }

        // 3. Refresh authoritative mount stats (immediately on item change + forced once per second)
        ticksSinceForceRefresh++;
        boolean forceRefresh = justMounted || ticksSinceForceRefresh >= FORCE_REFRESH_INTERVAL_TICKS;
        if (forceRefresh) {
            ticksSinceForceRefresh = 0;
        }
        refreshActiveMount(player, justMounted, forceRefresh);

        // 4. Periodic silent OPEN_INVENTORY sync (once per second when no GUI is open)
        boolean hasUnfilled = effectiveMountData != null && effectiveMountData.hasUnfilledStats();
        silentSync.onClientTick(client, true, hasUnfilled);

        // 5. Live PowerUP world entity & popup hologram detection + EXP bar progress sync
        if (config.mountTrainingEnabled && authoritativeMountData != null) {
            boolean powerupEventTriggered = scanWorldPowerupsAndPopups(client, player, level);
            boolean expEventTriggered = trackExpBarProgress(client, player);
            if (powerupEventTriggered || expEventTriggered) {
                refreshActiveMount(player, false, true);
                ticksSinceForceRefresh = 0;
            }
            rebuildEffectiveMountData();
        }
    }

    public Optional<MountData> scanBestMountInInventory(LocalPlayer player) {
        if (player == null) {
            return Optional.empty();
        }
        Map<Integer, MountData> mounts = scanMountSummonItems(player, false, true);
        int slot = pickBestSlot(player, mounts, false);
        return slot >= 0 ? Optional.ofNullable(mounts.get(slot)) : Optional.empty();
    }

    private void refreshActiveMount(LocalPlayer player, boolean justMounted, boolean forceReparse) {
        Map<Integer, MountData> currentMounts = scanMountSummonItems(player, true, forceReparse);

        if (currentMounts.isEmpty()) {
            authoritativeMountData = null;
            effectiveMountData = null;
            activeMountSlot = -1;
            activeMountIdentity = null;
            return;
        }

        int chosenSlot = pickBestSlot(player, currentMounts, justMounted);
        if (chosenSlot >= 0 && currentMounts.containsKey(chosenSlot)) {
            MountData fresh = currentMounts.get(chosenSlot);
            boolean switchedMount = !Objects.equals(activeMountIdentity, fresh.identityKey());

            activeMountSlot = chosenSlot;
            activeMountIdentity = fresh.identityKey();

            if (switchedMount) {
                hasSilentSyncOverride = false;
                lastInventoryBaseline = fresh;
                applyAuthoritativeMount(fresh, true);
            } else {
                boolean inventoryChanged = !Objects.equals(lastInventoryBaseline, fresh);
                lastInventoryBaseline = fresh;
                // Only overwrite a fresher silent-sync snapshot if the player's own inventory slot actually updated
                if (!hasSilentSyncOverride || inventoryChanged) {
                    hasSilentSyncOverride = false;
                    applyAuthoritativeMount(fresh, false);
                }
            }
        } else if (!hasSilentSyncOverride) {
            authoritativeMountData = null;
            effectiveMountData = null;
        }
    }

    /**
     * Applies refreshed items received from a silent OPEN_INVENTORY container contents packet.
     * Extracts both the Mount Training toggle (if present) and the freshest mount summon stats.
     */
    public void onSilentSyncItems(Minecraft client, List<ItemStack> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        List<MountData> summonMounts = new ArrayList<>();
        for (ItemStack stack : items) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            MountSettingsParser.parseToggleItem(stack).ifPresent(enabled -> {
                if (!config.mountTrainingSynced || config.mountTrainingEnabled != enabled) {
                    config.mountTrainingEnabled = enabled;
                    config.mountTrainingSynced = true;
                    config.save();
                    debugLog(client, "Silent sync updated Mount Training = " + (enabled ? "Enabled" : "Disabled"));
                }
            });
            MountLoreParser.parse(stack).ifPresent(data -> {
                if (data.summonItem()) {
                    summonMounts.add(data);
                }
            });
        }

        if (summonMounts.isEmpty()) {
            return;
        }

        MountData matched = selectMatchingMount(summonMounts);
        if (matched != null) {
            boolean switched = !Objects.equals(activeMountIdentity, matched.identityKey());
            activeMountIdentity = matched.identityKey();
            hasSilentSyncOverride = true;
            applyAuthoritativeMount(matched, switched);
            debugLog(client, "Silent sync updated " + matched.mountName()
                    + " (unfilled=" + matched.unfilledStats().size() + ")");
        }
    }

    public void onSilentSyncSingleItem(Minecraft client, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        onSilentSyncItems(client, List.of(stack));
    }

    private MountData selectMatchingMount(List<MountData> candidates) {
        if (activeMountIdentity != null) {
            for (MountData data : candidates) {
                if (activeMountIdentity.equals(data.identityKey())) {
                    return data;
                }
            }
        }
        if (lastSummonIdentity != null) {
            for (MountData data : candidates) {
                if (lastSummonIdentity.equals(data.identityKey())) {
                    return data;
                }
            }
        }
        // Fallback: prefer a mount with unfilled stats if available, else the last/hotbar-order item
        for (MountData data : candidates) {
            if (data.hasUnfilledStats()) {
                return data;
            }
        }
        return candidates.getLast();
    }

    private void applyAuthoritativeMount(MountData fresh, boolean switchedMount) {
        boolean statsChanged = authoritativeMountData != null
                && !switchedMount
                && !authoritativeMountData.stats().equals(fresh.stats());

        authoritativeMountData = fresh;

        if (switchedMount) {
            liveLevelOverrides.clear();
            liveSubProgress.clear();
            lastTrainedStat = null;
        } else if (statsChanged || hasSilentSyncOverride) {
            // Authoritative server data always reconciles optimistic overrides cleanly
            liveLevelOverrides.clear();
            for (StatProgress sp : fresh.stats()) {
                if (sp.isFilled()) {
                    liveSubProgress.remove(sp.stat());
                }
            }
        }
        rebuildEffectiveMountData();
    }

    private void rebuildEffectiveMountData() {
        if (authoritativeMountData == null) {
            effectiveMountData = null;
            return;
        }
        if (liveLevelOverrides.isEmpty() && liveSubProgress.isEmpty()) {
            effectiveMountData = authoritativeMountData;
            checkAndPlayCompletionSound(effectiveMountData);
            return;
        }

        List<StatProgress> merged = new ArrayList<>(authoritativeMountData.stats().size());
        for (StatProgress sp : authoritativeMountData.stats()) {
            int cur = sp.current();
            Integer liveLvl = liveLevelOverrides.get(sp.stat());
            if (liveLvl != null && liveLvl > cur) {
                cur = sp.cap() > 0 ? Math.min(liveLvl, sp.cap()) : liveLvl;
            }
            float sub = cur >= sp.cap() ? 0.0f : liveSubProgress.getOrDefault(sp.stat(), 0.0f);
            merged.add(new StatProgress(sp.stat(), cur, sp.cap(), sp.max(), sub));
        }

        effectiveMountData = new MountData(
                authoritativeMountData.mountName(),
                authoritativeMountData.mountType(),
                authoritativeMountData.summonItem(),
                authoritativeMountData.potential(),
                authoritativeMountData.currentEnergy(),
                authoritativeMountData.maxEnergy(),
                List.copyOf(merged));
        checkAndPlayCompletionSound(effectiveMountData);
    }

    private void checkAndPlayCompletionSound(MountData current) {
        if (!ridingMount || !config.mountTrainingEnabled || current == null) {
            return;
        }
        String id = current.identityKey();
        if (!Objects.equals(soundTrackedMountIdentity, id)) {
            soundTrackedMountIdentity = id;
            unfilledDuringSession.clear();
            for (StatProgress sp : current.stats()) {
                if (sp.isUnfilled()) {
                    unfilledDuringSession.add(sp.stat());
                }
            }
            fullCompletionSoundPlayed = false;
            return;
        }

        int newlyFilledCount = 0;
        for (StatProgress sp : current.stats()) {
            if (sp.isUnfilled()) {
                if (unfilledDuringSession.add(sp.stat())) {
                    fullCompletionSoundPlayed = false;
                }
            } else if (unfilledDuringSession.remove(sp.stat())) {
                newlyFilledCount++;
            }
        }

        if (newlyFilledCount <= 0 || !config.playCompletionSound) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getSoundManager() == null) {
            return;
        }

        if (!current.hasUnfilledStats()) {
            if (!fullCompletionSoundPlayed) {
                fullCompletionSoundPlayed = true;
                client.getSoundManager().play(
                        SimpleSoundInstance.forUI(Holder.direct(SoundEvents.PLAYER_LEVELUP), 1.0f, 0.85f));
                debugLog(client, "All mount stats trained to limit -> played PLAYER_LEVELUP");
            }
        } else {
            client.getSoundManager().play(
                    SimpleSoundInstance.forUI(Holder.direct(SoundEvents.EXPERIENCE_ORB_PICKUP), 1.25f, 0.55f));
            debugLog(client, "Stat reached current limit -> played soft completion chime");
        }
    }

    private boolean scanWorldPowerupsAndPopups(Minecraft client, LocalPlayer player, ClientLevel level) {
        boolean triggered = false;
        int nowTick = player.tickCount;
        Set<Integer> currentlyPresentIds = new HashSet<>();

        for (Entity entity : level.entitiesForRendering()) {
            if (entity == player || entity == player.getVehicle()) {
                continue;
            }
            double distSq = entity.distanceToSqr(player);
            if (distSq > ENTITY_SCAN_RADIUS_SQ) {
                continue;
            }

            int id = entity.getId();
            currentlyPresentIds.add(id);

            // 1. Floating TextDisplay popups / powerup labels
            if (entity instanceof Display.TextDisplay textDisplay) {
                Component text = textDisplay.getText();
                if (text != null) {
                    String raw = text.getString();
                    String prev = seenTextEntities.put(id, raw);
                    if (!Objects.equals(prev, raw)) {
                        Optional<ParsedStatEvent> eventOpt = PowerupTextParser.parse(raw);
                        if (eventOpt.isPresent()) {
                            applyParsedStatEvent(client, "TextDisplay", eventOpt.get(), raw);
                            triggered = true;
                        }
                    }
                }
                continue;
            }

            // 2. ArmorStand holograms
            if (entity instanceof ArmorStand armorStand) {
                Component customName = armorStand.getCustomName();
                if (customName != null) {
                    String raw = customName.getString();
                    String prev = seenTextEntities.put(id, raw);
                    if (!Objects.equals(prev, raw)) {
                        Optional<ParsedStatEvent> eventOpt = PowerupTextParser.parse(raw);
                        if (eventOpt.isPresent()) {
                            applyParsedStatEvent(client, "ArmorStand", eventOpt.get(), raw);
                            triggered = true;
                        }
                    }
                }
                continue;
            }

            // 3. World PowerUP ItemDisplay entities
            if (entity instanceof Display.ItemDisplay itemDisplay) {
                ItemStack stack = itemDisplay.getItemStack();
                if (stack != null && !stack.isEmpty()) {
                    MountStat stat = identifyPowerupItemStat(stack);
                    trackedPowerups.put(id, new TrackedPowerup(stat, distSq, nowTick));
                }
            }
        }

        // Clean up disappeared text entities
        seenTextEntities.keySet().removeIf(id -> !currentlyPresentIds.contains(id));

        // Detect disappeared ItemDisplay powerups right near the player (= collected!)
        List<Integer> removedIds = new ArrayList<>();
        for (Map.Entry<Integer, TrackedPowerup> entry : trackedPowerups.entrySet()) {
            int id = entry.getKey();
            if (!currentlyPresentIds.contains(id)) {
                removedIds.add(id);
                TrackedPowerup tp = entry.getValue();
                if (tp.stat() != null && tp.lastDistSq() <= POWERUP_PICKUP_RADIUS_SQ) {
                    MountStat resolved = resolveStatForCurrentMount(tp.stat());
                    lastTrainedStat = resolved;
                    lastTrainedStatTick = nowTick;
                    lastPowerupPickupTick = nowTick;
                    triggered = true;
                    debugLog(client, "PowerUP collected (ItemDisplay): " + resolved.displayName());
                } else if (tp.stat() == null && tp.lastDistSq() <= GENERIC_PICKUP_RADIUS_SQ) {
                    lastPowerupPickupTick = nowTick;
                    triggered = true;
                    debugLog(client, "Nearby ItemDisplay collected (generic pickup)");
                }
            }
        }
        for (Integer id : removedIds) {
            trackedPowerups.remove(id);
        }

        return triggered;
    }

    private boolean trackExpBarProgress(Minecraft client, LocalPlayer player) {
        float nowExp = player.experienceProgress;
        int nowLvl = player.experienceLevel;
        int nowTick = player.tickCount;

        if (!hasExpSnapshot) {
            hasExpSnapshot = true;
            prevExpProgress = nowExp;
            prevExpLevel = nowLvl;
            return false;
        }

        boolean progressChanged = Math.abs(nowExp - prevExpProgress) > 0.002f;
        boolean levelChanged = nowLvl != prevExpLevel;

        if (!progressChanged && !levelChanged) {
            return false;
        }

        float oldExp = prevExpProgress;
        prevExpProgress = nowExp;
        prevExpLevel = nowLvl;
        lastExpChangeTick = nowTick;

        MountStat targetStat = resolveActiveTrainedStat(nowTick);
        if (targetStat == null) {
            debugLog(client, String.format("EXP changed %.2f -> %.2f (no stat matched)", oldExp, nowExp));
            return true;
        }

        // Detect wrap-around (level up!) when training the same stat continuously
        boolean recentPickup = (nowTick - lastPowerupPickupTick) <= PICKUP_CORRELATION_TICKS
                || (nowTick - lastTrainedStatTick) <= PICKUP_CORRELATION_TICKS;
        boolean wrappedAround = oldExp >= 0.65f && nowExp < 0.35f;

        if (wrappedAround && recentPickup) {
            incrementLiveStat(targetStat, 1);
            liveSubProgress.put(targetStat, nowExp);
            debugLog(client, "EXP wrap-around -> " + targetStat.displayName() + " +1");
        } else {
            liveSubProgress.put(targetStat, nowExp);
            debugLog(client, String.format("EXP progress for %s -> %.0f%%", targetStat.displayName(), nowExp * 100.0f));
        }

        return true;
    }

    private MountStat resolveActiveTrainedStat(int nowTick) {
        if (effectiveMountData == null) {
            return null;
        }
        if (lastTrainedStat != null && (nowTick - lastTrainedStatTick) <= LAST_STAT_MEMORY_TICKS) {
            StatProgress sp = findStat(effectiveMountData, lastTrainedStat);
            if (sp != null && sp.isUnfilled()) {
                return lastTrainedStat;
            }
        }
        // If only ONE unfilled stat remains on this mount, any training EXP update must belong to it!
        List<StatProgress> unfilled = effectiveMountData.unfilledStats();
        if (unfilled.size() == 1) {
            return unfilled.getFirst().stat();
        }
        return null;
    }

    private void applyParsedStatEvent(Minecraft client, String sourceTag, ParsedStatEvent event, String rawText) {
        if (authoritativeMountData == null) {
            return;
        }
        int nowTick = client.player != null ? client.player.tickCount : 0;
        MountStat stat = resolveStatForCurrentMount(event.stat());
        StatProgress existing = findStat(effectiveMountData != null ? effectiveMountData : authoritativeMountData, stat);
        if (existing == null) {
            return;
        }

        lastTrainedStat = stat;
        lastTrainedStatTick = nowTick;
        lastPowerupPickupTick = nowTick;

        switch (event.kind()) {
            case EXACT_CAPPED -> {
                if (existing.cap() <= 0 || event.cap() == existing.cap()) {
                    setLiveStat(stat, event.value(), existing.cap());
                    liveSubProgress.remove(stat);
                    debugLog(client, sourceTag + " exact: " + stat.displayName() + " = " + event.value() + "/" + event.cap());
                }
            }
            case SET_LEVEL -> {
                if (event.value() >= existing.current()) {
                    setLiveStat(stat, event.value(), existing.cap());
                    liveSubProgress.remove(stat);
                    debugLog(client, sourceTag + " level: " + stat.displayName() + " -> " + event.value());
                }
            }
            case DELTA -> {
                incrementLiveStat(stat, event.value());
                liveSubProgress.remove(stat);
                debugLog(client, sourceTag + " delta: " + stat.displayName() + " +" + event.value());
            }
            case PICKUP_MENTION -> {
                // If EXP bar just updated on the same tick window, sync sub-progress immediately
                if (client.player != null && (nowTick - lastExpChangeTick) <= 4) {
                    liveSubProgress.put(stat, client.player.experienceProgress);
                }
                debugLog(client, sourceTag + " mention: " + stat.displayName() + " (" + TextSanitizer.stripToPlain(rawText) + ")");
            }
        }
        rebuildEffectiveMountData();
    }

    private void setLiveStat(MountStat stat, int newLevel, int cap) {
        int clamped = cap > 0 ? Math.clamp(newLevel, 0, cap) : Math.max(0, newLevel);
        liveLevelOverrides.put(stat, clamped);
        if (cap > 0 && clamped >= cap) {
            liveSubProgress.remove(stat);
        }
    }

    private void incrementLiveStat(MountStat stat, int delta) {
        MountData ref = effectiveMountData != null ? effectiveMountData : authoritativeMountData;
        if (ref == null) {
            return;
        }
        StatProgress existing = findStat(ref, stat);
        if (existing == null || existing.isFilled()) {
            return;
        }
        setLiveStat(stat, existing.current() + delta, existing.cap());
    }

    private MountStat resolveStatForCurrentMount(MountStat stat) {
        if (authoritativeMountData == null) {
            return stat;
        }
        // Horses/Adasaurs have Jump Height, Wyverns have Altitude
        if (stat == MountStat.ALTITUDE && findStat(authoritativeMountData, MountStat.ALTITUDE) == null
                && findStat(authoritativeMountData, MountStat.JUMP_HEIGHT) != null) {
            return MountStat.JUMP_HEIGHT;
        }
        if (stat == MountStat.JUMP_HEIGHT && findStat(authoritativeMountData, MountStat.JUMP_HEIGHT) == null
                && findStat(authoritativeMountData, MountStat.ALTITUDE) != null) {
            return MountStat.ALTITUDE;
        }
        return stat;
    }

    private static StatProgress findStat(MountData data, MountStat stat) {
        if (data == null || stat == null) {
            return null;
        }
        for (StatProgress sp : data.stats()) {
            if (sp.stat() == stat) {
                return sp;
            }
        }
        return null;
    }

    private static MountStat identifyPowerupItemStat(ItemStack stack) {
        Identifier modelId = stack.get(DataComponents.ITEM_MODEL);
        if (modelId != null) {
            Optional<MountStat> fromModel = PowerupTextParser.detectStatFromModelOrName(modelId.getPath());
            if (fromModel.isPresent()) {
                return fromModel.get();
            }
        }
        Component customName = stack.get(DataComponents.CUSTOM_NAME);
        if (customName != null) {
            Optional<MountStat> fromName = PowerupTextParser.detectStatFromModelOrName(customName.getString());
            if (fromName.isPresent()) {
                return fromName.get();
            }
        }
        return null;
    }

    private Map<Integer, MountData> scanMountSummonItems(LocalPlayer player, boolean detectLiveDeltas, boolean forceReparse) {
        Inventory inv = player.getInventory();
        Map<Integer, MountData> found = new HashMap<>();
        int changedMountSlot = -1;

        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            ItemStack stack = inv.getItem(slot);
            MountData previous = getPreviousParsed(slot);
            MountData parsed = parseWithCache(slot, stack, detectLiveDeltas, forceReparse);
            if (parsed != null && parsed.summonItem()) {
                found.put(slot, parsed);
                if (detectLiveDeltas && hasEnergyOrStatDelta(previous, parsed)) {
                    changedMountSlot = slot;
                }
            }
        }

        // Also check offhand slot
        ItemStack offhand = inv.getItem(Inventory.SLOT_OFFHAND);
        MountData prevOffhand = getPreviousParsed(Inventory.SLOT_OFFHAND);
        MountData offhandParsed = parseWithCache(Inventory.SLOT_OFFHAND, offhand, detectLiveDeltas, forceReparse);
        if (offhandParsed != null && offhandParsed.summonItem()) {
            found.put(Inventory.SLOT_OFFHAND, offhandParsed);
            if (detectLiveDeltas && hasEnergyOrStatDelta(prevOffhand, offhandParsed)) {
                changedMountSlot = Inventory.SLOT_OFFHAND;
            }
        }

        // Also inspect inventoryMenu slots on forced refresh in case a container slot diverges
        if (forceReparse && player.inventoryMenu != null) {
            int menuIdx = 1000;
            for (Slot menuSlot : player.inventoryMenu.slots) {
                if (menuSlot.container == inv) {
                    continue;
                }
                ItemStack stack = menuSlot.getItem();
                if (stack != null && !stack.isEmpty()) {
                    MountLoreParser.parse(stack).ifPresent(parsed -> {
                        if (parsed.summonItem()) {
                            found.putIfAbsent(menuIdx + menuSlot.index, parsed);
                        }
                    });
                }
            }
        }

        if (changedMountSlot >= 0 && found.containsKey(changedMountSlot)) {
            MountData changed = found.get(changedMountSlot);
            activeMountSlot = changedMountSlot;
            activeMountIdentity = changed.identityKey();
        }

        return found;
    }

    private MountData getPreviousParsed(int slot) {
        SlotSnapshot snapshot = slotSnapshots.get(slot);
        return snapshot != null ? snapshot.parsed() : null;
    }

    private MountData parseWithCache(int slot, ItemStack stack, boolean updateCache, boolean forceReparse) {
        if (stack == null || stack.isEmpty()) {
            if (updateCache) {
                slotSnapshots.remove(slot);
            }
            return null;
        }

        Object currentLore = stack.get(DataComponents.LORE);
        if (!forceReparse) {
            SlotSnapshot previous = slotSnapshots.get(slot);
            if (previous != null && previous.stackRef() == stack && Objects.equals(previous.loreRef(), currentLore)) {
                return previous.parsed();
            }
        }

        MountData parsed = MountLoreParser.parse(stack).orElse(null);
        if (updateCache) {
            slotSnapshots.put(slot, new SlotSnapshot(stack, currentLore, parsed));
        }
        return parsed;
    }

    private static boolean hasEnergyOrStatDelta(MountData previous, MountData current) {
        if (previous == null || current == null) {
            return false;
        }
        if (!Objects.equals(previous.identityKey(), current.identityKey())) {
            return false;
        }
        return previous.currentEnergy() != current.currentEnergy()
                || !previous.stats().equals(current.stats());
    }

    private int pickBestSlot(LocalPlayer player, Map<Integer, MountData> mounts, boolean justMounted) {
        if (justMounted && (player.tickCount - lastSummonTick) <= SUMMON_MEMORY_TICKS) {
            if (lastSummonSlot >= 0 && mounts.containsKey(lastSummonSlot)) {
                return lastSummonSlot;
            }
            if (lastSummonIdentity != null) {
                int byId = findSlotByIdentity(mounts, lastSummonIdentity);
                if (byId >= 0) {
                    return byId;
                }
            }
        }

        if (activeMountSlot >= 0 && mounts.containsKey(activeMountSlot)) {
            MountData atSlot = mounts.get(activeMountSlot);
            if (activeMountIdentity == null || activeMountIdentity.equals(atSlot.identityKey())) {
                return activeMountSlot;
            }
        }
        if (activeMountIdentity != null) {
            int byId = findSlotByIdentity(mounts, activeMountIdentity);
            if (byId >= 0) {
                return byId;
            }
        }

        int selected = player.getInventory().getSelectedSlot();
        if (mounts.containsKey(selected)) {
            return selected;
        }

        for (int slot = 0; slot < Inventory.SELECTION_SIZE; slot++) {
            if (mounts.containsKey(slot)) {
                return slot;
            }
        }

        return mounts.keySet().stream().min(Integer::compareTo).orElse(-1);
    }

    private static int findSlotByIdentity(Map<Integer, MountData> mounts, String identity) {
        for (Map.Entry<Integer, MountData> entry : mounts.entrySet()) {
            if (identity.equals(entry.getValue().identityKey())) {
                return entry.getKey();
            }
        }
        return -1;
    }

    private void clearRidingState(Minecraft client) {
        ridingMount = false;
        authoritativeMountData = null;
        effectiveMountData = null;
        lastInventoryBaseline = null;
        hasSilentSyncOverride = false;
        activeMountSlot = -1;
        activeMountIdentity = null;
        liveLevelOverrides.clear();
        liveSubProgress.clear();
        lastTrainedStat = null;
        hasExpSnapshot = false;
        seenTextEntities.clear();
        trackedPowerups.clear();
        soundTrackedMountIdentity = null;
        unfilledDuringSession.clear();
        fullCompletionSoundPlayed = false;
        silentSync.onMountEnded(client);
    }

    private void resetTransientState() {
        clearRidingState(null);
        slotSnapshots.clear();
    }

    public void debugLog(Minecraft client, String text) {
        if (!debugMode || client.player == null) {
            return;
        }
        client.player.sendSystemMessage(
                Component.literal("[MountBars DEBUG] " + text).withStyle(ChatFormatting.DARK_AQUA));
    }
}
