import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.graphics.BbsRenderPipelines;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.RenderPearlDraw;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.utils.iris.IrisUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import net.irisshaders.iris.shadows.ShadowRenderer;

import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;

import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;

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
        texture.uploadRawBytes(pixels, 4, 4);
        texture.setFilter(FilterMode.NEAREST);
        texture.setMaxMipLevel(0);

        return texture;
    }

    private static void checkDepth(RenderPipeline shader)
    {
        Texture texture = alphaTexture();
        ModelVAO vao = new ModelVAO(new ModelVAOData(
            new float[] {-0.8F, -0.8F, 0.5F, 0.8F, -0.8F, 0.5F, 0F, 0.8F, 0.5F},
            new float[] {0F, 0F, 1F, 0F, 0F, 1F, 0F, 0F, 1F},
            new float[] {1F, 0F, 0F, 1F, 1F, 0F, 0F, 1F, 1F, 0F, 0F, 1F},
            new float[] {0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F}));

        try (GameCanvas canvas = new GameCanvas("shadow format check", 32, true))
        {
            GpuTexture shadow = canvas.depthOutput().texture();

            canvas.bind();
            require(RenderPearlDraw.isPackDraw(shader), "The shadow draw bypasses Iris");
            GameCanvas.clearDepth(shadow, DepthConvention.FARTHEST);
            ShaderDrawScope.setShaderTexture(0, texture.id);
            BBSRendering.setProjectionMatrix(new Matrix4f(), ProjectionType.ORTHOGRAPHIC);
            RenderSystem.getModelViewStack().pushMatrix();
            RenderSystem.getModelViewStack().identity();
            try (ShaderDrawScope scope = new ShaderDrawScope(shader, new Matrix4f()))
            {
                GlState._disableCull();
                GlState._enableDepthTest();
                DepthConvention.depthCloserOrEqual();
                vao.render(DefaultVertexFormat.ENTITY, 1F, 1F, 1F, 1F, 0, 0);
            }
            finally
            {
                RenderSystem.getModelViewStack().popMatrix();
            }

            int written = 0;

            for (float value : GameCanvas.depth(shadow))
            {
                written += value == (float) DepthConvention.FARTHEST ? 0 : 1;
            }

            System.out.println("MODEL_SHADOW texels=" + written);
            require(written > 0, "Opaque texture center did not write shadow depth");
        }
        finally
        {
            vao.delete();
            texture.delete();
        }
    }

    private static void checkShadow()
    {
        boolean shadow = ShadowRenderer.ACTIVE;
        boolean override = IrisUtils.shouldOverrideShaders();
        require(override, "Iris world shader overrides are not active");

        try (RenderPassState state = new RenderPassState())
        {
            ShadowRenderer.ACTIVE = true;
            RenderPipeline entity = BBSRendering.getEntityTranslucentProgram();
            require(IrisUtils.hasShaderOverride(entity), "Iris entity shadow program missing");
            require(IrisUtils.hasShaderOverride(BbsRenderPipelines.ENTITY_TRANSLUCENT), "Iris item shadow program missing");
            require(BBSShaders.modelPipeline.getVertexFormatBinding(0).getElements().containsAll(DefaultVertexFormat.ENTITY.getElements()),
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
        require(BBSShaders.modelPipeline.getVertexFormatBinding(0).getElements().containsAll(DefaultVertexFormat.ENTITY.getElements()),
            "Vanilla model entity layout changed");
        require(BBSShaders.enchantGlintPipeline.getVertexFormatBinding(0).getElements().containsAll(DefaultVertexFormat.ENTITY.getElements()),
            "BBS glint lost the entity attributes carrying limb alpha");
        System.out.println("PASS: vanilla model and BBS glint retain entity attributes");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (!this.started && client.gui.overlay() == null)
            {
                require(client.gameDirectory.getName().equals("model-shadow-run"), "Use a disposable model-shadow-run client directory");
                this.started = true;
                client.createWorldOpenFlows().createFreshLevel("model-shadow-fixture-" + System.currentTimeMillis(),
                    new LevelSettings("model-shadow-fixture", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true,
                        WorldDataConfiguration.DEFAULT),
                    new WorldOptions(1L, false, false), WorldPresets::createNormalWorldDimensions, client.gui.screen());
            }
            else if (this.phase == 1)
            {
                BBSRendering.toggleIrisShaders();
                this.phase = 2;
            }
            else if (this.phase == 3)
            {
                client.stop();
            }
        });
        LevelRenderEvents.END_MAIN.register(context ->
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
