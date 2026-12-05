package me.alpha432.oyvey.mixin.input;

import me.alpha432.oyvey.features.modules.combat.SpearAuraModule;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MixinMinecraftAttack {
    @Inject(method = "startAttack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;"),
            cancellable = true)
    private void oyvey$spearAttack(CallbackInfoReturnable<Boolean> cir) {
        SpearAuraModule module = SpearAuraModule.active();
        if (module != null && !module.beforeAttack()) cir.setReturnValue(false);
    }
}
