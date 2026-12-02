package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;

import java.util.List;

/**
 * The transitions a Texture Transition makes between two keys of a track. The index is what is keyed and stored, so new ones
 * go at the end.
 */
public enum TransitionTextureMode
{
    /** No transition: the image changes at the key, as in a Texture Overlay. */
    OFF("off", TextureTweenMode.DIRECT_REPLACEMENT),
    COLOR("color", TextureTweenMode.COLOR_BLEND),
    PIXEL_DISSOLVE("pixel_dissolve", TextureTweenMode.PIXEL_DISSOLVE),
    DISSIPATION("dissipation", TextureTweenMode.DISSIPATION);

    public static final List<String> OPTIONS = List.of(OFF.id, COLOR.id, PIXEL_DISSOLVE.id, DISSIPATION.id);

    public final String id;
    /** The mode of {@link TextureTweenMode} the generator runs. */
    public final int tweenMode;

    private TransitionTextureMode(String id, int tweenMode)
    {
        this.id = id;
        this.tweenMode = tweenMode;
    }

    public static TransitionTextureMode fromIndex(int index)
    {
        TransitionTextureMode[] values = values();

        return values[Math.max(0, Math.min(values.length - 1, index))];
    }
}
