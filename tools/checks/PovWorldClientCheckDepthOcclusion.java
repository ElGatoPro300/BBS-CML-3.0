import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.pov.depth.PovHandDepth;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.lang.reflect.Field;
import java.nio.FloatBuffer;
import java.util.IdentityHashMap;
import java.util.Map;

/** Real film replay occluder versus a red camera-space hand accessory, through all four modes. */
public final class PovWorldClientCheckDepthOcclusion
{
    private final Map<KeyframeChannel<?>, BaseType> saved = new IdentityHashMap<>();
    private Replay occluder;
    private Replay source;
    private Form previous;
    private int phase = -1;
    private boolean painted;
    private int hiddenRed;

    public PovWorldClientCheckDepthOcclusion()
    {
        WorldRenderEvents.END.register(context ->
        {
            if (this.phase >= 0 && !BBSRendering.isIrisShadowPass()) this.painted = true;
        });
    }

    public void prepare(Film film)
    {
        this.occluder = film.replays.addReplay();
        BlockForm block = new BlockForm();
        block.blockState.set(Blocks.LIME_CONCRETE.getDefaultState());
        this.occluder.form.set(block);
        this.occluder.relative.set(true);
        this.occluder.relativeOffset.get().y = 0.5D;
        this.occluder.relativeOffset.get().z = 0.8D;
        this.occluder.shadow.set(false);
        this.occluder.keyframes.x.insert(0F, 0D);
        this.occluder.keyframes.y.insert(0F, 0D);
        this.occluder.keyframes.z.insert(0F, 0D);
    }

    public void hideOccluder()
    {
        this.occluder.enabled.set(false);
    }

    private <T> void replace(KeyframeChannel<T> track, T value)
    {
        this.saved.putIfAbsent(track, track.toData());
        track.removeAll();
        track.insert(0F, value);
    }

    private void begin(Replay source)
    {
        this.source = source;
        this.previous = source.pov.hand.baseForm.get();
        ModelForm root = new ModelForm();
        root.model.set("emoticons/steve");
        BodyPart part = new BodyPart("0");
        BlockForm block = new BlockForm();
        block.blockState.set(Blocks.REDSTONE_BLOCK.getDefaultState());
        part.setForm(block);
        part.transform.get().translate.set(0.4F, 0.5F, 0F);
        part.transform.get().scale.set(0.35F);
        root.parts.add(part);
        source.pov.hand.baseForm.set(root);
        this.replace(source.pov.hand.rightHandVisible, false);
        this.replace(source.pov.hand.leftHandVisible, false);
        this.replace(source.pov.hand.mainItem, "");
        this.replace(source.pov.hand.offItem, "");
        this.replace(source.pov.hand.activeHand, 0);
        this.occluder.enabled.set(true);
        this.setMode(3);
        this.phase = 0;
    }

    private void setMode(int mode)
    {
        this.replace(this.source.pov.hand.worldInteraction, (mode & 1) != 0);
        this.replace(this.source.pov.hand.replayInteraction, (mode & 2) != 0);
        this.painted = false;
    }

    public void steps(int tick, Replay source, PovWorldClientCheck.Capture capture) throws Exception
    {
        if (this.phase < 0 && (tick == 88 || tick == 164)) this.begin(source);
        if (this.phase < 0 || !this.painted) return;
        int red = redPixels();
        capture.save("hand-depth-" + this.phase + (tick >= 160 ? "-iris" : "-vanilla"));
        if (this.phase == 0)
        {
            verifyReplayCapture();
            this.hiddenRed = red;
            this.phase = 1;
            this.setMode(1);
        }
        else if (this.phase == 1)
        {
            PovWorldClientCheck.require(red > 40 && this.hiddenRed < red / 4,
                "Actual replay-interaction toggle did not hide/show the hand accessory: hidden=" + this.hiddenRed + ", visible=" + red);
            this.phase = 2;
            this.setMode(2);
        }
        else if (this.phase == 2)
        {
            PovWorldClientCheck.require(red < 40, "Replay-only interaction did not occlude the actual hand accessory");
            this.phase = 3;
            this.setMode(0);
        }
        else
        {
            PovWorldClientCheck.require(red > 40, "Disabling both interactions did not restore default native hand visibility");
            this.restore();
            System.out.println("PASS: actual native film replay occlusion across all four hand-depth control combinations; shaders=" + (tick >= 160));
        }
    }

    public boolean isPending()
    {
        return this.phase >= 0;
    }

    public void restore()
    {
        if (this.phase >= 0)
        {
            this.source.pov.hand.baseForm.set(this.previous);
            this.saved.forEach(KeyframeChannel::fromData);
            this.saved.clear();
            this.hideOccluder();
            this.phase = -1;
        }
    }

    private static int redPixels() throws Exception
    {
        int red = 0;
        try (NativeImage image = ScreenshotRecorder.takeScreenshot(MinecraftClient.getInstance().getFramebuffer()))
        {
            for (int y = image.getHeight() / 4; y < image.getHeight() - 80; y++)
            {
                for (int x = image.getWidth() / 5; x < image.getWidth() * 4 / 5; x++)
                {
                    int pixel = image.getColor(x, y);
                    int r = pixel & 255;
                    if (r > 60 && r > (pixel >> 8 & 255) * 1.6F && r > (pixel >> 16 & 255) * 1.6F) red++;
                }
            }
        }
        return red;
    }

    private static void verifyReplayCapture() throws Exception
    {
        PovHandDepth depth = PovHandDepth.of(MinecraftClient.getInstance().gameRenderer);
        Field replays = PovHandDepth.class.getDeclaredField("replays");
        replays.setAccessible(true);
        Object target = replays.get(depth);
        Field storage = target.getClass().getDeclaredField("buffer");
        storage.setAccessible(true);
        Framebuffer buffer = (Framebuffer) storage.get(target);
        try (RenderPassState state = new RenderPassState())
        {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, buffer.id);
            FloatBuffer value = BufferUtils.createFloatBuffer(1);
            GL11.glReadPixels(buffer.getMainTexture().width / 2, buffer.getMainTexture().height / 2, 1, 1, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, value);
            PovWorldClientCheck.require(value.get(0) < 0.99F, "Native replay depth capture omitted the actual rendered camera-relative block");
        }
    }
}
