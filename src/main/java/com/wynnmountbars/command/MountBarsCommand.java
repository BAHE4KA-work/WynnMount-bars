package com.wynnmountbars.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.wynnmountbars.WynnMountBarsClient;
import com.wynnmountbars.config.ModConfig;
import com.wynnmountbars.feeding.MountFeederDetector;
import com.wynnmountbars.hud.FeedingCalculatorScreen;
import com.wynnmountbars.hud.FeedingTodoHud;
import com.wynnmountbars.hud.HudPositionScreen;
import com.wynnmountbars.hud.MountBarsHud;
import com.wynnmountbars.model.MountData;
import com.wynnmountbars.model.StatProgress;
import com.wynnmountbars.state.MountTracker;
import com.wynnmountbars.util.Loc;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class MountBarsCommand {
    private MountBarsCommand() {
    }

    public static void register(MountTracker tracker, MountBarsHud hud, FeedingTodoHud todoHud) {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
            registerRoot(dispatcher, "mountbars", tracker, hud, todoHud);
            registerRoot(dispatcher, "mounttrain", tracker, hud, todoHud);
        });
    }

    private static void registerRoot(
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            String name,
            MountTracker tracker,
            MountBarsHud hud,
            FeedingTodoHud todoHud) {
        LiteralArgumentBuilder<FabricClientCommandSource> root = ClientCommands.literal(name)
                .executes(ctx -> {
                    sendHelp(ctx.getSource(), name);
                    return 1;
                })
                .then(ClientCommands.literal("status").executes(ctx -> {
                    sendStatus(ctx.getSource(), tracker);
                    return 1;
                }))
                .then(ClientCommands.literal("toggle").executes(ctx -> {
                    ModConfig cfg = tracker.config();
                    cfg.modEnabled = !cfg.modEnabled;
                    cfg.save();
                    ctx.getSource().sendFeedback(prefix().append(Loc.comp(
                            cfg.modEnabled ? "wynnmountbars.cmd.mod_on" : "wynnmountbars.cmd.mod_off")
                            .withStyle(cfg.modEnabled ? ChatFormatting.GREEN : ChatFormatting.RED)));
                    return 1;
                }))
                .then(ClientCommands.literal("preview").executes(ctx -> {
                    boolean active = tracker.togglePreviewMode();
                    ctx.getSource().sendFeedback(prefix().append(Loc.comp(
                            active ? "wynnmountbars.cmd.preview_on" : "wynnmountbars.cmd.preview_off")
                            .withStyle(active ? ChatFormatting.YELLOW : ChatFormatting.GRAY)));
                    return 1;
                }))
                .then(ClientCommands.literal("pos").executes(ctx -> {
                    WynnMountBarsClient.scheduleScreen(new HudPositionScreen(tracker, hud, todoHud));
                    return 1;
                }))
                .then(ClientCommands.literal("calc").executes(ctx -> {
                    var entries = MountFeederDetector.captureForCommand(ctx.getSource().getPlayer());
                    WynnMountBarsClient.scheduleScreen(new FeedingCalculatorScreen(entries, FeedingCalculatorScreen.Tab.FEEDING));
                    return 1;
                }))
                .then(ClientCommands.literal("breed").executes(ctx -> {
                    var entries = MountFeederDetector.captureForCommand(ctx.getSource().getPlayer());
                    WynnMountBarsClient.scheduleScreen(new FeedingCalculatorScreen(entries, FeedingCalculatorScreen.Tab.BREEDING));
                    return 1;
                }))
                .then(ClientCommands.literal("todo")
                        .executes(ctx -> {
                            ModConfig cfg = tracker.config();
                            if (cfg.todoItems == null || cfg.todoItems.isEmpty()) {
                                ctx.getSource().sendFeedback(prefix().append(Loc.comp("wynnmountbars.cmd.todo_empty")
                                        .withStyle(ChatFormatting.YELLOW)));
                                return 1;
                            }
                            cfg.todoVisible = !cfg.todoVisible;
                            cfg.save();
                            ctx.getSource().sendFeedback(prefix().append(Loc.comp(
                                    cfg.todoVisible ? "wynnmountbars.cmd.todo_shown" : "wynnmountbars.cmd.todo_hidden")
                                    .withStyle(cfg.todoVisible ? ChatFormatting.GREEN : ChatFormatting.GRAY)));
                            return 1;
                        })
                        .then(ClientCommands.literal("hide").executes(ctx -> {
                            ModConfig cfg = tracker.config();
                            cfg.todoVisible = false;
                            cfg.save();
                            ctx.getSource().sendFeedback(prefix().append(Loc.comp("wynnmountbars.cmd.todo_hidden")
                                    .withStyle(ChatFormatting.GRAY)));
                            return 1;
                        }))
                        .then(ClientCommands.literal("show").executes(ctx -> {
                            ModConfig cfg = tracker.config();
                            if (cfg.todoItems == null || cfg.todoItems.isEmpty()) {
                                ctx.getSource().sendFeedback(prefix().append(Loc.comp("wynnmountbars.cmd.todo_empty")
                                        .withStyle(ChatFormatting.YELLOW)));
                                return 1;
                            }
                            cfg.todoVisible = true;
                            cfg.save();
                            ctx.getSource().sendFeedback(prefix().append(Loc.comp("wynnmountbars.cmd.todo_shown")
                                    .withStyle(ChatFormatting.GREEN)));
                            return 1;
                        }))
                        .then(ClientCommands.literal("clear").executes(ctx -> {
                            ModConfig cfg = tracker.config();
                            cfg.todoItems.clear();
                            cfg.todoTitle = "";
                            cfg.todoVisible = false;
                            cfg.save();
                            ctx.getSource().sendFeedback(prefix().append(Loc.comp("wynnmountbars.cmd.todo_cleared")
                                    .withStyle(ChatFormatting.YELLOW)));
                            return 1;
                        }))
                        .then(ClientCommands.literal("scale")
                                .then(ClientCommands.argument("value", FloatArgumentType.floatArg(0.5f, 2.0f))
                                        .executes(ctx -> {
                                            float value = FloatArgumentType.getFloat(ctx, "value");
                                            ModConfig cfg = tracker.config();
                                            cfg.todoScale = Math.round(value * 100.0f) / 100.0f;
                                            cfg.save();
                                            ctx.getSource().sendFeedback(prefix().append(
                                                    Loc.comp("wynnmountbars.cmd.todo_scale", cfg.todoScale)
                                                            .withStyle(ChatFormatting.AQUA)));
                                            return 1;
                                        }))))
                .then(ClientCommands.literal("debug").executes(ctx -> {
                    boolean active = tracker.toggleDebugMode();
                    ctx.getSource().sendFeedback(prefix().append(Loc.comp(
                            active ? "wynnmountbars.cmd.debug_on" : "wynnmountbars.cmd.debug_off")
                            .withStyle(active ? ChatFormatting.DARK_AQUA : ChatFormatting.GRAY)));
                    return 1;
                }))
                .then(ClientCommands.literal("sound").executes(ctx -> {
                    ModConfig cfg = tracker.config();
                    cfg.playCompletionSound = !cfg.playCompletionSound;
                    cfg.save();
                    ctx.getSource().sendFeedback(prefix().append(Loc.comp(
                            cfg.playCompletionSound ? "wynnmountbars.cmd.sound_on" : "wynnmountbars.cmd.sound_off")
                            .withStyle(cfg.playCompletionSound ? ChatFormatting.GREEN : ChatFormatting.GRAY)));
                    return 1;
                }))
                .then(ClientCommands.literal("autosync")
                        .executes(ctx -> {
                            ModConfig cfg = tracker.config();
                            cfg.autoInventorySync = !cfg.autoInventorySync;
                            cfg.save();
                            ctx.getSource().sendFeedback(prefix().append(
                                    cfg.autoInventorySync
                                            ? Loc.comp("wynnmountbars.cmd.autosync_on", cfg.autoSyncIntervalTicks / 20.0f)
                                                    .withStyle(ChatFormatting.GREEN)
                                            : Loc.comp("wynnmountbars.cmd.autosync_off")
                                                    .withStyle(ChatFormatting.RED)));
                            return 1;
                        })
                        .then(ClientCommands.argument("seconds", FloatArgumentType.floatArg(0.5f, 10.0f))
                                .executes(ctx -> {
                                    float sec = FloatArgumentType.getFloat(ctx, "seconds");
                                    ModConfig cfg = tracker.config();
                                    cfg.autoInventorySync = true;
                                    cfg.autoSyncIntervalTicks = Math.clamp(Math.round(sec * 20.0f), 10, 200);
                                    cfg.save();
                                    ctx.getSource().sendFeedback(prefix().append(
                                            Loc.comp("wynnmountbars.cmd.autosync_interval", cfg.autoSyncIntervalTicks / 20.0f)
                                                    .withStyle(ChatFormatting.AQUA)));
                                    return 1;
                                })))
                .then(ClientCommands.literal("percent").executes(ctx -> {
                    ModConfig cfg = tracker.config();
                    cfg.showPercentage = !cfg.showPercentage;
                    cfg.save();
                    ctx.getSource().sendFeedback(prefix().append(Loc.comp(
                            cfg.showPercentage ? "wynnmountbars.cmd.percent_on" : "wynnmountbars.cmd.percent_off")
                            .withStyle(ChatFormatting.AQUA)));
                    return 1;
                }))
                .then(ClientCommands.literal("header").executes(ctx -> {
                    ModConfig cfg = tracker.config();
                    cfg.showHeader = !cfg.showHeader;
                    cfg.save();
                    ctx.getSource().sendFeedback(prefix().append(Loc.comp(
                            cfg.showHeader ? "wynnmountbars.cmd.header_on" : "wynnmountbars.cmd.header_off")
                            .withStyle(ChatFormatting.AQUA)));
                    return 1;
                }))
                .then(ClientCommands.literal("scale")
                        .then(ClientCommands.argument("value", FloatArgumentType.floatArg(0.5f, 2.0f))
                                .executes(ctx -> {
                                    float value = FloatArgumentType.getFloat(ctx, "value");
                                    ModConfig cfg = tracker.config();
                                    cfg.scale = Math.round(value * 100.0f) / 100.0f;
                                    cfg.save();
                                    ctx.getSource().sendFeedback(prefix().append(
                                            Loc.comp("wynnmountbars.cmd.scale_set", cfg.scale)
                                                    .withStyle(ChatFormatting.AQUA)));
                                    return 1;
                                })))
                .then(ClientCommands.literal("training")
                        .then(ClientCommands.literal("on").executes(ctx -> {
                            ModConfig cfg = tracker.config();
                            cfg.mountTrainingEnabled = true;
                            cfg.mountTrainingSynced = true;
                            cfg.save();
                            ctx.getSource().sendFeedback(prefix().append(
                                    Loc.comp("wynnmountbars.cmd.training_on").withStyle(ChatFormatting.GREEN)));
                            return 1;
                        }))
                        .then(ClientCommands.literal("off").executes(ctx -> {
                            ModConfig cfg = tracker.config();
                            cfg.mountTrainingEnabled = false;
                            cfg.mountTrainingSynced = true;
                            cfg.save();
                            ctx.getSource().sendFeedback(prefix().append(
                                    Loc.comp("wynnmountbars.cmd.training_off").withStyle(ChatFormatting.RED)));
                            return 1;
                        })))
                .then(ClientCommands.literal("reset").executes(ctx -> {
                    tracker.config().resetVisuals();
                    ctx.getSource().sendFeedback(prefix().append(
                            Loc.comp("wynnmountbars.cmd.reset").withStyle(ChatFormatting.YELLOW)));
                    return 1;
                }));

        dispatcher.register(root);
    }

    private static void sendHelp(FabricClientCommandSource source, String cmd) {
        source.sendFeedback(prefix().append(Loc.comp("wynnmountbars.cmd.help.header").withStyle(ChatFormatting.GOLD)));
        source.sendFeedback(Loc.comp("wynnmountbars.cmd.help.status", cmd).withStyle(ChatFormatting.GRAY));
        source.sendFeedback(Loc.comp("wynnmountbars.cmd.help.pos", cmd).withStyle(ChatFormatting.GRAY));
        source.sendFeedback(Loc.comp("wynnmountbars.cmd.help.calc", cmd).withStyle(ChatFormatting.GRAY));
        source.sendFeedback(Loc.comp("wynnmountbars.cmd.help.todo", cmd).withStyle(ChatFormatting.GRAY));
        source.sendFeedback(Loc.comp("wynnmountbars.cmd.help.preview", cmd).withStyle(ChatFormatting.GRAY));
        source.sendFeedback(Loc.comp("wynnmountbars.cmd.help.scale", cmd).withStyle(ChatFormatting.GRAY));
        source.sendFeedback(Loc.comp("wynnmountbars.cmd.help.percent", cmd).withStyle(ChatFormatting.GRAY));
        source.sendFeedback(Loc.comp("wynnmountbars.cmd.help.training", cmd).withStyle(ChatFormatting.GRAY));
        source.sendFeedback(Loc.comp("wynnmountbars.cmd.help.autosync", cmd).withStyle(ChatFormatting.GRAY));
        source.sendFeedback(Loc.comp("wynnmountbars.cmd.help.misc", cmd).withStyle(ChatFormatting.GRAY));
    }

    private static void sendStatus(FabricClientCommandSource source, MountTracker tracker) {
        ModConfig cfg = tracker.config();

        source.sendFeedback(prefix().append(Loc.comp("wynnmountbars.cmd.status.header").withStyle(ChatFormatting.GOLD)));
        source.sendFeedback(Loc.comp("wynnmountbars.cmd.status.mod")
                .withStyle(ChatFormatting.GRAY)
                .append(Loc.comp(cfg.modEnabled ? "wynnmountbars.cmd.status.on" : "wynnmountbars.cmd.status.off")
                        .withStyle(cfg.modEnabled ? ChatFormatting.GREEN : ChatFormatting.RED)));
        source.sendFeedback(Loc.comp("wynnmountbars.cmd.status.training")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal(cfg.mountTrainingEnabled ? "Enabled" : "Disabled")
                        .withStyle(cfg.mountTrainingEnabled ? ChatFormatting.GREEN : ChatFormatting.RED))
                .append(Loc.comp(cfg.mountTrainingSynced
                                ? "wynnmountbars.cmd.status.synced"
                                : "wynnmountbars.cmd.status.unsynced")
                        .withStyle(ChatFormatting.DARK_GRAY)));
        source.sendFeedback(Loc.comp("wynnmountbars.cmd.status.riding")
                .withStyle(ChatFormatting.GRAY)
                .append(Loc.comp(tracker.isRidingMount() ? "wynnmountbars.cmd.status.yes" : "wynnmountbars.cmd.status.no")
                        .withStyle(tracker.isRidingMount() ? ChatFormatting.GREEN : ChatFormatting.YELLOW)));
        source.sendFeedback(Loc.comp("wynnmountbars.cmd.status.autosync")
                .withStyle(ChatFormatting.GRAY)
                .append(cfg.autoInventorySync
                        ? Loc.comp("wynnmountbars.cmd.status.autosync_on", cfg.autoSyncIntervalTicks / 20.0f)
                                .withStyle(ChatFormatting.GREEN)
                        : Loc.comp("wynnmountbars.cmd.status.off").withStyle(ChatFormatting.RED)));
        source.sendFeedback(Loc.comp("wynnmountbars.cmd.status.sound")
                .withStyle(ChatFormatting.GRAY)
                .append(Loc.comp(cfg.playCompletionSound ? "wynnmountbars.cmd.status.on" : "wynnmountbars.cmd.status.off")
                        .withStyle(cfg.playCompletionSound ? ChatFormatting.GREEN : ChatFormatting.RED)));

        Optional<MountData> mountOpt = tracker.activeMountData()
                .or(() -> tracker.scanBestMountInInventory(source.getPlayer()));

        if (mountOpt.isEmpty()) {
            source.sendFeedback(Loc.comp("wynnmountbars.cmd.status.no_mount").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }

        MountData mount = mountOpt.get();
        List<StatProgress> unfilled = mount.unfilledStats();
        source.sendFeedback(Loc.comp("wynnmountbars.cmd.status.mount_summary",
                        mount.mountName(), mount.mountType().displayName(), unfilled.size(), mount.stats().size())
                .withStyle(ChatFormatting.AQUA));

        if (unfilled.isEmpty()) {
            source.sendFeedback(Loc.comp("wynnmountbars.cmd.status.all_filled").withStyle(ChatFormatting.GREEN));
        } else {
            for (StatProgress sp : unfilled) {
                source.sendFeedback(Component.literal("  • " + sp.stat().displayName() + ": " + sp.current() + "/" + sp.cap() + " (" + sp.percent() + "%)")
                        .withStyle(ChatFormatting.YELLOW));
            }
        }
    }

    private static MutableComponent prefix() {
        return Loc.comp("wynnmountbars.prefix").withStyle(ChatFormatting.GOLD);
    }
}
