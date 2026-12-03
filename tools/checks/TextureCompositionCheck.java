import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.texture.TextureComposition;
import mchorse.bbs_mod.utils.keyframes.texture.TextureLayer;
import mchorse.bbs_mod.utils.keyframes.texture.TextureLayerStack;
import mchorse.bbs_mod.utils.keyframes.texture.TextureRecipe;

import java.util.List;

/**
 * Checks the maths of the texture layers: laying a texel over or in place of another, the share of the maps that goes with it,
 * what a recipe leaves out because it cannot be seen, and the order of the layers of a film replay and of animation states.
 * It is plain Java and makes no pixels.
 */
public class TextureCompositionCheck
{
    private static final int RED = 0xFF0000FF;
    private static final int GREEN = 0x00FF00FF;
    private static final int BLUE = 0x0000FFFF;
    private static final int CLEAR = 0;
    private static final float HALF = 128F / 255F;

    private static final Link BASE = Link.bbs("textures/base.png");
    private static final Link FIRST = Link.bbs("textures/first.png");
    private static final Link SECOND = Link.bbs("textures/second.png");

    private static int failures;

    public static void main(String[] args)
    {
        checkTexels();
        checkMaps();
        checkRecipe();
        checkOrder();

        System.out.println(failures > 0 ? "FAIL TextureCompositionCheck: " + failures + " failure(s)" : "PASS TextureCompositionCheck ok");

        if (failures > 0)
        {
            System.exit(1);
        }
    }

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static void checkTexels()
    {
        check(TextureComposition.albedo(RED, GREEN, 1F, true) == GREEN, "an opaque texel at full opacity covers what is below");
        check(TextureComposition.albedo(RED, CLEAR, 1F, true) == RED, "over: a transparent texel shows what is below");
        check(TextureComposition.albedo(RED, CLEAR, 1F, false) == CLEAR, "in place: a transparent texel stays transparent");
        check(TextureComposition.albedo(RED, GREEN, 0F, true) == RED && TextureComposition.albedo(RED, GREEN, 0F, false) == RED, "no opacity leaves what is below, both ways");
        check(TextureComposition.albedo(RED, GREEN, 1F, false) == GREEN, "in place at full opacity is the layer");
        check(TextureComposition.albedo(RED, GREEN, HALF, true) == 0x7F8000FF, "over at half opacity mixes the colors");
        check(TextureComposition.albedo(RED, GREEN, HALF, false) == 0x7F8000FF, "in place at half opacity fades from one to the other");
        check(TextureComposition.albedo(RED, CLEAR, HALF, false) == 0xFF00007F, "fading to a transparent texel keeps the color and lowers the alpha");
        check(TextureComposition.albedo(CLEAR, GREEN, HALF, true) == 0x00FF0080, "over nothing, the opacity is the alpha");
        check(TextureComposition.albedo(CLEAR, CLEAR, 1F, true) == CLEAR, "nothing over nothing is nothing");
    }

    private static void checkMaps()
    {
        check(TextureComposition.share(RED, GREEN, 1F, true) == 1F, "an opaque layer brings its maps");
        check(TextureComposition.share(RED, CLEAR, 1F, true) == 0F, "a transparent texel leaves the maps below");
        check(Math.abs(TextureComposition.share(RED, GREEN, HALF, true) - HALF) < 1.0E-4F, "at half opacity, half of the maps");
        check(TextureComposition.share(CLEAR, GREEN, 0.25F, true) == 1F, "over nothing, every bit of color is the layer's, maps too");
        check(TextureComposition.share(RED, CLEAR, 1F, false) == 0F && TextureComposition.share(RED, GREEN, 0F, false) == 0F, "in place: nothing seen of the layer, none of its maps");

        int bumped = 0xC864FF80;

        check(TextureComposition.normal(TextureComposition.FLAT_NORMAL, bumped, 0F) == TextureComposition.FLAT_NORMAL, "no share: the normal below");
        check(TextureComposition.normal(TextureComposition.FLAT_NORMAL, bumped, 1F) == bumped, "full share: the normal of the layer, untouched");

        int mixed = TextureComposition.normal(TextureComposition.FLAT_NORMAL, bumped, 0.5F);
        int red = mixed >>> 24;

        check(red > 128 && red < 200 && (mixed & 0xFF) > 128 && (mixed & 0xFF) < 255, "half share: the normal and the height in between");
        check(TextureComposition.specular(0x102030FF, 0x405060FF, 0.5F) == 0x283848FF, "two specular maps without emission keep none");
        check((TextureComposition.specular(0x000000FF, 0x00000064, 0.5F) & 0xFF) == 50, "no emission (255) mixes as 0, not through the brightest values");
    }

    private static void checkRecipe()
    {
        TextureRecipe covered = TextureRecipe.of(BASE, List.of(new TextureLayer(FIRST, 255, true), new TextureLayer(SECOND, 255, false)), (link) -> false);

        check(covered.isPlain() && SECOND.equals(covered.base()), "a full layer in place hides everything under it");

        TextureRecipe opaque = TextureRecipe.of(BASE, List.of(new TextureLayer(FIRST, 255, true)), FIRST::equals);

        check(opaque.isPlain() && FIRST.equals(opaque.base()), "a full layer over with no transparent texel hides what is under it");

        TextureRecipe mix = TextureRecipe.of(BASE, List.of(new TextureLayer(FIRST, 255, true), new TextureLayer(SECOND, 100, true)), (link) -> false);

        check(!mix.isPlain() && BASE.equals(mix.base()) && mix.layers().size() == 2 && SECOND.equals(mix.top()), "layers that really mix stay, bottom first");
        check(TextureRecipe.of(BASE, List.of(new TextureLayer(FIRST, 0, true)), (link) -> true).isPlain(), "a layer with no opacity is left out");
        check(TextureRecipe.of(BASE, List.of(new TextureLayer(BASE, 100, false)), (link) -> false).isPlain(), "fading an image into itself makes nothing");
        check(!TextureRecipe.of(BASE, List.of(new TextureLayer(BASE, 100, true)), (link) -> false).isPlain(), "laying an image over itself can change its alpha");

        TextureRecipe faded = TextureRecipe.of(BASE, List.of(new TextureLayer(FIRST, 128, true), new TextureLayer(SECOND, 127, true)), (link) -> false);

        check(FIRST.equals(faded.fallback()), "when nothing can be mixed, the topmost layer from half opacity up shows");
        check(BASE.equals(TextureRecipe.of(BASE, List.of(new TextureLayer(FIRST, 100, true)), (link) -> false).fallback()), "and the base when none reaches it");
        check(TextureLayer.opacityOf(0F) == 0 && TextureLayer.opacityOf(0.5F) == 128 && TextureLayer.opacityOf(2F) == 255, "opacity goes in 255 steps");
    }

    private static void checkOrder()
    {
        TextureLayerStack stack = new TextureLayerStack();
        Object film = new Object();
        Object state = new Object();
        Object later = new Object();
        TextureLayer filmLayer = new TextureLayer(FIRST, 255, true);
        TextureLayer stateLayer = new TextureLayer(SECOND, 255, true);
        TextureLayer laterLayer = new TextureLayer(BASE, 255, true);

        stack.put(true, state, stateLayer);
        stack.put(false, film, filmLayer);
        check(stack.layers().equals(List.of(filmLayer, stateLayer)), "the layers of animation states go over the ones of the film");

        stack.put(false, later, laterLayer);
        check(stack.layers().equals(List.of(filmLayer, laterLayer, stateLayer)), "a later modifier lays over an earlier one");

        stack.put(false, film, stateLayer);
        check(stack.layers().equals(List.of(stateLayer, laterLayer, stateLayer)), "laying again for the same modifier changes its layer in place");

        stack.clear(false);
        check(stack.layers().equals(List.of(stateLayer)), "clearing the film keeps the states");

        stack.put(false, film, filmLayer);
        stack.clear(true);
        check(stack.layers().equals(List.of(filmLayer)), "clearing the states keeps the film");
        stack.clear(false);
        check(stack.isEmpty(), "and both leave nothing");
    }
}
