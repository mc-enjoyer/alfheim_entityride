package pm.alfheim.entityride;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;

/**
 * How a boat its rider's client moves handles: it answers the keys at once, with the numbers of
 * Minecraft 1.9 (0.04 blocks a tick more every tick, nine tenths of the speed kept: 8 blocks a
 * second, half of that after 7 ticks), in the direction the rider looks. Floating, land and falling are
 * those of 1.7.2. The server gives the two numbers, and its anti-cheat holds the boat to them.
 *
 * <p>This file is the same in alfheim_entityride and EntitySpeed-1.7.2 but for its first line;
 * change both.
 */
final class BoatHandling {
    /** Degrees the hull turns in a tick at most; the boat itself goes the new way at once. */
    private static final float TURN = 45.0F;

    private BoatHandling() {
    }

    /**
     * One tick. The boat {@code e} is where it was after the last one, with the motion and
     * {@code onGround} it had then; {@code given} is a horizontal motion {x, z} to have in place of
     * the one the keys make, or null. Turns the hull too, and returns its new yaw.
     */
    static float tick(Entity e, float hull, float look, float forward, float strafe, float push, float keep, double[] given) {
        // a current carries it
        e.handleWaterMovement();
        double water = submerged(e);
        e.motionY = buoyancy(water, e.motionY);
        double[] motion = given != null ? given : steer(e.motionX, e.motionZ, look, forward, strafe, push, keep);
        double drag = e.onGround ? 0.5 : 1;
        e.motionX = motion[0] * drag;
        e.motionZ = motion[1] * drag;
        e.motionY *= drag;
        e.stepHeight = 0;
        e.moveEntity(e.motionX, e.motionY, e.motionZ);
        e.motionY *= 0.95;
        float turn = forward * forward + strafe * strafe > 0.0001F ? Math.max(-TURN, Math.min(TURN, wrap(look - 90 - hull))) : 0;
        // drawn from the yaw before to this one, which must not go the long way round
        e.rotationYaw = wrap(hull + turn);
        e.prevRotationYaw = e.rotationYaw - wrap(e.rotationYaw - e.prevRotationYaw);
        e.rotationPitch = 0;
        return e.rotationYaw;
    }

    /** The horizontal motion {x, z} after one more tick with these keys. */
    static double[] steer(double x, double z, float look, float forward, float strafe, float push, float keep) {
        x *= keep;
        z *= keep;
        double keys = Math.sqrt(forward * forward + strafe * strafe);
        if (keys > 0.01) {
            double a = Math.toRadians(look), by = push / Math.max(keys, 1);
            x += (strafe * Math.cos(a) - forward * Math.sin(a)) * by;
            z += (forward * Math.cos(a) + strafe * Math.sin(a)) * by;
        }
        // (a current or a push from something adds to the keys, but not to the top speed)
        double top = push / (1 - keep), speed = Math.sqrt(x * x + z * z);
        if (speed > top) {
            x *= top / speed;
            z *= top / speed;
        }
        return new double[] {x, z};
    }

    /** The same angle from -180 to 180. */
    private static float wrap(float angle) {
        angle %= 360;
        return angle >= 180 ? angle - 360 : angle < -180 ? angle + 360 : angle;
    }

    private static double buoyancy(double water, double motionY) {
        if (water < 1) {
            return motionY + 0.04 * (water * 2 - 1);
        }
        return (motionY < 0 ? motionY / 2 : motionY) + 0.007;
    }

    /** How much of the boat is under water, 0 to 1 in fifths. */
    static double submerged(Entity e) {
        AxisAlignedBB b = e.boundingBox;
        double height = b.maxY - b.minY;
        int wet = 0;
        for (int i = 0; i < 5; i++) {
            double low = b.minY + height * i / 5 - 0.125, high = b.minY + height * (i + 1) / 5 - 0.125;
            if (e.worldObj.isAABBInMaterial(AxisAlignedBB.getBoundingBox(b.minX, low, b.minZ, b.maxX, high, b.maxZ), Material.water)) {
                wet++;
            }
        }
        return wet / 5.0;
    }
}
