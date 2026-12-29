import mchorse.bbs_mod.api.BBSAddonMod;
import com.mojang.renderpearl.api.GpuFormat;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.PixelReadScope;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.graphics.texture.TextureUploadState;
import mchorse.bbs_mod.ui.film.effects.CinematicDepthShader;
import mchorse.bbs_mod.ui.film.effects.ImpactFrameShader;
import mchorse.bbs_mod.ui.film.effects.PostProcessShaderHelper;
import mchorse.bbs_mod.ui.film.effects.UIEffectsRenderer;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.iris.IrisDepthBridge;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** GPU regression for explicit scene-depth snapshots and the effects that consume them. */
public final class EffectDepthClientCheck implements BBSAddonMod
{
    private final UIEffectsRenderer effects = new UIEffectsRenderer();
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

    private static Texture snapshot(UIEffectsRenderer effects, String name) throws Exception
    {
        Field field = effects.getClass().getDeclaredField(name);
        field.setAccessible(true);
        Object capture = field.get(effects);
        Field texture = capture.getClass().getDeclaredField("texture");
        texture.setAccessible(true);
        return (Texture) texture.get(capture);
    }

    private static float[] range(int texture, int width, int height)
    {
        FloatBuffer data = BufferUtils.createFloatBuffer(width * height);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(texture);
        try (PixelReadScope read = new PixelReadScope())
        {
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, data);
        }
        float min = 1F;
        float max = 0F;
        for (int i = 0; i < width * height; i++)
        {
            min = Math.min(min, data.get(i));
            max = Math.max(max, data.get(i));
        }
        return new float[] {min, max, data.get(0), data.get(width - 1)};
    }

    private static ByteBuffer readColor(int width, int height)
    {
        ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
        GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
        try (PixelReadScope read = new PixelReadScope())
        {
            GL11.glReadPixels(0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        }
        return pixels;
    }

    private static void verifyEffects(UIEffectsRenderer effects,
        ClipContext context, int depthId, int width, int height) throws Exception
    {
        Framebuffer source = new Framebuffer();
        TextureTarget output = new TextureTarget("effect output", width, height, GpuFormat.RGBA8_UNORM, null);
        TextureTarget input = new TextureTarget("effect input", width, height, GpuFormat.RGBA8_UNORM, null);
        ImpactFrameShader impact = new ImpactFrameShader();
        CinematicDepthShader cinematic = new CinematicDepthShader();
        try
        {
            source.bind();
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depthId, 0);
            GL11.glDrawBuffer(GL11.GL_NONE);
            GL11.glReadBuffer(GL11.GL_NONE);
            GlStateManager._viewport(0, 0, width, height);
            GlStateManager._disableScissorTest();
            GlStateManager._depthMask(true);
            GL11.glClearDepth(0.9999D);
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
            effects.captureTerrainDepth(context);
            source.bind();
            GlStateManager._enableScissorTest();
            GlStateManager._scissorBox(0, 0, width / 2, height);
            GL11.glClearDepth(0.2D);
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
            GlStateManager._disableScissorTest();
            GL11.glClearDepth(1D);
            /* A GUI pass leaves a color-only FBO bound; snapshots must still read the world. */
            Framebuffer.bindMinecraft(input);
            GlStateManager._colorMask(15);
            GL11.glClearColor(0.1F, 0.1F, 0.1F, 1F);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            effects.captureSceneDepth(context);
            Texture scene = snapshot(effects, "sceneDepth");
            Texture terrain = snapshot(effects, "terrainDepth");
            require(range(scene.id, width, height)[0] < 0.3F && range(terrain.id, width, height)[0] > 0.99F, "Terrain and actor snapshots were merged");
            Texture screen = OffscreenTextures.create(width, height, TextureFormat.RGBA_U8, GL11.GL_NEAREST);
            try
            {
                Framebuffer.bindMinecraft(input);
                screen.bind();
                GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
                Map<String, Double> values = new HashMap<>();
                values.put(EffectsClip.IMPACT_STRENGTH, 1D);
                values.put(EffectsClip.IMPACT_DEPTH_SPLIT, 1D);
                values.put(EffectsClip.IMPACT_DEPTH_CUTOFF, 1D);
                values.put(EffectsClip.IMPACT_EDGE_STRENGTH, 0D);
                values.put(EffectsClip.IMPACT_RAYS_STRENGTH, 0D);
                values.put(EffectsClip.IMPACT_BLAST_RADIUS, 0D);
                Framebuffer.bindMinecraft(output);
                require(impact.apply(values, Map.of(), scene.id, terrain.id, () -> screen), "Impact pass did not run");
                ByteBuffer color = readColor(width, height);
                int left = Byte.toUnsignedInt(color.get((height / 2 * width + width / 2 - width / 16) * 4));
                int right = Byte.toUnsignedInt(color.get((height / 2 * width + width / 2 + width / 16) * 4));
                require(left > 200 && right < 32, "Depth split did not separate the actor from the background: " + left + "/" + right);
                verifyCinematic(cinematic, screen, scene, width, height, output);
                System.out.println("PASS: effect scene/terrain snapshots, depthless rejection, impact silhouette, DOF and underwater fog; shaders=" + BBSRendering.isIrisShadersEnabled());
            }
            finally
            {
                screen.delete();
            }
        }
        finally
        {
            cinematic.delete();
            impact.delete();
            source.delete();
            output.destroyBuffers();
            input.destroyBuffers();
        }
    }

    private static void verifyCinematic(CinematicDepthShader cinematic, Texture screen,
        Texture scene, int width, int height, TextureTarget output)
    {
        ByteBuffer checker = BufferUtils.createByteBuffer(width * height * 4);
        for (int y = 0; y < height; y++)
        {
            for (int x = 0; x < width; x++)
            {
                byte value = (byte) (((x + y) % 2) * 255);
                checker.put(value).put(value).put(value).put((byte) 255);
            }
        }
        checker.flip();
        try (TextureUploadState upload = new TextureUploadState())
        {
            screen.bind();
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, checker);
        }
        Map<String, Double> values = new HashMap<>();
        values.put(EffectsClip.DOF_STRENGTH, 1D);
        values.put(EffectsClip.DOF_FOCUS_DISTANCE, 0.0004D);
        values.put(EffectsClip.DOF_FOCUS_RANGE, 0.002D);
        Framebuffer.bindMinecraft(output);
        require(cinematic.apply(values, Map.of(), scene.id, () -> screen), "DOF did not run");
        ByteBuffer pixels = readColor(width, height);
        double near = 0D;
        double far = 0D;
        for (int i = 0; i < 64; i++)
        {
            near += Math.abs(Byte.toUnsignedInt(pixels.get((height / 2 * width + width / 4 + i) * 4)) - 127.5D);
            far += Math.abs(Byte.toUnsignedInt(pixels.get((height / 2 * width + width * 3 / 4 + i) * 4)) - 127.5D);
        }
        require(near > 5000D && far < near * 0.8D, "DOF does not distinguish focused and distant pixels: " + near + "/" + far);
        values.clear();
        values.put(EffectsClip.UNDERWATER_STRENGTH, 1D);
        values.put(EffectsClip.UNDERWATER_FOG, 1D);
        values.put(EffectsClip.UNDERWATER_DISTORTION, 0D);
        values.put(EffectsClip.UNDERWATER_CAUSTICS, 0D);
        Framebuffer.bindMinecraft(output);
        require(cinematic.apply(values, Map.of(), scene.id, () -> screen), "Underwater pass did not run");
        pixels = readColor(width, height);
        int nearRed = Byte.toUnsignedInt(pixels.get((height / 2 * width + width / 4) * 4));
        int farRed = Byte.toUnsignedInt(pixels.get((height / 2 * width + width * 3 / 4) * 4));
        System.out.println("CINEMATIC nearContrast=" + near + " farContrast=" + far + " underwater=" + nearRed + "/" + farRed);
        require(nearRed > farRed + 8, "Underwater fog does not respond to depth");
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "Depth effects generated a GL error");
    }

    private void check() throws Exception
    {
        try (RenderPassState state = new RenderPassState(true))
        {
            RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            UIEffectsRenderer effects = this.effects;
            ClipContext context = new ClipContext()
            {
                @Override
                public boolean apply(Clip clip, Object position)
                {
                    return false;
                }
            };
            EffectsClip.getValues(context).put(EffectsClip.IMPACT_STRENGTH, 1D);
            int caller = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            effects.captureSceneDepth(context);
            require(caller == GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING), "Depth capture changed caller framebuffer");
            Texture live = snapshot(effects, "sceneDepth");
            require(live != null, "Scene depth snapshot unavailable");
            int error = GL11.glGetError();
            float[] actual = range(live.id, live.width, live.height);
            GlTexture nativeDepth = (GlTexture) main.getDepthTexture();
            IrisDepthBridge.SceneDepth iris = BBSRendering.isIrisShadersEnabled() ? IrisDepthBridge.sceneDepth() : null;
            float[] expected = iris == null ? range(nativeDepth.glId(), main.width, main.height) : range(iris.texture(), iris.width(), iris.height());
            System.out.println("LIVE DEPTH shaders=" + BBSRendering.isIrisShadersEnabled() + " error=" + error + " copy=" + Arrays.toString(actual) + " source=" + Arrays.toString(expected));
            require(error == 0 && actual[0] > 0F, "Scene depth contains zeros or generated a GL error");
            for (int i = 0; i < actual.length; i++)
            {
                require(Math.abs(actual[i] - expected[i]) < 0.000001F, "Snapshot differs from explicit scene depth");
            }
            verifyEffects(effects, context, iris == null ? nativeDepth.glId() : iris.texture(), main.width, main.height);
            TextureTarget target = new TextureTarget("depth fixture", 16, 8, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
            TextureTarget empty = new TextureTarget("depthless fixture", 16, 8, GpuFormat.RGBA8_UNORM, null);
            try
            {
                Framebuffer.bindMinecraft(target);
                GlStateManager._disableScissorTest();
                GlStateManager._depthMask(true);
                GL11.glClearDepth(0.2D);
                GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
                GlStateManager._enableScissorTest();
                GlStateManager._scissorBox(8, 0, 8, 8);
                GL11.glClearDepth(0.8D);
                GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
                GlStateManager._disableScissorTest();
                GL11.glClearDepth(1D);
                Texture depth = PostProcessShaderHelper.captureCurrentDepth(null);
                error = GL11.glGetError();
                System.out.println("SYNTHETIC DEPTH error=" + error + " copy=" + Arrays.toString(range(depth.id, 16, 8)));
                float[] values = range(depth.id, 16, 8);
                require(error == 0 && Math.abs(values[0] - 0.2F) < 0.000001F && Math.abs(values[1] - 0.8F) < 0.000001F, "Synthetic depth copy failed");
                int stale = depth.id;
                Framebuffer.bindMinecraft(empty);
                depth = PostProcessShaderHelper.captureCurrentDepth(depth);
                error = GL11.glGetError();
                System.out.println("DEPTHLESS error=" + error + " present=" + (depth != null));
                require(depth == null && error == 0 && !GL11.glIsTexture(stale), "Depthless framebuffer retained a valid or leaked stale snapshot");
            }
            finally
            {
                target.destroyBuffers();
                empty.destroyBuffers();
            }
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (!this.started && client.gui.overlay() == null)
            {
                require(client.gameDirectory.getName().equals("effects-depth-run"), "Use a disposable effects-depth-run directory");
                this.started = true;
                client.createWorldOpenFlows().createFreshLevel("effects-" + System.currentTimeMillis(),
                    new LevelSettings("Depth fixture", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true,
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
                this.effects.delete();
                client.stop();
            }
        });
        LevelRenderEvents.AFTER_SOLID_FEATURES.register(context ->
        {
            if (BBSRendering.isIrisShadowPass() || ++this.frames < 90 || this.phase == 1 || this.phase == 3)
            {
                return;
            }
            try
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
