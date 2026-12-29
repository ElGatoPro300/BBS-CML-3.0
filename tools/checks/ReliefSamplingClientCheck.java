import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.effects.pbr.render.FormPbrBinder;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.RenderPearlDraw;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.pbr.PbrValues;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.IrisPbrConstWrapper;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pbr.TextureTracker;
import net.irisshaders.iris.pbr.texture.PBRTextureHolder;
import net.irisshaders.iris.pbr.texture.PBRTextureManager;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import java.nio.ByteBuffer;

/** Checks the maps selected by a live Iris world program, including material changes. */
public final class ReliefSamplingClientCheck implements BBSAddonMod
{
    private static final Link WHITE = Link.assets("models/player/steve/steve.png");
    private boolean started;
    private int frames;
    private int phase;
    private boolean prepared;

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static void whiteTexture()
    {
        Texture texture = BBSModClient.getTextures().createTexture(WHITE);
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

    private static void checkSampling(GpuTextureView normal, GpuSampler sampler)
    {
        int width = normal.getWidth(0);
        int height = normal.getHeight(0);
        ByteBuffer expected = GameCanvas.color(normal.texture());
        ByteBuffer actual = GameCanvas.sample(normal, sampler, 1, 1, 0.5F, 0.5F, 0.5F, 0.5F);
        int center = ((height / 2) * width + width / 2) * 4;
        System.out.println("RELIEF size=" + width + "x" + height + " levels=" + normal.mipLevels() + " samplerMin=" + sampler.getMinFilter());
        require(normal.mipLevels() == 1, "Procedural relief exposes undefined mip levels");
        for (int channel = 0; channel < 4; channel++)
        {
            require(Math.abs(Byte.toUnsignedInt(actual.get(channel)) - Byte.toUnsignedInt(expected.get(center + channel))) <= 1,
                "GPU relief sample differs from the original base map at channel " + channel);
        }
        System.out.println("PASS: GPU relief sample matches the base map with Iris mipmapped sampler");
    }

    private static GpuTexture textureOf(int id)
    {
        GpuTexture texture = GpuTextureRegistry.resolveTexture(id);

        require(texture != null, "The texture " + id + " is not one of the game");

        return texture;
    }

    private static GpuTexture textureOf(TextureHandle handle)
    {
        return handle.textureView().texture();
    }

    /** Draws with the program of the pack, which takes the maps of the texture that is bound. */
    private static void draw(GameCanvas canvas, ModelVAO mesh, RenderPipeline program)
    {
        canvas.bind();
        require(RenderPearlDraw.isPackDraw(program), "PBR check bypassed Iris");

        try (ShaderDrawScope scope = new ShaderDrawScope(program, new Matrix4f()))
        {
            mesh.render(DefaultVertexFormat.ENTITY, 1F, 1F, 1F, 1F, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        }
    }

    private static GpuTexture boundAlbedo()
    {
        return textureOf(ShaderDrawScope.getShaderTexture(0));
    }

    private static void checkVariant(GameCanvas canvas, ModelVAO mesh, RenderPipeline program, IrisRenderingPipeline pipeline, PbrValues values, int index)
    {
        FormPbrBinder.bindResolved(WHITE, values, 731, "test" + index);
        GpuTexture albedo = boundAlbedo();
        require(index == 2 || TextureTracker.INSTANCE.getTexture(albedo) instanceof IrisPbrConstWrapper,
            "Fixture did not bind a procedural material variant");
        PBRTextureHolder holder = PBRTextureManager.INSTANCE.getOrLoadHolder(albedo);
        draw(canvas, mesh, program);
        System.out.println("PBR variant=" + index + " normal=" + pipeline.normalTextureView().texture().getLabel()
            + " specular=" + pipeline.specularTextureView().texture().getLabel());
        require(pipeline.normalTextureView().texture() == textureOf(holder.normalTexture()), "Iris normal map does not follow the bound albedo");
        require(pipeline.specularTextureView().texture() == textureOf(holder.specularTexture()), "Iris specular map does not follow the bound albedo");
        if (index == 0)
        {
            checkSampling(holder.normalTexture().textureView(), pipeline.normalNativeSampler());
            RenderType layer = RenderTypes.entityTranslucent(
                Identifier.fromNamespaceAndPath("minecraft", "textures/entity/chicken/temperate_chicken.png"));
            int texture = ShaderDrawScope.getLayerTextureId(layer);
            ShaderDrawScope.setShaderTexture(0, texture);
            GpuTexture layerSpecular = textureOf(PBRTextureManager.INSTANCE.getOrLoadHolder(textureOf(texture)).specularTexture());
            draw(canvas, mesh, program);
            require(pipeline.specularTextureView().texture() == layerSpecular, "Layer texture change retained procedural PBR");
        }
    }

    private static void check()
    {
        require(BBSRendering.isIrisShadersEnabled(), "PBR check needs a live shader pack");
        IrisRenderingPipeline pipeline =
            (IrisRenderingPipeline) Iris.getPipelineManager().getPipelineNullable();
        RenderPipeline program = BBSRendering.getEntityTranslucentProgram();
        PbrValues[] variants = {
            new PbrValues(1F, 1F, 0F, 0F, 1F),
            new PbrValues(0.2F, 0F, 0.5F, 1F, 0F),
            PbrValues.EMPTY
        };
        ModelVAO mesh = new ModelVAO(new ModelVAOData(
            new float[] {-0.9F, -0.9F, 0F, 0.9F, -0.9F, 0F, 0F, 0.9F, 0F},
            new float[] {0F, 0F, 1F, 0F, 0F, 1F, 0F, 0F, 1F},
            new float[] {1F, 0F, 0F, 1F, 1F, 0F, 0F, 1F, 1F, 0F, 0F, 1F},
            new float[] {0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F}));
        try (GameCanvas canvas = new GameCanvas("pbr binding", 32, true))
        {
            for (int repeat = 0; repeat < 2; repeat++)
            {
                for (int index = 0; index < variants.length; index++)
                {
                    checkVariant(canvas, mesh, program, pipeline, variants[index], index);
                }
            }
        }
        finally
        {
            mesh.delete();
        }
        System.out.println("PASS: procedural PBR normal/specular maps, material changes and neutral reset");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (!this.started && client.gui.overlay() == null)
            {
                require(client.gameDirectory.getName().equals("pbr-binding-run"), "Use a disposable pbr-binding-run directory");
                this.started = true;
                client.createWorldOpenFlows().createFreshLevel("pbr-binding-" + System.currentTimeMillis(),
                    new LevelSettings("PBR binding", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true,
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
        LevelRenderEvents.END_MAIN.register(context ->
        {
            if (++this.frames < 90 || this.phase == 1 || this.phase == 3)
            {
                return;
            }
            try (RenderPassState state = new RenderPassState())
            {
                if (!this.prepared)
                {
                    whiteTexture();
                    PbrValues[] variants = {new PbrValues(1F, 1F, 0F, 0F, 1F), new PbrValues(0.2F, 0F, 0.5F, 1F, 0F), PbrValues.EMPTY};
                    for (int index = 0; index < variants.length; index++)
                    {
                        FormPbrBinder.bindResolved(WHITE, variants[index], 731, "test" + index);
                        PBRTextureManager.INSTANCE.getOrLoadHolder(boundAlbedo());
                    }
                    this.prepared = true;
                    this.frames = 85;
                    return;
                }
                check();
                this.phase = 3;
            }
            catch (Throwable failure)
            {
                failure.printStackTrace();
                this.phase = 3;
            }
        });
    }
}
