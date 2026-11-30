import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureUploadState;
import mchorse.bbs_mod.utils.iris.IrisUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

import net.irisshaders.iris.shadows.ShadowRenderer;

import org.joml.Matrix4f;

import com.mojang.blaze3d.platform.GlStateManager;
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
        SimpleFramebuffer target = new SimpleFramebuffer(32, 32, true);
        ModelVAO vao = new ModelVAO(new ModelVAOData(
            new float[] {-0.8F, -0.8F, 0F, 0.8F, -0.8F, 0F, 0F, 0.8F, 0F},
            new float[] {0F, 0F, 1F, 0F, 0F, 1F, 0F, 0F, 1F},
            new float[] {1F, 0F, 0F, 1F, 1F, 0F, 0F, 1F, 1F, 0F, 0F, 1F},
            new float[] {0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F}));

        try
        {
            RenderSystem.setShaderTexture(0, texture.id);
            shader.initializeUniforms(VertexFormat.DrawMode.TRIANGLES, new Matrix4f(), new Matrix4f(), MinecraftClient.getInstance().getWindow());
            shader.bind();
            target.beginWrite(true);
            RenderSystem.disableScissor();
            RenderSystem.disableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            GL11.glClearDepth(1D);
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
            GL20.glVertexAttrib2f(2, 0F, 0F);
            vao.render(BBSShaders.formatOf(shader), 1F, 1F, 1F, 1F, 0, 0);
            FloatBuffer depth = BufferUtils.createFloatBuffer(1);
            GL11.glReadPixels(16, 16, 1, 1, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, depth);
            System.out.println("MODEL_SHADOW centerDepth=" + depth.get(0));
            require(depth.get(0) < 0.999F, "Opaque texture center did not write shadow depth");
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "OpenGL error while drawing the shadow VAO");
        }
        finally
        {
            shader.unbind();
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
            require(BBSShaders.isPositionTextureProgram(BBSShaders.program(ShaderProgramKeys.RENDERTYPE_GLINT)), "Iris world glint layout changed");
            require(!BBSShaders.isPositionTextureProgram(BBSShaders.program(ShaderProgramKeys.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL)), "Iris world entity layout changed");
            System.out.println("PASS: Iris world entity and glint formats preserved");
            ShadowRenderer.ACTIVE = true;
            ShaderProgram entity = BBSShaders.program(ShaderProgramKeys.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL);
            ShaderProgram glint = BBSShaders.program(ShaderProgramKeys.RENDERTYPE_GLINT);
            require(entity == glint, "Fixture did not reproduce the shared Iris shadow program");
            System.out.println("MODEL_SHADOW sharedProgram=true positionTexture=" + BBSShaders.isPositionTextureProgram(entity));
            checkDepth(entity);
            require(!BBSShaders.isPositionTextureProgram(entity), "Entity shadow was mistaken for a position/texture glint draw");
            require(BBSShaders.formatOf(entity) == VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, "Entity shadow layout lost");
            require(BBSShaders.isPositionTextureProgram(BBSShaders.program(ShaderProgramKeys.POSITION_TEX)), "Plain textured shadow layout lost");
            require(BBSShaders.formatOf(BBSShaders.program(ShaderProgramKeys.POSITION_TEX_COLOR)) == VertexFormats.POSITION_TEXTURE_COLOR, "Colored textured shadow layout lost");
            System.out.println("PASS: Iris entity shadow keeps entity attributes and writes alpha-tested depth");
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
        require(BBSShaders.isPositionTextureProgram(BBSShaders.program(ShaderProgramKeys.RENDERTYPE_GLINT)), "Vanilla glint layout changed");
        require(BBSShaders.isPositionTextureProgram(BBSShaders.program(ShaderProgramKeys.RENDERTYPE_ARMOR_ENTITY_GLINT)), "Armor glint layout changed");
        require(!BBSShaders.isPositionTextureProgram(BBSShaders.program(ShaderProgramKeys.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL)), "Vanilla entity layout changed");
        System.out.println("PASS: vanilla entity, glint and armor glint formats preserved");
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
                client.createIntegratedServerLoader().createAndStart("model-shadow-fixture",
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
