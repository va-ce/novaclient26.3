package dev.novaclient.modules;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Options;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoveSimulationType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * A client-only detached camera. The separate KeyboardInput samples the user's configured
 * movement bindings, while the real player is given an empty input state by FreecamModule.
 * Movement is integrated by Minecraft's client movement tick (26.3 MoveSimulationType).
 */
public final class NovaFreecamCamera extends AbstractClientPlayer {
    private final KeyboardInput keyboardInput;
    private final ClientInput emptyInput = new ClientInput();
    private final BooleanSupplier hasInput;

    private double horizontalSpeed = 0.65;
    private double verticalSpeed = 0.55;
    private float xBob;
    private float yBob;
    private float xBobO;
    private float yBobO;

    public NovaFreecamCamera(ClientLevel level, Options options, BooleanSupplier hasInput) {
        super(level, new GameProfile(UUID.randomUUID(), "NovaFreecam"));
        this.keyboardInput = new KeyboardInput(options);
        this.hasInput = hasInput;
        this.setId(-420);
        this.setPose(Pose.SWIMMING);
        this.setNoGravity(true);
        this.noPhysics = true;
        this.setSilent(true);
        this.getAbilities().flying = true;
        this.emptyInput.keyPresses = Input.EMPTY;
    }

    private ClientInput activeInput() {
        return hasInput.getAsBoolean() ? keyboardInput : emptyInput;
    }

    @Override
    public void tick() {
        // Sample bindings exactly once per camera tick, then let Minecraft's normal
        // client movement simulation integrate the velocity. Do not zero or snap the
        // velocity/position after super.tick(); doing so causes the visible camera shake.
        activeInput().tick();
        updateMotionFromKeys();
        this.getAbilities().flying = true;
        this.setOnGround(false);
        super.tick();
    }

    private void updateMotionFromKeys() {
        Input keys = activeInput().keyPresses;
        float yaw = this.getYRot();
        Vec3 forward = Vec3.directionFromRotation(0.0F, yaw);
        Vec3 side = Vec3.directionFromRotation(0.0F, yaw + 90.0F);
        double speed = horizontalSpeed * (keys.sprint() && keys.forward() ? 1.5 : 1.0);
        double vx = 0.0;
        double vz = 0.0;
        boolean straight = false;
        boolean strafing = false;

        if (keys.forward()) { vx += forward.x * speed; vz += forward.z * speed; straight = true; }
        if (keys.backward()) { vx -= forward.x * speed; vz -= forward.z * speed; straight = true; }
        if (keys.right()) { vx += side.x * speed; vz += side.z * speed; strafing = true; }
        if (keys.left()) { vx -= side.x * speed; vz -= side.z * speed; strafing = true; }
        if (straight && strafing) {
            double diagonal = Math.sqrt(0.5);
            vx *= diagonal;
            vz *= diagonal;
        }
        double vy = (keys.jump() ? verticalSpeed : 0.0) - (keys.shift() ? verticalSpeed : 0.0);
        this.setDeltaMovement(vx, vy, vz);
    }

    @Override
    protected void applyInput() {
        Vec2 moveVector = activeInput().getMoveVector();
        if (moveVector.lengthSquared() != 0.0F) moveVector = moveVector.scale(0.98F);
        this.xxa = moveVector.x;
        this.zza = moveVector.y;
        this.jumping = activeInput().keyPresses.jump();
        Input keys = activeInput().keyPresses;
        this.setSprinting(keys.sprint() && keys.forward());
        // Keep the camera's view bob interpolation synchronized with its own rotation.
        this.yBobO = this.yBob;
        this.xBobO = this.xBob;
        this.xBob += (this.getXRot() - this.xBob) * 0.5F;
        this.yBob += (this.getYRot() - this.yBob) * 0.5F;
    }

    @Override
    public boolean isEffectiveAi() {
        return true;
    }

    @Override
    public MoveSimulationType getMoveSimulationType() {
        return MoveSimulationType.SERVER_AND_CLIENT;
    }

    @Override
    public void setPose(Pose pose) {
        super.setPose(Pose.SWIMMING);
    }

    public void setMovementSpeeds(double horizontal, double vertical) {
        this.horizontalSpeed = Mth.clamp(horizontal, 0.05, 5.0);
        this.verticalSpeed = Mth.clamp(vertical, 0.05, 5.0);
    }

    /** Copy both transform and previous/current look interpolation from the real player. */
    @Override
    public void copyPosition(Entity entity) {
        this.snapTo(entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), entity.getXRot());
        this.xBob = this.getXRot();
        this.yBob = this.getYRot();
        this.xBobO = this.xBob;
        this.yBobO = this.yBob;
    }

    public float xBob() { return xBob; }
    public float yBob() { return yBob; }
    public float xBobO() { return xBobO; }
    public float yBobO() { return yBobO; }

    public void spawn() {
        ((ClientLevel) this.level()).addEntity(this);
    }

    public void despawn() {
        ((ClientLevel) this.level()).removeEntity(this.getId(), RemovalReason.DISCARDED);
    }

    @Override
    public float getViewXRot(float partialTick) {
        return this.getXRot();
    }

    @Override
    public float getViewYRot(float partialTick) {
        return this.getYRot();
    }
}
