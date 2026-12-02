import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.graphics.texture.tween.TextureTweenManager;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierLinks;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.overlay.OverlayTextureModifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayTextureTracks;
import mchorse.bbs_mod.modifiers.overlay.TransitionTextureModifier;
import mchorse.bbs_mod.modifiers.overlay.TransitionTextureMode;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.types.variables.RuleMode;
import mchorse.bbs_mod.modifiers.types.variables.VariableRule;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBridge;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

/**
 * Checks the Texture Transition in the client with real images: the color blend and the pixel dissolve over the window between
 * the keys of a track, a key with no image, two transitions stacked, the keyed mode and PBR format changing gradually, and rules
 * writing the parameters. It writes its images into a folder of the assets, deletes it when done, and closes the game.
 */
public class TextureTransitionCheck implements BBSAddonMod
{
    private static final String FOLDER = "textures/_texture_transition_check";
    private static final int SIDE = 8;
    private static final int RED = 0xFF0000FF;
    private static final int GREEN = 0x00FF00FF;
    private static final int BLUE = 0x0000FFFF;
    /* A color blend of red and green halfway */
    private static final int HALFWAY = 0x808000FF;

    private static int failures;

    private static Link red;
    private static Link green;
    private static Link blue;
    private static Link leftBlue;

    private boolean tested;

    /** A billboard form with a blue texture and a film stack with its keys. */
    private static final class Setup
    {
        private final BillboardForm form = new BillboardForm();
        private final ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        private final ModifierStack stack = new ModifierStack("context", ModifierStackKind.REPLAY);

        private Setup()
        {
            this.form.texture.set(blue);
        }

        private <T extends OverlayTextureModifier> T add(T modifier)
        {
            this.stack.addModifier(modifier);

            return modifier;
        }

        @SuppressWarnings("unchecked")
        private KeyframeChannel<Link> track(OverlayTextureModifier modifier)
        {
            String id = modifier.instanceId.get();
            ModifierKeyframeBank bank = this.maps.getActiveBank(id);

            return (KeyframeChannel<Link>) this.maps.getOrCreate(OverlayTextureTracks.pathOf(id, bank, "self"), KeyframeFactories.LINK);
        }

        @SuppressWarnings("unchecked")
        private void key(TransitionTextureModifier modifier, String param, float tick, float value)
        {
            String id = modifier.instanceId.get();
            String path = ModifierKeyframePaths.path(id, this.maps.getActiveBank(id), param);

            ((KeyframeChannel<Float>) this.maps.getOrCreate(path, KeyframeFactories.FLOAT)).insert(tick, value);
        }

        private Link pass(float tick)
        {
            ModifierReplayOverlay.applyPropertyOverlays(this.form, ModifierKeyframeContext.FILM_REPLAY, this.maps, tick, this.stack);

            return this.form.texture.get();
        }
    }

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
                    System.out.println("FAIL TextureTransitionCheck threw");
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

        red = image(folder, "red", RED, RED);
        green = image(folder, "green", GREEN, GREEN);
        blue = image(folder, "blue", BLUE, BLUE);
        leftBlue = image(folder, "left_blue", BLUE, 0);

        TextureTweenManager.get().invalidateAll();

        /* The runtime value is not saved: the setting of the user stays as it is */
        BBSSettings.modifiersEnabled.setRuntimeValue(true);

        try
        {
            check(ModifierRegistry.INSTANCE.get(Link.bbs("transition_texture")) != null, "the type is registered");

            checkPanel();
            checkWindow();
            checkEmptySide();
            checkDissolve();
            checkStack();
            checkBlockPerForm();
            checkDissipation();
            checkSurface();
            checkParameters();
            checkModeChange();
            checkFormatChange();
            checkRules();
            checkLeaks();
        }
        finally
        {
            BBSSettings.modifiersEnabled.setRuntimeValue(null);
            TextureTweenManager.get().invalidateAll();
        }

        System.out.println(failures > 0 ? "FAIL TextureTransitionCheck: " + failures + " failure(s)" : "PASS TextureTransitionCheck ok");
    }

    private static void checkPanel()
    {
        IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(Link.bbs("transition_texture"));
        TransitionTextureModifier transition = new TransitionTextureModifier();
        UIModifierPanel panel = descriptor == null ? null : descriptor.createEditorPanel(transition);

        check(panel != null, "the type has a panel");

        if (panel != null)
        {
            panel.fill(transition);
            check(panel.getModifier() == transition, "which shows a modifier");
        }
    }

    private static void checkWindow()
    {
        Setup setup = new Setup();
        TransitionTextureModifier transition = setup.add(new TransitionTextureModifier());
        KeyframeChannel<Link> track = setup.track(transition);

        track.insert(10F, red);
        track.insert(30F, green);

        check(blue.equals(setup.pass(5F)), "before its first key the track lets the texture through");
        check(red.equals(setup.pass(10F)) && green.equals(setup.pass(30F)), "on the keys the images are shown as they are");

        Link middle = setup.pass(20F);

        check(TextureTweenBridge.isRuntimeLink(middle) && all(middle, HALFWAY), "halfway between two keys the colors are blended");
        check(blue.equals(setup.form.texture.getOriginalValue()), "the stored texture is not touched");

        track.get(1).setTick(50F);
        check(all(setup.pass(20F), 0xBF4000FF), "moving a key changes how long the transition lasts");
        track.get(1).setTick(30F);

        transition.mode.set((float) TransitionTextureMode.OFF.ordinal());
        check(red.equals(setup.pass(20F)), "off: the image changes at the key, as in an overlay");
        transition.mode.set((float) TransitionTextureMode.COLOR.ordinal());

        transition.envelope.set(0F);
        check(blue.equals(setup.pass(20F)), "at no intensity nothing is laid");
        transition.envelope.set(1F);

        check(red.equals(TextureTweenBridge.recoverPersistentSource(setup.pass(20F), null, null)), "a transition that reaches saved data turns back into its first image");
    }

    private static void checkEmptySide()
    {
        Setup setup = new Setup();
        TransitionTextureModifier transition = setup.add(new TransitionTextureModifier());
        KeyframeChannel<Link> track = setup.track(transition);

        track.insert(0F, ModifierLinks.NONE);
        track.insert(20F, green);

        check(blue.equals(setup.pass(0F)), "a key with no image lets the texture through");
        check(all(setup.pass(10F), 0x00807FFF), "from no image the next one fades in over what is below");

        transition.hideBelow.set(true);
        check(all(setup.pass(10F), 0x00FF0080), "without what is below it fades in out of nothing");
    }

    private static void checkDissolve()
    {
        Setup setup = new Setup();
        TransitionTextureModifier transition = setup.add(new TransitionTextureModifier());
        KeyframeChannel<Link> track = setup.track(transition);

        track.insert(0F, red);
        track.insert(20F, green);
        transition.mode.set((float) TransitionTextureMode.PIXEL_DISSOLVE.ordinal());

        int[] forward = texels(setup.pass(10F));
        int changed = count(forward, GREEN);

        check(count(forward, RED) + changed == SIDE * SIDE && changed > 8 && changed < 56, "a dissolve has texels of one image or the other, never a blend (" + changed + ")");
        check(count(texels(setup.pass(15F)), GREEN) > changed, "and more of the second one as it goes");

        transition.reverse.set(true);
        check(!java.util.Arrays.equals(forward, texels(setup.pass(10F))), "reversed, the blocks change in another order");
        transition.reverse.set(false);

        transition.blockSize.set((float) SIDE);

        int[] block = texels(setup.pass(10F));

        check(count(block, block[0]) == SIDE * SIDE, "a block of the size of the image changes as one");
    }

    @SuppressWarnings("unchecked")
    private static void checkBlockPerForm()
    {
        Setup setup = new Setup();
        TransitionTextureModifier transition = setup.add(new TransitionTextureModifier());
        BillboardForm child = new BillboardForm();
        BodyPart part = new BodyPart("");

        child.texture.set(blue);
        part.setForm(child);
        setup.form.parts.addBodyPart(part);
        transition.mode.set((float) TransitionTextureMode.PIXEL_DISSOLVE.ordinal());

        String id = transition.instanceId.get();
        ModifierKeyframeBank bank = setup.maps.getActiveBank(id);
        String formId = "bp/" + part.getUid() + "/self";

        for (String track : new String[] {"self", formId})
        {
            KeyframeChannel<Link> channel = (KeyframeChannel<Link>) setup.maps.getOrCreate(OverlayTextureTracks.pathOf(id, bank, track), KeyframeFactories.LINK);

            channel.insert(0F, red);
            channel.insert(20F, green);
        }

        ((KeyframeChannel<Float>) setup.maps.getOrCreate(ModifierKeyframePaths.blockTrackPath(id, bank, formId), KeyframeFactories.FLOAT)).insert(0F, (float) SIDE);

        int[] own = texels(setup.pass(10F));
        int[] parts = texels(child.texture.get());

        check(count(own, own[0]) < SIDE * SIDE && count(parts, parts[0]) == SIDE * SIDE, "a body part with a block of its own dissolves with it, the others with the one of the modifier");
    }

    private static void checkDissipation()
    {
        Setup setup = new Setup();
        TransitionTextureModifier transition = setup.add(new TransitionTextureModifier());

        setup.track(transition).insert(0F, red);
        setup.track(transition).insert(20F, green);
        transition.mode.set((float) TransitionTextureMode.DISSIPATION.ordinal());
        transition.hideBelow.set(true);
        transition.edgeHardness.set(1F);

        int[] half = texels(setup.pass(5F));
        int left = count(half, RED);

        check(left > 0 && count(half, 0) > 0 && count(half, GREEN) == 0, "a dissipation leaves some texels of the image and empties the others (" + left + ")");
        check(count(texels(setup.pass(20F)), 0) == SIDE * SIDE, "after it the image stays gone");

        transition.hideBelow.set(false);
        check(blue.equals(setup.pass(30F)), "gone over what is below shows that");
        check(count(texels(setup.pass(5F)), BLUE) > 0, "and through the holes of a dissipation too");
        transition.hideBelow.set(true);

        transition.reverse.set(true);

        int[] coming = texels(setup.pass(5F));

        check(count(coming, GREEN) > 0 && count(coming, 0) > 0 && count(coming, RED) == 0, "reversed, the next image comes out of nothing");
        transition.reverse.set(false);

        transition.replace.set(true);

        int[] replaced = texels(setup.pass(5F));

        check(count(replaced, RED) > 0 && count(replaced, GREEN) > 0 && count(replaced, 0) == 0, "replacing, each block turns into the next image");
        check(green.equals(setup.pass(30F)), "and nothing stays gone");

        transition.originX.set(0F);
        transition.originY.set(0F);
        check(!java.util.Arrays.equals(replaced, texels(setup.pass(5F))), "the wave starts at the origin");

        transition.originX.set(0.5F);
        transition.originY.set(0.5F);
        check(java.util.Arrays.equals(replaced, texels(setup.pass(5F))), "and the same origin makes the same wave");

        transition.edgeHardness.set(0F);

        int[] soft = texels(setup.pass(5F));

        check(count(soft, RED) + count(soft, GREEN) < SIDE * SIDE, "a soft edge blends the texels of the wave");
    }

    /** The wave crosses the surface of a model, on the owner form and on a body part that is one. */
    @SuppressWarnings("unchecked")
    private static void checkSurface()
    {
        BBSModClient.getModels().loadModel("player/steve");

        Setup flat = new Setup();
        TransitionTextureModifier transition = flat.add(new TransitionTextureModifier());
        ModelForm model = new ModelForm();
        BodyPart part = new BodyPart("");

        model.model.set("player/steve");
        part.setForm(model);
        flat.form.parts.addBodyPart(part);
        transition.mode.set((float) TransitionTextureMode.DISSIPATION.ordinal());
        transition.replace.set(true);
        transition.edgeHardness.set(1F);

        String id = transition.instanceId.get();
        ModifierKeyframeBank bank = flat.maps.getActiveBank(id);

        for (String track : new String[] {"self", "bp/" + part.getUid() + "/self"})
        {
            KeyframeChannel<Link> channel = (KeyframeChannel<Link>) flat.maps.getOrCreate(OverlayTextureTracks.pathOf(id, bank, track), KeyframeFactories.LINK);

            channel.insert(0F, red);
            channel.insert(20F, green);
        }

        int[] plane = texels(flat.pass(5F));
        int[] surface = texels(model.texture.get());

        check(count(surface, RED) > 0 && count(surface, GREEN) > 0 && !java.util.Arrays.equals(plane, surface), "a body part that is a model dissolves along its surface, a billboard along its image");
    }

    private static void checkStack()
    {
        Setup setup = new Setup();
        TransitionTextureModifier lower = setup.add(new TransitionTextureModifier());
        TransitionTextureModifier upper = setup.add(new TransitionTextureModifier());

        setup.track(lower).insert(0F, red);
        setup.track(lower).insert(20F, green);
        setup.track(upper).insert(0F, ModifierLinks.NONE);
        setup.track(upper).insert(20F, leftBlue);

        Link mixed = setup.pass(10F);

        /* The upper one fades a half blue image in; the lower one goes on under it, seen whole where the upper is transparent */
        check(sides(mixed, 0x40407FFF, HALFWAY), "two transitions stacked: the one below goes on under the one above");

        int[] later = texels(setup.pass(15F));

        check(later[SIDE - 1] == 0x40BF00FF, "and it keeps changing with its own keys");

        upper.hideBelow.set(true);
        check(sides(setup.pass(10F), 0x0000FF80, 0), "without what is below, the one above takes the place of what it covers");
        upper.hideBelow.set(false);

        setup.stack.removeModifier(lower);
        setup.stack.addModifier(lower);
        check(all(setup.pass(10F), HALFWAY), "in the other order the opaque transition covers the other one");
    }

    private static void checkParameters()
    {
        Setup lit = new Setup();
        TransitionTextureModifier flashing = lit.add(new TransitionTextureModifier());

        lit.track(flashing).insert(0F, red);
        lit.track(flashing).insert(20F, green);
        flashing.flash.set(true);
        flashing.flashR.set(0F);
        flashing.flashG.set(0F);

        int texel = texels(lit.pass(10F))[0];

        check(((texel >>> 8) & 0xFF) > 150, "the flash lights the changing texels with its color");
    }

    /** A red to green track with the mode keyed from one at tick 0 to another at tick 20. */
    private static Setup changing(TransitionTextureMode from, TransitionTextureMode to)
    {
        Setup setup = new Setup();
        TransitionTextureModifier transition = setup.add(new TransitionTextureModifier());

        setup.track(transition).insert(0F, red);
        setup.track(transition).insert(20F, green);
        setup.key(transition, "mode", 0F, from.ordinal());
        setup.key(transition, "mode", 20F, to.ordinal());

        return setup;
    }

    private static void checkModeChange()
    {
        Setup setup = changing(TransitionTextureMode.OFF, TransitionTextureMode.COLOR);

        /* Halfway: the image as it is (red) and the color blend, one over the other by half */
        check(all(setup.pass(10F), 0xBF4000FF), "between two keys of the mode, one way of going fades into the other");

        int[] apart = texels(changing(TransitionTextureMode.OFF, TransitionTextureMode.PIXEL_DISSOLVE).pass(10F));
        int still = count(apart, RED);
        int faded = 0;

        for (int texel : apart)
        {
            faded += near(texel, 0x7F8000FF) ? 1 : 0;
        }

        check(still > 0 && faded > 0 && still + faded == SIDE * SIDE, "two modes apart fade into each other, without passing through the one in between (" + still + ", " + faded + ")");

        int[] both = texels(changing(TransitionTextureMode.COLOR, TransitionTextureMode.PIXEL_DISSOLVE).pass(10F));
        int mixed = 0;

        for (int texel : both)
        {
            mixed += near(texel, 0xBF4000FF) || near(texel, 0x40BF00FF) ? 1 : 0;
        }

        check(mixed == SIDE * SIDE, "two transitions fade into each other texel by texel (" + mixed + ")");

        Setup held = new Setup();
        TransitionTextureModifier transition = held.add(new TransitionTextureModifier());
        String id = transition.instanceId.get();

        held.track(transition).insert(0F, red);
        held.track(transition).insert(20F, green);
        held.key(transition, "mode", 0F, TransitionTextureMode.OFF.ordinal());
        held.key(transition, "mode", 20F, TransitionTextureMode.COLOR.ordinal());
        ((KeyframeChannel<?>) held.maps.get(ModifierKeyframePaths.path(id, held.maps.getActiveBank(id), "mode"))).get(0).getInterpolation().setInterp(Interpolations.CONST);
        check(red.equals(held.pass(10F)), "with a constant interpolation the mode holds its value");
    }

    private static void checkFormatChange()
    {
        Setup setup = new Setup();
        TransitionTextureModifier transition = setup.add(new TransitionTextureModifier());

        setup.track(transition).insert(0F, red);
        setup.track(transition).insert(20F, green);
        transition.flash.set(true);
        transition.pbrGlow.set(true);
        transition.pbrFormat.set(0F);

        int lab = specular(setup.pass(10F));

        check((lab & 0xFF) > 200 && ((lab >>> 8) & 0xFF) == 0, "LabPBR: the glow goes to the alpha of the specular map");

        setup.key(transition, "pbr_format", 0F, 0F);
        setup.key(transition, "pbr_format", 20F, 1F);

        int half = specular(setup.pass(10F));
        int alpha = half & 0xFF;
        int blue = (half >>> 8) & 0xFF;

        check(alpha > 100 && alpha < 116 && blue > 100 && blue < 116, "between LabPBR and SEUS the glow is shared by both channels (" + alpha + ", " + blue + ")");
    }

    private static int specular(Link link)
    {
        Pixels pixels = TextureTweenManager.get().copyPixels(new Link(link.source, link.path.replace(".png", "_s.png")));

        if (pixels == null)
        {
            System.out.println("no specular map for " + link);

            return 0;
        }

        int texel = pixels.getRgba(0, 0);

        pixels.delete();

        return texel;
    }

    private static void checkRules()
    {
        Setup setup = new Setup();
        VariablesModifier variables = new VariablesModifier();

        setup.stack.addModifier(variables);

        TransitionTextureModifier transition = setup.add(new TransitionTextureModifier());
        VariableRule mode = new VariableRule("rule");

        setup.track(transition).insert(0F, red);
        setup.track(transition).insert(20F, green);

        /* Every instance (there is one) gets the value of the rule */
        mode.targetModifier.set(transition.instanceId.get());
        mode.targetParam.set("mode");
        mode.mode.set(RuleMode.EVERY_N.id);
        mode.n.set(1);
        mode.value.set((float) TransitionTextureMode.OFF.ordinal());
        variables.rules.addRule(mode);
        check(red.equals(setup.pass(10F)), "a rule writes the mode of the transition");

        mode.value.set((float) TransitionTextureMode.PIXEL_DISSOLVE.ordinal());

        int[] dissolve = texels(setup.pass(10F));

        check(count(dissolve, RED) + count(dissolve, GREEN) == SIDE * SIDE, "and the one it writes is the one made");

        mode.targetParam.set("envelope");
        mode.value.set(0F);
        check(blue.equals(setup.pass(10F)), "a rule writes the intensity");

        mode.targetParam.set("time");
        mode.value.set(5F);
        check(all(setup.pass(10F), 0xBF4000FF), "a rule on the time of the modifier moves where its tracks are read");
    }

    private static void checkLeaks()
    {
        Setup setup = new Setup();
        TransitionTextureModifier transition = setup.add(new TransitionTextureModifier());

        setup.track(transition).insert(0F, red);
        setup.track(transition).insert(1000F, green);

        int most = 0;

        for (int frame = 1; frame < 500; frame++)
        {
            TextureTweenManager.get().beginFrame();
            setup.pass(frame);
            most = Math.max(most, (int) BBSModClient.getTextures().textures.keySet().stream().filter(TextureTweenBridge::isRuntimeLink).count());
        }

        check(most <= 64 * 3, "500 frames of a transition never keep more textures than the limit (" + most + ")");
    }

    private static Link image(File folder, String name, int left, int right) throws Exception
    {
        BufferedImage image = new BufferedImage(SIDE, SIDE, BufferedImage.TYPE_INT_ARGB);

        for (int x = 0; x < SIDE; x++)
        {
            for (int y = 0; y < SIDE; y++)
            {
                /* RGBA to the ARGB of the image */
                image.setRGB(x, y, Integer.rotateRight(x < SIDE / 2 ? left : right, 8));
            }
        }

        ImageIO.write(image, "png", new File(folder, name + ".png"));

        return Link.assets(FOLDER + "/" + name + ".png");
    }

    /** The texels of a runtime texture, row by row. */
    private static int[] texels(Link link)
    {
        int[] texels = new int[SIDE * SIDE];
        Pixels pixels = TextureTweenBridge.isRuntimeLink(link) ? TextureTweenManager.get().copyPixels(link) : null;

        if (pixels == null)
        {
            System.out.println("no pixels for " + link);

            return texels;
        }

        for (int i = 0; i < texels.length; i++)
        {
            texels[i] = pixels.getRgba(i % SIDE, i / SIDE);
        }

        pixels.delete();

        return texels;
    }

    private static int count(int[] texels, int color)
    {
        int count = 0;

        for (int texel : texels)
        {
            count += texel == color ? 1 : 0;
        }

        return count;
    }

    /** Whether the left and the right halves are these colors, give or take a rounding. */
    private static boolean sides(Link link, int left, int right)
    {
        int[] texels = texels(link);
        boolean same = near(texels[0], left) && near(texels[SIDE - 1], right);

        if (!same)
        {
            System.out.println(String.format("texels %08X %08X, expected %08X %08X", texels[0], texels[SIDE - 1], left, right));
        }

        return same;
    }

    private static boolean all(Link link, int color)
    {
        return sides(link, color, color);
    }

    private static boolean near(int a, int b)
    {
        for (int shift = 0; shift < 32; shift += 8)
        {
            if (Math.abs(((a >>> shift) & 0xFF) - ((b >>> shift) & 0xFF)) > 1)
            {
                return false;
            }
        }

        return true;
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
