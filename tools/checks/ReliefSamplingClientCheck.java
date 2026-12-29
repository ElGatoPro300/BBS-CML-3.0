import mchorse.bbs_mod.BBSModClient;
import com.mojang.renderpearl.api.GpuFormat;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.pbr.render.FormPbrBinder;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.PixelReadScope;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureUploadState;
import mchorse.bbs_mod.modifiers.pbr.PbrValues;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.IrisPbrConstWrapper;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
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
import net.irisshaders.iris.pipeline.programs.IrisProgram;

import org.joml.Matrix4f;

import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.TextureTarget;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

import java.nio.ByteBuffer;
import java.lang.reflect.Method;
import java.util.List;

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

    private static int compile(int type, String source)
    {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);
        require(GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) != 0, GL20.glGetShaderInfoLog(shader));
        return shader;
    }

    private static void checkSampling(int normal, int sampler)
    {
        TextureTarget target = new TextureTarget("relief sample", 8, 8, GpuFormat.RGBA8_UNORM, null);
        int vertex = compile(GL20.GL_VERTEX_SHADER, "#version 330 core\nvoid main(){vec2 p=vec2((gl_VertexID<<1)&2,gl_VertexID&2);gl_Position=vec4(p*2.0-1.0,0.0,1.0);}");
        int fragment = compile(GL20.GL_FRAGMENT_SHADER, "#version 330 core\nuniform sampler2D normalMap;out vec4 result;void main(){result=textureLod(normalMap,vec2(0.5),0.0);}");
        int program = GL20.glCreateProgram();
        int vao = GL30.glGenVertexArrays();
        try (RenderPassState state = new RenderPassState(true))
        {
            GL20.glAttachShader(program, vertex);
            GL20.glAttachShader(program, fragment);
            GL20.glLinkProgram(program);
            require(GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) != 0, GL20.glGetProgramInfoLog(program));
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(normal);
            int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            ByteBuffer expected = BufferUtils.createByteBuffer(width * height * 4);
            try (PixelReadScope read = new PixelReadScope())
            {
                GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, expected);
            }
            require(GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL) == 0, "Procedural relief exposes undefined mip levels");
            Framebuffer.bindMinecraft(target);
            GlStateManager._disableScissorTest();
            GlStateManager._disableDepthTest();
            GlStateManager._disableCull();
            GlStateManager._disableBlend(0);
            GlStateManager._colorMask(15);
            GlStateManager._glUseProgram(program);
            GL20.glUniform1i(GL20.glGetUniformLocation(program, "normalMap"), 0);
            GL33.glBindSampler(0, sampler);
            GL30.glBindVertexArray(vao);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
            ByteBuffer actual = BufferUtils.createByteBuffer(4);
            try (PixelReadScope read = new PixelReadScope())
            {
                GL11.glReadPixels(4, 4, 1, 1, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, actual);
            }
            int center = ((height / 2) * width + width / 2) * 4;
            for (int channel = 0; channel < 4; channel++)
            {
                require(Math.abs(Byte.toUnsignedInt(actual.get(channel)) - Byte.toUnsignedInt(expected.get(center + channel))) <= 1,
                    "GPU relief sample differs from the original base map at channel " + channel);
            }
            System.out.println("PASS: GPU relief sample matches the base map with Iris mipmapped sampler");
        }
        finally
        {
            GL30.glDeleteVertexArrays(vao);
            GL20.glDeleteProgram(program);
            GL20.glDeleteShader(vertex);
            GL20.glDeleteShader(fragment);
            target.destroyBuffers();
        }
    }

    /** The texture of the game an id of OpenGL is of. */
    private static GpuTexture textureOf(int id)
    {
        try
        {
            Method resolve = Class.forName("mchorse.bbs_mod.utils.iris.IrisTextureBridge").getDeclaredMethod("resolveGpuTexture", int.class);

            resolve.setAccessible(true);

            GpuTexture texture = (GpuTexture) resolve.invoke(null, id);

            require(texture != null, "The texture " + id + " is not one of the game");

            return texture;
        }
        catch (ReflectiveOperationException e)
        {
            throw new AssertionError(e);
        }
    }

    private static GpuTexture boundAlbedo()
    {
        return textureOf(ShaderDrawScope.getShaderTexture(0));
    }

    private static void check()
    {
        require(BBSRendering.isIrisShadersEnabled(), "PBR check needs a live shader pack");
        IrisRenderingPipeline pipeline =
            (IrisRenderingPipeline) Iris.getPipelineManager().getPipelineNullable();
        GlProgram program = BBSRendering.getEntityTranslucentProgram();
        require(program instanceof IrisProgram, "PBR check bypassed Iris");
        PbrValues[] variants = {
            new PbrValues(1F, 1F, 0F, 0F, 1F),
            new PbrValues(0.2F, 0F, 0.5F, 1F, 0F),
            PbrValues.EMPTY
        };
        for (int repeat = 0; repeat < 2; repeat++)
        {
            for (int index = 0; index < variants.length; index++)
            {
                FormPbrBinder.bindResolved(WHITE, variants[index], 731, "test" + index);
                GpuTexture albedo = boundAlbedo();
                require(index == 2 || TextureTracker.INSTANCE.getTexture(albedo) instanceof IrisPbrConstWrapper,
                    "Fixture did not bind a procedural material variant");
                PBRTextureHolder holder = PBRTextureManager.INSTANCE.getOrLoadHolder(albedo);
                int normal = ShaderDrawScope.getTextureGlId(holder.normalTexture());
                int specular = ShaderDrawScope.getTextureGlId(holder.specularTexture());
                if (repeat == 0 && index == 0)
                {
                    try (RenderPassState legacy = new RenderPassState(true))
                    {
                        ((IrisProgram) program).iris$setupState(List.of());
                        require(pipeline.getCurrentSpecularTexture() != specular, "Legacy reproduction unexpectedly selected the new material");
                        ((IrisProgram) program).iris$clearState();
                        System.out.println("REPRODUCED: legacy raw draw retained the previous specular map");
                    }
                }
                try (ShaderDrawScope scope = new ShaderDrawScope(program, new Matrix4f()))
                {
                    System.out.println("PBR variant=" + index + " normal=" + pipeline.getCurrentNormalTexture() + "/" + normal
                        + " specular=" + pipeline.getCurrentSpecularTexture() + "/" + specular);
                    require(pipeline.getCurrentNormalTexture() == normal, "Iris normal map does not follow the bound albedo");
                    require(pipeline.getCurrentSpecularTexture() == specular, "Iris specular map does not follow the bound albedo");
                    int location = GL20.glGetUniformLocation(program.getProgramId(), "specular");
                    require(location >= 0, "Shader pack has no specular sampler; enable LabPBR");
                    int unit = GL20.glGetUniformi(program.getProgramId(), location);
                    require(ShaderDrawScope.getShaderTexture(unit) == specular, "Specular sampler is bound to the wrong map");
                    int normalLocation = GL20.glGetUniformLocation(program.getProgramId(), "normals");
                    require(normalLocation >= 0, "Shader pack has no normal sampler");
                    int normalUnit = GL20.glGetUniformi(program.getProgramId(), normalLocation);
                    require(ShaderDrawScope.getShaderTexture(normalUnit) == normal, "Normal sampler is bound to the wrong map");
                    if (index == 0)
                    {
                        int sampler = GL30.glGetIntegeri(GL33.GL_SAMPLER_BINDING, normalUnit);
                        int min = GL33.glGetSamplerParameteri(sampler, GL11.GL_TEXTURE_MIN_FILTER);
                        checkSampling(normal, sampler);
                        try (RenderPassState sampling = new RenderPassState())
                        {
                            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
                            GlStateManager._bindTexture(normal);
                            System.out.println("RELIEF normal=" + normal + " samplerMin=" + min
                                + " maxLevel=" + GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL)
                                + " level0=" + GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH)
                                + " level1=" + GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 1, GL11.GL_TEXTURE_WIDTH));
                        }
                        RenderType layer = RenderTypes.entityTranslucent(
                            Identifier.fromNamespaceAndPath("minecraft", "textures/entity/chicken/temperate_chicken.png"));
                        scope.bindLayerTexture(layer);
                        GpuTexture layerAlbedo = textureOf(ShaderDrawScope.getLayerTextureId(layer));
                        int layerSpecular = ShaderDrawScope.getTextureGlId(PBRTextureManager.INSTANCE.getOrLoadHolder(layerAlbedo).specularTexture());
                        require(pipeline.getCurrentSpecularTexture() == layerSpecular, "Layer texture change retained procedural PBR");
                        require(ShaderDrawScope.getShaderTexture(unit) == layerSpecular, "Layer change did not refresh live specular sampler");
                    }
                }
            }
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
        LevelRenderEvents.AFTER_SOLID_FEATURES.register(context ->
        {
            if (++this.frames < 90 || this.phase == 1 || this.phase == 3)
            {
                return;
            }
            try (RenderPassState state = new RenderPassState(true))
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
