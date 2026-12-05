package me.alpha432.oyvey.mixin.network;

import me.alpha432.oyvey.features.modules.combat.SpearAuraModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.component.PiercingWeapon;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
public abstract class MixinMultiPlayerGameModeSpear {
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "piercingAttack", at = @At("TAIL"))
    private void oyvey$spearClientLunge(PiercingWeapon weapon, CallbackInfo ci) {
        LocalPlayer player = minecraft.player;
        SpearAuraModule module = SpearAuraModule.active();
        if (module != null && player != null) module.boostLunge(player, player.getMainHandItem());
    }
}
