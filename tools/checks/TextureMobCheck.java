import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.mob.MobFaceRecorder;
import mchorse.bbs_mod.forms.renderers.mob.MobRestFaces;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.overlay.OverlayTextureTracks;
import mchorse.bbs_mod.modifiers.overlay.TransitionTextureMode;
import mchorse.bbs_mod.modifiers.overlay.TransitionTextureModifier;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.texture.SurfaceTarget;
import mchorse.bbs_mod.utils.keyframes.texture.TextureSurface;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBridge;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenStyle;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.resource.DataConfiguration;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

import org.joml.Vector3f;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

/**
 * Checks, in a world of its own, that mobs join the shared wave of a dissipation: their faces are taken from their renderers,
 * stand upright, and the wave from their feet turns the legs of a zombie before its head. Run it with a game directory of its
 * own; it closes the game when done.
 */
public class TextureMobCheck implements BBSAddonMod
{
    private static final String FOLDER = "textures/_texture_mob_check";
    private static final int GREEN = 0x00FF00FF;

    private static int failures;

    private boolean started;
    private boolean done;
    private int ticks;

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register((client) ->
        {
            if (this.done)
            {
                return;
            }

            if (!this.started && client.getOverlay() == null)
            {
                this.started = true;
                client.options.pauseOnLostFocus = false;
                client.createIntegratedServerLoader().createAndStart("texture-mob-check-" + System.currentTimeMillis(),
                    new LevelInfo("texture-mob-check", GameMode.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), DataConfiguration.SAFE_MODE),
                    new GeneratorOptions(1L, false, false), WorldPresets::createDemoOptions, client.currentScreen);
            }

            if (client.world == null || client.player == null || ++this.ticks < 40)
            {
                return;
            }

            this.done = true;

            try
            {
                run();
                System.out.println(failures > 0 ? "FAIL TextureMobCheck: " + failures + " failure(s)" : "PASS TextureMobCheck ok");
            }
            catch (Throwable error)
            {
                System.out.println("FAIL TextureMobCheck threw");
                error.printStackTrace();
            }
            finally
            {
                client.scheduleStop();
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static void run() throws Exception
    {
        File folder = new File(BBSMod.getAssetsFolder(), FOLDER);

        folder.mkdirs();

        Link red = image(folder, "red", 0xFFFF0000);
        Link green = image(folder, "green", 0xFF00FF00);

        BBSSettings.modifiersEnabled.setRuntimeValue(true);

        for (String id : new String[] {"minecraft:zombie", "minecraft:sheep", "minecraft:creeper", "minecraft:player"})
        {
            List<float[]> quads = MobRestFaces.of(mob(id));
            float low = Float.POSITIVE_INFINITY;
            float high = Float.NEGATIVE_INFINITY;

            for (float[] quad : quads)
            {
                for (int i = 0; i < 4; i++)
                {
                    low = Math.min(low, quad[i * MobFaceRecorder.CORNER + 1]);
                    high = Math.max(high, quad[i * MobFaceRecorder.CORNER + 1]);
                }
            }

            System.out.println(id + ": " + quads.size() + " quads from " + low + " to " + high);
            check(quads.size() >= 6 && low > -0.5F && low < 0.5F && high > 0.8F && high < 2.6F, id + " gives upright faces in blocks");
        }

        MobForm zombie = mob("minecraft:zombie");
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        ModifierStack stack = new ModifierStack("context", ModifierStackKind.REPLAY);
        TransitionTextureModifier transition = new TransitionTextureModifier();

        stack.addModifier(transition);
        transition.mode.set((float) TransitionTextureMode.DISSIPATION.ordinal());
        transition.replace.set(true);
        transition.edgeHardness.set(1F);
        transition.originY.set(0F);

        String id = transition.instanceId.get();
        KeyframeChannel<Link> channel = (KeyframeChannel<Link>) maps.getOrCreate(OverlayTextureTracks.pathOf(id, "self"), KeyframeFactories.LINK);

        channel.insert(0F, red);
        channel.insert(20F, green);
        ModifierReplayOverlay.applyPropertyOverlays(zombie, ModifierKeyframeContext.FILM_REPLAY, maps, 8F, stack);

        Pixels pixels = BBSModClient.getTextures().getPixels(zombie.texture.get());
        /* The sides of the leg and of the head in the layout of the image of a zombie */
        int legs = count(pixels, 0, 20, 16, 32);
        int head = count(pixels, 0, 8, 32, 16);

        pixels.delete();
        check(legs / 192F > head / 256F + 0.3F, "from the feet the wave turns the legs before the head (" + legs + " of 192, " + head + " of 256)");

        ModelForm owner = new ModelForm();
        MobForm above = mob("minecraft:zombie");
        BodyPart part = new BodyPart("");

        owner.model.set("player/steve");
        BBSModClient.getModels().loadModel("player/steve");
        part.setForm(above);
        part.transform.get().translate.set(0F, 3F, 0F);
        owner.parts.addBodyPart(part);

        String chain = "bp/" + part.getUid() + "/";
        Map<String, TextureSurface> surfaces = TextureTweenBridge.surfaces(owner,
            List.of(new SurfaceTarget("self", "", "", red), new SurfaceTarget(chain + "self", chain, "", red)),
            new TextureTweenStyle(TextureTweenMode.DISSIPATION, false, 1, false, 0, false, 0F, 0F, 0F, false, 0.5F, 0F, 0.5F, 0F, 0F, 1F, null, null), null);
        TextureSurface low = surfaces.get("self");
        TextureSurface high = surfaces.get(chain + "self");

        check(low != null && high != null && low.reach() == high.reach(), "a mob part shares the reach of the model it stands on");
        check(low != null && high != null && high.toSpace().transformPosition(new Vector3f()).y > low.toSpace().transformPosition(new Vector3f()).y + 1F, "and stands above it");

        for (File file : folder.listFiles())
        {
            file.delete();
        }

        folder.delete();
    }

    private static MobForm mob(String id)
    {
        MobForm form = new MobForm();

        form.mobID.set(id);

        return form;
    }

    private static int count(Pixels pixels, int left, int top, int right, int bottom)
    {
        int count = 0;

        for (int x = left; x < right; x++)
        {
            for (int y = top; y < bottom; y++)
            {
                count += pixels.getRgba(x, y) == GREEN ? 1 : 0;
            }
        }

        return count;
    }

    private static Link image(File folder, String name, int argb) throws Exception
    {
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);

        for (int x = 0; x < 64; x++)
        {
            for (int y = 0; y < 64; y++)
            {
                image.setRGB(x, y, argb);
            }
        }

        ImageIO.write(image, "png", new File(folder, name + ".png"));

        return Link.assets(FOLDER + "/" + name + ".png");
    }

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }
}
