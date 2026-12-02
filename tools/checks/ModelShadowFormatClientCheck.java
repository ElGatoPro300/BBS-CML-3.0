import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureUploadState;
import mchorse.bbs_mod.utils.iris.IrisUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;
import net.minecraft.world.rule.GameRules;

import net.irisshaders.iris.shadows.ShadowRenderer;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;

/** Resolves real Iris shadow aliases and checks alpha-tested VAO depth in a disposable world. */
public final class ModelShadowFormatClientCheck implements BBSAddonMod
{
    private boolean started;
    private int frames;
    private int phase;

    private static void require(boolean value, String message)
    {
        if (!value)
        {
            throw new AssertionError(message);
        }
    }

    private static Texture alphaTexture()
    {
        try (TextureUploadState state = new TextureUploadState())
        {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            Texture texture = new Texture();
            ByteBuffer pixels = BufferUtils.createByteBuffer(4 * 4 * 4);

            for (int y = 0; y < 4; y++)
            {
                for (int x = 0; x < 4; x++)
                {
                    pixels.put((byte) 255).put((byte) 255).put((byte) 255);
                    pixels.put((byte) (x > 0 && x < 3 && y > 0 && y < 3 ? 255 : 0));
                }
            }

            pixels.flip();
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 4, 4, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            texture.setFilter(GL11.GL_NEAREST);
            texture.setParameter(GL20.GL_TEXTURE_MAX_LEVEL, 0);

            return texture;
        }
    }

    private static void checkDepth(ShaderProgram shader)
    {
        Texture texture = alphaTexture();
        SimpleFramebuffer target = new SimpleFramebuffer("shadow format check", 32, 32, true);
        ModelVAO vao = new ModelVAO(new ModelVAOData(
            new float[] {-0.8F, -0.8F, 0F, 0.8F, -0.8F, 0F, 0F, 0.8F, 0F},
            new float[] {0F, 0F, 1F, 0F, 0F, 1F, 0F, 0F, 1F},
            new float[] {1F, 0F, 0F, 1F, 1F, 0F, 0F, 1F, 1F, 0F, 0F, 1F},
            new float[] {0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F}));

        try
        {
            ShaderDrawScope.setShaderTexture(0, texture.id);
            BBSRendering.setProjectionMatrix(new Matrix4f(), ProjectionType.ORTHOGRAPHIC);
            RenderSystem.getModelViewStack().pushMatrix();
            RenderSystem.getModelViewStack().identity();
            try (ShaderDrawScope scope = new ShaderDrawScope(shader, new Matrix4f()))
            {
                /* Iris setup binds its own shadow target; select the fixture after that setup. */
                Framebuffer.bindMinecraft(target);
                GlStateManager._viewport(0, 0, 32, 32);
                GlStateManager._disableScissorTest();
                GlStateManager._disableCull();
                GlStateManager._enableDepthTest();
                GlStateManager._depthMask(true);
                GlStateManager._depthFunc(GL11.GL_LEQUAL);
                GL11.glClearDepth(1D);
                GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
                ModelVAORenderer.setupUniforms(new MatrixStack(), shader);
                vao.render(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, 1F, 1F, 1F, 1F, 0, 0);
            }
            finally
            {
                RenderSystem.getModelViewStack().popMatrix();
            }
            Framebuffer.bindMinecraft(target);
            FloatBuffer depth = BufferUtils.createFloatBuffer(1);
            GL11.glReadPixels(16, 16, 1, 1, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, depth);
            System.out.println("MODEL_SHADOW centerDepth=" + depth.get(0));
            require(depth.get(0) < 0.999F, "Opaque texture center did not write shadow depth");
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "OpenGL error while drawing the shadow VAO");
        }
        finally
        {
            vao.delete();
            target.delete();
            texture.delete();
        }
    }

    private static void checkShadow()
    {
        boolean shadow = ShadowRenderer.ACTIVE;
        boolean override = IrisUtils.shouldOverrideShaders();
        require(override, "Iris world shader overrides are not active");

        try (RenderPassState state = new RenderPassState(true))
        {
            ShadowRenderer.ACTIVE = true;
            ShaderProgram entity = IrisUtils.getEntityProgram();
            ShaderProgram item = IrisUtils.getProgram(RenderPipelines.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL);
            require(entity != null && entity != ShaderProgram.INVALID, "Iris entity shadow program missing");
            require(entity == item, "Entity and item did not resolve to the shared Iris shadow program");
            require(BBSShaders.modelPipeline.getVertexFormat().getElements().containsAll(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL.getElements()),
                "Retained model entity layout changed");
            checkDepth(entity);
            System.out.println("PASS: Iris entity shadow retains entity attributes and writes alpha-tested depth");
        }
        finally
        {
            ShadowRenderer.ACTIVE = shadow;
            IrisUtils.setMainBound(override);
        }
    }

    private static void checkVanilla()
    {
        require(!BBSRendering.isIrisShadersEnabled(), "Expected shaders disabled");
        require(BBSShaders.modelPipeline.getVertexFormat().getElements().containsAll(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL.getElements()),
            "Vanilla model entity layout changed");
        require(BBSShaders.enchantGlintPipeline.getVertexFormat().getElements().containsAll(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL.getElements()),
            "BBS glint lost the entity attributes carrying limb alpha");
        System.out.println("PASS: vanilla model and BBS glint retain entity attributes");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (!this.started && client.getOverlay() == null)
            {
                require(client.runDirectory.getName().equals("model-shadow-run"), "Use a disposable model-shadow-run client directory");
                this.started = true;
                client.createIntegratedServerLoader().createAndStart("model-shadow-fixture-" + System.currentTimeMillis(),
                    new LevelInfo("model-shadow-fixture", GameMode.CREATIVE, false, Difficulty.PEACEFUL,
                        true, new GameRules(FeatureFlags.DEFAULT_ENABLED_FEATURES), DataConfiguration.SAFE_MODE),
                    new GeneratorOptions(1L, false, false), WorldPresets::createDemoOptions, client.currentScreen);
            }
            else if (this.phase == 1)
            {
                BBSRendering.toggleIrisShaders();
                this.phase = 2;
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

            try
            {
                if (this.phase == 0)
                {
                    checkShadow();
                    this.phase = 1;
                }
                else
                {
                    checkVanilla();
                    this.phase = 3;
                }
            }
            catch (Throwable failure)
            {
                failure.printStackTrace();
                this.phase = 3;
            }
        });
    }
}
