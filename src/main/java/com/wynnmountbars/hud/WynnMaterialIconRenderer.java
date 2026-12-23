package com.wynnmountbars.hud;

import com.wynnmountbars.feeding.FeedingMaterial;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

/**
 * Draws official Wynncraft server resource pack material icons (textures/wynn/economy/...)
 * directly from Minecraft's active ResourceManager, cropping animated vertical sprite sheets
 * cleanly to their top square frame and falling back gracefully to vanilla item icons when offline.
 */
public final class WynnMaterialIconRenderer {
    private static final long MISSING_RETRY_MS = 3000L;
    private static final Identifier SUMMARY_GRAIN_TEXTURE =
            Identifier.withDefaultNamespace("textures/wynn/economy/farming/grain_wheat.png");

    private record CachedTexture(boolean present, int texW, int texH, long checkedAtMs) {
    }

    private static final Map<Identifier, CachedTexture> CACHE = new ConcurrentHashMap<>();

    private WynnMaterialIconRenderer() {
    }

    public static void invalidateCache() {
        CACHE.clear();
    }

    public static void drawMaterialIcon(GuiGraphicsExtractor g, FeedingMaterial material, int x, int y, int size) {
        if (material != null && material.serverTexturePath() != null) {
            Identifier id = Identifier.withDefaultNamespace(material.serverTexturePath());
            if (drawServerTextureIfPresent(g, id, x, y, size)) {
                return;
            }
        }

        // Graceful fallback when Wynncraft server resource pack is not loaded (e.g., singleplayer testing)
        ItemStack fallback = StatIconRenderer.iconForMaterial(material);
        drawScaledFallbackItem(g, fallback, x, y, size);
    }

    public static void drawSummaryFeedIcon(GuiGraphicsExtractor g, int x, int y, int size) {
        if (drawServerTextureIfPresent(g, SUMMARY_GRAIN_TEXTURE, x, y, size)) {
            return;
        }
        drawScaledFallbackItem(g, StatIconRenderer.iconForMaterial(null), x, y, size);
    }

    public static boolean drawServerTextureIfPresent(GuiGraphicsExtractor g, Identifier id, int x, int y, int size) {
        CachedTexture meta = resolveTexture(id);
        if (!meta.present() || meta.texW() <= 0 || meta.texH() <= 0) {
            return false;
        }

        int frameH = Math.min(meta.texW(), meta.texH());
        g.blit(
                GuiPipeline.TEXTURED,
                id,
                x,
                y,
                0.0f,
                0.0f,
                size,
                size,
                meta.texW(),
                frameH,
                meta.texW(),
                meta.texH());
        return true;
    }

    private static CachedTexture resolveTexture(Identifier id) {
        long now = System.currentTimeMillis();
        CachedTexture existing = CACHE.get(id);
        if (existing != null) {
            if (existing.present() || (now - existing.checkedAtMs()) < MISSING_RETRY_MS) {
                return existing;
            }
        }

        Minecraft client = Minecraft.getInstance();
        ResourceManager rm = client != null ? client.getResourceManager() : null;
        if (rm == null) {
            CachedTexture miss = new CachedTexture(false, 0, 0, now);
            CACHE.put(id, miss);
            return miss;
        }

        Optional<Resource> resOpt = rm.getResource(id);
        if (resOpt.isEmpty()) {
            CachedTexture miss = new CachedTexture(false, 0, 0, now);
            CACHE.put(id, miss);
            return miss;
        }

        int w = 16;
        int h = 16;
        try (InputStream is = resOpt.get().open()) {
            byte[] header = is.readNBytes(24);
            if (header.length >= 24 && isPngSignature(header)) {
                ByteBuffer bb = ByteBuffer.wrap(header, 16, 8);
                int parsedW = bb.getInt();
                int parsedH = bb.getInt();
                if (parsedW > 0 && parsedH > 0 && parsedW <= 4096 && parsedH <= 4096) {
                    w = parsedW;
                    h = parsedH;
                }
            }
        } catch (Exception ignored) {
            // Default to 16x16 if header unreadable
        }

        CachedTexture hit = new CachedTexture(true, w, h, now);
        CACHE.put(id, hit);
        return hit;
    }

    private static boolean isPngSignature(byte[] b) {
        return (b[0] & 0xFF) == 0x89
                && b[1] == 'P'
                && b[2] == 'N'
                && b[3] == 'G';
    }

    private static void drawScaledFallbackItem(GuiGraphicsExtractor g, ItemStack stack, int x, int y, int size) {
        if (size == 16) {
            g.fakeItem(stack, x, y);
            return;
        }
        float scale = size / 16.0f;
        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale);
        g.fakeItem(stack, 0, 0);
        pose.popMatrix();
    }
}
