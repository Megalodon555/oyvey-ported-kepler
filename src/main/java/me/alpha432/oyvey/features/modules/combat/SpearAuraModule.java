// SPDX-License-Identifier: GPL-3.0-only
// Ported from Spear Tech (babou.speartech).
package me.alpha432.oyvey.features.modules.combat;

import me.alpha432.oyvey.OyVey;
import me.alpha432.oyvey.event.impl.render.Render3DEvent;
import me.alpha432.oyvey.features.modules.Module;
import me.alpha432.oyvey.features.settings.Setting;
import me.alpha432.oyvey.util.inventory.InventoryUtil;
import me.alpha432.oyvey.util.render.RenderUtil;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.awt.Color;

public final class SpearAuraModule extends Module {
    private final Setting<Boolean> swap = bool("Swap", false);
    private final Setting<Boolean> lungeOnMiss = bool("LungeOnMiss", true);
    private final Setting<Boolean> reachSpear = bool("ReachSwap", true);
    private final Setting<Boolean> excludeLunge = bool("NoLungeSwap", true);
    private final Setting<Integer> scanRange = num("ScanRange", 8, 3, 20);
    private final Setting<Boolean> swapBack = bool("SwapBack", true);
    private final Setting<Integer> swapBackDelay = num("BackDelay", 2, 0, 20);

    private final Setting<Boolean> lungeBoost = bool("LungeBoost", false);
    private final Setting<Double> horizontalBoost = num("ForwardBoost", 0.75, 0.0, 8.0);
    private final Setting<Double> verticalBoost = num("YBoost", 0.0, -2.0, 4.0);
    private final Setting<Boolean> requireLunge = bool("RequireLunge", true);
    private final Setting<Boolean> scaleByLevel = bool("ScaleByLevel", true);

    private final Setting<Boolean> reach = bool("Reach", false);
    private final Setting<Double> extraReach = num("ExtraReach", 3.0, 0.0, 20.0);
    private final Setting<Boolean> reachSpearOnly = bool("ReachOnlySpear", true);

    private final Setting<Boolean> oneShot = bool("OneShot", false);
    private final Setting<DamageMode> damageMode = mode("Mode", DamageMode.Minimum);
    private final Setting<Double> multiplier = num("DamageMult", 10.0, 1.0, 100.0);
    private final Setting<Double> minimumDamage = num("MinDamage", 100.0, 1.0, 2048.0);
    private final Setting<Boolean> damageSpearOnly = bool("DamageOnlySpear", true);

    private final Setting<Boolean> cooldown = bool("Cooldown", false);
    private final Setting<Double> minimumCharge = num("MinCharge", 0.92, 0.0, 1.0);
    private final Setting<Boolean> cooldownSpearOnly = bool("ChargeOnlySpear", true);

    private final Setting<Boolean> velocity = bool("Velocity", false);
    private final Setting<Double> velocityMultiplier = num("SpeedMult", 1.08, 1.0, 3.0);
    private final Setting<Double> maxSpeed = num("MaxSpeed", 0.55, 0.05, 4.0);
    private final Setting<Boolean> onlyOnGround = bool("OnlyOnGround", true);
    private final Setting<Boolean> velocitySpearOnly = bool("SpeedOnlySpear", true);

    private final Setting<Boolean> rangePreview = bool("RangePreview", false);
    private final Setting<Boolean> previewSpearOnly = bool("LineOnlySpear", true);
    private final Setting<Color> lineColor = color("LineColor", 145, 61, 226, 220);

    private LocalPlayer swappedPlayer;
    private int originalSlot;
    private int swappedSlot;
    private int swapBackTimer;

    public SpearAuraModule() {
        super("SpearAura", "Spear Tech tools for spear attacks, movement and range.", Category.COMBAT);
        lungeOnMiss.setVisibility(value -> swap.getValue());
        reachSpear.setVisibility(value -> swap.getValue());
        excludeLunge.setVisibility(value -> swap.getValue() && reachSpear.getValue());
        scanRange.setVisibility(value -> swap.getValue() && reachSpear.getValue());
        swapBack.setVisibility(value -> swap.getValue());
        swapBackDelay.setVisibility(value -> swap.getValue() && swapBack.getValue());

        horizontalBoost.setVisibility(value -> lungeBoost.getValue());
        verticalBoost.setVisibility(value -> lungeBoost.getValue());
        requireLunge.setVisibility(value -> lungeBoost.getValue());
        scaleByLevel.setVisibility(value -> lungeBoost.getValue() && requireLunge.getValue());

        extraReach.setVisibility(value -> reach.getValue());
        reachSpearOnly.setVisibility(value -> reach.getValue());

        damageMode.setVisibility(value -> oneShot.getValue());
        multiplier.setVisibility(value -> oneShot.getValue() && damageMode.getValue() == DamageMode.Multiplier);
        minimumDamage.setVisibility(value -> oneShot.getValue() && damageMode.getValue() == DamageMode.Minimum);
        damageSpearOnly.setVisibility(value -> oneShot.getValue());

        minimumCharge.setVisibility(value -> cooldown.getValue());
        cooldownSpearOnly.setVisibility(value -> cooldown.getValue());

        velocityMultiplier.setVisibility(value -> velocity.getValue());
        maxSpeed.setVisibility(value -> velocity.getValue());
        onlyOnGround.setVisibility(value -> velocity.getValue());
        velocitySpearOnly.setVisibility(value -> velocity.getValue());

        previewSpearOnly.setVisibility(value -> rangePreview.getValue());
        lineColor.setVisibility(value -> rangePreview.getValue());
    }

    public static SpearAuraModule active() {
        if (OyVey.moduleManager == null) return null;
        SpearAuraModule module = OyVey.moduleManager.getModuleByClass(SpearAuraModule.class);
        return module != null && module.isEnabled() ? module : null;
    }

    private static boolean isLocalPlayer(Player player) {
        return player == mc.player || isWorldOwner(player);
    }

    private static boolean isWorldOwner(Player player) {
        return player instanceof ServerPlayer serverPlayer
                && serverPlayer.level().getServer().isSingleplayerOwner(new NameAndId(player.getGameProfile()));
    }

    public static int lungeLevel(ItemStack stack) {
        var enchantments = stack.getEnchantments();
        for (var enchantment : enchantments.keySet()) {
            if (enchantment.is(Enchantments.LUNGE)) return enchantments.getLevel(enchantment);
        }
        return 0;
    }

    public static double currentRange(Player player) {
        return player.getActiveItem().has(DataComponents.ATTACK_RANGE)
                ? player.entityAttackRange().effectiveMaxRange(player)
                : player.entityInteractionRange();
    }

    public boolean beforeAttack() {
        if (nullCheck() || mc.gameMode == null || mc.hitResult == null || mc.player.isSpectator()) return true;

        int slot = findSwapSlot();
        ItemStack weapon = slot < 0 ? mc.player.getMainHandItem() : mc.player.getInventory().getItem(slot);
        if (cooldown.getValue() && matchesWeapon(weapon, cooldownSpearOnly)
                && mc.player.getAttackStrengthScale(0.0f) < minimumCharge.getValue()) {
            return false;
        }

        if (slot >= 0 && slot != InventoryUtil.selected()) {
            if (swapBack.getValue()) {
                swappedPlayer = mc.player;
                originalSlot = InventoryUtil.selected();
                swappedSlot = slot;
                swapBackTimer = swapBackDelay.getValue();
            }
            InventoryUtil.swap(slot);
        }
        return true;
    }

    private int findSwapSlot() {
        if (!swap.getValue() || swappedPlayer != null || mc.hitResult.getType() == HitResult.Type.BLOCK) return -1;

        double normalRange = mc.player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE);
        double distance = reachSpear.getValue() ? Math.max(scanRange.getValue(), normalRange) : normalRange;
        Vec3 start = mc.player.getEyePosition();
        Vec3 ray = mc.player.getLookAngle().scale(distance);
        EntityHitResult target = ProjectileUtil.getEntityHitResult(mc.player, start, start.add(ray),
                mc.player.getBoundingBox().expandTowards(ray).inflate(1.0),
                entity -> !entity.isSpectator() && entity.isPickable() && mc.player.hasLineOfSight(entity),
                distance * distance);

        if (target != null) {
            if (start.distanceToSqr(target.getLocation()) <= normalRange * normalRange) return -1;
            if (reachSpear.getValue()) {
                int slot = findSpear(false);
                if (slot >= 0) return slot;
            }
        }
        return lungeOnMiss.getValue() ? findSpear(true) : -1;
    }

    private int findSpear(boolean forLunge) {
        int bestSlot = -1;
        int bestLevel = -1;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getItem(slot);
            if (!stack.is(ItemTags.SPEARS)) continue;
            int level = lungeLevel(stack);
            if (forLunge ? level == 0 : excludeLunge.getValue() && level > 0) continue;

            if (level > bestLevel || (level == bestLevel && slot == InventoryUtil.selected())) {
                bestSlot = slot;
                bestLevel = level;
            }
        }
        return bestSlot;
    }

    private void restoreSlot() {
        if (swappedPlayer != null && swappedPlayer == mc.player && mc.gameMode != null
                && InventoryUtil.selected() == swappedSlot) {
            InventoryUtil.swap(originalSlot);
        }
        swappedPlayer = null;
    }

    @Override
    public void onDisable() {
        restoreSlot();
    }

    @Override
    public void onUnload() {
        restoreSlot();
    }

    @Override
    public void onTick() {
        if (swappedPlayer != null && (swappedPlayer != mc.player || !swap.getValue()
                || !swapBack.getValue() || --swapBackTimer <= 0)) {
            restoreSlot();
        }

        if (nullCheck() || !velocity.getValue() || mc.player.isSpectator()
                || !matchesWeapon(mc.player.getMainHandItem(), velocitySpearOnly)
                || (onlyOnGround.getValue() && !mc.player.onGround())
                || mc.player.input.getMoveVector().lengthSquared() <= 1.0E-6f) return;

        Vec3 movement = mc.player.getDeltaMovement();
        double speed = movement.horizontalDistance();
        double boostedSpeed = Math.min(maxSpeed.getValue(), speed * velocityMultiplier.getValue());
        if (speed > 1.0E-7 && boostedSpeed > speed) {
            double scale = boostedSpeed / speed;
            mc.player.setDeltaMovement(movement.x * scale, movement.y, movement.z * scale);
        }
    }

    public double modifyInteractionRange(Player player, double range) {
        return range + reachBonus(player, player.getMainHandItem());
    }

    public AttackRange modifyAttackRange(Player player, AttackRange range) {
        float bonus = (float) reachBonus(player, player.getActiveItem());
        if (bonus == 0.0f) return range;
        return new AttackRange(range.minRange(), range.maxRange() + bonus,
                range.minCreativeRange(), range.maxCreativeRange() + bonus, range.hitboxMargin(), range.mobFactor());
    }

    private double reachBonus(Player player, ItemStack stack) {
        return reach.getValue() && isLocalPlayer(player) && matchesWeapon(stack, reachSpearOnly)
                ? extraReach.getValue() : 0.0;
    }

    public double modifyDamage(Player player, double damage) {
        if (!oneShot.getValue() || !isLocalPlayer(player)
                || !matchesWeapon(player.getMainHandItem(), damageSpearOnly)) return damage;
        return switch (damageMode.getValue()) {
            case Minimum -> Math.max(damage, minimumDamage.getValue());
            case Multiplier -> damage * multiplier.getValue();
        };
    }

    public void boostLunge(Player player, ItemStack weapon) {
        if (!lungeBoost.getValue() || !weapon.is(ItemTags.SPEARS)) return;
        // The integrated server runs the piercing attack itself. For a remote world use local movement.
        if (player instanceof LocalPlayer ? player != mc.player || mc.isLocalServer() : !isWorldOwner(player)) return;

        int level = lungeLevel(weapon);
        if (requireLunge.getValue() && level == 0) return;

        double scale = scaleByLevel.getValue() && level > 0 ? level : 1.0;
        Vec3 look = player.getLookAngle();
        Vec3 impulse = new Vec3(look.x, 0.0, look.z).normalize()
                .scale(horizontalBoost.getValue() * scale).add(0.0, verticalBoost.getValue() * scale, 0.0);
        if (impulse.lengthSqr() == 0.0) return;
        player.push(impulse.x, impulse.y, impulse.z);
        if (player instanceof ServerPlayer) player.hurtMarked = true;
    }

    @Override
    public void onRender3D(Render3DEvent event) {
        if (!rangePreview.getValue() || nullCheck()
                || !matchesWeapon(mc.player.getMainHandItem(), previewSpearOnly)) return;
        Vec3 eye = mc.player.getEyePosition(event.getDelta());
        Vec3 end = eye.add(mc.player.getViewVector(event.getDelta()).scale(currentRange(mc.player)));
        // Offset the near end so the line is also visible in first person.
        RenderUtil.drawLine(event.getMatrix(), eye.add(0.0, -0.25, 0.0), end, lineColor.getValue(), 1.0f);
    }

    private static boolean matchesWeapon(ItemStack weapon, Setting<Boolean> spearOnly) {
        return !spearOnly.getValue() || weapon.is(ItemTags.SPEARS);
    }

    public enum DamageMode {
        Minimum,
        Multiplier
    }
}
