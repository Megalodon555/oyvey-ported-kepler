package me.alpha432.oyvey.mixin.entity;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import me.alpha432.oyvey.features.modules.movement.ElytraFlyModule;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public class MixinLivingEntityElytraFly {
    @ModifyReturnValue(method = "isFallFlying", at = @At("RETURN"))
    private boolean oyvey$elytraFlyGliding(boolean gliding) {
        if (!((Object) this instanceof LocalPlayer player)) return gliding;
        ElytraFlyModule module = ElytraFlyModule.activeFor(player);
        return module == null ? gliding : module.adjustGliding(player, gliding);
    }
}
