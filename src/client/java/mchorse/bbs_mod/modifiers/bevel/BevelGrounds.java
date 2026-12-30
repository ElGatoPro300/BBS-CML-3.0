package mchorse.bbs_mod.modifiers.bevel;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySheet;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/** The rounded boxes the body part that is drawn now hangs from, so an image that is on one of them goes along it. Render thread only. */
public final class BevelGrounds
{
    public static final BevelGrounds NONE = new BevelGrounds(List.of(), false);

    private static BevelGrounds current = NONE;

    private final List<BevelGround> grounds;
    /** Whether a body part goes with its limb whatever is asked of the body parts. */
    private final boolean along;

    /**
     * The boxes of a bone, and of the ones it hangs from.
     *
     * @param bone  {@code null} or an empty text for none
     * @param holds from what hangs from a bone to the root of the model
     * @param root  where the root of the model is drawn
     * @param along whether what is chosen is the limb, and not the form
     */
    public static BevelGrounds of(Model model, String bone, Function<String, Matrix4f> holds, Matrix4f root, BooleanSupplier along)
    {
        List<BevelGround> grounds = new ArrayList<>();

        for (ModelGroup group = bone == null || bone.isEmpty() ? null : model.getGroup(bone); group != null; group = group.parent)
        {
            Matrix4f space = null;

            for (ModelCube cube : group.cubes)
            {
                Matrix4f hold = cube.getRounding() == null || space != null ? null : holds.apply(group.id);

                if (hold != null)
                {
                    Vector3f pivot = group.current.pivot;

                    space = new Matrix4f(root).mul(hold).rotateY(-MathUtils.PI).translate(-pivot.x / 16F, -pivot.y / 16F, -pivot.z / 16F);
                }

                if (cube.getRounding() != null && space != null)
                {
                    grounds.add(new BevelGround(cube.getRounding(), risingOf(cube), new Matrix4f(space).mul(placeOf(cube))));
                }
            }
        }

        return grounds.isEmpty() ? NONE : new BevelGrounds(grounds, along.getAsBoolean());
    }

    /** Which way each side of a box is cut in triangles: a face is cut from its first corner to its third one. */
    private static boolean[] risingOf(ModelCube cube)
    {
        boolean[] rising = new boolean[6];

        for (ModelQuad quad : cube.getSides())
        {
            Vector3f a = quad.vertices.get(0).vertex;
            Vector3f cut = new Vector3f(quad.vertices.get(2).vertex).sub(a);
            int axis = new Vector3f(cut).absolute().minComponent();
            float[] cuts = cube.getRounding().cuts(axis);
            int side = a.get(axis) * 2F < cuts[0] + cuts[cuts.length - 1] ? axis : axis + 3;

            rising[side] = cut.get((axis + 1) % 3) * cut.get((axis + 2) % 3) > 0F;
        }

        return rising;
    }

    private static Matrix4f placeOf(ModelCube cube)
    {
        Vector3f pivot = new Vector3f(cube.pivot).div(16F);

        return new Matrix4f().translate(pivot)
            .rotateZ(MathUtils.toRad(cube.rotate.z)).rotateY(MathUtils.toRad(cube.rotate.y)).rotateX(MathUtils.toRad(cube.rotate.x))
            .translate(pivot.negate());
    }

    /** Runs a draw of something that is on nothing rounded: what is inside an image. */
    public static void without(Runnable draw)
    {
        NONE.during(draw);
    }

    /**
     * @param matrix where an image is drawn
     * @param quadXY its corners
     * @return the image along the box it is on, or {@code null} when it stays flat
     */
    public static GeometrySheet sheet(Form form, Matrix4f matrix, float[] quadXY)
    {
        BevelGrounds now = current;

        if (now.grounds.isEmpty() || !now.along && FormBevels.of(form, List::of, (bone) -> null) == null)
        {
            return null;
        }

        return BevelGround.sheet(now.grounds, matrix, quadXY, form instanceof FramebufferForm);
    }

    private BevelGrounds(List<BevelGround> grounds, boolean along)
    {
        this.grounds = grounds;
        this.along = along;
    }

    /** Runs the draw of a body part that is on them. */
    public void during(Runnable draw)
    {
        BevelGrounds previous = current;

        current = this;

        try
        {
            draw.run();
        }
        finally
        {
            current = previous;
        }
    }
}
