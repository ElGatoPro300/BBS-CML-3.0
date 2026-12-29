import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.CubicVAORenderer;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.glint.render.GlintAlphaMask;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.PixelReadScope;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureUploadState;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.modifiers.glint.GlintBlend;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintMapping;
import mchorse.bbs_mod.modifiers.glint.GlintStyle;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import org.joml.Matrix4f;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.blaze3d.ProjectionType;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.util.Set;

/** Checks glint coverage against a half-transparent skin with and without Iris. */
public final class Merge262GlintClientCheck implements BBSAddonMod
{
    private static final Link WHITE = Link.bbs("__fluid_check/white.png");
    private static final Link PATTERN = Link.bbs("__glint_check/bands.png");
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

    private static void patternTexture()
    {
        try (TextureUploadState state = new TextureUploadState())
        {
            Texture texture = BBSModClient.getTextures().createTexture(PATTERN);
            texture.bind();
            Pixels pixels = Pixels.fromSize(64, 64);
            for (int y = 0; y < 64; y++)
            {
                for (int x = 0; x < 64; x++)
                {
                    float value = (x % 8) < 4 ? 1F : 0F;
                    pixels.setColor(x, y, new Color().set(value, value, value, 1F));
                }
            }
            pixels.rewindBuffer();
            texture.uploadTexture(pixels);
        }
    }

    private static void check()
    {
        for (Identifier image : new Identifier[] {
            ItemFeatureRenderer.ENCHANTED_GLINT_ARMOR, ItemFeatureRenderer.ENCHANTED_GLINT_ITEM})
        {
            require(Minecraft.getInstance().getResourceManager().getResource(image).isPresent(), "Missing native glint image: " + image);
            int texture = ShaderDrawScope.getTextureGlId(image);
            GlStateManager._bindTexture(texture);
            int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            require(width == 128, "Native glint resolved to the missing texture: " + image + " width=" + width);
            System.out.println("PASS: native glint resource " + image + " width=" + width);
        }
        whiteTexture();
        patternTexture();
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
                drawGlint(mesh, mask.id, mapping, false, false);
                drawGlint(mesh, mask.id, mapping, false, true);
                drawGlint(mesh, mask.id, mapping, true, false);
                drawGlint(mesh, mask.id, mapping, true, true);
            }
            drawGlint(mesh, mask.id, GlintMapping.FORM, false, false, true);
            drawGlint(mesh, mask.id, GlintMapping.FORM, true, false, true);
            System.out.println("PASS: glint cuts transparent texels in UV and Form mappings; shaders=" + BBSRendering.isIrisShadersEnabled());
        }
        finally
        {
            mesh.delete();
            mask.delete();
        }
    }

    private static void drawGlint(ModelVAO mesh, int mask,
        GlintMapping mapping, boolean shared, boolean pattern)
    {
        drawGlint(mesh, mask, mapping, shared, pattern, false);
    }

    private static void drawGlint(ModelVAO mesh, int mask,
        GlintMapping mapping, boolean shared, boolean pattern, boolean nativeTexture)
    {
        TextureTarget caller = new TextureTarget("glint caller", 64, 64, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        boolean pack = BBSRendering.isIrisShadersEnabled();
        GlProgram program = pack ? BBSRendering.getImmediateProgram(RenderPipelines.GLINT) : BBSShaders.getEnchantGlint();
        if (pack && !GlintAlphaMask.supports(program))
        {
            IntBuffer shaders = BufferUtils.createIntBuffer(16);
            GL20.glGetAttachedShaders(program.getProgramId(), null, shaders);
            for (int i = 0; i < shaders.limit(); i++)
            {
                int shader = shaders.get(i);
                if (shader == 0) continue;
                try
                {
                    Files.writeString(Minecraft.getInstance().gameDirectory.toPath().resolve("debug-glint-" + shader + ".glsl"),
                        GL20.glGetShaderSource(shader));
                }
                catch (IOException failure) { throw new RuntimeException(failure); }
            }
        }
        require(!pack || GlintAlphaMask.supports(program), "Iris glint alpha-mask patch is missing");
        try (RenderPassState state = new RenderPassState(true))
        {
            BBSRendering.setProjectionMatrix(DepthConvention.ortho(new Matrix4f(),-1F, 1F, -1F, 1F, -10F, 10F), ProjectionType.ORTHOGRAPHIC);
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
                GlintStyle style = new GlintStyle(
                    1F, 0F, 1F, 0F, 0F, 0xFFFFFFFF, 0F, false, 0F, true, 0F, 1F,
                    GlintBlend.VANILLA, mapping, nativeTexture ? null : pattern ? PATTERN : WHITE);
                GlintTable table = new GlintTable();
                table.contribute(style, Set.of(), true, false);
                PoseStack stack = new PoseStack();
                GlintModelPass.withModelMask(() ->
                    GlintModelPass.render(table, 0.5F,
                        GlintFamily.ENTITY, null, stack, mask,
                        LightTexture.FULL_BRIGHT, (selected, color, light) -> drawMesh(selected.get(), mesh, stack, color, light, shared)));
                GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, output);
                GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
                ByteBuffer pixels = BufferUtils.createByteBuffer(64 * 64 * 4);
                try (PixelReadScope read = new PixelReadScope())
                {
                    GL11.glReadPixels(0, 0, 64, 64, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
                }
                int left = 0;
                int right = 0;
                int minimum = 255;
                int maximum = 0;
                for (int y = 12; y < 52; y++)
                {
                    for (int x = 12; x < 52; x++)
                    {
                        int i = (y * 64 + x) * 4;
                        if (x > 36)
                        {
                            int red = Byte.toUnsignedInt(pixels.get(i));
                            minimum = Math.min(minimum, red);
                            maximum = Math.max(maximum, red);
                        }
                        if (Byte.toUnsignedInt(pixels.get(i)) > 16)
                        {
                            if (x < 28) left++;
                            if (x > 36) right++;
                        }
                    }
                }
                System.out.println("GLINT mapping=" + mapping + " shared=" + shared + " native=" + nativeTexture + " pattern=" + pattern + " shaders=" + pack + " transparent=" + left + " opaque=" + right);
                require(left == 0 && (nativeTexture ? maximum > 0 : right > 100), "Glint alpha mask did not match the skin");
                require(!nativeTexture || maximum - minimum > 3, "Native glint bands collapsed: " + minimum + "/" + maximum);
                require(!pattern || maximum - minimum > 16 && minimum < 8, "Glint bands collapsed into a uniform tint");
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

    private static void drawMesh(GlProgram program, ModelVAO mesh, PoseStack stack, Color color, int light, boolean shared)
    {
        if (!shared)
        {
            ModelVAORenderer.render(program, mesh, stack, color.r, color.g, color.b, color.a, light, OverlayTexture.NO_OVERLAY);
            return;
        }
        MolangParser parser = new MolangParser();
        Model model = new Model(parser);
        ModelGroup group = new ModelGroup("glint-check");
        ModelInstance instance = new ModelInstance("glint-check", model,
            new Animations(parser), WHITE);
        instance.getVaos().put(group, mesh);
        CubicVAORenderer renderer = new CubicVAORenderer(
            program, instance, light, OverlayTexture.NO_OVERLAY, null, null);
        renderer.setColor(color.r, color.g, color.b, color.a);
        try (ShaderDrawScope scope = new ShaderDrawScope(program, new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.last().pose())))
        {
            renderer.setDrawScope(scope);
            renderer.renderGroup(null, stack, group, model);
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (!this.started && client.gui.overlay() == null)
            {
                require(client.gameDirectory.getName().equals("glint-mask-run"), "Use a disposable glint-mask-run directory");
                this.started = true;
                client.createWorldOpenFlows().createFreshLevel("glint-mask-" + System.currentTimeMillis(),
                    new LevelSettings("Merge fixture", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT),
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
