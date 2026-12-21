package cn.blockforge.taczpitch.client;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import cn.blockforge.taczpitch.PitchShiftConfig;
import net.minecraft.resources.Identifier;


public final class BurstPitchTracker {

    private static final Map<UUID, Burst> BURSTS = new HashMap<>();
    private static final int MAX_TRACKED_PLAYERS = 64;

    private static final double MIN_VOLUME_FACTOR = 0.05D;
    private static final double MAX_VOLUME_FACTOR = 2.0D;

    private static final double MIN_PITCH_FACTOR = 0.05D;

    private static final double TACZ_PITCH_BASE = 0.9D;
    private static final double TACZ_PITCH_SPAN = 0.125D;
    private static final double TACZ_NOMINAL_PITCH = TACZ_PITCH_BASE + TACZ_PITCH_SPAN / 2.0D;

    private static final class Burst {
        private Identifier lastSoundId;
        private long lastShotMillis;
        private long lastGapMillis;
        private int shotIndex;
        private float basePitch = Float.NaN;
        private float nominalPitch = Float.NaN;
        private int burstShotCount = -1;
    }

    private BurstPitchTracker() {
    }

    public static int registerShot(UUID playerId, Identifier soundId, int burstShotCount, float nominalPitch) {
        long now = System.currentTimeMillis();
        long resetFloor = Math.max(50L, PitchShiftConfig.BURST_RESET_MILLIS.get());

        Burst burst = BURSTS.get(playerId);
        if (burst == null) {
            if (BURSTS.size() >= MAX_TRACKED_PLAYERS) {
                BURSTS.clear();
            }
            burst = new Burst();
            burst.lastSoundId = soundId;
            burst.lastShotMillis = now;
            burst.lastGapMillis = 0L;
            burst.shotIndex = 0;
            burst.basePitch = Float.NaN;
            burst.nominalPitch = nominalPitch;
            burst.burstShotCount = burstShotCount;
            BURSTS.put(playerId, burst);
            return 0;
        }

        long gap = now - burst.lastShotMillis;
        boolean sameGun = soundId.equals(burst.lastSoundId) && burst.burstShotCount == burstShotCount;

        boolean continues;
        if (burstShotCount > 0) {
            // BURST: keep counting across trigger pulls. Only a pause longer than the configured
            // limit counts as breaking the burst, because the pause between two trigger pulls is
            // already longer than the pause between rounds of one pull.
            continues = sameGun && gap <= resetFloor;
        } else {
            // A gap clearly longer than the previous one, or switching gun, breaks the burst.
            // lastGapMillis is capped at resetFloor, so the threshold is at most twice resetFloor -
            // that way slow-firing automatics are not mistaken for a new burst on every shot.
            continues = sameGun && gap <= Math.max(resetFloor, burst.lastGapMillis * 2L);
        }

        if (continues) {
            burst.shotIndex++;
        } else {
            burst.shotIndex = 0;
            burst.basePitch = Float.NaN;
        }

        burst.burstShotCount = burstShotCount;
        burst.nominalPitch = nominalPitch;
        burst.lastSoundId = soundId;
        burst.lastGapMillis = Math.min(gap, resetFloor);
        burst.lastShotMillis = now;
        return burst.shotIndex;
    }

    public static float pitchFor(UUID playerId, Identifier soundId, int shotIndex, float originalPitch,
                                 int remainingAmmo) {
        boolean overrideRandomPitch = PitchShiftConfig.SPEC.isLoaded()
                && PitchShiftConfig.OVERRIDE_RANDOM_PITCH.get();

        Burst burst = BURSTS.get(playerId);
        boolean sameBurst = burst != null && burst.shotIndex == shotIndex && soundId.equals(burst.lastSoundId);

        double reference;
        if (overrideRandomPitch) {
            // Do not read TaCZ's random pitch at all: rebuild it around TaCZ's average pitch, or
            // around the pitch the gun pack itself declared (TaCZ 1.2.0+), whichever we have.
            if (sameBurst && !Float.isNaN(burst.basePitch)) {
                // A later shot of the burst reuses the pitch sampled by its first shot.
                reference = burst.basePitch;
            } else {
                // First shot of the burst: take the one random sample that the whole burst plays at.
                // If the first shot's sound never resolved (e.g. a listener joined mid-burst and this
                // is the first shot they hear), sample here so the burst still gets a stable base.
                float nominal = sameBurst && !Float.isNaN(burst.nominalPitch)
                        ? burst.nominalPitch
                        : (float) TACZ_NOMINAL_PITCH;
                double sampled = nominal * randomPitchJitter();
                if (sameBurst) {
                    burst.basePitch = (float) sampled;
                }
                reference = sampled;
            }
            return (float) (reference * pitchFactor(shotIndex, remainingAmmo));
        }

        reference = originalPitch;
        if (sameBurst) {
            if (shotIndex == 0) {
                if (Float.isNaN(burst.basePitch)) {
                    burst.basePitch = originalPitch;
                }
            } else if (!Float.isNaN(burst.basePitch)) {
                reference = burst.basePitch;
            }
        }
        return (float) (reference * pitchFactor(shotIndex, remainingAmmo));
    }

    private static double randomPitchJitter() {
        double range = PitchShiftConfig.RANDOM_PITCH_RANGE.get();
        if (range <= 0.0D) {
            return 1.0D;
        }
        return 1.0D + ThreadLocalRandom.current().nextDouble(-range, range);
    }

    public static float volumeFor(int shotIndex, int remainingAmmo) {
        if (!PitchShiftConfig.SPEC.isLoaded() || !PitchShiftConfig.VOLUME_SHAPING_ENABLED.get()) {
            return 1.0F;
        }
        return (float) volumeFactor(shotIndex, remainingAmmo);
    }

    private static double volumeFactor(int shotIndex, int remainingAmmo) {
        if (shotIndex <= 0) {
            return 1.0D;
        }

        int earlyShots = Math.max(1, PitchShiftConfig.EARLY_PHASE_SHOTS.get());
        double earlyDecrease = PitchShiftConfig.EARLY_VOLUME_DECREASE_PER_SHOT.get();
        double perShotKeep = Math.max(0.0D, 1.0D - earlyDecrease);
        // Volume at the end of the early phase, used as the base for the mid and late phases.
        double midBase = Math.pow(perShotKeep, earlyShots);

        double factor;
        if (shotIndex <= earlyShots) {
            factor = Math.pow(perShotKeep, shotIndex);
        } else {
            int lateCount = PitchShiftConfig.LATE_PHASE_SWITCH_COUNT.get();
            if (lateCount > 0 && remainingAmmo >= 1 && remainingAmmo <= lateCount) {
                // remainingAmmo is counted before this shot, so 5 -> first late shot, 1 -> last round.
                int progress = Math.min(lateCount, lateCount - remainingAmmo + 1);
                double increase = PitchShiftConfig.LATE_VOLUME_INCREASE_PER_SHOT.get();
                factor = midBase * Math.pow(1.0D + increase, progress);
            } else {
                double range = PitchShiftConfig.MID_VOLUME_RANDOM_RANGE.get();
                double offset = range <= 0.0D
                        ? 0.0D
                        : ThreadLocalRandom.current().nextDouble(-range, range);
                factor = midBase * (1.0D + offset);
            }
        }
        return Math.max(MIN_VOLUME_FACTOR, Math.min(MAX_VOLUME_FACTOR, factor));
    }

    private static double pitchFactor(int shotIndex, int remainingAmmo) {
        if (shotIndex <= 0) {
            return 1.0D;
        }

        int earlyShots = Math.max(1, PitchShiftConfig.EARLY_PHASE_SHOTS.get());
        double earlyDropPerShot = PitchShiftConfig.EARLY_PITCH_DECREASE_PER_SHOT.get();

        // Pitch at the end of the early phase, used as the base for the mid and late phases.
        double earlyEndFactor = 1.0D - earlyDropPerShot * earlyShots;

        double factor;
        if (shotIndex <= earlyShots) {
            factor = 1.0D - earlyDropPerShot * shotIndex;
        } else {
            int lateCount = PitchShiftConfig.LATE_PHASE_SWITCH_COUNT.get();
            if (lateCount > 0 && remainingAmmo >= 1 && remainingAmmo <= lateCount) {
                // remainingAmmo is counted before this shot, so 5 -> first late shot, 1 -> last round.
                int progress = Math.min(lateCount, lateCount - remainingAmmo + 1);
                factor = earlyEndFactor - PitchShiftConfig.LATE_PITCH_DECREASE_PER_SHOT.get() * progress;
            } else {
                double range = PitchShiftConfig.MID_PITCH_RANDOM_RANGE.get();
                double offset = range <= 0.0D
                        ? 0.0D
                        : ThreadLocalRandom.current().nextDouble(-range, range);
                factor = earlyEndFactor + offset;
            }
        }
        return Math.max(MIN_PITCH_FACTOR, Math.min(1.0D, factor));
    }

    public static void clear() {
        BURSTS.clear();
    }
}
