import mchorse.bbs_mod.camera.clips.effects.EffectsClientClip;
import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.film.effects.ImpactFrameShader;
import mchorse.bbs_mod.ui.film.effects.UIEffectsRenderer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;

import java.lang.reflect.Field;

/** Master's impact pre/post depth snapshots must coexist with native POV world/replay hand depth. */
public final class PovWorldClientCheckMasterImpact
{
    private EffectsClientClip clip;
    private int[] baseline;

    public void steps(int tick, Film film, PovWorldClientCheck.Capture capture) throws Exception
    {
        if (tick == 106 || tick == 216)
        {
            this.baseline = pixels();
            this.clip = new EffectsClientClip();
            this.clip.duration.set(1000);
            this.clip.staticValues.addChannel(EffectsClip.IMPACT_STRENGTH).insert(0F, 1D);
            film.camera.addClip(this.clip);
        }
        if (tick == 107 || tick == 217)
        {
            int[] sampled = pixels();
            int changed = 0;
            for (int i = 0; i < sampled.length; i++)
            {
                int before = this.baseline[i];
                int after = sampled[i];
                if (Math.abs((before & 255) - (after & 255)) + Math.abs((before >> 8 & 255) - (after >> 8 & 255))
                    + Math.abs((before >> 16 & 255) - (after >> 16 & 255)) > 100) changed++;
            }
            PovWorldClientCheck.require(changed > sampled.length / 4, "Master impact frame did not reach the actual POV scene: " + changed);
            this.clip.staticValues.addChannel(EffectsClip.IMPACT_DEPTH_SPLIT).insert(0F, 1D);
        }
        if (tick == 109 || tick == 219)
        {
            Field rendererField = BBSRendering.class.getDeclaredField("effectsRenderer");
            rendererField.setAccessible(true);
            UIEffectsRenderer renderer = (UIEffectsRenderer) rendererField.get(null);
            Field shaderField = UIEffectsRenderer.class.getDeclaredField("impactShader");
            shaderField.setAccessible(true);
            ImpactFrameShader shader = (ImpactFrameShader) shaderField.get(renderer);
            for (String name : new String[] {"terrainDepthTex", "depthTex"})
            {
                Field field = ImpactFrameShader.class.getDeclaredField(name);
                field.setAccessible(true);
                Texture texture = (Texture) field.get(shader);
                PovWorldClientCheck.require(texture != null && texture.id > 0
                    && texture.width == MinecraftClient.getInstance().getFramebuffer().textureWidth,
                    "Master impact depth snapshot was lost or sized incorrectly alongside POV: " + name);
            }
            capture.save(tick == 109 ? "master-impact-depth-vanilla" : "master-impact-depth-iris");
            this.clip.enabled.set(false);
            System.out.println("PASS: master's impact-frame rendering and terrain/scene depth capture alongside native POV hand depth; shaders=" + (tick == 219));
        }
    }

    private static int[] pixels()
    {
        try (NativeImage image = ScreenshotRecorder.takeScreenshot(MinecraftClient.getInstance().getFramebuffer()))
        {
            int[] pixels = new int[32 * 18];
            for (int y = 0; y < 18; y++)
            {
                for (int x = 0; x < 32; x++) pixels[y * 32 + x] = image.getColor((x * 2 + 1) * image.getWidth() / 64,
                    (y * 2 + 1) * image.getHeight() / 36);
            }
            return pixels;
        }
    }
}
