package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.geometry.GeometryAbove;
import mchorse.bbs_mod.modifiers.geometry.GeometryChain;
import mchorse.bbs_mod.modifiers.geometry.GeometryChains;
import mchorse.bbs_mod.modifiers.geometry.GeometryContext;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometrySource;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.GeometryTable;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryQuads;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySurface;
import mchorse.bbs_mod.modifiers.motion.MotionBakes;
import mchorse.bbs_mod.modifiers.motion.MotionPaths;
import mchorse.bbs_mod.modifiers.motionlines.MotionLines;
import mchorse.bbs_mod.modifiers.motionlines.MotionLinesAbove;
import mchorse.bbs_mod.modifiers.motionlines.MotionLinesTable;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.modifiers.trail.CopyReach;
import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * What the geometry modifiers do to a form in the draw in course. Each renderer gives the bones of its form as they are posed and says how it takes the
 * matrices: one without bones goes whole through the stack.
 */
public class FormGeometry
{
    /** The most something flat measures across, as a part of its longest side. */
    private static final float FLAT = 0.1F;
    /** How far from the middle of a box something flat is on its side, as a part of the way to that side. */
    private static final float ON_SIDE = 0.9F;
    /** How far from the middle of a box something flat on its side can go, in halves of the longest side of the box. */
    private static final float FLAT_REACH = 8F;

    protected final Form form;
    private GeometryChains chains;
    private Collection<String> bones = List.of();
    private GeometrySource source;
    /** The lines behind it, until they are drawn. */
    private MotionLines lines;
    /** Where the form is, without what the geometry modifiers do; {@code null} when it does not turn to the camera. */
    private Matrix4f placed;
    /** What a form without bones is drawn with, and its faces once they are asked for. */
    private GeometryStream stream;
    private GeometrySurface surface;
    /** What was needed to cut the faces of a form without bones. */
    private GeometryQuads quads;

    /** Something with too many faces goes as one thing, or it would take longer to draw than everything else. */
    public static boolean isTooBig(int faces)
    {
        return (long) faces * 4 > BBSSettings.modifiersGeometryMaxVertices.get();
    }

    public FormGeometry(Form form)
    {
        this.form = form;
    }

    /** Whether the form has to be measured in this draw: something changes its shape, there are lines behind it, or its copies ask how big its limbs are. The picking sees it as it is posed. */
    public boolean isAsked(FormRenderingContext context)
    {
        return this.isShapeAsked(context) || this.hasLines(context) || !context.isPicking() && MotionBakes.isMeasured(this.form);
    }

    /** They are not picked, and are no part of a silhouette. */
    private boolean hasLines(FormRenderingContext context)
    {
        return !context.isPicking()
            && (!context.motionLinesAbove.apart().isEmpty() || ModifierFrameTables.of(this.form).get(MotionLinesTable.CAPABILITY) != null);
    }

    private boolean isShapeAsked(FormRenderingContext context)
    {
        return (!context.isPicking() || context.maskPass)
            && (!context.geometryAbove.apart().isEmpty() || context.geometryAbove.along() != null || ModifierFrameTables.of(this.form).get(GeometryTable.CAPABILITY) != null);
    }

    /**
     * Once the form is posed, and where it is was noted for the motion.
     *
     * @param facing whether the form always faces the camera
     */
    public void prepare(GeometrySource source, FormRenderingContext context, boolean facing)
    {
        GeometryTable table = ModifierFrameTables.of(this.form).get(GeometryTable.CAPABILITY);

        this.source = source;
        this.bones = source.bones();
        this.placed = facing ? context.posedMatrix() : null;

        MotionBakes.measure(this.form, source, facing);

        MotionPaths motion = new MotionPaths(MotionBakes.source(this.form), facing);

        GeometryContext shapes = new GeometryContext(source.hasMesh(), motion);

        this.chains = GeometryChains.of(table, source, shapes, context.geometryAbove);
        CopyReach.Shown shown = context.shown(this.form);

        this.lines = !this.hasLines(context) ? null : MotionLines.of(
            ModifierFrameTables.of(this.form).get(MotionLinesTable.CAPABILITY), source, motion, context.motionLinesAbove, shown == null ? null : shown.weights(),
            (before) -> this.chainsOf(table, context.geometryAbove, before, shapes), source.hasMesh(), FormUtils.getPath(this.form).hashCode()
        );
    }

    /** @return what only some modifiers do to the shape of the form, or {@code null} for nothing */
    private GeometryChains chainsOf(GeometryTable table, GeometryAbove above, Set<String> modifiers, GeometryContext context)
    {
        GeometryTable own = table == null ? null : table.only(modifiers);
        GeometryAbove hung = above.only(modifiers);

        if (own == table && hung == above)
        {
            return this.chains;
        }

        return own == null && hung.apart().isEmpty() && hung.along() == null ? null : GeometryChains.of(own, this.source, context, hung);
    }

    public void clear()
    {
        this.chains = null;
        this.lines = null;
        this.source = null;
        this.bones = List.of();
        this.placed = null;
        this.stream = null;
        this.surface = null;
    }

    /** Whether something is done to the shape of the form in this draw. */
    public final boolean isShaped()
    {
        return this.chains != null;
    }

    /** @return what puts back what there is now, for a draw of the form in the middle of its own */
    public Runnable keep()
    {
        GeometryChains chains = this.chains;
        MotionLines lines = this.lines;
        Collection<String> bones = this.bones;
        GeometrySource source = this.source;
        Matrix4f placed = this.placed;
        GeometryStream stream = this.stream;
        GeometrySurface surface = this.surface;

        return () ->
        {
            this.chains = chains;
            this.lines = lines;
            this.bones = bones;
            this.source = source;
            this.placed = placed;
            this.stream = stream;
            this.surface = surface;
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

    /** @return the matrix that goes before the one of a bone when its points are moved too, if the form can: {@code null} when they are all there is to do */
    public final Matrix4f placed(String bone)
    {
        return this.placedBy(this.chain(bone));
    }

    private Matrix4f placedBy(GeometryChain chain)
    {
        return chain != null && chain.needsMesh() && this.source != null && this.source.hasMesh() ? chain.matrix() : matrixOf(chain);
    }

    /**
     * What is left to do to the points of a form without bones while it is drawn (see {@code CustomVertexConsumerProvider#deforming}).
     *
     * @param root the stack of the form, with {@link #whole} in it already
     * @return {@code null} for nothing
     */
    public final GeometryStream stream(Matrix4f root)
    {
        GeometryChain chain = this.source instanceof WholeGeometrySource && this.source.hasMesh() ? this.chain(PieceReach.FORM) : null;

        if (chain == null || !chain.needsMesh())
        {
            return null;
        }

        WholeGeometrySource whole = (WholeGeometrySource) this.source;
        List<GeometryPiece.Part> parts = whole.parts(PieceReach.FORM);
        BoneDeform faces = BoneDeform.of(chain, whole.drawn(), parts.isEmpty() ? null : parts.get(0));

        if (faces == null)
        {
            return null;
        }

        int mostParts = GeometryMesh.partsFor(whole.faces());

        if (this.quads == null || this.quads.mostParts() != mostParts)
        {
            this.quads = new GeometryQuads(PieceReach.FORM, mostParts);
        }

        this.stream = GeometryStream.of(this.quads, faces, new Matrix4f(root).mul(whole.drawn()));
        this.surface = null;

        return this.stream;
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

        return this.placedBy(whole);
    }

    /**
     * @param stuck whether they are on the surface ({@link #isOver})
     * @return the matrix that goes before the one of the bone for the body parts that go along with it, or {@code null} when there is none, or when it is not all there is to do: then each
     *         one takes it by itself ({@link #along})
     */
    public final Matrix4f bodyParts(String bone, boolean stuck)
    {
        GeometryChain chain = this.chains == null ? null : this.chains.bodyParts(this.limbOf(bone), stuck);

        return chain == null || chain.needsMesh() ? null : chain.matrix();
    }

    /** @return what is done to the points of the body parts that go along with a bone, or {@code null} when a matrix is enough ({@link #bodyParts}) */
    public final GeometryChain along(String bone, boolean stuck)
    {
        GeometryChain chain = this.chains == null ? null : this.chains.bodyParts(this.limbOf(bone), stuck);

        return chain == null || !chain.needsMesh() ? null : chain;
    }

    /** @return the faces of what hangs from a bone hangs from, or {@code null} when it has none */
    public final GeometryPiece.Part skinOf(String bone)
    {
        return this.source == null ? null : this.source.skin(this.limbOf(bone));
    }

    /** @return the same faces as they are drawn, or {@code null} when that is not known */
    public final GeometrySurface surfaceOf(String bone)
    {
        if (this.stream != null && this.surface == null)
        {
            this.surface = this.stream.surface();
        }

        return this.stream != null ? this.surface : this.source == null ? null : this.source.surface(this.limbOf(bone));
    }

    /**
     * Whether something is over the faces of what it hangs from (an image on a face, some glasses), and not something of its own: a tree in the hands of a player has no place on them.
     *
     * @param parts what it is drawn with, in the space of the root of this form; empty when it was not drawn yet
     */
    public final boolean isOver(String bone, List<GeometryPiece.Part> parts)
    {
        GeometryPiece.Part skin = this.chains == null ? null : this.skinOf(bone);
        Matrix4f toSkin = skin == null ? null : new Matrix4f(skin.matrix()).invert();

        if (toSkin == null || !toSkin.isFinite())
        {
            return false;
        }

        AABB box = skin.box();
        Vector3f half = new Vector3f((float) box.w, (float) box.h, (float) box.d).mul(0.5F);
        Vector3f middle = new Vector3f((float) box.x, (float) box.y, (float) box.z).add(half);
        /* Half of the box more on each side, and as much for a flat one */
        Vector3f reach = new Vector3f(half).mul(2F).max(new Vector3f(half.get(half.maxComponent())));
        Vector3f corner = new Vector3f();
        Vector3f min = new Vector3f();
        Vector3f max = new Vector3f();

        for (GeometryPiece.Part part : parts)
        {
            min.set(Float.MAX_VALUE);
            max.set(-Float.MAX_VALUE);

            for (int i = 0; i < 8; i++)
            {
                toSkin.transformPosition(part.corner(i, corner)).sub(middle);
                min.min(corner);
                max.max(corner);
            }

            if (!isInside(min, max, reach) && !liesOn(min, max, half, reach))
            {
                return false;
            }
        }

        return true;
    }

    private static boolean isInside(Vector3f min, Vector3f max, Vector3f reach)
    {
        return furthest(min, max, 0) <= reach.x && furthest(min, max, 1) <= reach.y && furthest(min, max, 2) <= reach.z;
    }

    private static float furthest(Vector3f min, Vector3f max, int axis)
    {
        return Math.max(-min.get(axis), max.get(axis));
    }

    /** Whether something flat is in front of a side of the box, along it. An image is placed by its middle and has empty borders, so it can go far past the side and still be on it. */
    private static boolean liesOn(Vector3f min, Vector3f max, Vector3f half, Vector3f reach)
    {
        Vector3f size = new Vector3f(max).sub(min);
        int axis = size.minComponent();
        float most = half.get(half.maxComponent()) * FLAT_REACH;

        /* What goes through the box, as a sword in a hand, is not on any side of it */
        if (size.get(axis) > size.get(size.maxComponent()) * FLAT || Math.abs(min.get(axis) + max.get(axis)) * 0.5F < half.get(axis) * ON_SIDE || furthest(min, max, axis) > reach.get(axis))
        {
            return false;
        }

        for (int i = 0; i < 3; i++)
        {
            if (i != axis && (min.get(i) >= half.get(i) || max.get(i) <= -half.get(i) || furthest(min, max, i) > most))
            {
                return false;
            }
        }

        return true;
    }

    /** @return from where a form without bones left the stack for its body parts to its root: a form that turned to the camera leaves it turned */
    public final Matrix4f hold(FormRenderingContext context)
    {
        return this.placed == null ? new Matrix4f() : new Matrix4f(this.placed).invert().mul(context.posedMatrix());
    }

    /** @return what a body part that hangs from a bone has to know, or {@code null} when nothing changes the shape of this form */
    public final GeometryAbove above(String bone, boolean stuck)
    {
        return this.chains == null ? null : this.chains.above(this.limbOf(bone), stuck);
    }

    /**
     * @param above what this form was told itself
     * @return what a body part that hangs from a bone has to know of the lines
     */
    public final MotionLinesAbove linesAbove(String bone, MotionLinesAbove above)
    {
        return this.lines == null ? above.further() : this.lines.above(this.limbOf(bone));
    }

    /** @return the lines of the draw in course, or {@code null} when there are none */
    public final MotionLines getLines()
    {
        return this.lines;
    }

    private static Matrix4f matrixOf(GeometryChain chain)
    {
        return chain == null ? null : chain.nearest();
    }
}
