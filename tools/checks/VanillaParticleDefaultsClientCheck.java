import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.forms.particles.VanillaParticleEffects;
import mchorse.bbs_mod.forms.particles.VanillaParticleEmitter;
import mchorse.bbs_mod.forms.particles.VanillaParticlePreviewRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.PixelReadScope;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.utils.colors.Color;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.DragonBreathParticleEffect;
import net.minecraft.particle.EffectParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.util.Identifier;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;
import net.minecraft.world.rule.GameRules;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3d;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.ProjectionType;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.util.List;

/** Parameter defaults, real emitter births and isolated native preview draws. */
public final class VanillaParticleDefaultsClientCheck implements BBSAddonMod
{
    private boolean started;
    private int frames;
    private int phase;

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static ParticleSettings settings(String particle, String arguments)
    {
        ParticleSettings settings = new ParticleSettings();
        settings.particle = Identifier.ofVanilla(particle);
        settings.arguments = arguments;

        return settings;
    }

    private static void arguments()
    {
        for (String name : List.of("instant_effect", "effect", "dragon_breath", "flash", "tinted_leaves", "block_crumble",
            "flame", "dust", "dust_color_transition", "entity_effect", "sculk_charge", "shriek", "item", "block", "block_marker", "falling_dust", "dust_pillar"))
        {
            require(VanillaParticleEffects.resolve(settings(name, "")) != null, "Missing default for " + name);
        }
        EffectParticleEffect instant = (EffectParticleEffect) VanillaParticleEffects.resolve(settings("instant_effect", ""));
        require(instant.getType() == ParticleTypes.INSTANT_EFFECT && instant.getPower() == 1F, "Wrong instant-effect defaults");
        EffectParticleEffect custom = (EffectParticleEffect) VanillaParticleEffects.resolve(settings("instant_effect", "{\"color\":16711680,\"power\":0.5}"));
        require(custom != null && custom.getPower() == 0.5F && custom.getRed() == 1F && custom.getGreen() == 0F,
            "Explicit effect arguments were replaced by defaults");
        DragonBreathParticleEffect dragon = (DragonBreathParticleEffect) VanillaParticleEffects.resolve(settings("dragon_breath", "{\"power\":0.25}"));
        require(dragon != null && dragon.getPower() == 0.25F, "Explicit dragon-breath power was lost");
        BlockStateParticleEffect block = (BlockStateParticleEffect) VanillaParticleEffects.resolve(settings("block_crumble", "minecraft:gold_block"));
        require(block != null && block.getBlockState().isOf(Blocks.GOLD_BLOCK), "Block-crumble block alias failed");
        require(VanillaParticleEffects.resolve(settings("instant_effect", "{\"power\":\"invalid\"}")) == null, "Invalid explicit arguments were silently replaced");
        require(VanillaParticleEffects.resolve(settings("instant_effect", "{")) == null, "Malformed JSON was accepted");
        require(VanillaParticleEffects.resolve(settings("not_a_particle", "")) == null, "Unknown particle was accepted");
        require(VanillaParticleEffects.resolve(settings("trail", "")) == null, "Invented a target for a trail particle");
        require(VanillaParticleEffects.resolve(settings("vibration", "")) == null, "Invented a vibration destination");
        System.out.println("PASS: particle defaults, explicit parameters, block aliases and invalid-argument handling");
    }

    private static void preview(List<Particle> particles, String name)
    {
        net.minecraft.client.gl.Framebuffer target = MinecraftClient.getInstance().getFramebuffer();
        try (RenderPassState state = new RenderPassState(true))
        {
            Matrix4f projection = new Matrix4f().setOrtho(-1F, 1F, -1F, 1F, 0.01F, 10F);
            BBSRendering.setProjectionMatrix(projection, ProjectionType.ORTHOGRAPHIC);
            Framebuffer.bindMinecraft(target);
            GlStateManager._disableScissorTest();
            GlStateManager._depthMask(true);
            GlStateManager._colorMask(true, true, true, true);
            GL11.glColorMask(true, true, true, true);
            GL30.glClearBufferfv(GL30.GL_COLOR, 0, new float[] {0F, 0F, 0F, 0F});
            GL30.glClearBufferfv(GL30.GL_DEPTH, 0, new float[] {1F});
            FormRenderingContext context = new FormRenderingContext().set(null, new StubEntity(), new MatrixStack(),
                LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, 0F);
            context.modelRenderer = true;
            context.camera.projection.set(projection);
            BBSRendering.renderOffscreen(() -> new VanillaParticlePreviewRenderer().render(particles, context, 0.5F));
            Framebuffer.bindMinecraft(target);
            ByteBuffer pixels = BufferUtils.createByteBuffer(target.textureWidth * target.textureHeight * 4);
            try (PixelReadScope read = new PixelReadScope())
            {
                GL11.glReadPixels(0, 0, target.textureWidth, target.textureHeight, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            }
            int visible = 0;
            for (int i = 0; i < target.textureWidth * target.textureHeight; i++)
            {
                if (Byte.toUnsignedInt(pixels.get(i * 4 + 3)) > 0)
                {
                    visible++;
                }
            }
            require(visible > 0, "No visible preview pixels for " + name);
            System.out.println("PARTICLE " + name + " previewPixels=" + visible);
        }
    }

    private static void emission(String name)
    {
        VanillaParticleForm form = new VanillaParticleForm();
        form.settings.set(settings(name, ""));
        form.count.set(4);
        form.frequency.set(1);
        form.velocity.set(0F);
        form.colored.set(true);
        form.color.set(new Color().set(0.75F, 1F, 0.1F, 1F));
        VanillaParticleEmitter world = new VanillaParticleEmitter(form);
        VanillaParticleEmitter editor = new VanillaParticleEmitter(form, true);
        Vector3d position = new Vector3d(0D, 0D, -3D);
        try
        {
            world.synchronize(position, new Matrix3f(), Float.NaN, 0F);
            world.tick();
            require(world.getParticles().size() == 4, "World emitter produced no particles for " + name);
            editor.synchronize(position, new Matrix3f(), 1F, 0F);
            require(!editor.getParticles().isEmpty(), "Editor emitter produced no particles for " + name);
            require(editor.getParticles().stream().anyMatch(Particle::isAlive), "Editor particles immediately died for " + name);
            preview(editor.getParticles(), name);
            System.out.println("PASS: world and editor emit " + name + "; shaders=" + BBSRendering.isIrisShadersEnabled());
        }
        finally
        {
            world.clear();
            editor.clear();
        }
    }

    private static void check()
    {
        arguments();
        for (String name : List.of("instant_effect", "effect", "dragon_breath", "flash", "tinted_leaves", "block_crumble"))
        {
            emission(name);
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (!this.started && client.getOverlay() == null)
            {
                require(client.runDirectory.getName().equals("particle-defaults-run"), "Use a disposable particle-defaults-run directory");
                this.started = true;
                client.createIntegratedServerLoader().createAndStart("particle-defaults-" + System.currentTimeMillis(),
                    new LevelInfo("Particle defaults", GameMode.CREATIVE, false, Difficulty.PEACEFUL, true,
                        new GameRules(FeatureFlags.DEFAULT_ENABLED_FEATURES), DataConfiguration.SAFE_MODE),
                    new GeneratorOptions(1L, false, false), WorldPresets::createDemoOptions, client.currentScreen);
            }
            else if (this.phase == 1)
            {
                BBSRendering.toggleIrisShaders();
                this.phase = 2;
                this.frames = 0;
            }
            else if (this.phase == 3)
            {
                client.scheduleStop();
            }
        });
        WorldRenderEvents.AFTER_ENTITIES.register(context ->
        {
            if (++this.frames < 90 || this.phase == 1 || this.phase == 3)
            {
                return;
            }
            try (RenderPassState state = new RenderPassState(true))
            {
                check();
                this.phase = this.phase == 0 ? 1 : 3;
            }
            catch (Throwable failure)
            {
                failure.printStackTrace();
                this.phase = 3;
            }
        });
    }
}
