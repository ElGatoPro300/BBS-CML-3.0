import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.ui.film.effects.CinematicDepthShader;
import mchorse.bbs_mod.ui.film.effects.ImpactFrameShader;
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

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;

import org.lwjgl.BufferUtils;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** GPU regression for explicit scene-depth snapshots and the effects that consume them. */
public final class EffectDepthClientCheck implements BBSAddonMod
{
    /* The nearest depth is 1 */
    private static final float NEAR = 0.8F;
    private static final float FAR = 0.0001F;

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

    private static float[] range(GpuTexture texture)
    {
        float[] data = GameCanvas.depth(texture);
        float min = 1F;
        float max = 0F;
        for (float value : data)
        {
            min = Math.min(min, value);
            max = Math.max(max, value);
        }
        return new float[] {min, max, data[0], data[texture.getWidth(0) - 1]};
    }

    private static void verifyEffects(UIEffectsRenderer effects,
        ClipContext context, GpuTexture depth, int width, int height) throws Exception
    {
        TextureTarget output = new TextureTarget("effect output", width, height, GpuFormat.RGBA8_UNORM, null);
        TextureTarget input = new TextureTarget("effect input", width, height, GpuFormat.RGBA8_UNORM, null);
        ImpactFrameShader impact = new ImpactFrameShader();
        CinematicDepthShader cinematic = new CinematicDepthShader();
        try
        {
            GameCanvas.clearDepth(depth, FAR);
            effects.captureTerrainDepth(context);
            GameCanvas.fillDepth(depth, NEAR, 0, width / 2);
            /* A GUI pass leaves a target of its own without depth; snapshots must still read the world. */
            Framebuffer.bindMinecraft(input);
            effects.captureSceneDepth(context);
            Texture scene = snapshot(effects, "sceneDepth");
            Texture terrain = snapshot(effects, "terrainDepth");
            require(range(scene.getGpuTexture())[1] > 0.7F && range(terrain.getGpuTexture())[1] < 0.001F, "Terrain and actor snapshots were merged");
            Texture screen = OffscreenTextures.create(width, height, TextureFormat.RGBA_U8, FilterMode.NEAREST);
            try
            {
                GameCanvas.clear(screen.getGpuTexture(), 0.1F, 0.1F, 0.1F, 1F);
                Map<String, Double> values = new HashMap<>();
                values.put(EffectsClip.IMPACT_STRENGTH, 1D);
                values.put(EffectsClip.IMPACT_DEPTH_SPLIT, 1D);
                values.put(EffectsClip.IMPACT_DEPTH_CUTOFF, 1D);
                values.put(EffectsClip.IMPACT_EDGE_STRENGTH, 0D);
                values.put(EffectsClip.IMPACT_RAYS_STRENGTH, 0D);
                values.put(EffectsClip.IMPACT_BLAST_RADIUS, 0D);
                Framebuffer.bindMinecraft(output);
                require(impact.apply(values, Map.of(), scene.id, terrain.id, () -> screen), "Impact pass did not run");
                ByteBuffer color = GameCanvas.color(output);
                int left = Byte.toUnsignedInt(color.get((height / 2 * width + width / 2 - width / 16) * 4));
                int right = Byte.toUnsignedInt(color.get((height / 2 * width + width / 2 + width / 16) * 4));
                require(left > 200 && right < 32, "Depth split did not separate the actor from the background: " + left + "/" + right);
                verifyCinematic(cinematic, screen, scene, width, height, output);
                System.out.println("PASS: effect scene/terrain snapshots, impact silhouette, DOF and underwater fog; shaders=" + BBSRendering.isIrisShadersEnabled());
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
        screen.uploadRawBytes(checker, width, height);
        Map<String, Double> values = new HashMap<>();
        values.put(EffectsClip.DOF_STRENGTH, 1D);
        values.put(EffectsClip.DOF_FOCUS_DISTANCE, 0.0004D);
        values.put(EffectsClip.DOF_FOCUS_RANGE, 0.002D);
        Framebuffer.bindMinecraft(output);
        require(cinematic.apply(values, Map.of(), scene.id, () -> screen), "DOF did not run");
        ByteBuffer pixels = GameCanvas.color(output);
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
        pixels = GameCanvas.color(output);
        int nearRed = Byte.toUnsignedInt(pixels.get((height / 2 * width + width / 4) * 4));
        int farRed = Byte.toUnsignedInt(pixels.get((height / 2 * width + width * 3 / 4) * 4));
        System.out.println("CINEMATIC nearContrast=" + near + " farContrast=" + far + " underwater=" + nearRed + "/" + farRed);
        require(nearRed > farRed + 8, "Underwater fog does not respond to depth");
    }

    private void check() throws Exception
    {
        try (RenderPassState state = new RenderPassState())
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
            RenderTarget caller = Framebuffer.currentMinecraft();
            effects.captureSceneDepth(context);
            require(caller == Framebuffer.currentMinecraft(), "Depth capture changed caller framebuffer");
            Texture live = snapshot(effects, "sceneDepth");
            require(live != null, "Scene depth snapshot unavailable");
            float[] actual = range(live.getGpuTexture());
            IrisDepthBridge.SceneDepth iris = BBSRendering.isIrisShadersEnabled() ? IrisDepthBridge.sceneDepth() : null;
            GpuTexture depth = iris == null ? main.getDepthTexture() : GpuTextureRegistry.resolveTexture(iris.texture());
            float[] expected = range(depth);
            System.out.println("LIVE DEPTH shaders=" + BBSRendering.isIrisShadersEnabled() + " copy=" + Arrays.toString(actual) + " source=" + Arrays.toString(expected));
            require(actual[1] > 0F, "Scene depth contains only the farthest one");
            for (int i = 0; i < actual.length; i++)
            {
                require(Math.abs(actual[i] - expected[i]) < 0.000001F, "Snapshot differs from explicit scene depth");
            }
            verifyEffects(effects, context, depth, main.width, main.height);
            TextureTarget target = new TextureTarget("depth fixture", 16, 8, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
            Texture copy = OffscreenTextures.create(16, 8, TextureFormat.DEPTH_F24, FilterMode.NEAREST);
            try
            {
                /* The copy of the depth takes the one of the target that is bound */
                Framebuffer.bindMinecraft(target);
                GameCanvas.clearDepth(target.getDepthTexture(), NEAR);
                GameCanvas.fillDepth(target.getDepthTexture(), FAR, 8, 8);
                OffscreenTextures.copyDepth(copy, 0, 0, 0);
                float[] values = range(copy.getGpuTexture());
                System.out.println("SYNTHETIC DEPTH copy=" + Arrays.toString(values));
                require(Math.abs(values[2] - NEAR) < 0.000001F && Math.abs(values[3] - FAR) < 0.000001F, "Synthetic depth copy failed");
            }
            finally
            {
                target.destroyBuffers();
                copy.delete();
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
        LevelRenderEvents.END_MAIN.register(context ->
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
