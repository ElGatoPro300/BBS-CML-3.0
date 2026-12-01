import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.glint.render.GlintAlphaMask;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.PixelReadScope;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureUploadState;
import mchorse.bbs_mod.modifiers.glint.GlintBlend;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintMapping;
import mchorse.bbs_mod.modifiers.glint.GlintStyle;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;
import net.minecraft.world.rule.GameRules;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.util.Set;

/** Checks glint coverage against a half-transparent skin with and without Iris. */
public final class GlintMaskClientCheck implements BBSAddonMod
{
    private static final Link WHITE = Link.bbs("__fluid_check/white.png");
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

    private static void whiteTexture()
    {
        try (TextureUploadState state = new TextureUploadState())
        {
            Texture texture = BBSModClient.getTextures().createTexture(WHITE);
            texture.bind();
            Pixels pixels = Pixels.fromSize(4, 4);
            for (int x = 0; x < 4; x++)
            {
                for (int y = 0; y < 4; y++)
                {
                    pixels.setColor(x, y, Color.white());
                }
            }
            pixels.rewindBuffer();
            texture.uploadTexture(pixels);
        }
    }

    private static void check()
    {
        whiteTexture();
        Texture mask;
        try (TextureUploadState upload = new TextureUploadState())
        {
            Pixels pixels = Pixels.fromSize(4, 4);
            for (int y = 0; y < 4; y++)
            {
                for (int x = 0; x < 4; x++)
                {
                    pixels.setColor(x, y, new Color().set(1F, 1F, 1F, x < 2 ? 0F : 1F));
                }
            }
            pixels.rewindBuffer();
            mask = Texture.textureFromPixels(pixels, GL11.GL_NEAREST);
        }
        float[] positions = {-0.8F,-0.8F,0F, 0.8F,-0.8F,0F, 0.8F,0.8F,0F, -0.8F,-0.8F,0F, 0.8F,0.8F,0F, -0.8F,0.8F,0F};
        float[] normals = {0F,0F,1F, 0F,0F,1F, 0F,0F,1F, 0F,0F,1F, 0F,0F,1F, 0F,0F,1F};
        float[] uv = {0F,0F, 1F,0F, 1F,1F, 0F,0F, 1F,1F, 0F,1F};
        ModelVAO mesh = new ModelVAO(new ModelVAOData(positions, normals, new float[24], uv));
        try
        {
            for (GlintMapping mapping : GlintMapping.values())
            {
                drawGlint(mesh, mask.id, mapping);
            }
            System.out.println("PASS: glint cuts transparent texels in UV and Form mappings; shaders=" + BBSRendering.isIrisShadersEnabled());
        }
        finally
        {
            mesh.delete();
            mask.delete();
        }
    }

    private static void drawGlint(ModelVAO mesh, int mask,
        GlintMapping mapping)
    {
        SimpleFramebuffer caller = new SimpleFramebuffer("glint caller", 64, 64, true);
        boolean pack = BBSRendering.isIrisShadersEnabled();
        ShaderProgram program = pack ? BBSRendering.getImmediateProgram(RenderPipelines.GLINT) : BBSShaders.getEnchantGlint();
        require(!pack || GlintAlphaMask.supports(program), "Iris glint alpha-mask patch is missing");
        try (RenderPassState state = new RenderPassState(true))
        {
            BBSRendering.setProjectionMatrix(new Matrix4f().setOrtho(-1F, 1F, -1F, 1F, -10F, 10F), ProjectionType.ORTHOGRAPHIC);
            RenderSystem.getModelViewStack().pushMatrix().identity();
            try
            {
                Framebuffer.bindMinecraft(caller);
                int output = Framebuffer.getMinecraftId(caller);
                if (pack)
                {
                    try (ShaderDrawScope probe = new ShaderDrawScope(program, new Matrix4f()))
                    {
                        output = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
                    }
                }
                GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, output);
                GlStateManager._disableScissorTest();
                GlStateManager._colorMask(true, true, true, true);
                GlStateManager._depthMask(true);
                GL30.glClearBufferfv(GL30.GL_COLOR, 0, new float[] {0F, 0F, 0F, 0F});
                GL30.glClearBufferfv(GL30.GL_DEPTH, 0, new float[] {1F});
                Framebuffer.bindMinecraft(caller);
                GlintStyle style = new GlintStyle(
                    1F, 0F, 1F, 0F, 0F, 0xFFFFFFFF, 0F, false, 0F, true, 0F, 1F,
                    GlintBlend.VANILLA, mapping, WHITE);
                GlintTable table = new GlintTable();
                table.contribute(style, Set.of(), true, false);
                MatrixStack stack = new MatrixStack();
                GlintModelPass.withModelMask(() ->
                    GlintModelPass.render(table, 0.5F,
                        GlintFamily.ENTITY, null, stack, mask,
                        LightmapTextureManager.MAX_LIGHT_COORDINATE, (selected, color, light) ->
                            ModelVAORenderer.render(selected.get(), mesh, stack, color.r, color.g, color.b, color.a, light, OverlayTexture.DEFAULT_UV)));
                GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, output);
                GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
                ByteBuffer pixels = BufferUtils.createByteBuffer(64 * 64 * 4);
                try (PixelReadScope read = new PixelReadScope())
                {
                    GL11.glReadPixels(0, 0, 64, 64, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
                }
                int left = 0;
                int right = 0;
                for (int y = 12; y < 52; y++)
                {
                    for (int x = 12; x < 52; x++)
                    {
                        int i = (y * 64 + x) * 4;
                        if (Byte.toUnsignedInt(pixels.get(i)) > 16)
                        {
                            if (x < 28) left++;
                            if (x > 36) right++;
                        }
                    }
                }
                System.out.println("GLINT mapping=" + mapping + " shaders=" + pack + " transparent=" + left + " opaque=" + right);
                require(left == 0 && right > 100, "Glint alpha mask did not match the skin");
            }
            finally
            {
                RenderSystem.getModelViewStack().popMatrix();
            }
        }
        finally
        {
            caller.delete();
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (!this.started && client.getOverlay() == null)
            {
                require(client.runDirectory.getName().equals("glint-mask-run"), "Use a disposable glint-mask-run directory");
                this.started = true;
                client.createIntegratedServerLoader().createAndStart("glint-mask-" + System.currentTimeMillis(),
                    new LevelInfo("Fluid shader", GameMode.CREATIVE, false, Difficulty.PEACEFUL, true,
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
