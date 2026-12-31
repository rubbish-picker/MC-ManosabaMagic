package com.rubbishpicker.manosabamagic.leia.client;

import com.rubbishpicker.manosabamagic.common.registry.ModBlocks;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.SimpleParticleType;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

public class LeiaGazeMarkerParticle extends TextureSheetParticle {
    private static final int BLOCK_LIGHT = 12;

    protected LeiaGazeMarkerParticle(ClientLevel level, double x, double y, double z,
            double xSpeed, double ySpeed, double zSpeed, SpriteSet sprites) {
        super(level, x, y, z, xSpeed, ySpeed, zSpeed);
        this.xd = xSpeed * 0.02D;
        this.yd = ySpeed * 0.02D;
        this.zd = zSpeed * 0.02D;
        this.friction = 0.94F;
        this.gravity = 0.0F;
        this.hasPhysics = false;
        this.lifetime = 18 + this.random.nextInt(8);
        this.quadSize = 0.13F + this.random.nextFloat() * 0.05F;
        this.rCol = 1.0F;
        this.gCol = 0.88F + this.random.nextFloat() * 0.08F;
        this.bCol = 0.05F;
        this.alpha = 0.82F;
        this.pickSprite(sprites);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public int getLightColor(float partialTick) {
        int base = super.getLightColor(partialTick);
        return LightTexture.pack(Math.max(BLOCK_LIGHT, LightTexture.block(base)), LightTexture.sky(base));
    }

    @Override
    public void tick() {
        super.tick();
        float life = 1.0F - (float) this.age / (float) this.lifetime;
        this.alpha = Math.max(0.0F, 0.82F * life);
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                double xSpeed, double ySpeed, double zSpeed) {
            return new LeiaGazeMarkerParticle(level, x, y, z, xSpeed, ySpeed, zSpeed, this.sprites);
        }
    }

    public static void onRegisterParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModBlocks.LEIA_GAZE_MARKER.get(), Provider::new);
    }
}
