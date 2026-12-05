package me.alpha432.oyvey.mixin.entity;

import me.alpha432.oyvey.features.modules.combat.SpearAuraModule;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class MixinPlayerSpear {
    @Inject(method = "entityInteractionRange", at = @At("RETURN"), cancellable = true)
    private void oyvey$spearInteractionRange(CallbackInfoReturnable<Double> cir) {
        SpearAuraModule module = SpearAuraModule.active();
        if (module == null) return;
        double original = cir.getReturnValueD();
        double range = module.modifyInteractionRange((Player) (Object) this, original);
        if (range != original) cir.setReturnValue(range);
    }
}
