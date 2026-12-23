package com.wynnmountbars.mixin;

import com.wynnmountbars.WynnMountBarsClient;
import com.wynnmountbars.state.MountTracker;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(method = "sendOpenInventory", at = @At("HEAD"))
    private void wynnmountbars$onSendOpenInventory(CallbackInfo ci) {
        MountTracker tracker = WynnMountBarsClient.tracker();
        if (tracker != null) {
            tracker.silentSync().onManualOpenInventory((LocalPlayer) (Object) this);
        }
    }
}
