package dev.aetheria.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class AmbientParticles {
    private AmbientParticles() {}

    static double resolveSettleY(ClientLevel level, BlockPos bp) {
        BlockState st = level.getBlockState(bp);
        if (st.isAir() || !level.getFluidState(bp).isEmpty()) return Double.NaN;
        VoxelShape shape = st.is(Blocks.SNOW) ? st.getShape(level, bp) : st.getCollisionShape(level, bp);
        if (shape.isEmpty()) return Double.NaN;
        return bp.getY() + shape.max(Direction.Axis.Y);
    }

    public static final class LeafParticle extends SingleQuadParticle {
        private final float subU0, subU1, subV0, subV1;
        private final float rotSpeed, flutterFreq, flutterPhase, flutterAmp;
        private final int groundHoldTicks;
        private boolean settled = false;
        private int restTicks = 0;

        public LeafParticle(ClientLevel level, double x, double y, double z,
                            double windX, double windZ, TextureAtlasSprite sprite, int tintRgb,
                            float sizeScale, float flutterScale, float groundTimeScale) {
            super(level, x, y, z, windX * 0.07, -0.028, windZ * 0.07, sprite);
            this.gravity = 0.0F;
            this.friction = 0.96F;
            this.hasPhysics = false;
            this.lifetime = 80 + this.random.nextInt(55);
            this.quadSize = (0.070F + this.random.nextFloat() * 0.045F) * sizeScale;

            float du = sprite.getU1() - sprite.getU0();
            float dv = sprite.getV1() - sprite.getV0();
            float ox = this.random.nextFloat() * 0.6F;
            float oy = this.random.nextFloat() * 0.6F;
            this.subU0 = sprite.getU0() + du * ox;
            this.subU1 = this.subU0 + du * 0.36F;
            this.subV0 = sprite.getV0() + dv * oy;
            this.subV1 = this.subV0 + dv * 0.36F;

            this.rCol = ((tintRgb >> 16) & 0xFF) / 255.0F;
            this.gCol = ((tintRgb >> 8) & 0xFF) / 255.0F;
            this.bCol = (tintRgb & 0xFF) / 255.0F;
            this.rotSpeed = (this.random.nextFloat() - 0.5F) * 0.16F * flutterScale;
            this.flutterFreq = 0.14F + this.random.nextFloat() * 0.12F;
            this.flutterPhase = this.random.nextFloat() * 6.28F;
            this.flutterAmp = 0.015F * flutterScale;
            this.groundHoldTicks = Math.max(0, Math.round(28 * groundTimeScale));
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

            if (this.settled) {
                if (this.groundHoldTicks <= 0) { this.remove(); return; }
                this.restTicks++;
                if (this.restTicks > this.groundHoldTicks) {
                    this.alpha = Math.max(0.0F, 1.0F - (this.restTicks - this.groundHoldTicks) / 14.0F);
                    if (this.alpha <= 0.03F) this.remove();
                }
                return;
            }

            float wX = AmbientEffectsEngine.currentWindX();
            float wZ = AmbientEffectsEngine.currentWindZ();
            double flutter = Math.sin(this.age * this.flutterFreq + this.flutterPhase) * this.flutterAmp;
            this.xd = (this.xd + wX * 0.014 + flutter) * this.friction;
            this.zd = (this.zd + wZ * 0.014 - flutter * 0.7) * this.friction;
            this.yd = Math.max(-0.055, this.yd - 0.0022 + Math.cos(this.age * 0.18 + this.flutterPhase) * 0.0018);
            this.roll += this.rotSpeed;

            this.x += this.xd;
            this.y += this.yd;
            this.z += this.zd;

            if ((this.age & 1) == 0) {
                BlockPos bp = BlockPos.containing(this.x, this.y - 0.03, this.z);
                if (!this.level.getFluidState(bp).isEmpty()) {
                    this.yd = 0.002; this.xd *= 0.6; this.zd *= 0.6;
                } else {
                    double sy = resolveSettleY(this.level, bp);
                    if (!Double.isNaN(sy) && this.y <= sy + 0.05) {
                        this.settled = true;
                        this.y = sy + 0.025;
                        this.xd = 0; this.yd = 0; this.zd = 0;
                    }
                }
            }
        }
    }

    public static final class TwigParticle extends SingleQuadParticle {
        private final float subU0, subU1, subV0, subV1, spin;
        private boolean settled = false;
        private int restTicks = 0;

        public TwigParticle(ClientLevel level, double x, double y, double z,
                            double windX, double windZ, TextureAtlasSprite sprite, int tintRgb) {
            super(level, x, y, z, windX * 0.03, -0.04, windZ * 0.03, sprite);
            this.gravity = 0.0F;
            this.friction = 0.95F;
            this.hasPhysics = false;
            this.lifetime = 85 + this.random.nextInt(40);
            this.quadSize = 0.048F + this.random.nextFloat() * 0.022F;

            float du = sprite.getU1() - sprite.getU0();
            float dv = sprite.getV1() - sprite.getV0();
            this.subU0 = sprite.getU0() + du * 0.2F;
            this.subU1 = this.subU0 + du * 0.12F;
            this.subV0 = sprite.getV0() + dv * 0.2F;
            this.subV1 = this.subV0 + dv * 0.45F;

            this.rCol = ((tintRgb >> 16) & 0xFF) / 255.0F;
            this.gCol = ((tintRgb >> 8) & 0xFF) / 255.0F;
            this.bCol = (tintRgb & 0xFF) / 255.0F;
            this.spin = (this.random.nextFloat() - 0.5F) * 0.35F;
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
            if (this.settled) {
                if (++this.restTicks > 20) {
                    this.alpha = Math.max(0.0F, 1.0F - (this.restTicks - 20) / 12.0F);
                    if (this.alpha <= 0.03F) this.remove();
                }
                return;
            }
            this.roll += this.spin;
            this.yd = Math.max(-0.14, this.yd - 0.015);
            this.x += this.xd; this.y += this.yd; this.z += this.zd;
            if ((this.age & 1) == 0) {
                double sy = resolveSettleY(this.level, BlockPos.containing(this.x, this.y - 0.03, this.z));
                if (!Double.isNaN(sy) && this.y <= sy + 0.05) {
                    this.settled = true;
                    this.y = sy + 0.02;
                    this.xd = 0; this.yd = 0; this.zd = 0;
                }
            }
        }
    }

    public static final class SplashDropletParticle extends SingleQuadParticle {
        public SplashDropletParticle(ClientLevel level, double x, double y, double z,
                                     double xd, double yd, double zd, TextureAtlasSprite sprite, float size) {
            super(level, x, y, z, xd, yd, zd, sprite);
            this.gravity = 0.72F;
            this.friction = 0.94F;
            this.hasPhysics = false;
            this.lifetime = 10 + this.random.nextInt(8);
            this.quadSize = size;
            this.rCol = 0.78F; this.gCol = 0.90F; this.bCol = 1.0F;
            this.alpha = 0.82F;
        }
        @Override public SingleQuadParticle.Layer getLayer() { return SingleQuadParticle.Layer.bySprite(this.sprite); }
        @Override public void tick() {
            this.xo = this.x; this.yo = this.y; this.zo = this.z;
            if (this.age++ >= this.lifetime) { this.remove(); return; }
            this.yd -= 0.035 * this.gravity;
            this.x += this.xd; this.y += this.yd; this.z += this.zd;
            this.xd *= 0.94; this.zd *= 0.94;
            this.alpha = Math.max(0.05F, 0.82F * (1.0F - this.age / (float) Math.max(1, this.lifetime)));
        }
    }

    public static final class GlowFireflyParticle extends SingleQuadParticle {
        private final float subU0, subU1, subV0, subV1, phase, baseSize, glowScale;

        public GlowFireflyParticle(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite, float glowScale) {
            super(level, x, y, z, (Math.random() - 0.5) * 0.02, (Math.random() - 0.5) * 0.01, (Math.random() - 0.5) * 0.02, sprite);
            this.gravity = 0.0F;
            this.hasPhysics = false;
            this.lifetime = 80 + this.random.nextInt(70);
            this.glowScale = glowScale;
            this.baseSize = (0.035F + this.random.nextFloat() * 0.028F) * glowScale;
            this.quadSize = this.baseSize;

            float du = sprite.getU1() - sprite.getU0();
            float dv = sprite.getV1() - sprite.getV0();
            this.subU0 = sprite.getU0() + du * 0.35F;
            this.subU1 = this.subU0 + du * 0.18F;
            this.subV0 = sprite.getV0() + dv * 0.35F;
            this.subV1 = this.subV0 + dv * 0.18F;

            boolean gold = this.random.nextBoolean();
            this.rCol = gold ? 1.0F : 0.72F;
            this.gCol = gold ? 0.88F : 1.0F;
            this.bCol = 0.25F;
            this.phase = this.random.nextFloat() * 6.28F;
        }
        @Override protected float getU0() { return subU0; }
        @Override protected float getU1() { return subU1; }
        @Override protected float getV0() { return subV0; }
        @Override protected float getV1() { return subV1; }
        @Override public SingleQuadParticle.Layer getLayer() { return SingleQuadParticle.Layer.bySprite(this.sprite); }
        @Override public int getLightCoords(float pt) { return 0xF000F0; }
        @Override public void tick() {
            this.xo = this.x; this.yo = this.y; this.zo = this.z;
            if (this.age++ >= this.lifetime) { this.remove(); return; }
            float pulse = 0.35F + 0.65F * (0.5F + 0.5F * (float) Math.sin(this.age * 0.22 + this.phase));
            float fade = Math.min(1.0F, Math.min(this.age / 12.0F, (this.lifetime - this.age) / 14.0F));
            this.alpha = Math.min(1.0F, pulse * fade * (0.75F + 0.25F * glowScale));
            this.quadSize = this.baseSize * (0.8F + 0.4F * pulse);

            this.xd = (this.xd + (this.random.nextFloat() - 0.5F) * 0.005 + AmbientEffectsEngine.currentWindX() * 0.002) * 0.94;
            this.yd = (this.yd + (this.random.nextFloat() - 0.5F) * 0.004 + Math.sin(this.age * 0.14 + this.phase) * 0.002) * 0.92;
            this.zd = (this.zd + (this.random.nextFloat() - 0.5F) * 0.005 + AmbientEffectsEngine.currentWindZ() * 0.002) * 0.94;
            this.x += this.xd; this.y += this.yd; this.z += this.zd;
        }
    }

    public static final class FloatingMoteParticle extends SingleQuadParticle {
        private final float subU0, subU1, subV0, subV1, phase;
        private final boolean rise, emissive;

        public FloatingMoteParticle(ClientLevel level, double x, double y, double z,
                                    TextureAtlasSprite sprite, int rgb, float size, boolean rise, boolean emissive) {
            super(level, x, y, z, (Math.random() - 0.5) * 0.01, rise ? 0.025 : -0.003, (Math.random() - 0.5) * 0.01, sprite);
            this.gravity = 0.0F;
            this.hasPhysics = false;
            this.lifetime = 55 + this.random.nextInt(45);
            this.quadSize = size;

            float du = sprite.getU1() - sprite.getU0();
            float dv = sprite.getV1() - sprite.getV0();
            this.subU0 = sprite.getU0() + du * 0.35F;
            this.subU1 = this.subU0 + du * 0.18F;
            this.subV0 = sprite.getV0() + dv * 0.35F;
            this.subV1 = this.subV0 + dv * 0.18F;

            this.rCol = ((rgb >> 16) & 0xFF) / 255.0F;
            this.gCol = ((rgb >> 8) & 0xFF) / 255.0F;
            this.bCol = (rgb & 0xFF) / 255.0F;
            this.rise = rise;
            this.emissive = emissive;
            this.phase = this.random.nextFloat() * 6.28F;
        }
        @Override protected float getU0() { return subU0; }
        @Override protected float getU1() { return subU1; }
        @Override protected float getV0() { return subV0; }
        @Override protected float getV1() { return subV1; }
        @Override public SingleQuadParticle.Layer getLayer() { return SingleQuadParticle.Layer.bySprite(this.sprite); }
        @Override public int getLightCoords(float pt) { return emissive ? 0xF000F0 : super.getLightCoords(pt); }
        @Override public void tick() {
            this.xo = this.x; this.yo = this.y; this.zo = this.z;
            if (this.age++ >= this.lifetime) { this.remove(); return; }
            this.alpha = Math.min(0.70F, Math.min(this.age / 10.0F, (this.lifetime - this.age) / 14.0F));
            this.xd = (this.xd + AmbientEffectsEngine.currentWindX() * 0.004 + Math.sin(this.age * 0.1 + phase) * 0.0012) * 0.94;
            this.zd = (this.zd + AmbientEffectsEngine.currentWindZ() * 0.004 + Math.cos(this.age * 0.1 + phase) * 0.0012) * 0.94;
            this.yd = (this.yd + (rise ? 0.0012 : Math.sin(this.age * 0.15 + phase) * 0.0008)) * 0.96;
            this.x += this.xd; this.y += this.yd; this.z += this.zd;
        }
    }

    public static final class WaterBubbleParticle extends SingleQuadParticle {
        private final float subU0, subU1, subV0, subV1, phase;
        public WaterBubbleParticle(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
            super(level, x, y, z, (Math.random() - 0.5) * 0.02, 0.035 + Math.random() * 0.03, (Math.random() - 0.5) * 0.02, sprite);
            this.gravity = 0.0F;
            this.hasPhysics = false;
            this.lifetime = 26 + this.random.nextInt(18);
            this.quadSize = 0.035F + this.random.nextFloat() * 0.025F;
            float du = sprite.getU1() - sprite.getU0(), dv = sprite.getV1() - sprite.getV0();
            this.subU0 = sprite.getU0() + du * 0.30F; this.subU1 = this.subU0 + du * 0.25F;
            this.subV0 = sprite.getV0() + dv * 0.30F; this.subV1 = this.subV0 + dv * 0.25F;
            this.rCol = 0.85F; this.gCol = 0.96F; this.bCol = 1.0F; this.alpha = 0.85F;
            this.phase = this.random.nextFloat() * 6.28F;
        }
        @Override protected float getU0() { return subU0; }
        @Override protected float getU1() { return subU1; }
        @Override protected float getV0() { return subV0; }
        @Override protected float getV1() { return subV1; }
        @Override public SingleQuadParticle.Layer getLayer() { return SingleQuadParticle.Layer.bySprite(this.sprite); }
        @Override public void tick() {
            this.xo = this.x; this.yo = this.y; this.zo = this.z;
            if (this.age++ >= this.lifetime) { this.remove(); return; }
            this.x += Math.sin(this.age * 0.35 + phase) * 0.012 + this.xd;
            this.y += this.yd;
            this.z += Math.cos(this.age * 0.35 + phase) * 0.012 + this.zd;
            if (this.level.getFluidState(BlockPos.containing(this.x, this.y + 0.05, this.z)).isEmpty()) this.remove();
        }
    }
}