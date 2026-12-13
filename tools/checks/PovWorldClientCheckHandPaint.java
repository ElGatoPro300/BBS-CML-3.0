import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.modifiers.color.ColorGradeModifier;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;

import java.nio.file.Path;

/** Paint must reach the actual arm shader and leave shared form runtime state restored. */
public final class PovWorldClientCheckHandPaint
{
    private BaseType main;
    private BaseType off;
    private BaseType color;
    private BaseType paint;
    private BaseType leftVisible;
    private Form previous;
    private ModelForm painted;
    private ColorGradeModifier grade;

    public void steps(int tick, Replay replay) throws Exception
    {
        if (tick == 84 || tick == 150)
        {
            this.main = replay.pov.hand.mainItem.toData();
            this.off = replay.pov.hand.offItem.toData();
            this.color = replay.pov.hand.color.toData();
            this.paint = replay.pov.hand.colorOverlay.toData();
            this.leftVisible = replay.pov.hand.leftHandVisible.toData();
            this.previous = replay.pov.hand.baseForm.get();
            this.painted = new ModelForm();
            this.painted.model.set(tick == 84 ? "player/steve" : "emoticons/steve");
            this.grade = new ColorGradeModifier();
            this.grade.brightness.set(0.1F);
            this.grade.contrast.set(1.2F);
            this.grade.saturation.set(0.8F);
            this.grade.configureForForm(this.painted);
            this.painted.modifiers.addModifier(this.grade);
            replay.pov.hand.baseForm.set(this.painted);
            replay.pov.hand.mainItem.removeAll();
            replay.pov.hand.offItem.removeAll();
            replay.pov.hand.color.removeAll();
            replay.pov.hand.colorOverlay.removeAll();
            replay.pov.hand.mainItem.insert(0F, "");
            replay.pov.hand.offItem.insert(0F, "");
            replay.pov.hand.color.insert(0F, new Color(1F, 1F, 1F, 1F));
            replay.pov.hand.colorOverlay.insert(0F, new Color(0F, 1F, 0F, 1F));
            replay.pov.hand.leftHandVisible.removeAll();
            replay.pov.hand.leftHandVisible.insert(0F, true);
        }
        if (tick == 152) replay.pov.hand.color.get(0).setNoshadingOpacity(true);
        if (tick == 86 || tick == 154) replay.pov.hand.leftHandVisible.get(0).setValue(false);
        if (tick == 85 || tick == 87 || tick == 151 || tick == 153 || tick == 155)
        {
            PovWorldClientCheck.require(this.painted.color.getRuntimeValue() == null && this.painted.modifiers.getAllTyped().size() == 1
                    && this.grade.brightness.getRuntimeValue() == null && this.grade.contrast.getRuntimeValue() == null
                    && this.grade.saturation.getRuntimeValue() == null && this.grade.brightness.get() == 0.1F
                    && this.grade.contrast.get() == 1.2F && this.grade.saturation.get() == 0.8F,
                "POV hand paint leaked its runtime color effects into a shared form");
            PovWorldClientCheck.require(this.painted.noshadingOpacity.getRuntimeValue() == null && !this.painted.noshadingOpacity.get(),
                "POV color-keyframe no-shading metadata leaked into its shared form");
            try (NativeImage image = ScreenshotRecorder.takeScreenshot(MinecraftClient.getInstance().getFramebuffer()))
            {
                int green = 0;
                int left = 0;
                int right = 0;
                for (int y = image.getHeight() / 2; y < image.getHeight(); y++)
                {
                    for (int x = 0; x < image.getWidth(); x++)
                    {
                        int pixel = image.getColor(x, y);
                        int r = pixel & 255;
                        int g = pixel >> 8 & 255;
                        int b = pixel >> 16 & 255;
                        if (g > 70 && r < g / 2 && b < g / 2)
                        {
                            green++;
                            if (x < image.getWidth() / 2) left++;
                            else right++;
                        }
                    }
                }
                PovWorldClientCheck.require(green > 1000, "Native hand paint did not reach the actual arm meshes: " + green);
                boolean hidden = tick == 87 || tick == 155;
                PovWorldClientCheck.require(right > 500 && (hidden ? left == 0 : left > 500),
                    "Empty offhand or independent arm visibility failed: left=" + left + ", right=" + right);
                image.writeTo(Path.of(System.getenv("BBS_POV_CHECK_RESULT")).getParent()
                    .resolve("hand-paint-" + tick + ".png"));
            }
            System.out.println("PASS: actual native hand paint and scoped color effects; model=" + this.painted.model.get());
        }
        if ((tick == 88 || tick == 156) && this.painted != null)
        {
            replay.pov.hand.baseForm.set(this.previous);
            replay.pov.hand.mainItem.fromData(this.main);
            replay.pov.hand.offItem.fromData(this.off);
            replay.pov.hand.color.fromData(this.color);
            replay.pov.hand.colorOverlay.fromData(this.paint);
            replay.pov.hand.leftHandVisible.fromData(this.leftVisible);
            this.painted = null;
        }
    }
}
