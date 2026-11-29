package gg.vape.module.combat.aimassist;

import gg.vape.rotation.RotationMath;

/** Geometry and frame-rate-independent movement for AimAssist's Simple mode. */
public final class SimpleAimMath {
    private SimpleAimMath() {}

    /** Signed shortest yaw error, including targets exactly on a cardinal axis. */
    public static float yawError(double fromX, double fromZ, float yaw, double toX, double toZ) {
        double dx = toX - fromX, dz = toZ - fromZ;
        if (!Double.isFinite(dx) || !Double.isFinite(dz) || !Float.isFinite(yaw)
                || dx * dx + dz * dz < 1.0E-12) return 0.0f;
        float targetYaw = (float)(Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        return RotationMath.wrapDegrees(targetYaw - yaw);
    }

    /** Pitch is measured from the player's eyes to the chosen point. */
    public static float pitchError(double fromX, double fromY, double fromZ, float pitch,
                                   double toX, double toY, double toZ) {
        double dx = toX - fromX, dy = toY - fromY, dz = toZ - fromZ;
        if (!Double.isFinite(dx) || !Double.isFinite(dy) || !Double.isFinite(dz)
                || !Float.isFinite(pitch)) return 0.0f;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal < 1.0E-6 && Math.abs(dy) < 1.0E-6) return 0.0f;
        float targetPitch = (float)-Math.toDegrees(Math.atan2(dy, horizontal));
        return Math.max(-90.0f, Math.min(90.0f, targetPitch)) - pitch;
    }

    /** Keep a predicted point inside the current, slightly inset hitbox. */
    public static double boundedLead(double point, double lead, double min, double max) {
        return Math.max(min, Math.min(max, point + lead));
    }

    /**
     * Exponential response with a maximum turn rate, relative mouse-step
     * quantization and no more than half a step of stationary overshoot.
     */
    public static float step(float error, double speed, double seconds, float mouseStep,
                             double strength, RotationMath.StepQuantizer quantizer) {
        if (!Float.isFinite(error) || !Double.isFinite(speed) || !Double.isFinite(seconds)
                || !Float.isFinite(mouseStep) || mouseStep <= 0.0f
                || !Double.isFinite(strength) || strength <= 0.0 || seconds <= 0.0
                || Math.abs(error) < mouseStep * 0.5f) {
            quantizer.reset();
            return 0.0f;
        }
        speed = Math.max(1.0, Math.min(10.0, speed));
        seconds = Math.min(seconds, 0.05);
        strength = Math.min(strength, 1.6);
        double fraction = (speed - 1.0) / 9.0;
        double response = (2.0 + 10.0 * fraction) * strength;
        double maxRate = (70.0 + 240.0 * fraction) * strength;
        double requested = error * (1.0 - Math.exp(-response * seconds));
        requested = Math.max(-maxRate * seconds, Math.min(maxRate * seconds, requested));
        float result = quantizer.quantize((float)requested, mouseStep);
        float maximum = RotationMath.snapDelta(error, mouseStep);
        if (Math.signum(result) != Math.signum(error)) return 0.0f;
        if (Math.abs(result) > Math.abs(maximum)) {
            quantizer.reset();
            return maximum;
        }
        return result;
    }
}
