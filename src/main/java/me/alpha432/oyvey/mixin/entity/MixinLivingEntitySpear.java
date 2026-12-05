package me.alpha432.oyvey.mixin.entity;

import me.alpha432.oyvey.features.modules.combat.SpearAuraModule;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.AttackRange;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class MixinLivingEntitySpear {
    @Inject(method = "getAttributeValue", at = @At("RETURN"), cancellable = true)
    private void oyvey$spearAttackDamage(Holder<Attribute> attribute, CallbackInfoReturnable<Double> cir) {
        if (!Attributes.ATTACK_DAMAGE.equals(attribute) || !((Object) this instanceof Player player)) return;
        SpearAuraModule module = SpearAuraModule.active();
        if (module == null) return;

        double original = cir.getReturnValueD();
        double damage = module.modifyDamage(player, original);
        if (damage != original) cir.setReturnValue(damage);
    }

    @Inject(method = "entityAttackRange", at = @At("RETURN"), cancellable = true)
    private void oyvey$spearAttackRange(CallbackInfoReturnable<AttackRange> cir) {
        if (!((Object) this instanceof Player player)) return;
        SpearAuraModule module = SpearAuraModule.active();
        if (module == null) return;
        AttackRange original = cir.getReturnValue();
        AttackRange range = module.modifyAttackRange(player, original);
        if (range != original) cir.setReturnValue(range);
    }
}
