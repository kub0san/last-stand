package dev.laststand.weapon.effect;

import org.bukkit.Color;
import org.bukkit.Particle;

/** Immutable visual and audio recipe for one weapon. Build presets in {@link WeaponStyles}. */
public final class WeaponStyle {
    private final String id;
    private final int coreRgb, midRgb, edgeRgb, smokeRgb;
    private final String tracerModel, muzzleModel, impactModel;
    private final float tracerScale, muzzleScale, impactScale;
    private final double tracerSpeed, particleStep;
    private final String fireSound, reloadSound, ambientSound;
    private final String fireFallback, reloadFallback;
    private final float fireVolume, firePitch, reloadVolume, reloadPitch;
    private final float ambientVolume, ambientPitch;

    private WeaponStyle(Builder b) {
        this.id = b.id;
        this.coreRgb = b.coreRgb;
        this.midRgb = b.midRgb;
        this.edgeRgb = b.edgeRgb;
        this.smokeRgb = b.smokeRgb;
        this.tracerModel = b.tracerModel;
        this.tracerScale = b.tracerScale;
        this.tracerSpeed = b.tracerSpeed;
        this.particleStep = b.particleStep;
        this.muzzleModel = b.muzzleModel;
        this.muzzleScale = b.muzzleScale;
        this.impactModel = b.impactModel;
        this.impactScale = b.impactScale;
        this.fireSound = b.fireSound;
        this.fireFallback = b.fireFallback;
        this.fireVolume = b.fireVolume;
        this.firePitch = b.firePitch;
        this.reloadSound = b.reloadSound;
        this.reloadFallback = b.reloadFallback;
        this.reloadVolume = b.reloadVolume;
        this.reloadPitch = b.reloadPitch;
        this.ambientSound = b.ambientSound;
        this.ambientVolume = b.ambientVolume;
        this.ambientPitch = b.ambientPitch;
    }

    public String id() { return id; }
    public int coreRgb() { return coreRgb; }
    public int midRgb() { return midRgb; }
    public int edgeRgb() { return edgeRgb; }
    public int smokeRgb() { return smokeRgb; }
    public int accentRgb() { return midRgb; }
    public Color core() { return Color.fromRGB(coreRgb); }
    public Color mid() { return Color.fromRGB(midRgb); }
    public Color edge() { return Color.fromRGB(edgeRgb); }
    public Color smoke() { return Color.fromRGB(smokeRgb); }
    public Particle.DustTransition dust() { return new Particle.DustTransition(core(), edge(), 0.95f); }
    public String tracerModel() { return tracerModel; }
    public float tracerScale() { return tracerScale; }
    public double tracerSpeed() { return tracerSpeed; }
    public double particleStep() { return particleStep; }
    public String muzzleModel() { return muzzleModel; }
    public float muzzleScale() { return muzzleScale; }
    public String impactModel() { return impactModel; }
    public float impactScale() { return impactScale; }
    public String fireSound() { return fireSound; }
    public String fireFallback() { return fireFallback; }
    public float fireVolume() { return fireVolume; }
    public float firePitch() { return firePitch; }
    public String reloadSound() { return reloadSound; }
    public String reloadFallback() { return reloadFallback; }
    public float reloadVolume() { return reloadVolume; }
    public float reloadPitch() { return reloadPitch; }
    public String ambientSound() { return ambientSound; }
    public float ambientVolume() { return ambientVolume; }
    public float ambientPitch() { return ambientPitch; }

    /** Fluent constructor for a style; every field has a usable default. */
    public static final class Builder {
        private final String id;
        private int coreRgb = 0xFFF0AF, midRgb = 0xFFB446, edgeRgb = 0xD2641E, smokeRgb = 0x5A321E;
        private String tracerModel;
        private float tracerScale = 0.85f;
        private double tracerSpeed = 8.0;
        private double particleStep = 1.2;
        private String muzzleModel = "muzzle_flash";
        private float muzzleScale = 0.45f;
        private String impactModel = "impact_spark";
        private float impactScale = 0.55f;
        private String fireSound;
        private String fireFallback;
        private float fireVolume = 1f;
        private float firePitch = 1f;
        private String reloadSound;
        private String reloadFallback;
        private float reloadVolume = 0.8f;
        private float reloadPitch = 1f;
        private String ambientSound;
        private float ambientVolume = 0.6f;
        private float ambientPitch = 1f;

        public Builder(String id) {
            this.id = id;
        }

        public Builder colors(int core, int mid, int edge, int smoke) {
            this.coreRgb = core;
            this.midRgb = mid;
            this.edgeRgb = edge;
            this.smokeRgb = smoke;
            return this;
        }

        public Builder tracer(String model, float scale, double speed, double particleStep) {
            this.tracerModel = model;
            this.tracerScale = scale;
            this.tracerSpeed = speed;
            this.particleStep = particleStep;
            return this;
        }

        public Builder muzzle(String model, float scale) {
            this.muzzleModel = model;
            this.muzzleScale = scale;
            return this;
        }

        public Builder impact(String model, float scale) {
            this.impactModel = model;
            this.impactScale = scale;
            return this;
        }

        public Builder fire(String sound, String fallback, float volume, float pitch) {
            this.fireSound = sound;
            this.fireFallback = fallback;
            this.fireVolume = volume;
            this.firePitch = pitch;
            return this;
        }

        public Builder reload(String sound, String fallback, float volume, float pitch) {
            this.reloadSound = sound;
            this.reloadFallback = fallback;
            this.reloadVolume = volume;
            this.reloadPitch = pitch;
            return this;
        }

        public Builder ambient(String sound, float volume, float pitch) {
            this.ambientSound = sound;
            this.ambientVolume = volume;
            this.ambientPitch = pitch;
            return this;
        }

        public WeaponStyle build() {
            return new WeaponStyle(this);
        }
    }
}
