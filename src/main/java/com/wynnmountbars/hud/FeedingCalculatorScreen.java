package com.wynnmountbars.hud;

import com.wynnmountbars.WynnMountBarsClient;
import com.wynnmountbars.config.ModConfig;
import com.wynnmountbars.config.ModConfig.TodoMaterialEntry;
import com.wynnmountbars.feeding.BreedingEstimator;
import com.wynnmountbars.feeding.BreedingEstimator.BreedingForecast;
import com.wynnmountbars.feeding.BreedingEstimator.ParentInput;
import com.wynnmountbars.feeding.BreedingEstimator.StatForecast;
import com.wynnmountbars.feeding.FeedingMaterial;
import com.wynnmountbars.feeding.MountFeederDetector.MountEntry;
import com.wynnmountbars.feeding.MountFeedingSolver;
import com.wynnmountbars.feeding.MountFeedingSolver.FeedingPhase;
import com.wynnmountbars.feeding.MountFeedingSolver.FeedingPlan;
import com.wynnmountbars.feeding.MountFeedingSolver.OptimizationMode;
import com.wynnmountbars.model.MountData;
import com.wynnmountbars.model.MountStat;
import com.wynnmountbars.model.MountType;
import com.wynnmountbars.model.StatProgress;
import com.wynnmountbars.util.Loc;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Dual-tab interactive Wynncraft Mount Calculator screen (fully localized in EN/RU/FR/ES):
 * 1. Feeding Calculator (optimal material solver, official Wynncraft icons, export to TODO overlay).
 * 2. Breeding Estimator (Monte Carlo offspring forecast for Parent A x Parent B, "current" vs "if maxed" limits).
 */
public final class FeedingCalculatorScreen extends Screen {
    public enum Tab {
        FEEDING,
        BREEDING
    }

    private static final int STAT_COUNT = FeedingMaterial.STAT_COUNT;
    private static final int[] TIER_OPTIONS = {-1, 1, 10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 105, 110, 115};
    private static final int RESULT_ROW_HEIGHT = 25;

    private static final int BG_CARD = 0xEE171311;
    private static final int BORDER_GOLD = 0xDD8A6A42;
    private static final int SUB_CARD = 0xCC201A17;
    private static final int SUB_BORDER = 0xAA4A3E35;
    private static final int HEADER_GOLD = 0xFFF2DFB6;
    private static final int LABEL_TEXT = 0xFFF4F1EA;
    private static final int MUTED_TEXT = 0xFFA8A29E;
    private static final int GREEN_TEXT = 0xFF7BED9F;
    private static final int YELLOW_TEXT = 0xFFF5D547;
    private static final int AQUA_TEXT = 0xFF70D6FF;
    private static final int PINK_TEXT = 0xFFFF9FF3;
    private static final int RED_TEXT = 0xFFFF6B6B;

    private final List<MountEntry> mounts;
    private Tab activeTab;

    // ─── Feeding tab state ───
    private int selectedMountIndex;
    private MountType activeMountType = MountType.HORSE;
    private final int[] levels = new int[STAT_COUNT];
    private final int[] limits = new int[STAT_COUNT];
    private final int[] maxCaps = new int[STAT_COUNT];
    private final int[] targets = new int[STAT_COUNT];
    private final int[] queuedBonus = new int[STAT_COUNT];
    private OptimizationMode mode = OptimizationMode.CURRENT_TIER;
    private int tierOptionIndex = 0; // -1 = Auto
    private boolean includeQueuedFood = true;

    private final EditBox[] levelBoxes = new EditBox[STAT_COUNT];
    private final EditBox[] limitBoxes = new EditBox[STAT_COUNT];
    private final EditBox[] targetBoxes = new EditBox[STAT_COUNT];
    private Button mountSelectBtn;
    private Button modeBtn;
    private Button tierBtn;
    private Button queuedBtn;

    private FeedingPlan currentPlan;
    private List<ResultRow> renderedRows = List.of();
    private int scrollOffset;
    private int maxScroll;

    // ─── Breeding tab state ───
    private int parentAIndex;
    private int parentBIndex;
    private MountType breedingMountType = MountType.HORSE;
    private final int[] parentAVal = new int[STAT_COUNT];
    private final int[] parentALim = new int[STAT_COUNT];
    private final int[] parentAMax = new int[STAT_COUNT];
    private int parentAEnergyVal = 180;
    private int parentAEnergyMax = 240;

    private final int[] parentBVal = new int[STAT_COUNT];
    private final int[] parentBLim = new int[STAT_COUNT];
    private final int[] parentBMax = new int[STAT_COUNT];
    private int parentBEnergyVal = 180;
    private int parentBEnergyMax = 240;

    private boolean breedAssumeMaxed;
    private long breedingSeed = 424242L;
    private BreedingForecast breedingForecast;

    private final EditBox[] breedALimBoxes = new EditBox[STAT_COUNT];
    private final EditBox[] breedAValBoxes = new EditBox[STAT_COUNT];
    private final EditBox[] breedBLimBoxes = new EditBox[STAT_COUNT];
    private final EditBox[] breedBValBoxes = new EditBox[STAT_COUNT];
    private Button parentABtn;
    private Button parentBBtn;
    private Button assumeMaxBtn;

    private Button tabFeedingBtn;
    private Button tabBreedingBtn;
    private boolean suppressingResponders;

    private String feedbackMessage = "";
    private long feedbackUntilMs;

    // Layout geometry
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int leftW;
    private int bodyY;
    private int bodyH;
    private int rightX;
    private int rightW;
    private int listY;
    private int listH;

    private record StatBoostBadge(MountStat stat, int points) {
    }

    private record ResultRow(
            boolean isHeader,
            boolean isEmptyState,
            FeedingMaterial material,
            int quantity,
            String headerTitle,
            String headerSubtitle,
            List<StatBoostBadge> badges) {
    }

    public FeedingCalculatorScreen(List<MountEntry> entries) {
        this(entries, Tab.FEEDING);
    }

    public FeedingCalculatorScreen(List<MountEntry> entries, Tab initialTab) {
        super(Loc.comp("wynnmountbars.calc.title"));
        this.mounts = entries != null ? List.copyOf(entries) : List.of();
        this.activeTab = initialTab != null ? initialTab : Tab.FEEDING;
        this.selectedMountIndex = 0;
        this.parentAIndex = 0;
        this.parentBIndex = this.mounts.size() >= 2 ? 1 : 0;

        loadSelectedFeedingMount();
        loadParentState(true, this.parentAIndex);
        loadParentState(false, this.parentBIndex);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        super.init();

        panelW = Math.min(this.width - 14, 536);
        panelH = Math.min(this.height - 14, 272);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        leftW = Math.min(278, Math.max(232, (int) (panelW * 0.53f)));
        rightX = panelX + 8 + leftW + 8;
        rightW = panelX + panelW - 8 - rightX;

        bodyY = panelY + 46;
        bodyH = panelH - 72;
        listY = bodyY + 33;
        listH = Math.max(40, bodyH - 35);

        // Top tab bar
        tabFeedingBtn = addRenderableWidget(Button.builder(
                        Loc.comp("wynnmountbars.calc.tab.feeding"),
                        btn -> switchTab(Tab.FEEDING))
                .bounds(panelX + 8, panelY + 5, 76, 16)
                .build());
        tabFeedingBtn.active = (activeTab != Tab.FEEDING);

        tabBreedingBtn = addRenderableWidget(Button.builder(
                        Loc.comp("wynnmountbars.calc.tab.breeding"),
                        btn -> switchTab(Tab.BREEDING))
                .bounds(panelX + 88, panelY + 5, 82, 16)
                .build());
        tabBreedingBtn.active = (activeTab != Tab.BREEDING);

        if (activeTab == Tab.FEEDING) {
            initFeedingTab();
        } else {
            initBreedingTab();
        }
    }

    private void switchTab(Tab nextTab) {
        if (this.activeTab == nextTab) {
            return;
        }
        this.activeTab = nextTab;
        this.rebuildWidgets();
    }

    private void initFeedingTab() {
        int mountBtnW = Math.min(200, panelW - 186);
        mountSelectBtn = addRenderableWidget(Button.builder(
                        Component.literal(currentMountLabel()),
                        btn -> {
                            int totalChoices = mounts.size() + 1;
                            selectedMountIndex = (selectedMountIndex + 1) % totalChoices;
                            loadSelectedFeedingMount();
                            syncFeedingBoxes();
                            updateFeedingButtons();
                            recalculateFeeding();
                        })
                .bounds(panelX + panelW - 8 - mountBtnW, panelY + 5, mountBtnW, 16)
                .build());

        int ctrlY = panelY + 25;
        int cx = panelX + 8;

        int modeW = 114;
        modeBtn = addRenderableWidget(Button.builder(
                        Component.literal(modeLabel()),
                        btn -> {
                            mode = mode.next();
                            updateFeedingButtons();
                            recalculateFeeding();
                        })
                .bounds(cx, ctrlY, modeW, 16)
                .build());
        cx += modeW + 4;

        int tierW = 66;
        tierBtn = addRenderableWidget(Button.builder(
                        Component.literal(tierLabel()),
                        btn -> {
                            tierOptionIndex = (tierOptionIndex + 1) % TIER_OPTIONS.length;
                            updateFeedingButtons();
                            recalculateFeeding();
                        })
                .bounds(cx, ctrlY, tierW, 16)
                .build());
        cx += tierW + 4;

        int queuedW = 84;
        queuedBtn = addRenderableWidget(Button.builder(
                        Component.literal(queuedLabel()),
                        btn -> {
                            includeQueuedFood = !includeQueuedFood;
                            updateFeedingButtons();
                            recalculateFeeding();
                        })
                .bounds(cx, ctrlY, queuedW, 16)
                .build());
        cx += queuedW + 4;

        int maxBtnW = 48;
        addRenderableWidget(Button.builder(
                        Loc.comp("wynnmountbars.calc.btn.max"),
                        btn -> {
                            applyMaxTargets();
                            syncFeedingBoxes();
                            recalculateFeeding();
                        })
                .bounds(cx, ctrlY, maxBtnW, 16)
                .build());
        cx += maxBtnW + 4;

        int resetBtnW = Math.min(62, Math.max(46, panelX + panelW - 8 - cx));
        addRenderableWidget(Button.builder(
                        Loc.comp("wynnmountbars.calc.btn.limit"),
                        btn -> {
                            System.arraycopy(limits, 0, targets, 0, STAT_COUNT);
                            syncFeedingBoxes();
                            recalculateFeeding();
                        })
                .bounds(cx, ctrlY, resetBtnW, 16)
                .build());

        int tableX = panelX + 8;
        int rowStartY = bodyY + 14;
        int rowH = Math.max(17, Math.min(20, (bodyH - 16) / STAT_COUNT));

        int lvlX = tableX + leftW - 160;
        int limX = tableX + leftW - 127;
        int tgtX = tableX + leftW - 94;
        int boxW = 29;
        int boxH = 14;

        for (int i = 0; i < STAT_COUNT; i++) {
            final int statIdx = i;
            int ry = rowStartY + i * rowH;

            levelBoxes[i] = addRenderableWidget(createNumberBox(lvlX, ry, boxW, boxH, levels[i], val -> {
                levels[statIdx] = Math.clamp(val, 0, 500);
                recalculateFeeding();
            }));
            limitBoxes[i] = addRenderableWidget(createNumberBox(limX, ry, boxW, boxH, limits[i], val -> {
                limits[statIdx] = Math.clamp(val, 0, 500);
                recalculateFeeding();
            }));
            targetBoxes[i] = addRenderableWidget(createNumberBox(tgtX, ry, boxW, boxH, targets[i], val -> {
                targets[statIdx] = Math.clamp(val, 0, 500);
                recalculateFeeding();
            }));
        }

        int bottomY = panelY + panelH - 21;
        addRenderableWidget(Button.builder(
                        Loc.comp("wynnmountbars.calc.btn.to_todo"),
                        btn -> exportPlanToTodoOverlay())
                .bounds(panelX + 8, bottomY, 64, 16)
                .build());

        addRenderableWidget(Button.builder(
                        Loc.comp("wynnmountbars.calc.btn.copy"),
                        btn -> copyFeedingPlanToClipboard())
                .bounds(panelX + 76, bottomY, 76, 16)
                .build());

        addRenderableWidget(Button.builder(
                        Loc.comp("wynnmountbars.calc.btn.chat"),
                        btn -> sendFeedingPlanToChat())
                .bounds(panelX + 156, bottomY, 52, 16)
                .build());

        addRenderableWidget(Button.builder(
                        Loc.comp("wynnmountbars.calc.btn.close"),
                        btn -> onClose())
                .bounds(panelX + panelW - 68, bottomY, 60, 16)
                .build());

        updateFeedingButtons();
        recalculateFeeding();
    }

    private void initBreedingTab() {
        int availRight = panelW - 186;
        int pBtnW = Math.min(165, Math.max(76, (availRight - 4) / 2));
        int pBX = panelX + panelW - 8 - pBtnW;
        int pAX = pBX - 4 - pBtnW;

        parentABtn = addRenderableWidget(Button.builder(
                        Component.literal(parentLabel("A", parentAIndex)),
                        btn -> {
                            int total = mounts.size() + 1;
                            parentAIndex = (parentAIndex + 1) % total;
                            loadParentState(true, parentAIndex);
                            syncBreedingBoxes();
                            updateBreedingButtons();
                            recalculateBreeding(false);
                        })
                .bounds(pAX, panelY + 5, pBtnW, 16)
                .build());

        parentBBtn = addRenderableWidget(Button.builder(
                        Component.literal(parentLabel("B", parentBIndex)),
                        btn -> {
                            int total = mounts.size() + 1;
                            parentBIndex = (parentBIndex + 1) % total;
                            loadParentState(false, parentBIndex);
                            syncBreedingBoxes();
                            updateBreedingButtons();
                            recalculateBreeding(false);
                        })
                .bounds(pBX, panelY + 5, pBtnW, 16)
                .build());

        int ctrlY = panelY + 25;
        int cx = panelX + 8;

        int simW = 86;
        addRenderableWidget(Button.builder(
                        Loc.comp("wynnmountbars.breed.btn.simulate"),
                        btn -> {
                            recalculateBreeding(true);
                            showFeedback(Loc.tr("wynnmountbars.breed.toast.simulated"));
                        })
                .bounds(cx, ctrlY, simW, 16)
                .build());
        cx += simW + 4;

        int modeW = 122;
        assumeMaxBtn = addRenderableWidget(Button.builder(
                        Component.literal(assumeMaxLabel()),
                        btn -> {
                            breedAssumeMaxed = !breedAssumeMaxed;
                            syncBreedingBoxes();
                            updateBreedingButtons();
                            recalculateBreeding(false);
                        })
                .bounds(cx, ctrlY, modeW, 16)
                .build());
        cx += modeW + 4;

        int copyABW = 46;
        addRenderableWidget(Button.builder(
                        Component.literal("A → B"),
                        btn -> {
                            System.arraycopy(parentAVal, 0, parentBVal, 0, STAT_COUNT);
                            System.arraycopy(parentALim, 0, parentBLim, 0, STAT_COUNT);
                            System.arraycopy(parentAMax, 0, parentBMax, 0, STAT_COUNT);
                            parentBEnergyVal = parentAEnergyVal;
                            parentBEnergyMax = parentAEnergyMax;
                            parentBIndex = mounts.size();
                            syncBreedingBoxes();
                            updateBreedingButtons();
                            recalculateBreeding(false);
                            showFeedback(Loc.tr("wynnmountbars.breed.toast.copied_ab"));
                        })
                .bounds(cx, ctrlY, copyABW, 16)
                .build());

        int tableX = panelX + 8;
        int rowStartY = bodyY + 14;
        int rowH = Math.max(17, Math.min(20, (bodyH - 16) / STAT_COUNT));

        int aLimX = tableX + leftW - 150;
        int aValX = tableX + leftW - 119;
        int bLimX = tableX + leftW - 86;
        int bValX = tableX + leftW - 55;
        int boxW = 28;
        int boxH = 14;

        for (int i = 0; i < STAT_COUNT; i++) {
            final int statIdx = i;
            int ry = rowStartY + i * rowH;

            breedALimBoxes[i] = addRenderableWidget(createNumberBox(aLimX, ry, boxW, boxH, effectiveParentLim(true, i), val -> {
                if (breedAssumeMaxed) {
                    parentAMax[statIdx] = Math.clamp(val, 0, 500);
                } else {
                    parentALim[statIdx] = Math.clamp(val, 0, 500);
                }
                recalculateBreeding(false);
            }));
            breedAValBoxes[i] = addRenderableWidget(createNumberBox(aValX, ry, boxW, boxH, parentAVal[i], val -> {
                parentAVal[statIdx] = Math.clamp(val, 0, 500);
                recalculateBreeding(false);
            }));
            breedBLimBoxes[i] = addRenderableWidget(createNumberBox(bLimX, ry, boxW, boxH, effectiveParentLim(false, i), val -> {
                if (breedAssumeMaxed) {
                    parentBMax[statIdx] = Math.clamp(val, 0, 500);
                } else {
                    parentBLim[statIdx] = Math.clamp(val, 0, 500);
                }
                recalculateBreeding(false);
            }));
            breedBValBoxes[i] = addRenderableWidget(createNumberBox(bValX, ry, boxW, boxH, parentBVal[i], val -> {
                parentBVal[statIdx] = Math.clamp(val, 0, 500);
                recalculateBreeding(false);
            }));
        }

        int bottomY = panelY + panelH - 21;
        addRenderableWidget(Button.builder(
                        Loc.comp("wynnmountbars.calc.btn.copy"),
                        btn -> copyBreedingToClipboard())
                .bounds(panelX + 8, bottomY, 80, 16)
                .build());

        addRenderableWidget(Button.builder(
                        Loc.comp("wynnmountbars.calc.btn.chat"),
                        btn -> sendBreedingToChat())
                .bounds(panelX + 92, bottomY, 54, 16)
                .build());

        addRenderableWidget(Button.builder(
                        Loc.comp("wynnmountbars.calc.btn.close"),
                        btn -> onClose())
                .bounds(panelX + panelW - 68, bottomY, 60, 16)
                .build());

        updateBreedingButtons();
        recalculateBreeding(false);
    }

    private EditBox createNumberBox(int x, int y, int w, int h, int initial, java.util.function.IntConsumer onValue) {
        EditBox box = new EditBox(this.font, x, y, w, h, Component.empty());
        box.setMaxLength(3);
        box.setValue(String.valueOf(initial));
        box.setResponder(raw -> {
            if (suppressingResponders) {
                return;
            }
            String digits = digitsOnly(raw);
            if (!digits.equals(raw)) {
                suppressingResponders = true;
                box.setValue(digits);
                suppressingResponders = false;
            }
            int parsed = digits.isEmpty() ? 0 : Integer.parseInt(digits);
            onValue.accept(parsed);
        });
        return box;
    }

    private static String digitsOnly(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= '0' && c <= '9') {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    // ─── Feeding Data Helpers ───

    private void loadSelectedFeedingMount() {
        Arrays.fill(levels, 10);
        Arrays.fill(limits, 10);
        Arrays.fill(maxCaps, 30);
        Arrays.fill(targets, 30);
        Arrays.fill(queuedBonus, 0);
        activeMountType = MountType.HORSE;

        if (selectedMountIndex >= 0 && selectedMountIndex < mounts.size()) {
            MountEntry entry = mounts.get(selectedMountIndex);
            MountData data = entry.mountData();
            activeMountType = data.mountType() != null ? data.mountType() : MountType.HORSE;

            for (StatProgress sp : data.stats()) {
                int idx = FeedingMaterial.statIndex(sp.stat());
                levels[idx] = sp.current();
                limits[idx] = sp.cap();
                int resolvedMax = sp.max() > 0 ? Math.max(sp.max(), sp.cap()) : sp.cap();
                maxCaps[idx] = resolvedMax;
                targets[idx] = resolvedMax;
            }

            for (FeedingMaterial queued : entry.queuedMaterials()) {
                for (int s = 0; s < STAT_COUNT; s++) {
                    queuedBonus[s] += queued.gain(s);
                }
            }
        }
    }

    private void applyMaxTargets() {
        for (int i = 0; i < STAT_COUNT; i++) {
            targets[i] = Math.max(limits[i], maxCaps[i]);
        }
    }

    private void syncFeedingBoxes() {
        suppressingResponders = true;
        try {
            for (int i = 0; i < STAT_COUNT; i++) {
                if (levelBoxes[i] != null) levelBoxes[i].setValue(String.valueOf(levels[i]));
                if (limitBoxes[i] != null) limitBoxes[i].setValue(String.valueOf(limits[i]));
                if (targetBoxes[i] != null) targetBoxes[i].setValue(String.valueOf(targets[i]));
            }
        } finally {
            suppressingResponders = false;
        }
    }

    private void updateFeedingButtons() {
        if (mountSelectBtn != null) mountSelectBtn.setMessage(Component.literal(currentMountLabel()));
        if (modeBtn != null) modeBtn.setMessage(Component.literal(modeLabel()));
        if (tierBtn != null) tierBtn.setMessage(Component.literal(tierLabel()));
        if (queuedBtn != null) {
            queuedBtn.setMessage(Component.literal(queuedLabel()));
            queuedBtn.active = hasQueuedMaterials();
        }
    }

    private boolean hasQueuedMaterials() {
        for (int b : queuedBonus) {
            if (b > 0) return true;
        }
        return false;
    }

    private int[] effectiveStartLimits() {
        int[] eff = Arrays.copyOf(limits, STAT_COUNT);
        if (includeQueuedFood && hasQueuedMaterials()) {
            for (int i = 0; i < STAT_COUNT; i++) {
                int capBound = Math.max(targets[i], Math.max(maxCaps[i], limits[i]));
                eff[i] = Math.min(capBound, eff[i] + queuedBonus[i]);
            }
        }
        return eff;
    }

    private void recalculateFeeding() {
        int[] effectiveLimits = effectiveStartLimits();
        int tierCap = TIER_OPTIONS[tierOptionIndex];

        currentPlan = MountFeedingSolver.solve(
                activeMountType, levels, effectiveLimits, targets, mode, tierCap);

        buildFeedingResultRows();
        scrollOffset = Math.clamp(scrollOffset, 0, maxScroll);
    }

    private void buildFeedingResultRows() {
        List<ResultRow> rows = new ArrayList<>();
        if (currentPlan == null || currentPlan.isEmpty()) {
            rows.add(new ResultRow(
                    false, true, null, 0,
                    Loc.tr("wynnmountbars.calc.empty.title"),
                    Loc.tr("wynnmountbars.calc.empty.subtitle"),
                    List.of()));
        } else if (currentPlan.phases().size() == 1) {
            FeedingPhase phase = currentPlan.phases().getFirst();
            for (Map.Entry<FeedingMaterial, Integer> entry : phase.materialCounts().entrySet()) {
                rows.add(buildMaterialRow(entry.getKey(), entry.getValue()));
            }
        } else {
            int phaseNum = 1;
            for (FeedingPhase phase : currentPlan.phases()) {
                rows.add(new ResultRow(
                        true, false, null, 0,
                        Loc.tr("wynnmountbars.calc.phase.header", phaseNum++, formatPhaseLabel(phase)),
                        phase.totalFeeds() == 0
                                ? Loc.tr("wynnmountbars.calc.phase.train_only")
                                : Loc.tr("wynnmountbars.calc.phase.feeds", phase.totalFeeds()),
                        List.of()));
                for (Map.Entry<FeedingMaterial, Integer> entry : phase.materialCounts().entrySet()) {
                    rows.add(buildMaterialRow(entry.getKey(), entry.getValue()));
                }
            }
        }

        renderedRows = rows;
        int totalHeight = rows.size() * RESULT_ROW_HEIGHT + 4;
        maxScroll = Math.max(0, totalHeight - listH);
    }

    private static String formatPhaseLabel(FeedingPhase phase) {
        return switch (phase.kind()) {
            case STANDARD_TIER -> Loc.tr("wynnmountbars.calc.phase.tier_label", phase.tierUsed());
            case TRAIN_UNLOCK -> Loc.tr(
                    "wynnmountbars.calc.phase.train_unlock",
                    phase.unlockStat() != null ? phase.unlockStat().displayName() : "",
                    phase.targetTier(),
                    phase.targetTier());
            case FEED_UNLOCK -> Loc.tr(
                    "wynnmountbars.calc.phase.feed_unlock",
                    phase.tierUsed(),
                    phase.unlockStat() != null ? phase.unlockStat().displayName() : "",
                    phase.targetTier());
        };
    }

    private ResultRow buildMaterialRow(FeedingMaterial mat, int qty) {
        MountStat[] stats = FeedingMaterial.statsFor(activeMountType);
        List<StatBoostBadge> badges = new ArrayList<>(3);
        for (int s = 0; s < STAT_COUNT; s++) {
            int pts = mat.gain(s) * qty;
            if (pts > 0) {
                badges.add(new StatBoostBadge(stats[s], pts));
            }
        }
        return new ResultRow(false, false, mat, qty, null, null, List.copyOf(badges));
    }

    // ─── Breeding Data Helpers ───

    private void loadParentState(boolean isA, int index) {
        int[] valArr = isA ? parentAVal : parentBVal;
        int[] limArr = isA ? parentALim : parentBLim;
        int[] maxArr = isA ? parentAMax : parentBMax;

        Arrays.fill(valArr, 20);
        Arrays.fill(limArr, 25);
        Arrays.fill(maxArr, 30);
        int engVal = 190;
        int engMax = 240;

        if (index >= 0 && index < mounts.size()) {
            MountData data = mounts.get(index).mountData();
            if (isA && data.mountType() != null) {
                breedingMountType = data.mountType();
            }
            for (StatProgress sp : data.stats()) {
                int idx = FeedingMaterial.statIndex(sp.stat());
                valArr[idx] = sp.current();
                limArr[idx] = sp.cap();
                maxArr[idx] = sp.max() > 0 ? Math.max(sp.max(), sp.cap()) : sp.cap();
            }
            if (data.maxEnergy() > 0) {
                engMax = data.maxEnergy();
                engVal = Math.max(0, data.currentEnergy());
            }
        }

        if (isA) {
            parentAEnergyVal = engVal;
            parentAEnergyMax = engMax;
        } else {
            parentBEnergyVal = engVal;
            parentBEnergyMax = engMax;
        }
    }

    private int effectiveParentLim(boolean isA, int statIdx) {
        if (breedAssumeMaxed) {
            return isA ? Math.max(parentALim[statIdx], parentAMax[statIdx])
                    : Math.max(parentBLim[statIdx], parentBMax[statIdx]);
        }
        return isA ? parentALim[statIdx] : parentBLim[statIdx];
    }

    private void syncBreedingBoxes() {
        suppressingResponders = true;
        try {
            for (int i = 0; i < STAT_COUNT; i++) {
                if (breedALimBoxes[i] != null) breedALimBoxes[i].setValue(String.valueOf(effectiveParentLim(true, i)));
                if (breedAValBoxes[i] != null) breedAValBoxes[i].setValue(String.valueOf(parentAVal[i]));
                if (breedBLimBoxes[i] != null) breedBLimBoxes[i].setValue(String.valueOf(effectiveParentLim(false, i)));
                if (breedBValBoxes[i] != null) breedBValBoxes[i].setValue(String.valueOf(parentBVal[i]));
            }
        } finally {
            suppressingResponders = false;
        }
    }

    private void updateBreedingButtons() {
        if (parentABtn != null) parentABtn.setMessage(Component.literal(parentLabel("A", parentAIndex)));
        if (parentBBtn != null) parentBBtn.setMessage(Component.literal(parentLabel("B", parentBIndex)));
        if (assumeMaxBtn != null) assumeMaxBtn.setMessage(Component.literal(assumeMaxLabel()));
    }

    private void recalculateBreeding(boolean freshSeed) {
        if (freshSeed) {
            breedingSeed = System.nanoTime();
        }
        int[] effALim = new int[STAT_COUNT];
        int[] effBLim = new int[STAT_COUNT];
        for (int i = 0; i < STAT_COUNT; i++) {
            effALim[i] = effectiveParentLim(true, i);
            effBLim[i] = effectiveParentLim(false, i);
        }

        ParentInput pA = new ParentInput(parentAVal, effALim, parentAMax, parentAEnergyVal, parentAEnergyMax);
        ParentInput pB = new ParentInput(parentBVal, effBLim, parentBMax, parentBEnergyVal, parentBEnergyMax);

        breedingForecast = BreedingEstimator.simulate(pA, pB, BreedingEstimator.DEFAULT_RUNS, breedingSeed);
    }

    // ─── Rendering ───

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        graphics.fill(0, 0, this.width, this.height, 0x88000000);

        graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, BG_CARD);
        graphics.outline(panelX, panelY, panelW, panelH, BORDER_GOLD);
        graphics.fill(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + 2, 0x33F2DFB6);

        if (activeTab == Tab.FEEDING) {
            graphics.fill(panelX + 8, panelY + 21, panelX + 84, panelY + 23, YELLOW_TEXT);
            renderFeedingBody(graphics);
        } else {
            graphics.fill(panelX + 88, panelY + 21, panelX + 170, panelY + 23, PINK_TEXT);
            renderBreedingBody(graphics);
        }

        if (!feedbackMessage.isEmpty() && System.currentTimeMillis() < feedbackUntilMs) {
            int toastX = activeTab == Tab.FEEDING ? panelX + 214 : panelX + 152;
            StatIconRenderer.drawCheckIcon(graphics, toastX, panelY + panelH - 17, GREEN_TEXT);
            graphics.text(this.font, feedbackMessage, toastX + 10, panelY + panelH - 17, GREEN_TEXT, true);
        }

        super.extractRenderState(graphics);
    }

    private void renderFeedingBody(GuiGraphicsExtractor graphics) {
        int leftX = panelX + 8;
        graphics.fill(leftX, bodyY, leftX + leftW, bodyY + bodyH, SUB_CARD);
        graphics.outline(leftX, bodyY, leftW, bodyH, SUB_BORDER);

        int hdrY = bodyY + 3;
        int lvlX = leftX + leftW - 160;
        int limX = leftX + leftW - 127;
        int tgtX = leftX + leftW - 94;
        int needX = leftX + leftW - 60;
        int projX = leftX + leftW - 27;

        graphics.text(this.font, Loc.tr("wynnmountbars.calc.col.stat"), leftX + 16, hdrY, MUTED_TEXT, false);
        graphics.text(this.font, Loc.tr("wynnmountbars.calc.col.lvl"), lvlX + 4, hdrY, MUTED_TEXT, false);
        graphics.text(this.font, Loc.tr("wynnmountbars.calc.col.lim"), limX + 2, hdrY, MUTED_TEXT, false);
        graphics.text(this.font, Loc.tr("wynnmountbars.calc.col.target"), tgtX + 2, hdrY, YELLOW_TEXT, false);
        graphics.text(this.font, Loc.tr("wynnmountbars.calc.col.need"), needX + 2, hdrY, MUTED_TEXT, false);
        graphics.text(this.font, Loc.tr("wynnmountbars.calc.col.result"), projX, hdrY, MUTED_TEXT, false);

        MountStat[] statOrder = FeedingMaterial.statsFor(activeMountType);
        int[] effLimits = effectiveStartLimits();
        int rowStartY = bodyY + 14;
        int rowH = Math.max(17, Math.min(20, (bodyH - 16) / STAT_COUNT));

        for (int i = 0; i < STAT_COUNT; i++) {
            MountStat st = statOrder[i];
            int ry = rowStartY + i * rowH;

            int need = Math.max(0, targets[i] - effLimits[i]);
            int projected = currentPlan != null ? currentPlan.projectedLimits()[i] : effLimits[i];
            boolean willIncrease = projected > effLimits[i];

            if (need > 0) {
                graphics.fill(leftX + 2, ry - 1, leftX + leftW - 2, ry + 15, 0x18F5D547);
            } else if (willIncrease) {
                graphics.fill(leftX + 2, ry - 1, leftX + leftW - 2, ry + 15, 0x1655E070);
            }

            StatIconRenderer.drawStatIcon(graphics, st, leftX + 4, ry + 2);
            String label = compactStatLabel(st, lvlX - (leftX + 18));
            graphics.text(this.font, label, leftX + 16, ry + 3, LABEL_TEXT, true);

            if (need > 0) {
                StatIconRenderer.drawUpArrowIcon(graphics, needX, ry + 3, YELLOW_TEXT);
                graphics.text(this.font, "+" + need, needX + 8, ry + 3, YELLOW_TEXT, false);
            } else {
                StatIconRenderer.drawCheckIcon(graphics, needX + 7, ry + 3, GREEN_TEXT);
            }

            int projColor = willIncrease ? GREEN_TEXT : MUTED_TEXT;
            if (willIncrease) {
                StatIconRenderer.drawUpArrowIcon(graphics, projX - 6, ry + 3, GREEN_TEXT);
            }
            graphics.text(this.font, String.valueOf(projected), projX + 2, ry + 3, projColor, willIncrease);
        }

        // Right results card
        graphics.fill(rightX, bodyY, rightX + rightW, bodyY + bodyH, SUB_CARD);
        graphics.outline(rightX, bodyY, rightW, bodyH, SUB_BORDER);

        int totalFeeds = currentPlan != null ? currentPlan.totalFeeds() : 0;
        String timeStr = currentPlan != null ? Loc.formatDuration(currentPlan.estimatedFeedingSeconds(), false) : Loc.tr("wynnmountbars.time.min", 0);
        int startTier = currentPlan != null ? currentPlan.startingTier() : 1;
        int highTier = currentPlan != null ? currentPlan.highestTierUsed() : startTier;

        WynnMaterialIconRenderer.drawSummaryFeedIcon(graphics, rightX + 5, bodyY + 4, 10);
        String feedStr = Loc.tr("wynnmountbars.calc.summary.feeds", totalFeeds);
        graphics.text(this.font, feedStr, rightX + 18, bodyY + 5, HEADER_GOLD, true);

        int clockX = rightX + 24 + this.font.width(feedStr);
        StatIconRenderer.drawClockIcon(graphics, clockX, bodyY + 4, YELLOW_TEXT);
        graphics.text(this.font, "~" + timeStr, clockX + 11, bodyY + 5, YELLOW_TEXT, true);

        String tierInfo = highTier > startTier
                ? Loc.tr("wynnmountbars.calc.summary.tier_multi", startTier, highTier)
                : Loc.tr("wynnmountbars.calc.summary.tier_single", startTier);
        if (includeQueuedFood && hasQueuedMaterials()) {
            tierInfo += Loc.tr("wynnmountbars.calc.summary.with_feeder");
        }
        StatIconRenderer.drawTierUpIcon(graphics, rightX + 6, bodyY + 17, AQUA_TEXT);
        graphics.text(this.font, tierInfo, rightX + 16, bodyY + 17, AQUA_TEXT, false);
        graphics.fill(rightX + 4, bodyY + 29, rightX + rightW - 4, bodyY + 30, SUB_BORDER);

        graphics.enableScissor(rightX + 2, listY, rightX + rightW - 2, listY + listH);
        int cursorY = listY + 2 - scrollOffset;

        for (ResultRow row : renderedRows) {
            if (cursorY + RESULT_ROW_HEIGHT >= listY && cursorY <= listY + listH) {
                renderFeedingResultRow(graphics, row, rightX + 4, cursorY, rightW - 10);
            }
            cursorY += RESULT_ROW_HEIGHT;
        }
        graphics.disableScissor();

        if (maxScroll > 0) {
            int barX = rightX + rightW - 4;
            int thumbH = Math.max(16, (int) ((float) listH * listH / (listH + maxScroll)));
            int thumbY = listY + (int) ((float) scrollOffset / maxScroll * (listH - thumbH));
            graphics.fill(barX, listY, barX + 2, listY + listH, 0x44FFFFFF);
            graphics.fill(barX, thumbY, barX + 2, thumbY + thumbH, BORDER_GOLD);
        }
    }

    private void renderBreedingBody(GuiGraphicsExtractor graphics) {
        if (breedingForecast != null) {
            String avgA = String.format(Locale.ROOT, "%.1f", breedingForecast.parentAAvgLimit());
            String avgB = String.format(Locale.ROOT, "%.1f", breedingForecast.parentBAvgLimit());
            String readyTxt = breedingForecast.readyToBreed()
                    ? Loc.tr("wynnmountbars.breed.ready", avgA, avgB)
                    : Loc.tr("wynnmountbars.breed.not_ready", avgA, avgB);
            int readyColor = breedingForecast.readyToBreed() ? GREEN_TEXT : RED_TEXT;
            int rx = panelX + panelW - 8 - this.font.width(readyTxt);
            if (rx > panelX + 266) {
                graphics.text(this.font, readyTxt, rx, panelY + 29, readyColor, true);
            }
        }

        int leftX = panelX + 8;
        graphics.fill(leftX, bodyY, leftX + leftW, bodyY + bodyH, SUB_CARD);
        graphics.outline(leftX, bodyY, leftW, bodyH, SUB_BORDER);

        int hdrY = bodyY + 3;
        int aLimX = leftX + leftW - 150;
        int aValX = leftX + leftW - 119;
        int bLimX = leftX + leftW - 86;
        int bValX = leftX + leftW - 55;
        int avgX = leftX + leftW - 23;

        graphics.text(this.font, Loc.tr("wynnmountbars.calc.col.stat"), leftX + 16, hdrY, MUTED_TEXT, false);
        graphics.text(this.font, Loc.tr("wynnmountbars.breed.col.a_lim"), aLimX, hdrY, PINK_TEXT, false);
        graphics.text(this.font, Loc.tr("wynnmountbars.breed.col.a_val"), aValX + 2, hdrY, MUTED_TEXT, false);
        graphics.text(this.font, Loc.tr("wynnmountbars.breed.col.b_lim"), bLimX, hdrY, AQUA_TEXT, false);
        graphics.text(this.font, Loc.tr("wynnmountbars.breed.col.b_val"), bValX + 2, hdrY, MUTED_TEXT, false);
        graphics.text(this.font, Loc.tr("wynnmountbars.breed.col.avg"), avgX, hdrY, MUTED_TEXT, false);

        MountStat[] statOrder = FeedingMaterial.statsFor(breedingMountType);
        int rowStartY = bodyY + 14;
        int rowH = Math.max(17, Math.min(20, (bodyH - 16) / STAT_COUNT));

        for (int i = 0; i < STAT_COUNT; i++) {
            MountStat st = statOrder[i];
            int ry = rowStartY + i * rowH;

            StatIconRenderer.drawStatIcon(graphics, st, leftX + 4, ry + 2);
            String label = compactStatLabel(st, aLimX - (leftX + 18));
            graphics.text(this.font, label, leftX + 16, ry + 3, LABEL_TEXT, true);

            int avg = (int) Math.round((effectiveParentLim(true, i) + effectiveParentLim(false, i)) / 2.0);
            graphics.text(this.font, String.valueOf(avg), avgX + 1, ry + 3, HEADER_GOLD, false);
        }

        graphics.fill(rightX, bodyY, rightX + rightW, bodyY + bodyH, SUB_CARD);
        graphics.outline(rightX, bodyY, rightW, bodyH, SUB_BORDER);

        if (breedingForecast == null) {
            return;
        }

        var pot = breedingForecast.potential();
        int potCol = BreedingEstimator.potentialColor(pot.mean());

        StatIconRenderer.drawHeartIcon(graphics, rightX + 6, bodyY + 4, PINK_TEXT);
        String potStr = Loc.tr("wynnmountbars.breed.potential", pot.mean(), Math.round(pot.stdDev()));
        graphics.text(this.font, potStr, rightX + 18, bodyY + 5, potCol, true);

        String durStr = Loc.tr("wynnmountbars.time.hour", 6);
        int durW = this.font.width(durStr);
        StatIconRenderer.drawClockIcon(graphics, rightX + rightW - durW - 17, bodyY + 4, YELLOW_TEXT);
        graphics.text(this.font, durStr, rightX + rightW - durW - 6, bodyY + 5, YELLOW_TEXT, true);

        String rangeStr = Loc.tr("wynnmountbars.breed.range", pot.p25(), pot.p75(), pot.min(), pot.max());
        graphics.text(this.font, fitText(rangeStr, rightW - 12), rightX + 6, bodyY + 17, MUTED_TEXT, false);

        graphics.fill(rightX + 4, bodyY + 29, rightX + rightW - 4, bodyY + 30, SUB_BORDER);

        int rHdrY = bodyY + 33;
        int colValX = rightX + 54;
        int colLimX = rightX + 86;
        int colMaxX = rightX + 124;

        graphics.text(this.font, Loc.tr("wynnmountbars.calc.col.stat"), rightX + 16, rHdrY, MUTED_TEXT, false);
        graphics.text(this.font, Loc.tr("wynnmountbars.calc.col.lvl"), colValX, rHdrY, MUTED_TEXT, false);
        graphics.text(this.font, Loc.tr("wynnmountbars.calc.col.lim"), colLimX, rHdrY, YELLOW_TEXT, false);
        graphics.text(this.font, Loc.tr("wynnmountbars.breed.col.max_range"), colMaxX, rHdrY, GREEN_TEXT, false);

        int rStartY = bodyY + 45;
        int rRowH = Math.max(15, Math.min(18, (bodyH - 48) / STAT_COUNT));

        for (int i = 0; i < STAT_COUNT; i++) {
            MountStat st = statOrder[i];
            StatForecast sf = breedingForecast.stats()[i];
            int ry = rStartY + i * rRowH;

            if (i % 2 == 0) {
                graphics.fill(rightX + 3, ry - 1, rightX + rightW - 3, ry + rRowH - 2, 0x18FFFFFF);
            }

            StatIconRenderer.drawStatIcon(graphics, st, rightX + 5, ry + 1);
            graphics.text(this.font, FeedingMaterial.shortStatName(st), rightX + 17, ry + 2, st.barColor(), true);

            graphics.text(this.font, "~" + sf.val().mean(), colValX, ry + 2, LABEL_TEXT, false);
            graphics.text(this.font, "~" + sf.lim().mean(), colLimX, ry + 2, YELLOW_TEXT, true);

            String maxMain = "~" + sf.max().mean();
            String maxRange = " (" + sf.max().p25() + "–" + sf.max().p75() + ")";
            graphics.text(this.font, maxMain, colMaxX, ry + 2, GREEN_TEXT, true);
            int maxMainW = this.font.width(maxMain);
            if (colMaxX + maxMainW + this.font.width(maxRange) <= rightX + rightW - 4) {
                graphics.text(this.font, maxRange, colMaxX + maxMainW, ry + 2, MUTED_TEXT, false);
            }
        }
    }

    private void renderFeedingResultRow(GuiGraphicsExtractor g, ResultRow row, int x, int y, int width) {
        if (row.isEmptyState()) {
            StatIconRenderer.drawCheckIcon(g, x + 2, y + 3, GREEN_TEXT);
            g.text(this.font, fitText(row.headerTitle(), width - 14), x + 12, y + 2, GREEN_TEXT, true);
            g.text(this.font, fitText(row.headerSubtitle(), width - 4), x + 2, y + 13, MUTED_TEXT, false);
            return;
        }

        if (row.isHeader()) {
            g.fill(x, y, x + width, y + RESULT_ROW_HEIGHT - 2, 0x448A6A42);
            StatIconRenderer.drawTierUpIcon(g, x + 3, y + 3, YELLOW_TEXT);
            g.text(this.font, fitText(row.headerTitle(), width - 15), x + 12, y + 2, YELLOW_TEXT, true);
            g.text(this.font, fitText(row.headerSubtitle(), width - 6), x + 4, y + 13, MUTED_TEXT, false);
            return;
        }

        g.fill(x, y, x + width, y + RESULT_ROW_HEIGHT - 2, 0x332E2622);
        WynnMaterialIconRenderer.drawMaterialIcon(g, row.material(), x + 2, y + 3, 16);

        int textX = x + 21;
        int availW = Math.max(24, width - 23);

        String qtyStr = row.quantity() + "x ";
        int qtyW = this.font.width(qtyStr);
        g.text(this.font, qtyStr, textX, y + 2, YELLOW_TEXT, true);
        g.text(this.font, fitText(row.material().name(), availW - qtyW), textX + qtyW, y + 2, LABEL_TEXT, true);

        int bx = textX;
        int maxBx = x + width - 2;
        for (StatBoostBadge badge : row.badges()) {
            String txt = FeedingMaterial.shortStatName(badge.stat()) + "+" + badge.points();
            int bw = 7 + this.font.width(txt);
            if (bx + bw > maxBx && bx > textX) {
                break;
            }
            StatIconRenderer.drawMiniStatDot(g, badge.stat(), bx, y + 14);
            g.text(this.font, txt, bx + 7, y + 13, badge.stat().barColor(), false);
            bx += bw + 5;
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (activeTab == Tab.FEEDING
                && maxScroll > 0
                && mouseX >= rightX && mouseX <= rightX + rightW
                && mouseY >= listY && mouseY <= listY + listH) {
            scrollOffset = Math.clamp(scrollOffset - (int) Math.round(verticalAmount * 20.0), 0, maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    // ─── Export Actions ───

    private void exportPlanToTodoOverlay() {
        var tracker = WynnMountBarsClient.tracker();
        if (tracker == null) {
            return;
        }
        ModConfig cfg = tracker.config();
        List<TodoMaterialEntry> entries = new ArrayList<>();
        if (currentPlan != null && !currentPlan.isEmpty()) {
            for (Map.Entry<FeedingMaterial, Integer> entry : currentPlan.combinedMaterials().entrySet()) {
                entries.add(new TodoMaterialEntry(entry.getKey().name(), entry.getValue()));
            }
        }
        if (entries.isEmpty()) {
            showFeedback(Loc.tr("wynnmountbars.calc.toast.todo_empty"));
            return;
        }
        cfg.todoItems = entries;
        cfg.todoTitle = shortMountTitle();
        cfg.todoVisible = true;
        cfg.save();
        showFeedback(Loc.tr("wynnmountbars.calc.toast.todo_added", entries.size()));
    }

    private void copyFeedingPlanToClipboard() {
        Minecraft.getInstance().keyboardHandler.setClipboard(formatFeedingPlainText());
        showFeedback(Loc.tr("wynnmountbars.calc.toast.copied"));
    }

    private void sendFeedingPlanToChat() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return;
        }
        client.player.sendSystemMessage(Loc.comp("wynnmountbars.calc.chat_prefix")
                .withStyle(ChatFormatting.GOLD)
                .append(Loc.comp("wynnmountbars.calc.chat.header",
                        currentMountLabel(), currentPlan != null ? currentPlan.totalFeeds() : 0)
                        .withStyle(ChatFormatting.YELLOW)));

        if (currentPlan == null || currentPlan.isEmpty()) {
            client.player.sendSystemMessage(Loc.comp("wynnmountbars.calc.chat.done")
                    .withStyle(ChatFormatting.GREEN));
        } else {
            for (FeedingPhase phase : currentPlan.phases()) {
                if (currentPlan.phases().size() > 1) {
                    client.player.sendSystemMessage(Component.literal(" • " + formatPhaseLabel(phase))
                            .withStyle(ChatFormatting.AQUA));
                }
                for (Map.Entry<FeedingMaterial, Integer> entry : phase.materialCounts().entrySet()) {
                    FeedingMaterial mat = entry.getKey();
                    int qty = entry.getValue();
                    client.player.sendSystemMessage(Component.literal(
                            "   " + qty + "x " + mat.name() + " (" + mat.formatRaises(activeMountType, qty) + ")")
                            .withStyle(ChatFormatting.WHITE));
                }
            }
        }
        showFeedback(Loc.tr("wynnmountbars.calc.toast.sent_chat"));
    }

    private void copyBreedingToClipboard() {
        Minecraft.getInstance().keyboardHandler.setClipboard(formatBreedingPlainText());
        showFeedback(Loc.tr("wynnmountbars.breed.toast.copied"));
    }

    private void sendBreedingToChat() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || breedingForecast == null) {
            return;
        }
        var pot = breedingForecast.potential();
        client.player.sendSystemMessage(Loc.comp("wynnmountbars.breed.chat_prefix")
                .withStyle(ChatFormatting.LIGHT_PURPLE)
                .append(Loc.comp("wynnmountbars.breed.chat.header",
                        pot.mean(), pot.p25(), pot.p75(), pot.min(), pot.max())
                        .withStyle(ChatFormatting.YELLOW)));

        MountStat[] statOrder = FeedingMaterial.statsFor(breedingMountType);
        for (int i = 0; i < STAT_COUNT; i++) {
            StatForecast sf = breedingForecast.stats()[i];
            client.player.sendSystemMessage(Loc.comp("wynnmountbars.breed.chat.row",
                    statOrder[i].displayName(),
                    sf.val().mean(),
                    sf.lim().mean(),
                    sf.max().mean(),
                    sf.max().p25(),
                    sf.max().p75())
                    .withStyle(ChatFormatting.GRAY));
        }
        showFeedback(Loc.tr("wynnmountbars.breed.toast.sent_chat"));
    }

    private String formatFeedingPlainText() {
        if (currentPlan == null || currentPlan.isEmpty()) {
            return Loc.tr("wynnmountbars.calc.clip.done", currentMountLabel());
        }
        StringBuilder sb = new StringBuilder();
        sb.append(Loc.tr("wynnmountbars.calc.clip.header",
                        currentMountLabel(),
                        currentPlan.totalFeeds(),
                        Loc.formatDuration(currentPlan.estimatedFeedingSeconds(), false)))
                .append("\n");
        for (FeedingPhase phase : currentPlan.phases()) {
            if (currentPlan.phases().size() > 1) {
                sb.append("[").append(formatPhaseLabel(phase)).append("]\n");
            }
            for (Map.Entry<FeedingMaterial, Integer> entry : phase.materialCounts().entrySet()) {
                FeedingMaterial mat = entry.getKey();
                int qty = entry.getValue();
                sb.append(qty).append("x ").append(mat.name())
                        .append(" (").append(mat.formatRaises(activeMountType, qty)).append(")\n");
            }
        }
        return sb.toString().trim();
    }

    private String formatBreedingPlainText() {
        if (breedingForecast == null) {
            return "";
        }
        var pot = breedingForecast.potential();
        StringBuilder sb = new StringBuilder();
        sb.append(Loc.tr("wynnmountbars.breed.clip.header",
                        parentLabel("A", parentAIndex),
                        parentLabel("B", parentBIndex),
                        Loc.tr(breedAssumeMaxed ? "wynnmountbars.breed.clip.maxed" : "wynnmountbars.breed.clip.current")))
                .append("\n");
        sb.append(Loc.tr("wynnmountbars.breed.clip.potential",
                        pot.mean(), pot.p25(), pot.p75(), pot.min(), pot.max()))
                .append("\n");
        MountStat[] statOrder = FeedingMaterial.statsFor(breedingMountType);
        for (int i = 0; i < STAT_COUNT; i++) {
            StatForecast sf = breedingForecast.stats()[i];
            sb.append(Loc.tr("wynnmountbars.breed.clip.row",
                            statOrder[i].displayName(),
                            sf.val().mean(),
                            sf.lim().mean(),
                            sf.max().mean(),
                            sf.max().p25(),
                            sf.max().p75()))
                    .append("\n");
        }
        return sb.toString().trim();
    }

    private void showFeedback(String msg) {
        this.feedbackMessage = msg;
        this.feedbackUntilMs = System.currentTimeMillis() + 2500L;
    }

    private String shortMountTitle() {
        if (selectedMountIndex >= 0 && selectedMountIndex < mounts.size()) {
            return mounts.get(selectedMountIndex).label();
        }
        return activeMountType.displayName();
    }

    private String currentMountLabel() {
        if (selectedMountIndex >= 0 && selectedMountIndex < mounts.size()) {
            return Loc.tr("wynnmountbars.calc.mount", mounts.get(selectedMountIndex).label());
        }
        return Loc.tr("wynnmountbars.calc.mount_custom", activeMountType.displayName());
    }

    private String parentLabel(String prefix, int index) {
        if (index >= 0 && index < mounts.size()) {
            return Loc.tr("wynnmountbars.breed.parent", prefix, mounts.get(index).label());
        }
        return Loc.tr("wynnmountbars.breed.parent_custom", prefix);
    }

    private String assumeMaxLabel() {
        return Loc.tr(breedAssumeMaxed ? "wynnmountbars.breed.limits_maxed" : "wynnmountbars.breed.limits_current");
    }

    private String modeLabel() {
        return Loc.tr("wynnmountbars.calc.mode", Loc.tr(mode.translationKey()));
    }

    private String tierLabel() {
        int t = TIER_OPTIONS[tierOptionIndex];
        return t < 0 ? Loc.tr("wynnmountbars.calc.tier_auto") : Loc.tr("wynnmountbars.calc.tier_cap", t);
    }

    private String queuedLabel() {
        if (!hasQueuedMaterials()) {
            return Loc.tr("wynnmountbars.calc.feeder_empty");
        }
        return Loc.tr(includeQueuedFood ? "wynnmountbars.calc.feeder_included" : "wynnmountbars.calc.feeder_ignored");
    }

    private String compactStatLabel(MountStat stat, int maxWidth) {
        String full = stat.displayName();
        if (this.font.width(full) <= maxWidth) {
            return full;
        }
        return switch (stat) {
            case ACCELERATION -> "Accel.";
            case JUMP_HEIGHT -> "Jump";
            case TOUGHNESS -> "Tough.";
            default -> fitText(full, maxWidth);
        };
    }

    private String fitText(String text, int maxWidth) {
        if (text == null || this.font.width(text) <= maxWidth) {
            return text == null ? "" : text;
        }
        int dots = this.font.width("...");
        if (maxWidth <= dots) {
            return "";
        }
        return this.font.plainSubstrByWidth(text, maxWidth - dots) + "...";
    }
}
