package mchorse.bbs_mod.modifiers.outlinepercube;

/**
 * The lines between the cubes of a form in a Visual outline. Two of them that draw nothing are equal, so styles that look the same are.
 *
 * @param opacity how much they are seen: from only around the form to around every cube (see {@link OutlinePerCube})
 * @param layers  whether an outer layer (the sleeves, the hat, a skin in relief) has a line of its own instead of being a part of the cube it covers
 * @param fillers whether the boxes that close the joints of a model that bends have theirs
 */
public record OutlineCubeLines(float opacity, boolean layers, boolean fillers)
{
    /** Only around the form. */
    public static final OutlineCubeLines NONE = new OutlineCubeLines(OutlinePerCube.AROUND_FORM, false, false);

    public static OutlineCubeLines of(float opacity, boolean layers, boolean fillers)
    {
        float value = OutlinePerCube.snap(opacity);

        return value <= OutlinePerCube.AROUND_FORM ? NONE : new OutlineCubeLines(value, layers, fillers);
    }

    public boolean isVisible()
    {
        return this.opacity > OutlinePerCube.AROUND_FORM;
    }
}
