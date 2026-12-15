package dev.aetheria.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;

public final class AmbientParticles {
    private AmbientParticles() {}

    public static final class LeafParticle extends SingleQuadParticle {
        private final float subU0, subU1, subV0, subV1;
        private final float rotSpeed, flutterFreq, flutterPhase;
        private int restTicks = 0;

        public LeafParticle(ClientLevel level, double x, double y, double z,
                            double windX, double windZ, TextureAtlasSprite sprite, int tintRgb, float sizeScale) {
            super(level, x, y, z, windX * 0.08, -0.025, windZ * 0.08, sprite);
            this.gravity = 0.0F;
            this.friction = 0.96F;
            this.hasPhysics = true;
            this.lifetime = 120 + this.random.nextInt(90);
            this.quadSize = (0.075F + this.random.nextFloat() * 0.055F) * sizeScale;

            float du = sprite.getU1() - sprite.getU0();
            float dv = sprite.getV1() - sprite.getV0();
            float ox = this.random.nextFloat() * 0.6F;
            float oy = this.random.nextFloat() * 0.6F;
            this.subU0 = sprite.getU0() + du * ox;
            this.subU1 = this.subU0 + du * 0.38F;
            this.subV0 = sprite.getV0() + dv * oy;
            this.subV1 = this.subV0 + dv * 0.38F;

            this.rCol = ((tintRgb >> 16) & 0xFF) / 255.0F;
            this.gCol = ((tintRgb >> 8) & 0xFF) / 255.0F;
            this.bCol = (tintRgb & 0xFF) / 255.0F;
            this.rotSpeed = (this.random.nextFloat() - 0.5F) * 0.16F;
            this.flutterFreq = 0.12F + this.random.nextFloat() * 0.12F;
            this.flutterPhase = this.random.nextFloat() * 6.28F;
            this.roll = this.random.nextFloat() * 6.28F;
            this.oRoll = this.roll;
        }

        @Override protected float getU0() { return subU0; }
        @Override protected float getU1() { return subU1; }
        @Override protected float getV0() { return subV0; }
        @Override protected float getV1() { return subV1; }
        @Override public SingleQuadParticle.Layer getLayer() { return SingleQuadParticle.Layer.bySprite(this.sprite); }

        @Override public void tick() {
            this.xo = this.x; this.yo = this.y; this.zo = this.z;
            this.oRoll = this.roll;
            if (this.age++ >= this.lifetime) { this.remove(); return; }

            if (this.onGround) {
                this.restTicks++;
                if (this.restTicks > 35) {
                    this.alpha = Math.max(0.0F, 1.0F - (this.restTicks - 35) / 18.0F);
                    if (this.alpha <= 0.02F) this.remove();
                }
                return;
            }

            float wX = AmbientEffectsEngine.currentWindX();
            float wZ = AmbientEffectsEngine.currentWindZ();
            double flutter = Math.sin(this.age * this.flutterFreq + this.flutterPhase) * 0.016;
            this.xd += (wX * 0.014 + flutter);
            this.zd += (wZ * 0.014 - flutter * 0.7);
            this.yd = Math.max(-0.055, this.yd - 0.0022 + Math.cos(this.age * 0.18 + this.flutterPhase) * 0.0018);
            this.roll += this.rotSpeed;

            this.move(this.xd, this.yd, this.zd);
            this.xd *= this.friction; this.zd *= this.friction;

            if (!this.level.getFluidState(BlockPos.containing(this.x, this.y, this.z)).isEmpty()) {
                this.yd = 0.002; this.xd *= 0.7; this.zd *= 0.7;
            }
        }
    }

    public static final class SplashDropletParticle extends SingleQuadParticle {
        public SplashDropletParticle(ClientLevel level, double x, double y, double z,
                                     double xd, double yd, double zd, TextureAtlasSprite sprite, float size) {
            super(level, x, y, z, xd, yd, zd, sprite);
            this.gravity = 0.72F;
            this.friction = 0.94F;
            this.lifetime = 10 + this.random.nextInt(10);
            this.quadSize = size;
            this.rCol = 0.78F; this.gCol = 0.90F; this.bCol = 1.0F;
            this.alpha = 0.85F;
        }
        @Override public SingleQuadParticle.Layer getLayer() { return SingleQuadParticle.Layer.bySprite(this.sprite); }
        @Override public void tick() {
            super.tick();
            if (this.onGround) this.remove();
            else this.alpha = Math.max(0.05F, 0.85F * (1.0F - this.age / (float) Math.max(1, this.lifetime)));
        }
    }

    public static final class GlowFireflyParticle extends SingleQuadParticle {
        private final float phase, baseSize;

        public GlowFireflyParticle(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
            super(level, x, y, z, (Math.random() - 0.5) * 0.02, (Math.random() - 0.5) * 0.01, (Math.random() - 0.5) * 0.02, sprite);
            this.gravity = 0.0F;
            this.friction = 0.98F;
            this.hasPhysics = true;
            this.lifetime = 90 + this.random.nextInt(90);
            this.baseSize = 0.055F + this.random.nextFloat() * 0.045F;
            this.quadSize = this.baseSize;
            boolean gold = this.random.nextBoolean();
            this.rCol = gold ? 1.0F : 0.72F;
            this.gCol = gold ? 0.88F : 1.0F;
            this.bCol = 0.25F;
            this.phase = this.random.nextFloat() * 6.28F;
        }
        @Override public SingleQuadParticle.Layer getLayer() { return SingleQuadParticle.Layer.bySprite(this.sprite); }
        @Override public int getLightColor(float pt) { return 0xF000F0; }
        @Override public void tick() {
            this.xo = this.x; this.yo = this.y; this.zo = this.z;
            if (this.age++ >= this.lifetime) { this.remove(); return; }
            float pulse = 0.35F + 0.65F * (0.5F + 0.5F * (float) Math.sin(this.age * 0.22 + this.phase));
            float fade = Math.min(1.0F, Math.min(this.age / 12.0F, (this.lifetime - this.age) / 14.0F));
            this.alpha = pulse * fade;
            this.quadSize = this.baseSize * (0.8F + 0.4F * pulse);

            this.xd += (this.random.nextFloat() - 0.5F) * 0.006 + AmbientEffectsEngine.currentWindX() * 0.002;
            this.yd += (this.random.nextFloat() - 0.5F) * 0.005 + Math.sin(this.age * 0.14 + this.phase) * 0.002;
            this.zd += (this.random.nextFloat() - 0.5F) * 0.006 + AmbientEffectsEngine.currentWindZ() * 0.002;
            this.move(this.xd, this.yd, this.zd);
            this.xd *= 0.94; this.yd *= 0.92; this.zd *= 0.94;
        }
    }
}