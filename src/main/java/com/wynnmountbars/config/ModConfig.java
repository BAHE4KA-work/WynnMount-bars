package com.wynnmountbars.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ModConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("WynnMountBars");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "wynnmountbars.json";

    public enum HudAnchor {
        TOP_LEFT,
        TOP_RIGHT,
        BOTTOM_LEFT,
        BOTTOM_RIGHT
    }

    public static final class TodoMaterialEntry {
        public String materialName;
        public int requiredCount;

        public TodoMaterialEntry() {
        }

        public TodoMaterialEntry(String materialName, int requiredCount) {
            this.materialName = materialName;
            this.requiredCount = requiredCount;
        }
    }

    public boolean modEnabled = true;
    public boolean mountTrainingEnabled = true;
    public boolean mountTrainingSynced = false;
    public boolean autoInventorySync = true;
    public int autoSyncIntervalTicks = 20;
    public boolean playCompletionSound = true;
    public HudAnchor anchor = HudAnchor.TOP_RIGHT;
    public int offsetX = 10;
    public int offsetY = 30;
    public float scale = 1.0f;
    public int barWidth = 148;
    public boolean showHeader = true;
    public boolean showPercentage = false;

    // Feeding TODO overlay settings & persisted shopping list
    public boolean todoVisible = false;
    public String todoTitle = "";
    public HudAnchor todoAnchor = HudAnchor.TOP_LEFT;
    public int todoOffsetX = 10;
    public int todoOffsetY = 10;
    public float todoScale = 1.0f;
    public List<TodoMaterialEntry> todoItems = new ArrayList<>();

    public static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
    }

    public static ModConfig load() {
        Path path = configPath();
        if (Files.exists(path)) {
            try {
                String json = Files.readString(path, StandardCharsets.UTF_8);
                ModConfig loaded = GSON.fromJson(json, ModConfig.class);
                if (loaded != null) {
                    loaded.sanitize();
                    return loaded;
                }
            } catch (Exception e) {
                LOGGER.warn("Failed to read {}, using defaults", path, e);
            }
        }
        ModConfig defaults = new ModConfig();
        defaults.save();
        return defaults;
    }

    public void save() {
        sanitize();
        Path path = configPath();
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("Failed to save {}", path, e);
        }
    }

    public void resetVisuals() {
        anchor = HudAnchor.TOP_RIGHT;
        offsetX = 10;
        offsetY = 30;
        scale = 1.0f;
        barWidth = 148;
        showHeader = true;
        showPercentage = false;
        todoAnchor = HudAnchor.TOP_LEFT;
        todoOffsetX = 10;
        todoOffsetY = 10;
        todoScale = 1.0f;
        save();
    }

    public void sanitize() {
        if (anchor == null) {
            anchor = HudAnchor.TOP_RIGHT;
        }
        if (todoAnchor == null) {
            todoAnchor = HudAnchor.TOP_LEFT;
        }
        if (todoItems == null) {
            todoItems = new ArrayList<>();
        }
        if (todoTitle == null) {
            todoTitle = "";
        }
        scale = Math.clamp(scale, 0.5f, 2.0f);
        todoScale = Math.clamp(todoScale, 0.5f, 2.0f);
        barWidth = Math.clamp(barWidth, 90, 260);
        autoSyncIntervalTicks = Math.clamp(autoSyncIntervalTicks, 10, 200);
        offsetX = Math.max(0, offsetX);
        offsetY = Math.max(0, offsetY);
        todoOffsetX = Math.max(0, todoOffsetX);
        todoOffsetY = Math.max(0, todoOffsetY);
    }
}
