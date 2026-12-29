import mchorse.bbs_mod.BBSModClient;
import com.mojang.renderpearl.api.GpuFormat;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawEntry;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparency;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.FluidForm;
import mchorse.bbs_mod.forms.renderers.FluidFormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.PixelReadScope;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureUploadState;
import mchorse.bbs_mod.rendering.soft.SoftBatch;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import net.irisshaders.iris.pipeline.programs.IrisProgram;

import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;

/** Reads actual fluid draws from the pack's entity target, not a preselected diagnostic target. */
public final class FluidShaderClientCheck implements BBSAddonMod
{
    private static final Link WHITE = Link.bbs("__fluid_check/white.png");
    private boolean started;
    private int frames;
    private int phase;

    private static final class Probe extends FluidFormRenderer
    {
        private Probe(FluidForm form)
        {
            super(form);
        }

        private void draw(FormRenderingContext context)
        {
            this.render3D(context);
        }
    }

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

    private static int[] draw(int mode, boolean queued, boolean picking)
    {
        return draw(mode, queued, picking, 0.6F);
    }

    private static int[] draw(int mode, boolean queued, boolean picking, float opacity)
    {
        TextureTarget caller = new TextureTarget("fluid caller", 128, 128, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        boolean pack = BBSRendering.isIrisShadersEnabled() && !picking;
        try (RenderPassState state = new RenderPassState(true))
        {
            BBSRendering.setProjectionMatrix(DepthConvention.ortho(new Matrix4f(), -2F, 2F, -2F, 2F, -10F, 10F), ProjectionType.ORTHOGRAPHIC);
            RenderSystem.getModelViewStack().pushMatrix().identity();
            try
            {
                Framebuffer.bindMinecraft(caller);
                int output = Framebuffer.getMinecraftId(caller);
                int[] viewport = {0, 0, 128, 128};
                if (pack)
                {
                    GlProgram shader = BBSShaders.program(RenderPipelines.ENTITY_TRANSLUCENT);
                    require(shader instanceof IrisProgram, "Fluid world program bypasses Iris");
                    try (ShaderDrawScope probe = new ShaderDrawScope(shader, new Matrix4f()))
                    {
                        output = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
                        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
                    }
                    GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, output);
                }
                GlStateManager._disableScissorTest();
                GlStateManager._colorMask(15);
                GL11.glColorMask(true, true, true, true);
                GlStateManager._depthMask(true);
                GL30.glClearBufferfv(GL30.GL_COLOR, 0, new float[] {0F, 0F, 0F, 0F});
                GL30.glClearBufferfv(GL30.GL_DEPTH, 0, new float[] {(float) DepthConvention.FARTHEST});
                /* The draw must choose the pack target itself; the old vanilla-only route writes into caller instead. */
                Framebuffer.bindMinecraft(caller);
                FluidForm form = new FluidForm();
                form.mode.set(mode);
                form.quality.set(0);
                form.width.set(2F);
                form.depth.set(2F);
                form.radius.set(0.8F);
                form.color.set(new Color().set(0.9F, 0.1F, 0.05F, opacity));
                form.texture.set(WHITE);
                FormRenderingContext context = new FormRenderingContext().set(null, new StubEntity(), new PoseStack(),
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0F);
                context.stack.rotate(Axis.XP.rotationDegrees(35F));
                if (picking)
                {
                    StencilMap map = new StencilMap();
                    map.objectIndex = 73;
                    map.increment = false;
                    context.stencilMap(map);
                }
                Probe renderer = new Probe(form);
                SoftTransparency soft = BBSModClient.getSoftTransparency();
                if (queued)
                {
                    /* Closing the scope draws what was queued, as an editor viewport does */
                    try (SoftTransparency.PreviewScope scope = soft.openPreview())
                    {
                        renderer.draw(context);
                    }
                }
                else
                {
                    /* While the queue is being flushed nothing is queued, so the fluid draws at once */
                    List<SoftBatch.Entry<SoftDrawEntry>> held = soft.getQueue().beginFlush();
                    try
                    {
                        renderer.draw(context);
                    }
                    finally
                    {
                        soft.getQueue().endFlush();
                        soft.getQueue().restore(held);
                    }
                }
                GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, output);
                GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
                ByteBuffer pixels = BufferUtils.createByteBuffer(viewport[2] * viewport[3] * 4);
                try (PixelReadScope read = new PixelReadScope())
                {
                    GL11.glReadPixels(0, 0, viewport[2], viewport[3], GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
                }
                int count = 0;
                int alpha = 0;
                int red = 0;
                for (int i = 0; i < viewport[2] * viewport[3]; i++)
                {
                    int r = Byte.toUnsignedInt(pixels.get(i * 4));
                    int g = Byte.toUnsignedInt(pixels.get(i * 4 + 1));
                    if (r > 16 && r > g * 2)
                    {
                        count++;
                        red = Math.max(red, r);
                        alpha = Math.max(alpha, Byte.toUnsignedInt(pixels.get(i * 4 + 3)));
                    }
                }
                return new int[] {count, red, alpha};
            }
            finally
            {
                RenderSystem.getModelViewStack().popMatrix();
            }
        }
        finally
        {
            caller.destroyBuffers();
        }
    }

    private static void check()
    {
        boolean world = BBSRendering.renderingWorld;
        try
        {
            BBSRendering.renderingWorld = true;
            whiteTexture();
            for (int mode : new int[] {0, 1, 2})
            {
                for (boolean queued : new boolean[] {false, true})
                {
                    int[] pixels = draw(mode, queued, false);
                    System.out.println("FLUID mode=" + mode + " queued=" + queued + " shaders="
                        + BBSRendering.isIrisShadersEnabled() + " pixels=" + Arrays.toString(pixels));
                    require(pixels[0] > 20, "Fluid vanished from the active render target");
                    if (!BBSRendering.isIrisShadersEnabled())
                    {
                        require(pixels[2] > 20 && pixels[2] < 250, "Fluid lost fractional alpha");
                    }
                }
                int[] picked = draw(mode, true, true);
                System.out.println("FLUID picking mode=" + mode + " pixels=" + Arrays.toString(picked));
                require(picked[0] > 20 && Math.abs(picked[1] - 73) <= 1, "Fluid picking ID was lost");
            }
            int[] dense = draw(0, true, false, 0.6F);
            int[] thin = draw(0, true, false, 0.3F);
            require(thin[0] > 20 && thin[1] < dense[1] - 10, "Fluid opacity did not affect the blended color");
            System.out.println("PASS: fluid surfaces, sphere, deferred draws, transparency and picking; shaders=" + BBSRendering.isIrisShadersEnabled());
        }
        finally
        {
            BBSRendering.renderingWorld = world;
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (!this.started && client.gui.overlay() == null)
            {
                require(client.gameDirectory.getName().equals("fluid-shader-run"), "Use a disposable fluid-shader-run directory");
                this.started = true;
                client.createWorldOpenFlows().createFreshLevel("fluid-shader-" + System.currentTimeMillis(),
                    new LevelSettings("Fluid shader", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true,
                        WorldDataConfiguration.DEFAULT),
                    new WorldOptions(1L, false, false), WorldPresets::createNormalWorldDimensions, client.gui.screen());
            }
            else if (this.phase == 1)
            {
                BBSRendering.toggleIrisShaders();
                this.phase = 2;
                this.frames = 0;
            }
            else if (this.phase == 3)
            {
                client.stop();
            }
        });
        LevelRenderEvents.AFTER_SOLID_FEATURES.register(context ->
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
