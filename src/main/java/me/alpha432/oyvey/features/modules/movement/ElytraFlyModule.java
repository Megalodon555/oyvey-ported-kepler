/*
 * Adapted from Meteor Client's ElytraFly, Copyright (c) Meteor Development.
 * Bounce is based on Luna's Elytra Recast (https://github.com/InLieuOfLuna/elytra-recast).
 * Modified for OyVey and Minecraft 1.21.11, 2026. GPL-3.0-only.
 */
package me.alpha432.oyvey.features.modules.movement;

import com.mojang.blaze3d.platform.InputConstants;
import me.alpha432.oyvey.OyVey;
import me.alpha432.oyvey.event.impl.entity.player.MoveEvent;
import me.alpha432.oyvey.event.impl.entity.player.TickEvent;
import me.alpha432.oyvey.event.impl.network.PacketEvent;
import me.alpha432.oyvey.event.system.Subscribe;
import me.alpha432.oyvey.features.commands.Command;
import me.alpha432.oyvey.features.commands.MessageSignatures;
import me.alpha432.oyvey.features.modules.Module;
import me.alpha432.oyvey.features.settings.Setting;
import me.alpha432.oyvey.util.inventory.InventoryUtil;
import me.alpha432.oyvey.util.inventory.Result;
import me.alpha432.oyvey.util.inventory.ResultType;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.lwjgl.glfw.GLFW;

import java.util.function.BooleanSupplier;

public final class ElytraFlyModule extends Module {
    private static final int CHEST_SLOT = InventoryMenu.ARMOR_SLOT_START + 1;
    private static final int ELYTRA_MAX_DAMAGE = Items.ELYTRA.components().getOrDefault(DataComponents.MAX_DAMAGE, 432);
    private static final double UNBOUNDED = Double.MAX_VALUE;

    // General
    private final Setting<FlightMode> mode = option("mode", FlightMode.Vanilla, "The mode of flying.", () -> true);
    private final Setting<Boolean> autoTakeOff = option("auto-take-off", false,
            "Automatically takes off when you hold jump without needing to double jump.", this::usesSpeedControls);
    private final Setting<Double> fallMultiplier = number("fall-multiplier", 0.01, 0.0, UNBOUNDED, 0.0, 10.0,
            "Controls how fast will you go down naturally.", this::usesSpeedControls);
    private final Setting<Double> horizontalSpeed = number("horizontal-speed", 1.0, 0.0, UNBOUNDED, 0.0, 10.0,
            "How fast you go forward and backward.", this::usesSpeedControls);
    private final Setting<Double> verticalSpeed = number("vertical-speed", 1.0, 0.0, UNBOUNDED, 0.0, 10.0,
            "How fast you go up and down.", this::usesSpeedControls);
    private final Setting<Boolean> acceleration = option("acceleration", false, "", this::usesSpeedControls);
    private final Setting<Double> accelerationStep = number("acceleration-step", 1.0, 0.1, 5.0, 0.1, 5.0,
            "", () -> usesSpeedControls() && acceleration.getValue());
    private final Setting<Double> accelerationMin = number("acceleration-start", 0.0, 0.1, UNBOUNDED, 0.1, 10.0,
            "", () -> usesSpeedControls() && acceleration.getValue());
    private final Setting<Boolean> stopInWater = option("stop-in-water", true,
            "Stops flying in water.", () -> !isBounce());
    private final Setting<Boolean> noUnloadedChunks = option("no-unloaded-chunks", true,
            "Stops you from going into unloaded chunks.", () -> true);
    private final Setting<Boolean> autoHover = option("auto-hover", false,
            "Automatically hovers 0.3 blocks off the ground when holding sneak.", () -> !isBounce());
    private final Setting<Boolean> noCrash = option("no-crash", false,
            "Stops you from going into walls.", () -> !isBounce());
    private final Setting<Integer> crashLookAhead = number("crash-look-ahead", 5, 1, 15, 1, 10,
            "Distance to look ahead when flying.", () -> !isBounce() && noCrash.getValue());
    private final Setting<Boolean> instaDrop = option("insta-drop", false,
            "Makes you drop out of flight instantly.", () -> !isBounce());
    private final Setting<Double> pitch40LowerBounds = number("pitch40-lower-bounds", 80.0, -128.0, UNBOUNDED, 0.0, 360.0,
            "The bottom height boundary for Pitch40.", this::isPitch40);
    private final Setting<Double> pitch40UpperBounds = number("pitch40-upper-bounds", 120.0, -128.0, UNBOUNDED, 0.0, 360.0,
            "The upper height boundary for Pitch40.", this::isPitch40);
    private final Setting<Double> pitch40RotationSpeed = number("pitch40-rotate-speed", 15.0, 1.0, UNBOUNDED, 1.0, 20.0,
            "The speed for pitch rotation (degrees per tick).", this::isPitch40);
    private final Setting<Boolean> autoJump = option("auto-jump", true, "Automatically jumps for you.", this::isBounce);
    private final Setting<YawLock> yawLock = option("yaw-lock", YawLock.Smart, "Whether to enable yaw lock.", this::isBounce);
    private final Setting<Double> yaw = number("yaw", 0.0, 0.0, 360.0, 0.0, 360.0,
            "The yaw angle to use with Simple rotation lock.", () -> isBounce() && yawLock.getValue() == YawLock.Simple);
    private final Setting<Boolean> lockPitch = option("pitch-lock", true, "Whether to lock your pitch angle.", this::isBounce);
    private final Setting<Double> pitch = number("pitch", 85.0, 0.0, 90.0, 0.0, 90.0,
            "The pitch angle to use in Bounce mode.", () -> isBounce() && lockPitch.getValue());
    private final Setting<Boolean> restart = option("restart", true, "Restarts gliding after rubberbanding.", this::isBounce);
    private final Setting<Integer> restartDelay = number("restart-delay", 7, 0, Integer.MAX_VALUE, 0, 20,
            "Ticks to wait before restarting after rubberbanding.", () -> isBounce() && restart.getValue());
    private final Setting<Boolean> sprint = option("sprint-constantly", true,
            "Sprints constantly. When off, only sprints on the ground during Bounce.", this::isBounce);
    private final Setting<Boolean> manualTakeoff = option("manual-takeoff", false,
            "Does not automatically take off.", this::isBounce);

    // Inventory
    private final Setting<Boolean> replace = option("elytra-replace", false, "Replaces worn elytra with a spare.", () -> true);
    private final Setting<Integer> replaceDurability = number("replace-durability", 2, 1,
            ELYTRA_MAX_DAMAGE - 1, 1, ELYTRA_MAX_DAMAGE - 1,
            "The remaining durability at which to replace the elytra.", replace::getValue);
    private final Setting<ChestSwapMode> chestSwap = option("chest-swap", ChestSwapMode.Never,
            "Swaps between chest armor and elytra when toggling this module.", () -> true);
    private final Setting<Boolean> autoReplenish = option("replenish-fireworks", false,
            "Moves fireworks into a selected hotbar slot.", () -> true);
    private final Setting<Integer> replenishSlot = number("replenish-slot", 9, 1, 9, 1, 9,
            "The hotbar slot to replenish.", autoReplenish::getValue);

    // Autopilot
    private final Setting<Boolean> autoPilot = option("auto-pilot", false, "Moves forward while elytra flying.", this::usesSpeedControls);
    private final Setting<Boolean> useFireworks = option("use-fireworks", false, "Uses fireworks at the configured interval.",
            () -> usesSpeedControls() && autoPilot.getValue());
    private final Setting<Double> fireworkDelay = number("firework-delay", 8.0, 1.0, UNBOUNDED, 1.0, 20.0,
            "Seconds between firework uses.", () -> usesSpeedControls() && useFireworks.getValue());
    private final Setting<Double> minimumHeight = number("minimum-height", 120.0, -128.0, UNBOUNDED, 0.0, 260.0,
            "The minimum height for autopilot.", () -> usesSpeedControls() && useFireworks.getValue());

    private LocalPlayer sessionPlayer;
    private FlightMode activeMode;
    private boolean pendingEquip;
    private boolean forwardForced;
    private boolean jumpForced;
    private Boolean previousSprinting;
    private Double previousFov;
    private boolean packetFlying;
    private boolean previousFlying;
    private float previousFlyingSpeed;
    private boolean lastJumpDown;
    private int takeoffTicks;
    private double currentSpeed;
    private double fireworkTicks;
    private float currentPitch;
    private boolean pitchingDown;
    private boolean previousGliding;
    private boolean checkingBounceRecast;
    private boolean rubberbanded;
    private int restartTicks;
    private LocalPlayer pendingPlayer;
    private boolean pendingChestSwap;
    private boolean pendingDrop;

    public ElytraFlyModule() {
        super("ElytraFly", "Gives you more control over your elytra.", Category.MOVEMENT);
        group("Inventory", replace, replaceDurability, chestSwap, autoReplenish, replenishSlot);
        group("Autopilot", autoPilot, useFireworks, fireworkDelay, minimumHeight);
        ClientTickEvents.END_CLIENT_TICK.register(client -> finishDisable());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> onUnload());
    }

    public static ElytraFlyModule activeFor(LocalPlayer player) {
        if (player == null || player != mc.player || OyVey.moduleManager == null) return null;
        ElytraFlyModule module = OyVey.moduleManager.getModuleByClass(ElytraFlyModule.class);
        return module != null && module.isEnabled() && module.sessionPlayer == player ? module : null;
    }

    @Override
    public String getDisplayInfo() {
        return mode.getValue().name();
    }

    @Override
    public void onEnable() {
        clearPendingActions();
    }

    @Override
    public void onDisable() {
        LocalPlayer player = mc.player;
        boolean drop = player != null && instaDrop.getValue() && player.isFallFlying();
        endSession();
        if (player == null || !player.isAlive()) return;

        pendingPlayer = player;
        pendingDrop = drop;
        pendingChestSwap = chestSwap.getValue() != ChestSwapMode.Never && chestItem(player).is(Items.ELYTRA);
        finishDisable();
    }

    @Override
    public void onUnload() {
        endSession();
        clearPendingActions();
    }

    @Subscribe
    private void onPreTick(TickEvent.Pre event) {
        LocalPlayer player = mc.player;
        if (player == null || !player.isAlive()) {
            endSession();
            return;
        }
        boolean newPlayer = sessionPlayer != player;
        if (newPlayer || activeMode != mode.getValue()) {
            boolean equip = newPlayer || pendingEquip;
            endSession();
            sessionPlayer = player;
            activeMode = mode.getValue();
            pendingEquip = equip && chestSwap.getValue() != ChestSwapMode.Never;
            currentPitch = 32.0f;
            pitchingDown = true;
            if (activeMode == FlightMode.Pitch40 && !startPitch40(player)) return;
        }
        if (pendingEquip && canManageInventory(player)) {
            pendingEquip = false;
            if (chestSwap.getValue() != ChestSwapMode.Never && !chestItem(player).has(DataComponents.GLIDER)) {
                Result glider = InventoryUtil.find(stack -> stack.has(DataComponents.GLIDER), InventoryUtil.FULL_SCOPE);
                if (glider.found()) swapChestItem(player, glider);
            }
        }
        if (activeMode == FlightMode.Bounce && sprint.getValue() && canBounce(player)) {
            setBounceSprint(player, true);
        } else if (activeMode == FlightMode.Packet && !canPacketFly(player)) {
            restorePacketAbilities();
        }
        handleTakeoff(player);
    }

    @Override
    public void onTick() {
        LocalPlayer player = sessionPlayer;
        if (player == null || player != mc.player || !player.isAlive()) return;

        if (canManageInventory(player)) updateInventory(player);
        switch (activeMode) {
            case Vanilla -> tickAutopilot(player);
            case Packet -> {
                tickAutopilot(player);
                tickPacket(player);
            }
            case Pitch40 -> tickPitch40(player);
            case Bounce -> tickBounce(player);
        }
    }

    @Subscribe
    private void onMove(MoveEvent event) {
        LocalPlayer player = sessionPlayer;
        if (event.isCancelled() || event.getType() != MoverType.SELF || player == null
                || player != mc.player || !chestItem(player).has(DataComponents.GLIDER) || !player.isFallFlying()) return;

        if (activeMode != FlightMode.Bounce && stopInWater.getValue() && player.isInWater()) {
            requestGlide(player);
            return;
        }

        Vec3 movement = event.getMovement();
        if (activeMode == FlightMode.Vanilla || activeMode == FlightMode.Packet) {
            movement = controlledMovement(player, movement);
        }
        if (noUnloadedChunks.getValue() && !mc.level.hasChunk(
                SectionPos.blockToSectionCoord(player.getX() + movement.x),
                SectionPos.blockToSectionCoord(player.getZ() + movement.z))) {
            currentSpeed = 0;
            movement = new Vec3(0, movement.y, 0);
        }
        if (activeMode != FlightMode.Bounce) {
            if (noCrash.getValue() && approachingWall(player)) movement = new Vec3(0, movement.y, 0);
            if (autoHover.getValue() && player.input.keyPresses.shift()
                    && mc.getCameraEntity() == player) movement = hover(player, movement);
        }
        event.setMovement(movement);
        if (activeMode == FlightMode.Packet && canPacketFly(player)) enablePacketAbilities(player);
    }

    @Subscribe
    private void onPacketSend(PacketEvent.Send event) {
        LocalPlayer player = sessionPlayer;
        if (!mc.isSameThread() || event.isCancelled() || player == null || player != mc.player) return;
        if (activeMode == FlightMode.Packet && event.getPacket() instanceof ServerboundMovePlayerPacket
                && canPacketFly(player)) {
            requestGlide(player);
        } else if (activeMode == FlightMode.Bounce && !sprint.getValue() && canBounce(player)
                && event.getPacket() instanceof ServerboundPlayerCommandPacket command
                && command.getAction() == ServerboundPlayerCommandPacket.Action.START_FALL_FLYING) {
            setBounceSprint(player, true);
        }
    }

    public void onPositionCorrection(LocalPlayer player) {
        currentSpeed = 0;
        if (activeMode == FlightMode.Bounce && canBounce(player)) {
            rubberbanded = true;
            restartTicks = restartDelay.getValue();
            previousGliding = false;
            forceForward(false);
            forceJump(false);
            player.stopFallFlying();
        }
    }

    // Meteor uses this hook for both Packet's local glide state and Bounce's recast.
    public boolean adjustGliding(LocalPlayer player, boolean gliding) {
        if (activeMode == FlightMode.Packet) return gliding || canPacketFly(player);
        if (activeMode != FlightMode.Bounce || !mc.isSameThread() || checkingBounceRecast) return gliding;
        boolean stoppedGliding = previousGliding && !gliding;
        previousGliding = gliding;
        if (!stoppedGliding || rubberbanded) return gliding;

        // onClimbable() queries isFallFlying() itself. Nested calls must see the vanilla state.
        checkingBounceRecast = true;
        try {
            if (!canBounce(player) || player.isInWater() || player.hasEffect(MobEffects.LEVITATION)) return false;
            player.startFallFlying();
            previousGliding = true;
            requestGlide(player);
            return true;
        } finally {
            checkingBounceRecast = false;
        }
    }

    private Vec3 controlledMovement(LocalPlayer player, Vec3 movement) {
        int forward = axis(mc.options.keyUp, mc.options.keyDown);
        int sideways = axis(mc.options.keyRight, mc.options.keyLeft);
        double speed = horizontalSpeed.getValue();
        if (acceleration.getValue()) {
            if (forward == 0 && sideways == 0) currentSpeed = 0;
            else currentSpeed = Math.min(speed, currentSpeed + accelerationMin.getValue() + accelerationStep.getValue() * 0.1);
            speed = currentSpeed;
        }

        Vec3 direction = Vec3.directionFromRotation(0, player.getYRot()).scale(forward)
                .add(Vec3.directionFromRotation(0, player.getYRot() + 90).scale(sideways));
        double y = Math.min(0, movement.y) * fallMultiplier.getValue();
        y += axis(mc.options.keyJump, mc.options.keyShift) * verticalSpeed.getValue() * 0.5;
        Vec3 horizontal = direction.normalize().scale(speed);
        return new Vec3(horizontal.x, y, horizontal.z);
    }

    private static int axis(KeyMapping positive, KeyMapping negative) {
        if (positive.isDown()) return 1;
        return negative.isDown() ? -1 : 0;
    }

    private void handleTakeoff(LocalPlayer player) {
        boolean enabled = switch (activeMode) {
            case Vanilla, Packet -> autoTakeOff.getValue();
            case Bounce -> !manualTakeoff.getValue() && !rubberbanded;
            case Pitch40 -> false;
        };
        boolean held = mc.options.keyJump.isDown();
        if (!enabled || !held || !chestItem(player).has(DataComponents.GLIDER) || player.isFallFlying()) {
            takeoffTicks = 0;
        } else {
            if (!lastJumpDown) takeoffTicks = 8;
            if (takeoffTicks > 0 && --takeoffTicks == 0 && !player.isInWater() && !player.isPassenger()) {
                if (activeMode == FlightMode.Bounce) setBounceSprint(player, true);
                else player.setSprinting(true);
                player.jumpFromGround();
                requestGlide(player);
            }
        }
        lastJumpDown = held;
    }

    private boolean approachingWall(LocalPlayer player) {
        Vec3 start = player.position();
        Vec3 ahead = start.add(player.getDeltaMovement().normalize().scale(crashLookAhead.getValue()));
        Vec3 end = new Vec3(ahead.x, start.y, ahead.z);
        return mc.level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
                .getType() == HitResult.Type.BLOCK;
    }

    private Vec3 hover(LocalPlayer player, Vec3 movement) {
        BlockPos below = player.blockPosition().below();
        if (solidOrFluid(player, below)) {
            player.setXRot(Mth.clamp(player.getXRot(), -50.0f, 20.0f));
            if (player.getY() <= below.getY() + 1.34) {
                player.setShiftKeyDown(false);
                return new Vec3(movement.x, 0, movement.z);
            }
            return new Vec3(movement.x, -0.03, movement.z);
        }
        if (solidOrFluid(player, below.below())) {
            player.setXRot(Mth.clamp(player.getXRot(), -50.0f, 20.0f));
            return new Vec3(movement.x, -0.1, movement.z);
        }
        return movement;
    }

    private boolean solidOrFluid(LocalPlayer player, BlockPos pos) {
        var state = mc.level.getBlockState(pos);
        return !state.getFluidState().isEmpty() || !state.getCollisionShape(mc.level, pos, CollisionContext.of(player)).isEmpty();
    }

    private void tickAutopilot(LocalPlayer player) {
        if (!player.isFallFlying() || (stopInWater.getValue() && player.isInWater())) {
            forceForward(false);
            currentSpeed = 0;
            return;
        }
        forceForward(autoPilot.getValue() && player.getY() > minimumHeight.getValue());
        if (!useFireworks.getValue() || mc.gameMode == null) return;
        if (fireworkTicks > 0) {
            fireworkTicks--;
            return;
        }
        fireworkTicks = fireworkDelay.getValue() * 20 - 1;
        Result rocket = player.getMainHandItem().is(Items.FIREWORK_ROCKET) && !player.getOffhandItem().is(Items.FIREWORK_ROCKET)
                ? new Result(InventoryUtil.selected(), player.getMainHandItem(), ResultType.HOTBAR)
                : InventoryUtil.find(Items.FIREWORK_ROCKET, InventoryUtil.HOTBAR_SCOPE);
        if (!rocket.found()) return;
        int selected = InventoryUtil.selected();
        if (!InventoryUtil.swap(rocket)) return;
        try {
            mc.gameMode.useItem(player, rocket.hand());
            player.swing(rocket.hand());
        } finally {
            InventoryUtil.swapBack(rocket, selected);
        }
    }

    private boolean canPacketFly(LocalPlayer player) {
        return !player.onGround() && !player.isPassenger() && chestItem(player).has(DataComponents.GLIDER)
                && !(stopInWater.getValue() && player.isInWater());
    }

    private void tickPacket(LocalPlayer player) {
        if (!canPacketFly(player) || !chestItem(player).is(Items.ELYTRA)
                || player.fallDistance <= 0.2 || mc.options.keyShift.isDown()) return;
        int forward = axis(mc.options.keyUp, mc.options.keyDown);
        Vec3 horizontal = Vec3.directionFromRotation(0, player.getYRot()).scale(horizontalSpeed.getValue() * forward);
        double vertical = mc.options.keyJump.isDown() ? verticalSpeed.getValue() : -verticalSpeed.getValue();
        player.setDeltaMovement(horizontal.x, vertical, horizontal.z);
        requestGlide(player);
        sendGroundStatus(player);
    }

    private void enablePacketAbilities(LocalPlayer player) {
        Abilities abilities = player.getAbilities();
        if (!packetFlying) {
            previousFlying = abilities.flying;
            previousFlyingSpeed = abilities.getFlyingSpeed();
            packetFlying = true;
        }
        abilities.flying = true;
        abilities.setFlyingSpeed(horizontalSpeed.getValue().floatValue() / 20);
    }

    private void restorePacketAbilities() {
        if (!packetFlying) return;
        Abilities abilities = sessionPlayer.getAbilities();
        abilities.flying = previousFlying && abilities.mayfly;
        abilities.setFlyingSpeed(previousFlyingSpeed);
        packetFlying = false;
    }

    private boolean startPitch40(LocalPlayer player) {
        String error = null;
        if (player.getY() < pitch40UpperBounds.getValue()) error = "Player must be above upper bounds!";
        else if (player.getY() - 40 < pitch40LowerBounds.getValue()) error = "Player must be at least 40 blocks above the lower bounds!";
        if (error != null) {
            Command.sendMessage("{red} %s", MessageSignatures.GENERAL, error);
            disable();
            return false;
        }
        if (autoPilot.getValue()) autoPilot.setValue(false);
        return true;
    }

    private void tickPitch40(LocalPlayer player) {
        if (pitchingDown && player.getY() <= pitch40LowerBounds.getValue()) pitchingDown = false;
        else if (!pitchingDown && player.getY() >= pitch40UpperBounds.getValue()) pitchingDown = true;
        if (!pitchingDown) {
            currentPitch -= pitch40RotationSpeed.getValue().floatValue() + pitchVariation(3.0f);
            if (currentPitch < -49.0f) {
                currentPitch = -49.0f;
                pitchingDown = true;
            }
        } else if (currentPitch < 32.0f) {
            currentPitch += 0.5f + pitchVariation(0.125f);
        }
        player.setXRot(currentPitch);
    }

    private static float pitchVariation(float range) {
        return (float) ((Math.random() - 0.5) * range);
    }

    private boolean canBounce(LocalPlayer player) {
        ItemStack chest = chestItem(player);
        return player.isAlive() && !player.getAbilities().flying && !player.isPassenger() && !player.onClimbable()
                && chest.has(DataComponents.GLIDER) && !chest.nextDamageWillBreak();
    }

    private void tickBounce(LocalPlayer player) {
        if (!canBounce(player)) {
            releaseBounceControls();
            return;
        }
        if (mc.options.keyJump.isDown() && !player.isFallFlying() && !manualTakeoff.getValue() && !rubberbanded) {
            requestGlide(player);
        }
        if (!sprint.getValue()) {
            setBounceSprint(player, !player.isFallFlying() || player.onGround());
        } else {
            restoreFov();
        }
        if (rubberbanded) {
            if (restart.getValue() && restartTicks-- <= 0) {
                requestGlide(player);
                rubberbanded = false;
            }
            return;
        }
        if (!sprint.getValue() && previousFov == null) {
            previousFov = mc.options.fovEffectScale().get();
            mc.options.fovEffectScale().set(0.0);
        }
        forceForward(true);
        forceJump(autoJump.getValue());
        switch (yawLock.getValue()) {
            case Smart -> player.setYRot(Math.round((player.getYRot() + 1) / 45) * 45);
            case Simple -> player.setYRot(yaw.getValue().floatValue());
            case None -> { }
        }
        if (lockPitch.getValue()) player.setXRot(pitch.getValue().floatValue());
    }

    private void setBounceSprint(LocalPlayer player, boolean sprinting) {
        if (previousSprinting == null) previousSprinting = player.isSprinting();
        player.setSprinting(sprinting);
    }

    private void releaseBounceControls() {
        forceForward(false);
        forceJump(false);
        restoreFov();
        if (previousSprinting != null) {
            sessionPlayer.setSprinting(previousSprinting);
            previousSprinting = null;
        }
    }

    private void restoreFov() {
        if (previousFov == null) return;
        if (mc.options.fovEffectScale().get() == 0.0) mc.options.fovEffectScale().set(previousFov);
        previousFov = null;
    }

    private void forceForward(boolean force) {
        updateForcedKey(mc.options.keyUp, force, forwardForced);
        forwardForced = force;
    }

    private void forceJump(boolean force) {
        updateForcedKey(mc.options.keyJump, force, jumpForced);
        jumpForced = force;
    }

    private static void updateForcedKey(KeyMapping mapping, boolean force, boolean wasForced) {
        if (force) {
            mapping.setDown(true);
        } else if (wasForced) {
            var key = InputConstants.getKey(mapping.saveString());
            boolean down = mc.screen == null && key.getValue() >= 0 && (key.getType() == InputConstants.Type.MOUSE
                    ? GLFW.glfwGetMouseButton(mc.getWindow().handle(), key.getValue()) == GLFW.GLFW_PRESS
                    : InputConstants.isKeyDown(mc.getWindow(), key.getValue()));
            mapping.setDown(down);
        }
    }

    private void endSession() {
        restorePacketAbilities();
        releaseBounceControls();
        sessionPlayer = null;
        activeMode = null;
        pendingEquip = false;
        takeoffTicks = 0;
        lastJumpDown = false;
        currentSpeed = 0;
        fireworkTicks = 0;
        previousGliding = false;
        rubberbanded = false;
        restartTicks = 0;
    }

    private void finishDisable() {
        LocalPlayer player = pendingPlayer;
        if (player == null) return;
        if (player != mc.player || !player.isAlive() || isEnabled()) {
            clearPendingActions();
            return;
        }
        if (pendingDrop) {
            pendingDrop = player.isFallFlying();
            if (pendingDrop) {
                player.setDeltaMovement(Vec3.ZERO);
                sendGroundStatus(player);
            }
        }
        if (pendingChestSwap && (chestSwap.getValue() != ChestSwapMode.WaitForGround || player.onGround())
                && canManageInventory(player)) {
            if (chestItem(player).is(Items.ELYTRA)) equipChestplate(player);
            pendingChestSwap = false;
        }
        if (!pendingChestSwap && !pendingDrop) clearPendingActions();
    }

    private void clearPendingActions() {
        pendingPlayer = null;
        pendingChestSwap = false;
        pendingDrop = false;
    }

    private static ItemStack chestItem(LocalPlayer player) {
        return player.getItemBySlot(EquipmentSlot.CHEST);
    }

    private static void requestGlide(LocalPlayer player) {
        player.connection.send(new ServerboundPlayerCommandPacket(player, ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
    }

    private static void sendGroundStatus(LocalPlayer player) {
        player.connection.send(new ServerboundMovePlayerPacket.StatusOnly(true, player.horizontalCollision));
    }

    private static boolean canManageInventory(LocalPlayer player) {
        return mc.gameMode != null && !player.isSpectator() && player.containerMenu == player.inventoryMenu
                && InventoryUtil.cursor().isEmpty();
    }

    private void updateInventory(LocalPlayer player) {
        if (autoReplenish.getValue()) {
            Result rocket = InventoryUtil.find(Items.FIREWORK_ROCKET, InventoryUtil.INVENTORY_SCOPE);
            if (rocket.found() && !hasHotbarFireworks(player)) {
                InventoryUtil.click(menuSlot(rocket), replenishSlot.getValue() - 1, ClickType.SWAP);
            }
        }
        if (replace.getValue() && chestItem(player).is(Items.ELYTRA)
                && remainingDurability(chestItem(player)) <= replaceDurability.getValue()) {
            Result spare = InventoryUtil.find(stack -> stack.is(Items.ELYTRA)
                    && remainingDurability(stack) > replaceDurability.getValue(), InventoryUtil.FULL_SCOPE);
            if (spare.found()) swapChestItem(player, spare);
        }
    }

    private boolean hasHotbarFireworks(LocalPlayer player) {
        for (int slot = 0; slot < 9; slot++) {
            if (player.getInventory().getItem(slot).is(Items.FIREWORK_ROCKET)) return true;
        }
        return false;
    }

    private static int remainingDurability(ItemStack stack) {
        return stack.getMaxDamage() - stack.getDamageValue();
    }

    private void equipChestplate(LocalPlayer player) {
        Result armor = InventoryUtil.find(Items.NETHERITE_CHESTPLATE, InventoryUtil.FULL_SCOPE);
        if (!armor.found()) armor = InventoryUtil.find(Items.DIAMOND_CHESTPLATE, InventoryUtil.FULL_SCOPE);
        if (armor.found()) swapChestItem(player, armor);
    }

    private static int menuSlot(Result item) {
        return switch (item.type()) {
            case OFFHAND -> InventoryMenu.SHIELD_SLOT;
            case HOTBAR -> InventoryMenu.USE_ROW_SLOT_START + item.slot();
            default -> item.slot();
        };
    }

    private void swapChestItem(LocalPlayer player, Result item) {
        int sourceId = menuSlot(item);
        var source = player.inventoryMenu.getSlot(sourceId);
        var chest = player.inventoryMenu.getSlot(CHEST_SLOT);
        if (!source.mayPickup(player) || !chest.mayPickup(player) || !chest.mayPlace(source.getItem())
                || (chest.hasItem() && !source.mayPlace(chest.getItem()))) return;

        InventoryUtil.click(sourceId, 0, ClickType.PICKUP);
        InventoryUtil.click(CHEST_SLOT, 0, ClickType.PICKUP);
        if (!InventoryUtil.cursor().isEmpty()) InventoryUtil.click(sourceId, 0, ClickType.PICKUP);
    }

    private boolean usesSpeedControls() {
        return !isPitch40() && !isBounce();
    }

    private boolean isPitch40() {
        return mode.getValue() == FlightMode.Pitch40;
    }

    private boolean isBounce() {
        return mode.getValue() == FlightMode.Bounce;
    }

    private <T> Setting<T> option(String name, T value, String description, BooleanSupplier visible) {
        Setting<T> setting = new Setting<>(name, value, description);
        setting.setGroup("General");
        setting.setVisibility(ignored -> visible.getAsBoolean());
        return register(setting);
    }

    private <T extends Number> Setting<T> number(String name, T value, T min, T max, T sliderMin, T sliderMax,
                                                  String description, BooleanSupplier visible) {
        Setting<T> setting = new FlightNumber<>(name, value, min, max, sliderMin, sliderMax, description, visible);
        setting.setGroup("General");
        return register(setting);
    }

    private static void group(String group, Setting<?>... settings) {
        for (Setting<?> setting : settings) setting.setGroup(group);
    }

    private static final class FlightNumber<T extends Number> extends Setting<T> {
        private final T minimum;
        private final T sliderMin;
        private final T sliderMax;

        FlightNumber(String name, T value, T min, T max, T sliderMin, T sliderMax, String description,
                     BooleanSupplier visible) {
            // Meteor's acceleration-start defaults to zero even though its slider starts at 0.1.
            super(name, value, value.doubleValue() < min.doubleValue() ? value : min, max,
                    ignored -> visible.getAsBoolean(), description);
            this.minimum = min;
            this.sliderMin = sliderMin;
            this.sliderMax = sliderMax;
        }

        @Override
        public void setValue(T value) {
            super.setValue(respectMinimum(value));
        }

        @Override
        public void setValueNoEvent(T value) {
            super.setValueNoEvent(respectMinimum(value));
        }

        private T respectMinimum(T value) {
            if (!Double.isFinite(value.doubleValue())) return getDefaultValue();
            if (value.equals(getDefaultValue()) || value.doubleValue() >= minimum.doubleValue()) return value;
            return minimum;
        }

        @Override
        public T getSliderMin() {
            return sliderMin;
        }

        @Override
        public T getSliderMax() {
            return sliderMax;
        }

        @Override
        public int getSliderPrecision() {
            return 3;
        }
    }

    private enum FlightMode { Vanilla, Packet, Pitch40, Bounce }
    private enum ChestSwapMode { Always, Never, WaitForGround }
    private enum YawLock { Smart, Simple, None }
}
