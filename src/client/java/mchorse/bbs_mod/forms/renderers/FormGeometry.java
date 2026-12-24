package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.geometry.GeometryAbove;
import mchorse.bbs_mod.modifiers.geometry.GeometryChain;
import mchorse.bbs_mod.modifiers.geometry.GeometryChains;
import mchorse.bbs_mod.modifiers.geometry.GeometryContext;
import mchorse.bbs_mod.modifiers.geometry.GeometrySource;
import mchorse.bbs_mod.modifiers.geometry.GeometryTable;
import mchorse.bbs_mod.modifiers.motion.MotionBakes;
import mchorse.bbs_mod.modifiers.motion.MotionPaths;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import org.joml.Matrix4f;

import java.util.Collection;
import java.util.List;

/**
 * What the geometry modifiers do to a form in the draw in course. Each renderer gives the bones of its form as they are posed and says how it takes the
 * matrices: one without bones goes whole through the stack.
 */
public class FormGeometry
{
    protected final Form form;
    private GeometryChains chains;
    private Collection<String> bones = List.of();

    public FormGeometry(Form form)
    {
        this.form = form;
    }

    /** Whether something changes the shape of the form in this draw. The picking sees it as it is posed. */
    public boolean isAsked(FormRenderingContext context)
    {
        return (!context.isPicking() || context.maskPass)
            && (!context.geometryAbove.apart().isEmpty() || ModifierFrameTables.of(this.form).get(GeometryTable.CAPABILITY) != null);
    }

    /**
     * Once the form is posed, and where it is was noted for the motion.
     *
     * @param facing whether the form always faces the camera
     */
    public void prepare(GeometrySource source, FormRenderingContext context, boolean facing)
    {
        GeometryTable table = ModifierFrameTables.of(this.form).get(GeometryTable.CAPABILITY);

        this.bones = source.bones();
        this.chains = GeometryChains.of(table, source, new GeometryContext(source.hasMesh(), new MotionPaths(MotionBakes.source(this.form), facing)), context.geometryAbove);
    }

    public void clear()
    {
        this.chains = null;
        this.bones = List.of();
    }

    /** @return what puts back what there is now, for a draw of the form in the middle of its own */
    public Runnable keep()
    {
        GeometryChains chains = this.chains;
        Collection<String> bones = this.bones;

        return () ->
        {
            this.chains = chains;
            this.bones = bones;
        };
    }

    /** @return the name the bone something hangs from has in the source; one the form does not have is {@link PieceReach#FORM} */
    protected String limbOf(String bone)
    {
        return PieceReach.FORM;
    }

    /** @return the matrix that goes before the one of a bone of the source for what cannot move its points, or {@code null} */
    public final Matrix4f bone(String bone)
    {
        return matrixOf(this.chain(bone));
    }

    /** @return everything that is done to a bone of the source, for who can do more than a matrix, or {@code null} */
    public final GeometryChain chain(String bone)
    {
        return this.chains == null ? null : this.chains.bone(bone);
    }

    /** @return the matrix that is the same for all of the form, or {@code null} when there is none, or some bones have another one */
    public final Matrix4f whole()
    {
        GeometryChain whole = this.chains == null ? null : this.chains.bone(PieceReach.FORM);

        if (whole != null)
        {
            for (String bone : this.bones)
            {
                if (this.chains.bone(bone) != whole)
                {
                    return null;
                }
            }
        }

        return matrixOf(whole);
    }

    /** @return the matrix that goes before the one of the bone for the body parts that go along with it, or {@code null} */
    public final Matrix4f bodyParts(String bone)
    {
        return this.chains == null ? null : matrixOf(this.chains.bodyParts(this.limbOf(bone)));
    }

    /** @return what a body part that hangs from a bone has to know, or {@code null} when nothing changes the shape of this form */
    public final GeometryAbove above(String bone)
    {
        return this.chains == null ? null : this.chains.above(this.limbOf(bone));
    }

    private static Matrix4f matrixOf(GeometryChain chain)
    {
        return chain == null ? null : chain.nearest();
    }
}
