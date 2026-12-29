import mchorse.bbs_mod.BBSMod;
import com.mojang.renderpearl.api.GpuFormat;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryRenderer;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.PixelReadScope;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineFaceColors;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryColorMode;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.resources.packs.ExternalAssetsSourcePack;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import org.joml.Matrix4f;
import org.joml.Vector2f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Set;

import javax.imageio.ImageIO;

/** Checks actual shell colors and alpha clipping in a disposable world. */
public final class OutlineGeometryClientCheck implements BBSAddonMod
{
    private static final Link CLEAR = new Link("outline-check", "clear.png");
    private static final Link PARTIAL = new Link("outline-check", "partial.png");
    private boolean assets;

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

    private static int[] draw(ModelInstance instance, int tint, boolean masked, Link image)
    {
        TextureTarget caller = new TextureTarget("outline caller", 64, 64, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        boolean pack = BBSRendering.isIrisShadersEnabled();
        GlProgram program = pack ? BBSShaders.program(RenderPipelines.ENTITY_TRANSLUCENT_CULL) : BBSShaders.getOutlineGeometry();
        try (RenderPassState state = new RenderPassState(true))
        {
            BBSRendering.setProjectionMatrix(DepthConvention.ortho(new Matrix4f(), -1F, 1F, -1F, 1F, -10F, 10F), ProjectionType.ORTHOGRAPHIC);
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
                GlStateManager._colorMask(15);
                GlStateManager._depthMask(true);
                GL30.glClearBufferfv(GL30.GL_COLOR, 0, new float[] {0F, 0F, 0F, 0F});
                GL30.glClearBufferfv(GL30.GL_DEPTH, 0, new float[] {(float) DepthConvention.FARTHEST});
                Framebuffer.bindMinecraft(caller);
                OutlineGeometryStyle style = OutlineGeometryStyle.of(
                    tint, 1F, OutlineGeometryColorMode.SOLID,
                    OutlineFaceColors.DEFAULT, 1F, 1F, 0F, false, masked);
                OutlineGeometryTable table = new OutlineGeometryTable();
                table.contribute(style, Set.of(), true);
                OutlineGeometryRenderer.drawColor(instance, new PoseStack(), table, 1F,
                    LightTexture.FULL_BRIGHT, image);
                GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, output);
                GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
                ByteBuffer pixels = BufferUtils.createByteBuffer(64 * 64 * 4);
                try (PixelReadScope read = new PixelReadScope())
                {
                    GL11.glReadPixels(0, 0, 64, 64, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
                }
                int count = 0;
                int magenta = 0;
                int white = 0;
                int red = 0;
                for (int i = 0; i < 64 * 64; i++)
                {
                    int r = Byte.toUnsignedInt(pixels.get(i * 4));
                    int g = Byte.toUnsignedInt(pixels.get(i * 4 + 1));
                    int b = Byte.toUnsignedInt(pixels.get(i * 4 + 2));
                    if (r > 16 || g > 16 || b > 16) count++;
                    if (r > 32 && b > 32 && g < Math.min(r, b) / 2) magenta++;
                    if (r > 32 && g > r / 2 && b > r / 2) white++;
                    if (r > 32 && r > g * 2 && r > b * 2) red++;
                }
                return new int[] {count, magenta, white, red};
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

    private void check() throws Exception
    {
        if (!this.assets)
        {
            File folder = new File(Minecraft.getInstance().gameDirectory, "outline-fixture");
            require(folder.mkdirs() || folder.isDirectory(), "Fixture assets directory could not be created");
            ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB), "png", new File(folder, "clear.png"));
            BufferedImage partial = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 64; y++)
            {
                for (int x = 0; x < 64; x++)
                {
                    if (x % 8 < 4) partial.setRGB(x, y, 0xFFFFFFFF);
                }
            }
            ImageIO.write(partial, "png", new File(folder, "partial.png"));
            BBSMod.getProvider().register(new ExternalAssetsSourcePack("outline-check", folder));
            this.assets = true;
        }
        Field white = Class.forName("mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryPaint").getDeclaredField("WHITE");
        white.setAccessible(true);
        Identifier whiteId = (Identifier) white.get(null);
        require(Minecraft.getInstance().getResourceManager().getResource(whiteId).isPresent(), "Outline white texture is missing");
        MolangParser parser = new MolangParser();
        Model model = new Model(parser);
        ModelGroup group = new ModelGroup("cube");
        ModelCube cube = new ModelCube();
        cube.origin.set(-6F, -6F, -6F);
        cube.size.set(12F, 12F, 12F);
        cube.setupBoxUV(new Vector2f(), false);
        cube.generateQuads(64, 64);
        group.cubes.add(cube);
        model.topGroups.add(group);
        model.textureWidth = 64;
        model.textureHeight = 64;
        model.initialize();
        ModelInstance instance = new ModelInstance("outline-check", model,
            new Animations(parser), CLEAR);
        try
        {
            int[] whitePixels = draw(instance, 0xFFFFFFFF, false, CLEAR);
            int[] redPixels = draw(instance, 0xFFFF0000, false, CLEAR);
            int[] transparent = draw(instance, 0xFFFFFFFF, true, CLEAR);
            int[] partial = draw(instance, 0xFFFFFFFF, true, PARTIAL);
            System.out.println("OUTLINE shaders=" + BBSRendering.isIrisShadersEnabled() + " white=" + Arrays.toString(whitePixels)
                + " red=" + Arrays.toString(redPixels) + " transparent=" + Arrays.toString(transparent) + " partial=" + Arrays.toString(partial));
            require(whitePixels[0] > 100 && whitePixels[2] > 100 && whitePixels[1] == 0, "White outline is missing or magenta");
            require(redPixels[0] > 100 && redPixels[3] > 100, "Outline tint was not preserved");
            require(transparent[0] == 0, "Outline ignored transparent texels");
            require(partial[0] > 0 && partial[0] < whitePixels[0] && partial[1] == 0, "Partial silhouette lost its transparent holes or outline color");
            System.out.println("PASS: geometry outline white fallback, tint and transparent silhouette; shaders=" + BBSRendering.isIrisShadersEnabled());
        }
        finally
        {
            instance.delete();
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (!this.started && client.gui.overlay() == null)
            {
                require(client.gameDirectory.getName().equals("outline-geometry-run"), "Use a disposable outline-geometry-run directory");
                this.started = true;
                client.createWorldOpenFlows().createFreshLevel("outline-geometry-" + System.currentTimeMillis(),
                    new LevelSettings("Outline geometry", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true,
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
                this.check();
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
