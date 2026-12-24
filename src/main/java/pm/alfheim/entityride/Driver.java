package pm.alfheim.entityride;

import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.util.MathHelper;

/**
 * One vehicle this client moves, from a CONTROL message on: pigs and horses by the rules the
 * server moves them with, boats as {@link BoatHandling} has it. On a server from before that
 * (its parameters for a boat are 0) the game itself moves the boat: a 1.7.2 client already runs
 * the whole boat of its own player, only nobody ever heard of it.
 */
final class Driver {
    private static final int BOAT = 0, PIG = 1;

    final int epoch;
    private final int id, kind;
    private Entity vehicle;
    private int waited;
    private double x, y, z, motionX, motionY, motionZ;
    private float yaw, pitch;
    /**
     * Input factor, ground speed, air speed, jump, Jump Boost, step height. A boat's first two: what
     * the keys add to its speed each tick, and the share of it that it keeps.
     */
    private final float[] params = new float[6];

    private boolean jumpKey, leapt;
    private float swing, swingAmount;

    /** {@code before}: what this one corrects, if it is the same ride. */
    Driver(int epoch, ByteBuf b, Driver before) {
        this.epoch = epoch;
        id = b.readInt();
        kind = b.readUnsignedByte();
        x = b.readDouble();
        y = b.readDouble();
        z = b.readDouble();
        yaw = b.readFloat();
        pitch = b.readFloat();
        motionX = b.readDouble();
        motionY = b.readDouble();
        motionZ = b.readDouble();
        readParams(b);
        if (before != null && before.id == id) {
            jumpKey = before.jumpKey;
            leapt = before.leapt;
            swing = before.swing;
            swingAmount = before.swingAmount;
        }
    }

    void readParams(ByteBuf b) {
        for (int i = 0; i < params.length; i++) {
            params[i] = b.readFloat();
        }
    }

    /** The game moves the boat, not we. */
    private boolean gameMoves() {
        return kind == BOAT && params[0] <= 0;
    }

    void push(double px, double py, double pz) {
        if (gameMoves() && vehicle != null) {
            vehicle.addVelocity(px, py, pz);
        } else {
            motionX += px;
            motionY += py;
            motionZ += pz;
        }
    }

    /** The player is no longer on the vehicle (or never gets on it). */
    boolean lost(EntityPlayerSP player) {
        Entity on = player.ridingEntity;
        if (vehicle == null) {
            return (on == null || on.getEntityId() != id) && ++waited > 20;
        }
        if (on != vehicle || vehicle.isDead) {
            release();
            return true;
        }
        return false;
    }

    /** The server moves it from here on. */
    void release() {
        if (vehicle != null && kind != BOAT) {
            vehicle.motionX = vehicle.motionY = vehicle.motionZ = 0;
            vehicle.stepHeight = 0.5F;
        }
    }

    /** One tick; false while there is no move to tell. */
    boolean tick(EntityPlayerSP player) {
        if (vehicle == null) {
            Entity on = player.ridingEntity;
            if (on == null || on.getEntityId() != id || (kind != BOAT && !(on instanceof EntityLivingBase))) {
                return false;
            }
            vehicle = on;
            if (on instanceof EntityLivingBase) {
                // the end of any glide to a position the server sent before
                on.setPositionAndRotation2(x, y, z, yaw, pitch, 0);
            }
            vehicle.setPosition(x, y, z);
            vehicle.rotationYaw = yaw;
            vehicle.rotationPitch = pitch;
            vehicle.motionX = motionX;
            vehicle.motionY = motionY;
            vehicle.motionZ = motionZ;
            if (gameMoves()) {
                // the game moves it from here in its next tick; to say "not moved" now would be to say
                // that it has lost its speed
                return false;
            }
        }
        if (kind != BOAT) {
            move((EntityLivingBase) vehicle, player);
        } else if (!gameMoves()) {
            boat(player);
        } else {
            // the game has just moved it
            yaw = vehicle.rotationYaw;
            pitch = 0;
        }
        x = vehicle.posX;
        y = vehicle.posY;
        z = vehicle.posZ;
        return true;
    }

    ByteBuf position(ByteBuf b) {
        return b.writeInt(epoch).writeDouble(x).writeDouble(y).writeDouble(z).writeFloat(yaw).writeFloat(pitch);
    }

    private void boat(EntityPlayerSP player) {
        Entity e = vehicle;
        // the game has moved it in its own update: back to where it was
        boolean ground = grounded != null ? grounded : e.onGround;
        e.setPosition(x, y, z);
        e.motionX = motionX;
        e.motionY = motionY;
        e.motionZ = motionZ;
        e.onGround = ground;
        yaw = BoatHandling.tick(e, yaw, player.rotationYaw, player.movementInput.moveForward, player.movementInput.moveStrafe, params[0], params[1], null);
        pitch = 0;
        grounded = e.onGround;
        // (left on the boat too: the game splashes by it)
        motionX = e.motionX;
        motionY = e.motionY;
        motionZ = e.motionZ;
        e.updateRiderPosition();
    }

    private void move(EntityLivingBase e, EntityPlayerSP player) {
        // the game has let the mob fall and drift in its own update: back to where it was
        boolean ground = standing(e);
        e.setPosition(x, y, z);
        e.motionX = Math.abs(motionX) < 0.005 ? 0 : motionX;
        e.motionY = Math.abs(motionY) < 0.005 ? 0 : motionY;
        e.motionZ = Math.abs(motionZ) < 0.005 ? 0 : motionZ;
        e.onGround = ground;
        e.stepHeight = params[5];
        e.fallDistance = 0;
        // also lets a current push it
        boolean water = e.handleWaterMovement();

        boolean key = player.movementInput.jump;
        float strafe = 0, forward;
        if (kind == PIG) {
            // at once, as a horse; the server's own pig turns by 5 degrees a tick at most
            yaw = player.rotationYaw;
            pitch = 0;
            // it walks while the rider holds forward, as fast as a carrot makes it, and stands otherwise
            forward = player.moveForward > 0 ? params[0] : 0;
            if (water || e.handleLavaMovement()) {
                e.motionY += 0.04;
            } else if (forward > 0 && e.onGround && blockedByAStep(e)) {
                // (only on servers that let a pig step up less than a block)
                e.motionY = params[3] + params[4];
            }
        } else {
            yaw = player.rotationYaw;
            pitch = player.rotationPitch * 0.5F;
            strafe = player.moveStrafing * 0.5F;
            forward = player.moveForward;
            if (forward <= 0) {
                forward *= 0.25F;
            }
            boolean rearing = e instanceof EntityHorse && ((EntityHorse) e).isRearing();
            if (jumpKey && !key && e.onGround) {
                jump(e, (int) (player.getHorseJumpPower() * 100), forward > 0);
            } else if (rearing && !leapt && e.onGround) {
                strafe = forward = 0;
            } else if (e.onGround && !rearing) {
                leapt = false;
            }
        }
        jumpKey = key;
        e.rotationYaw = e.renderYawOffset = e.rotationYawHead = yaw;
        e.rotationPitch = pitch;

        double fromX = x, fromZ = z;
        travel(e, strafe, forward, water);
        grounded = e.onGround;
        motionX = e.motionX;
        motionY = e.motionY;
        motionZ = e.motionZ;
        e.motionX = e.motionY = e.motionZ = 0;
        legs(e, e.posX - fromX, e.posZ - fromZ);
        e.updateRiderPosition();
    }

    /** Whether the last move here ended on the ground; null before the first. */
    private Boolean grounded;

    private boolean standing(EntityLivingBase e) {
        return grounded != null ? grounded : e.onGround;
    }

    /** The charge the game shows and sends is the one used: a full bar is a full jump. */
    private void jump(EntityLivingBase e, int charge, boolean ahead) {
        float power = charge >= 90 ? 1 : 0.4F + 0.4F * Math.max(charge, 0) / 90F;
        e.motionY = params[3] * power + params[4];
        leapt = true;
        if (ahead) {
            float a = yaw * (float) Math.PI / 180F;
            e.motionX -= 0.4F * MathHelper.sin(a) * power;
            e.motionZ += 0.4F * MathHelper.cos(a) * power;
        }
    }

    /** Something a jump gets over is in a pig's way. */
    private boolean blockedByAStep(EntityLivingBase e) {
        float a = yaw * (float) Math.PI / 180F;
        double dx = -MathHelper.sin(a) * 0.4, dz = MathHelper.cos(a) * 0.4;
        return !free(e, dx, params[5] + 0.01, dz) && free(e, dx, 1.05, dz);
    }

    private static boolean free(Entity e, double dx, double dy, double dz) {
        return e.worldObj.getCollidingBoundingBoxes(e, e.boundingBox.getOffsetBoundingBox(dx, dy, dz)).isEmpty();
    }

    private void travel(EntityLivingBase e, float strafe, float forward, boolean water) {
        boolean lava = !water && e.handleLavaMovement();
        if (water || lava) {
            double fromY = e.posY;
            e.moveFlying(strafe, forward, water ? 0.04F : 0.02F);
            e.moveEntity(e.motionX, e.motionY, e.motionZ);
            double drag = water ? 0.8 : 0.5;
            e.motionX *= drag;
            e.motionY = e.motionY * drag - 0.02;
            e.motionZ *= drag;
            if (e.isCollidedHorizontally && e.isOffsetPositionInLiquid(e.motionX, e.motionY + 0.6 - e.posY + fromY, e.motionZ)) {
                e.motionY = 0.3;
            }
            return;
        }
        float drag = 0.91F, speed = params[2];
        if (e.onGround) {
            Block below = e.worldObj.getBlock(MathHelper.floor_double(e.posX), MathHelper.floor_double(e.boundingBox.minY) - 1, MathHelper.floor_double(e.posZ));
            drag *= below.slipperiness;
            speed = params[1] * 0.16277136F / (drag * drag * drag);
        }
        e.moveFlying(strafe, forward, speed);
        if (e.isOnLadder()) {
            e.motionX = MathHelper.clamp_double(e.motionX, -0.15, 0.15);
            e.motionZ = MathHelper.clamp_double(e.motionZ, -0.15, 0.15);
            e.motionY = Math.max(e.motionY, -0.15);
        }
        e.moveEntity(e.motionX, e.motionY, e.motionZ);
        if (e.isCollidedHorizontally && e.isOnLadder()) {
            e.motionY = 0.2;
        }
        e.motionY = (e.motionY - 0.08) * 0.98;
        e.motionX *= drag;
        e.motionZ *= drag;
    }

    /** The walk of the legs, which the game works out for mobs it moves itself. */
    private void legs(EntityLivingBase e, double dx, double dz) {
        e.prevLimbSwingAmount = swingAmount;
        swingAmount += (Math.min(MathHelper.sqrt_double(dx * dx + dz * dz) * 4, 1) - swingAmount) * 0.4F;
        swing += swingAmount;
        e.limbSwingAmount = swingAmount;
        e.limbSwing = swing;
    }
}
