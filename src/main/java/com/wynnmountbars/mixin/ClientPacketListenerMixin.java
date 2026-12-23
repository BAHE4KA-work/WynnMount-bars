package com.wynnmountbars.mixin;

import com.wynnmountbars.WynnMountBarsClient;
import com.wynnmountbars.state.MountTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundMountScreenOpenPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    private static final String ENSURE_SAME_THREAD =
            "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V";

    @Inject(
            method = "handleOpenScreen",
            at = @At(value = "INVOKE", target = ENSURE_SAME_THREAD, shift = At.Shift.AFTER),
            cancellable = true)
    private void wynnmountbars$onHandleOpenScreen(ClientboundOpenScreenPacket packet, CallbackInfo ci) {
        MountTracker tracker = WynnMountBarsClient.tracker();
        if (tracker != null && tracker.silentSync().shouldSuppressScreenOpen(Minecraft.getInstance(), packet.getContainerId())) {
            ci.cancel();
        }
    }

    @Inject(
            method = "handleMountScreenOpen",
            at = @At(value = "INVOKE", target = ENSURE_SAME_THREAD, shift = At.Shift.AFTER),
            cancellable = true)
    private void wynnmountbars$onHandleMountScreenOpen(ClientboundMountScreenOpenPacket packet, CallbackInfo ci) {
        MountTracker tracker = WynnMountBarsClient.tracker();
        if (tracker != null && tracker.silentSync().shouldSuppressScreenOpen(Minecraft.getInstance(), packet.getContainerId())) {
            ci.cancel();
        }
    }

    @Inject(
            method = "handleContainerContent",
            at = @At(value = "INVOKE", target = ENSURE_SAME_THREAD, shift = At.Shift.AFTER),
            cancellable = true)
    private void wynnmountbars$onHandleContainerContent(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        MountTracker tracker = WynnMountBarsClient.tracker();
        if (tracker != null && tracker.silentSync().onContainerContent(Minecraft.getInstance(), packet.containerId(), packet.items())) {
            ci.cancel();
        }
    }

    @Inject(
            method = "handleContainerSetSlot",
            at = @At(value = "INVOKE", target = ENSURE_SAME_THREAD, shift = At.Shift.AFTER),
            cancellable = true)
    private void wynnmountbars$onHandleContainerSetSlot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        MountTracker tracker = WynnMountBarsClient.tracker();
        if (tracker != null && tracker.silentSync().onContainerSetSlot(Minecraft.getInstance(), packet.getContainerId(), packet.getItem())) {
            ci.cancel();
        }
    }

    @Inject(
            method = "handleContainerClose",
            at = @At(value = "INVOKE", target = ENSURE_SAME_THREAD, shift = At.Shift.AFTER),
            cancellable = true)
    private void wynnmountbars$onHandleContainerClose(ClientboundContainerClosePacket packet, CallbackInfo ci) {
        MountTracker tracker = WynnMountBarsClient.tracker();
        if (tracker != null && tracker.silentSync().onServerContainerClose(Minecraft.getInstance(), packet.getContainerId())) {
            ci.cancel();
        }
    }
}
