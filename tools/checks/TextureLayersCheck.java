import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenStyle;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTransition;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.graphics.texture.TextureManager;
import mchorse.bbs_mod.graphics.texture.tween.TextureTweenManager;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.overlay.OverlayTextureModifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayTextureTracks;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.texture.TextureComposition;
import mchorse.bbs_mod.utils.keyframes.texture.TextureLayer;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBridge;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

/**
 * Checks the mixing of texture layers in the client with real images: two layers composite with alpha, a layer that covers
 * everything makes no texels, a mix is made once per recipe, the {@code _n} map follows the color, a runtime texture can be what
 * is under a mix, a model with its default texture has that one under it, and many frames of changing mixes leave no more
 * textures than the limit. It writes its images into a folder of
 * the assets, deletes it when done, and closes the game.
 */
public class TextureLayersCheck implements BBSAddonMod
{
    private static final String FOLDER = "textures/_texture_layers_check";
    private static final int RED = 0xFF0000FF;
    private static final int GREEN = 0x00FF00FF;
    private static final int BLUE = 0x0000FFFF;
    private static final int BUMPED = 0xC864FFFF;
    /* How many runtime textures can be alive at once: the slots times their color and map textures */
    private static final int LIMIT = 64 * 3;

    private static int failures;

    private boolean tested;

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
            {
                if (this.tested || client.getOverlay() != null)
                {
                    return;
                }

                this.tested = true;

                File folder = new File(BBSMod.getAssetsFolder(), FOLDER);

                try
                {
                    run(folder);
                }
                catch (Throwable error)
                {
                    System.out.println("FAIL TextureLayersCheck threw");
                    error.printStackTrace();
                }
                finally
                {
                    delete(folder);
                    client.scheduleStop();
                }
            }));
    }

    private static void run(File folder) throws Exception
    {
        folder.mkdirs();

        /* Two texels each: "half" is green on the first and transparent on the second */
        Link base = image(folder, "base", RED, RED);
        Link half = image(folder, "half", GREEN, 0);
        Link blue = image(folder, "blue", BLUE, BLUE);
        Link other = image(folder, "other", BLUE, 0);

        image(folder, "half_n", BUMPED, BUMPED);

        TextureTweenManager.get().invalidateAll();

        /* The runtime value is not saved: the setting of the user stays as it is */
        BBSSettings.modifiersEnabled.setRuntimeValue(true);

        try
        {
            Link wide = image(folder, "wide", 4, 1, GREEN, 0, GREEN, 0);

            checkShape(base, wide);
            checkPlain(base, half, blue);
            checkMix(base, half, blue);
            checkRuntimeSources(base, half, other);
            checkModifier(base, half);
            checkModelBelow(half);
            checkAnimated(folder, half);
            checkTween(base, blue, half);
            checkPlainTrack(base);
            checkLeaks(base, blue);
        }
        finally
        {
            BBSSettings.modifiersEnabled.setRuntimeValue(null);
            TextureTweenManager.get().invalidateAll();
        }

        check(runtimeTextures() == 0, "dropping everything leaves no runtime texture");

        System.out.println(failures > 0 ? "FAIL TextureLayersCheck: " + failures + " failure(s)" : "PASS TextureLayersCheck ok");
    }

    private static void checkShape(Link base, Link wide) throws Exception
    {
        ValueLink value = value(base);

        lay(value, "a", wide, 255, true);

        Pixels pixels = TextureTweenManager.get().copyPixels(value.get());

        check(pixels != null && pixels.width == 4 && pixels.height == 2, "the mix keeps the shape of the bottom image at the finest resolution");

        if (pixels != null)
        {
            pixels.delete();
        }

        value.clearLayers(ValueLink.Layer.REPLAY);
        TextureTweenManager.get().invalidateAll();
    }

    private static void checkPlain(Link base, Link half, Link blue)
    {
        ValueLink value = value(base);

        lay(value, "a", half, 255, false);
        check(half.equals(value.get()), "a full layer in place is the image itself");
        check(half.equals(value.getFoundation()), "and counts as the texture");

        value.clearLayers(ValueLink.Layer.REPLAY);
        lay(value, "a", blue, 255, true);
        check(blue.equals(value.get()), "a full layer over with no transparent texel is the image itself");
        check(runtimeTextures() == 0, "a layer that covers everything makes no texels");

        value.clearLayers(ValueLink.Layer.REPLAY);
        check(base.equals(value.get()), "with no layers the value shows");
    }

    private static void checkMix(Link base, Link half, Link blue) throws Exception
    {
        ValueLink value = value(base);

        lay(value, "a", half, 255, true);

        Link mixed = value.get();

        check(TextureTweenBridge.isRuntimeLink(mixed), "a transparent texel over an image makes a mix");
        check(base.equals(value.getFoundation()), "whose foundation is what is under it");
        check(texels(mixed, GREEN, RED), "over: the layer where it is opaque, the base where it is not");
        check(texels(normalOf(mixed), BUMPED, TextureComposition.FLAT_NORMAL), "the _n map follows the color: the layer's where it covers, flat elsewhere");
        check(mixed.equals(value.get()), "the same recipe is the same texture");

        lay(value, "b", blue, 128, true);

        Link two = value.get();

        check(!mixed.equals(two) && texels(two, 0x007F80FF, 0x7F0080FF), "two layers composite with alpha, in order");

        value.clearLayers(ValueLink.Layer.REPLAY);
        lay(value, "a", half, 128, false);
        check(texels(value.get(), 0x7F8000FF, 0xFF00007F), "in place at half opacity fades towards the layer, transparency included");

        check(base.equals(TextureTweenBridge.recoverPersistentSource(two, null, null)), "a mix that reaches saved data turns back into its base");

        /* A form with no texture of its own: below the layer there is nothing */
        ValueLink empty = value(null);

        lay(empty, "a", blue, 128, true);
        check(texels(empty.get(), 0x0000FF80, 0x0000FF80), "over nothing, the opacity is the alpha");

        /* What cannot be read is not mixed */
        ValueLink broken = value(base);
        Link missing = Link.assets(FOLDER + "/missing.png");

        lay(broken, "a", missing, 128, true);
        check(missing.equals(broken.get()), "a missing image shows whole from half opacity up");
        lay(broken, "a", missing, 127, true);
        check(base.equals(broken.get()), "and not below it");

        TextureTweenManager.get().invalidateLink(base);

        ValueLink again = value(base);

        lay(again, "a", half, 255, true);

        Link renewed = again.get();

        check(!renewed.equals(mixed) && texels(renewed, GREEN, RED), "changing a file drops the mixes made from it, and they are made again");
    }

    private static void checkRuntimeSources(Link base, Link half, Link other) throws Exception
    {
        ValueLink lower = value(base);

        lay(lower, "a", half, 255, true);

        /* As a tween of the texture track: the value holds a runtime texture */
        ValueLink upper = value(base);

        upper.setRuntimeValue(lower.get());
        lay(upper, "a", other, 128, true);
        check(texels(upper.get(), 0x007F80FF, RED), "a runtime texture can be what is under a mix");

        check(BBSModClient.getTextures().getExtruder().get(upper.get()) != null, "an extruded form can read a runtime texture");
    }

    private static void checkModifier(Link base, Link half)
    {
        BillboardForm form = new BillboardForm();
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        ModifierStack stack = new ModifierStack("context", ModifierStackKind.REPLAY);
        OverlayTextureModifier overlay = new OverlayTextureModifier();

        form.texture.set(base);
        stack.addModifier(overlay);
        key(maps, overlay, "self", half);

        ModifierReplayOverlay.applyPropertyOverlays(form, ModifierKeyframeContext.FILM_REPLAY, maps, 0F, stack);
        check(TextureTweenBridge.isRuntimeLink(form.texture.get()), "the modifier mixes its image over the texture of the form");
        check(base.equals(form.texture.getOriginalValue()), "the stored texture is not touched");

        overlay.useBelow.set(false);
        ModifierReplayOverlay.applyPropertyOverlays(form, ModifierKeyframeContext.FILM_REPLAY, maps, 0F, stack);
        check(half.equals(form.texture.get()), "without what is below, the image takes the place of the texture");

        overlay.envelope.set(0F);
        ModifierReplayOverlay.applyPropertyOverlays(form, ModifierKeyframeContext.FILM_REPLAY, maps, 0F, stack);
        check(base.equals(form.texture.get()), "at no intensity the texture of the form shows");

        overlay.envelope.set(1F);
        overlay.muted.set(true);
        ModifierReplayOverlay.applyPropertyOverlays(form, ModifierKeyframeContext.FILM_REPLAY, maps, 0F, stack);
        check(base.equals(form.texture.get()), "muted: nothing is laid");
    }

    /** An animated image is mixed with the frame it shows, and goes on animating. */
    private static void checkAnimated(File folder, Link half) throws Exception
    {
        /* Two frames of two texels, one above the other: red, then blue */
        Link strip = image(folder, "strip", 2, 2, RED, RED, BLUE, BLUE);

        try (FileWriter writer = new FileWriter(new File(folder, "strip.png.mcmeta")))
        {
            writer.write("{\"animation\": {\"frametime\": 1, \"height\": 1, \"width\": 2}}");
        }

        TextureManager textures = BBSModClient.getTextures();
        ValueLink alone = value(half);

        lay(alone, "a", strip, 255, true);
        check(strip.equals(alone.get()), "an animated image that covers everything is shown as it is");

        ValueLink value = value(strip);

        lay(value, "a", half, 255, true);

        int offset = textures.getTickOffset();
        int start = textures.getAnimationTick() - offset;

        textures.setTickOffset(-start);
        check(texels(value.get(), GREEN, RED), "a mix over an animated image takes its first frame");
        textures.setTickOffset(1 - start);
        check(texels(value.get(), GREEN, BLUE), "and the second one when it is the one shown");

        Link tween = tween(strip, half).get();
        Pixels pixels = TextureTweenManager.get().copyPixels(tween);

        check(pixels != null && pixels.height == 1, "a tween of an animated image takes a frame, not the strip");

        if (pixels != null)
        {
            pixels.delete();
        }

        check(strip.equals(TextureTweenBridge.recoverPersistentSource(tween, null, null)), "and turns back into the image when stored");
        textures.setTickOffset(offset);
    }

    /** A model form that sets no texture shows the one of its model, so that is what a layer is mixed over. */
    private static void checkModelBelow(Link half) throws Exception
    {
        ModelInstance model = BBSModClient.getModels().loadModel("player/steve");
        ModelForm form = new ModelForm();

        form.model.set("player/steve");
        lay(form.texture, "a", half, 255, true);

        Link mixed = form.texture.get();

        check(TextureTweenBridge.isRuntimeLink(mixed), "a layer with transparent texels mixes over the default texture of a model");
        check(form.texture.getFoundation() == null, "and the model still counts as showing its default, so its materials keep their own");

        Pixels shown = TextureTweenManager.get().copyPixels(mixed);
        Pixels own = BBSModClient.getTextures().getPixels(model.texture);

        check(shown != null && shown.width == own.width && shown.height == own.height, "the mix has the size of the texture of the model");

        if (shown != null)
        {
            /* The left half of the layer is green, the right one transparent; the second spot is on an arm of the skin */
            int x = own.width * 45 / 64;
            int y = own.height * 24 / 64;

            check(shown.getRgba(own.width / 8, y) == GREEN && shown.getRgba(x, y) == own.getRgba(x, y) && (own.getRgba(x, y) & 0xFF) != 0, "the layer where it is opaque, the texture of the model where it is not");
            shown.delete();
        }

        own.delete();
    }

    /** The transitions share the slots with the mixes. */
    private static void checkTween(Link base, Link blue, Link half)
    {
        ValueLink value = tween(base, blue);
        Link tween = value.get();

        check(TextureTweenBridge.isRuntimeLink(tween) && texels(tween, 0x800080FF, 0x800080FF), "a color blend is made");
        check(tween.equals(tween(base, blue).get()), "and the same step is the same texture");
        check(base.equals(TextureTweenBridge.recoverPersistentSource(tween, null, null)), "and turns back into its first image when stored");

        lay(value, "a", half, 255, true);
        check(texels(value.get(), GREEN, 0x800080FF), "a layer mixes over a transition that is under way");
    }

    /** A value halfway through a color blend from one image to another. */
    private static ValueLink tween(Link from, Link to)
    {
        ValueLink value = value(from);
        TextureTweenStyle style = new TextureTweenStyle(TextureTweenMode.COLOR_BLEND, false, 1, false, 0, false, 0F, 0F, 0F, false, 0.5F, 0.5F, 0.5F, 0F);

        value.putLayer(ValueLink.Layer.REPLAY, "tween", new TextureLayer(null, 255, false, new TextureTransition(from, to, TextureTransition.stepOf(0.5F), style)));

        return value;
    }

    /** The texture track is a plain link track: no tween between its keys, and the fields old films wrote are left out. */
    private static void checkPlainTrack(Link base)
    {
        KeyframeChannel<Link> track = new KeyframeChannel<>("texture", KeyframeFactories.LINK);
        Link other = Link.assets("textures/_other.png");

        track.insert(0F, base);
        track.insert(20F, other);

        MapType old = (MapType) track.get(0).toData();

        old.putInt("texture_tween_mode", 0);
        old.putBool("texture_tween_replace", true);
        track.get(0).fromData(old);

        MapType saved = (MapType) track.get(0).toData();

        check(!saved.has("texture_tween_mode") && !saved.has("texture_tween_replace"), "a key of an old film loads without its tween");
        check(base.equals(track.interpolate(10F)) && other.equals(track.interpolate(20F)), "and holds its image up to the next key");
    }

    private static void checkLeaks(Link base, Link blue)
    {
        ValueLink value = value(base);
        List<Link> made = new ArrayList<>();
        int most = 0;

        for (int frame = 0; frame < 500; frame++)
        {
            TextureTweenManager.get().beginFrame();
            lay(value, "a", blue, 1 + frame % 254, true);
            made.add(value.get());
            BBSModClient.getTextures().getExtruder().get(value.get());
            most = Math.max(most, runtimeTextures());
        }

        check(most <= LIMIT, "500 frames of changing mixes never keep more than the limit (" + most + ")");
        check(!BBSModClient.getTextures().textures.containsKey(made.get(0)), "the oldest textures are deleted");
    }

    private static ValueLink value(Link link)
    {
        ValueLink value = new ValueLink("texture", null);

        value.set(link);

        return value;
    }

    private static void lay(ValueLink value, String owner, Link image, int opacity, boolean useBelow)
    {
        value.putLayer(ValueLink.Layer.REPLAY, owner, new TextureLayer(image, opacity, useBelow));
    }

    @SuppressWarnings("unchecked")
    private static void key(ModifierKeyframeMaps maps, OverlayTextureModifier overlay, String trackId, Link link)
    {
        String id = overlay.instanceId.get();
        ModifierKeyframeBank bank = maps.getActiveBank(id);
        KeyframeChannel<Link> channel = (KeyframeChannel<Link>) maps.getOrCreate(OverlayTextureTracks.pathOf(id, bank, trackId), KeyframeFactories.LINK);

        channel.insert(0F, link);
    }

    private static Link image(File folder, String name, int first, int second) throws Exception
    {
        return image(folder, name, 2, 1, first, second);
    }

    private static Link image(File folder, String name, int width, int height, int... texels) throws Exception
    {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);

        for (int i = 0; i < texels.length; i++)
        {
            /* RGBA to the ARGB of the image */
            image.setRGB(i % width, i / width, Integer.rotateRight(texels[i], 8));
        }

        ImageIO.write(image, "png", new File(folder, name + ".png"));

        return Link.assets(FOLDER + "/" + name + ".png");
    }

    private static Link normalOf(Link link)
    {
        return new Link(link.source, link.path.replace(".png", "_n.png"));
    }

    /** Whether the two texels of a runtime texture are these. */
    private static boolean texels(Link link, int first, int second)
    {
        Pixels pixels = TextureTweenManager.get().copyPixels(link);

        if (pixels == null)
        {
            System.out.println("no pixels for " + link);

            return false;
        }

        int a = pixels.getRgba(0, 0);
        int b = pixels.getRgba(1, 0);
        boolean same = a == first && b == second;

        if (!same)
        {
            System.out.println(String.format("texels %08X %08X, expected %08X %08X", a, b, first, second));
        }

        pixels.delete();

        return same;
    }

    private static int runtimeTextures()
    {
        return (int) BBSModClient.getTextures().textures.keySet().stream().filter(TextureTweenBridge::isRuntimeLink).count();
    }

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static void delete(File folder)
    {
        File[] files = folder.listFiles();

        if (files != null)
        {
            for (File file : files)
            {
                file.delete();
            }
        }

        folder.delete();
    }
}
