import mchorse.bbs_mod.camera.clips.misc.PovCameraClip;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;

import java.util.IdentityHashMap;
import java.util.Map;

/** Actual post-hands camera attachments, with both arm meshes and held items disabled. */
public final class PovWorldClientCheckCameraParts
{
    private final Map<KeyframeChannel<?>, BaseType> saved = new IdentityHashMap<>();
    private Replay replay;
    private Form base;
    private ModelForm root;
    private BaseType serialized;
    private Object pose;
    private boolean painted;
    private boolean iris;
    private int started;
    private PovCameraClip camera;
    private boolean hands;
    private int phase;
    private ModelForm modelChild;

    public PovWorldClientCheckCameraParts()
    {
        WorldRenderEvents.END.register(context ->
        {
            PovPlaybackFrame frame = PovPlaybackFrame.current(0F);
            if (this.root != null && frame != null && frame.replay().pov.hand.baseForm.get() == this.root)
            {
                this.painted = true;
            }
        });
    }

    private <T> void replace(KeyframeChannel<T> channel, T value)
    {
        this.saved.put(channel, channel.toData());
        channel.removeAll();
        channel.insert(0F, value);
    }

    private void begin(Replay replay, int tick)
    {
        this.replay = replay;
        this.camera = PovPlaybackFrame.current(0F).clip();
        this.hands = this.camera.hands.get();
        this.camera.hands.set(true);
        this.base = replay.pov.hand.baseForm.get();
        this.root = new ModelForm();
        this.root.model.set("emoticons/steve");
        BodyPart blockPart = new BodyPart("0");
        BlockForm block = new BlockForm();
        block.blockState.set(Blocks.REDSTONE_BLOCK.getDefaultState());
        blockPart.setForm(block);
        blockPart.transform.get().translate.set(0.4F, 0.5F, 0F);
        blockPart.transform.get().scale.set(0.35F);
        this.root.parts.add(blockPart);
        BodyPart modelPart = new BodyPart("1");
        ModelForm model = new ModelForm();
        this.modelChild = model;
        model.model.set("emoticons/steve");
        modelPart.setForm(model);
        modelPart.transform.get().translate.set(-0.35F, 0.2F, 0F);
        modelPart.transform.get().scale.set(0.35F);
        this.root.parts.add(modelPart);
        replay.pov.hand.baseForm.set(this.root);
        this.replace(replay.pov.hand.mainItem, "");
        this.replace(replay.pov.hand.offItem, "");
        this.replace(replay.pov.hand.activeHand, 0);
        this.replace(replay.pov.hand.rightHandVisible, false);
        this.replace(replay.pov.hand.leftHandVisible, false);
        this.serialized = this.root.toData();
        this.pose = this.root.pose.getRuntimeValue();
        this.iris = tick == 160;
        this.started = tick;
        this.painted = false;
        this.phase = 0;
    }

    public void steps(int tick, Replay replay, PovWorldClientCheck.Capture capture) throws Exception
    {
        if (tick == 101 || tick == 160)
        {
            this.begin(replay, tick);
        }
        if (this.root != null && this.painted)
        {
            capture.save("camera-parts-" + this.phase + (this.iris ? "-iris" : "-vanilla"));
            this.verifyPixels();
            PovWorldClientCheck.require(this.serialized.equals(this.root.toData()) && this.pose == this.root.pose.getRuntimeValue(),
                "Camera bodyparts changed parent persistent/runtime pose data");
            if (this.phase == 2)
            {
                this.restore();
                System.out.println("PASS: camera-attached native block/model accessories, translucent/deferred and no-shading children without arm meshes; shaders=" + this.iris);
            }
            else
            {
                this.phase++;
                this.modelChild.color.set(new Color(0F, 1F, 0F, 0.5F));
                this.modelChild.noshadingOpacity.set(this.phase == 2);
                this.serialized = this.root.toData();
                this.painted = false;
            }
        }
        if (this.root != null && tick - this.started > 7)
        {
            throw new AssertionError("Camera bodyparts did not reach an actual world render");
        }
    }

    public void restore()
    {
        if (this.root != null)
        {
            this.replay.pov.hand.baseForm.set(this.base);
            this.camera.hands.set(this.hands);
            this.saved.forEach(KeyframeChannel::fromData);
            this.saved.clear();
            this.root = null;
        }
    }

    private void verifyPixels()
    {
        try (NativeImage image = ScreenshotRecorder.takeScreenshot(MinecraftClient.getInstance().getFramebuffer()))
        {
            int red = 0;
            int green = 0;
            for (int y = image.getHeight() / 4; y < image.getHeight() - 80; y++)
            {
                for (int x = image.getWidth() / 5; x < image.getWidth() * 4 / 5; x++)
                {
                    int pixel = image.getColor(x, y);
                    int r = pixel & 255;
                    int g = pixel >> 8 & 255;
                    int b = pixel >> 16 & 255;
                    if (r > 60 && r > g * 1.6F && r > b * 1.6F)
                    {
                        red++;
                    }
                    if (g > 40 && g > r && g > b * 1.2F) green++;
                }
            }
            PovWorldClientCheck.require(red > 40, "Standalone camera redstone accessory did not paint visible pixels");
            if (this.phase > 0) PovWorldClientCheck.require(green > 40,
                "Deferred camera model accessory did not paint its translucent tint: phase=" + this.phase + ", green=" + green);
        }
    }
}
