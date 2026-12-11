import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.keyframes.ModifierLinks;
import mchorse.bbs_mod.modifiers.overlay.TransitionWindow;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTransition;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenStyle;

/**
 * Checks the window of a texture transition (the segment between two keys and its progress), a choice between two keys and the
 * rule that keeps an image gone after a dissipation that replaces nothing. It is plain Java and makes no pixels.
 */
public class TransitionWindowCheck
{
    private static final Link FIRST = Link.bbs("textures/first.png");
    private static final Link SECOND = Link.bbs("textures/second.png");

    private static final TextureTweenStyle OFF = style(TextureTweenMode.DIRECT_REPLACEMENT, false);
    private static final TextureTweenStyle COLOR = style(TextureTweenMode.COLOR_BLEND, false);
    private static final TextureTweenStyle AWAY = style(TextureTweenMode.DISSIPATION, false);
    private static final TextureTweenStyle BACK = style(TextureTweenMode.DISSIPATION, true);

    private static int failures;

    public static void main(String[] args)
    {
        checkWindow();
        checkGone();
        checkChoice();
        checkFirstImage();

        System.out.println(failures > 0 ? "FAIL TransitionWindowCheck: " + failures + " failure(s)" : "PASS TransitionWindowCheck ok");

        if (failures > 0)
        {
            System.exit(1);
        }
    }

    private static void checkWindow()
    {
        KeyframeChannel<Link> channel = new KeyframeChannel<>("texture/self", KeyframeFactories.LINK);

        check(TransitionWindow.at(channel, 0F) == null, "no keys, no window");

        channel.insert(10F, FIRST);
        channel.insert(30F, SECOND);

        check(TransitionWindow.at(channel, 5F) == null, "before the first key there is none either");

        TransitionWindow middle = TransitionWindow.at(channel, 20F);

        check(middle.between() && middle.changes() && FIRST.equals(middle.from()) && SECOND.equals(middle.to()), "between two keys: from one to the other");
        check(near(middle.progress(), 0.5F), "halfway between them");

        channel.get(1).setTick(50F);
        check(near(TransitionWindow.at(channel, 20F).progress(), 0.25F), "moving a key changes how long the transition lasts");

        channel.get(0).getInterpolation().setInterp(Interpolations.CONST);
        check(near(TransitionWindow.at(channel, 40F).progress(), 0F), "the interpolation of the first key shapes the progress");

        TransitionWindow after = TransitionWindow.at(channel, 60F);

        check(!after.between() && !after.changes() && SECOND.equals(after.from()), "after the last key nothing is under way");

        channel.insert(70F, ModifierLinks.NONE);
        check(TransitionWindow.at(channel, 60F).to() == null, "a key with no image has none");

        check(TextureTransition.stepOf(0F) == 0 && TextureTransition.stepOf(1F) == TextureTransition.STEPS && TextureTransition.stepOf(2F) == TextureTransition.STEPS, "the progress goes in whole steps");
        check(new TextureTransition(FIRST, SECOND, 119, COLOR).nearest().equals(FIRST) && new TextureTransition(FIRST, SECOND, 120, COLOR).nearest().equals(SECOND), "what cannot be made shows the nearer image");
    }

    private static void checkGone()
    {
        KeyframeChannel<Link> channel = new KeyframeChannel<>("texture/self", KeyframeFactories.LINK);

        channel.insert(0F, FIRST);
        channel.insert(10F, SECOND);
        channel.insert(20F, SECOND);
        channel.insert(30F, SECOND);

        /* The first segment takes the image away; the ones that follow have no transition and show the same one */
        check(TransitionWindow.isGone(channel, 15F, (at) -> at == 0F ? AWAY : OFF), "gone after a dissipation that replaces nothing");
        check(TransitionWindow.isGone(channel, 35F, (at) -> at == 0F ? AWAY : OFF), "and while the same image is keyed with no transition");
        check(!TransitionWindow.isGone(channel, 5F, (at) -> at == 0F ? AWAY : OFF), "not while it is still dissipating");
        check(!TransitionWindow.isGone(channel, 25F, (at) -> at == 0F ? AWAY : at == 10F ? COLOR : OFF), "another transition brings it back");

        channel.get(2).setValue(FIRST);
        check(!TransitionWindow.isGone(channel, 25F, (at) -> at == 0F ? AWAY : OFF), "so does a key with another image");

        check(TransitionWindow.isGone(channel, -5F, (at) -> BACK), "hidden before a dissipation that brings the image out of nothing");
        check(!TransitionWindow.isGone(channel, -5F, (at) -> COLOR), "and not before any other");
        check(!TransitionWindow.isGone(channel, 25F, (at) -> OFF), "without a dissipation nothing is gone");
    }

    @SuppressWarnings("unchecked")
    private static void checkChoice()
    {
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        KeyframeChannel<Float> channel = (KeyframeChannel<Float>) maps.getOrCreate("choice", KeyframeFactories.FLOAT);

        channel.insert(0F, 0F);
        channel.insert(20F, 2F);

        ModifierKeyframeResolver.ChoiceBlend middle = ModifierKeyframeResolver.resolveChoiceBlend(ModifierKeyframeContext.FILM_REPLAY, maps, "choice", 10F, 1);

        check(middle.from() == 0 && middle.to() == 2 && near(middle.mix(), 0.5F), "between two keys a choice is the two options and how far, never the number in between");

        ModifierKeyframeResolver.ChoiceBlend after = ModifierKeyframeResolver.resolveChoiceBlend(ModifierKeyframeContext.FILM_REPLAY, maps, "choice", 30F, 1);

        check(after.from() == 2 && after.to() == 2 && after.mix() == 0F, "outside two keys it is one option");

        channel.get(0).getInterpolation().setInterp(Interpolations.CONST);
        check(near(ModifierKeyframeResolver.resolveChoiceBlend(ModifierKeyframeContext.FILM_REPLAY, maps, "choice", 10F, 1).mix(), 0F), "a constant interpolation keeps the first one");

        ModifierKeyframeResolver.ChoiceBlend stored = ModifierKeyframeResolver.resolveChoiceBlend(ModifierKeyframeContext.FILM_REPLAY, maps, "none", 10F, 1);

        check(stored.from() == 1 && stored.to() == 1, "with no keys, the stored one");
    }

    private static TextureTweenStyle style(int mode, boolean reverse)
    {
        return new TextureTweenStyle(mode, reverse, 1, false, 0xFFFFFF, false, 1F, 1F, 1F, false, 0.5F, 0.5F, 0.5F, 0F, 0F, 1F, null, null);
    }

    private static boolean near(float a, float b)
    {
        return Math.abs(a - b) < 1.0E-4F;
    }

    private static void checkFirstImage()
    {
        KeyframeChannel<Link> channel = new KeyframeChannel<>("texture/self", KeyframeFactories.LINK);

        check(TransitionWindow.firstImage(channel) == null, "a track with no keys has no image");
        channel.insert(0F, ModifierLinks.NONE);
        check(TransitionWindow.firstImage(channel) == null, "nor one whose keys have none");
        channel.insert(10F, FIRST);
        channel.insert(20F, SECOND);
        check(FIRST.equals(TransitionWindow.firstImage(channel)), "an image that appears out of nothing gives the shape, not the empty key before it");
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
