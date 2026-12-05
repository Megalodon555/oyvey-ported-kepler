package me.alpha432.oyvey.mixin.entity;

import me.alpha432.oyvey.features.modules.combat.SpearAuraModule;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.PiercingWeapon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PiercingWeapon.class)
public abstract class MixinPiercingWeapon {
    @Inject(method = "attack", at = @At("TAIL"))
    private void oyvey$spearLunge(LivingEntity attacker, EquipmentSlot slot, CallbackInfo ci) {
        SpearAuraModule module = SpearAuraModule.active();
        if (module != null && attacker instanceof Player player) {
            module.boostLunge(player, player.getItemBySlot(slot));
        }
    }
}
