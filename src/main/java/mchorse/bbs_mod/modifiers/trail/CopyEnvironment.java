package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.array.ArrayTransform;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.function.DoubleFunction;
import java.util.function.Supplier;

/**
 * What the adapter that draws the copies hands to the generators when they build their level of the nesting:
 * the axes a Trail is spaced on, the size of the form and the offset objects of the Arrays. Any part may be
 * {@code null}: a Trail then spaces on plain time and an Array uses 1 block and no object. Zero-UI.
 *
 * @param axes     the axis of each Trail
 * @param formSize size of the form in blocks (X, Y, Z)
 * @param objects  the offset object of each Array
 * @param path     where the form has been, or {@code null}: with it a Trail spaced by distance follows the path of each copy the generators
 *                 after it move around the form (the form plus the places of the copy) instead of the path of the form alone
 * @param form     what is copied, or {@code null} when it is not known
 * @param bones    what is known of its bones and of the ones of its body parts, or {@code null}
 * @param pace     how fast its limbs went, or {@code null} when it is not known: then every copy is as far as it can be
 */
public record CopyEnvironment(TrailAxisProvider axes, double[] formSize, ObjectOffsets objects, FormPath path, Form form, CopyReach.Bones bones, CopyPace pace)
{
    /** Without the form. */
    public CopyEnvironment(TrailAxisProvider axes, double[] formSize, ObjectOffsets objects, FormPath path)
    {
        this(axes, formSize, objects, path, null, null, null);
    }

    /** Without the path of the form. */
    public CopyEnvironment(TrailAxisProvider axes, double[] formSize, ObjectOffsets objects)
    {
        this(axes, formSize, objects, null);
    }

    /** Only the axes of the Trails. */
    public static CopyEnvironment of(TrailAxisProvider axes)
    {
        return new CopyEnvironment(axes, null, null);
    }

    /** The same with the form that is copied. */
    public CopyEnvironment with(Form form, CopyReach.Bones bones)
    {
        return new CopyEnvironment(this.axes, this.formSize, this.objects, this.path, form, bones, this.pace);
    }

    /** The same once it is known how fast its limbs went. */
    public CopyEnvironment with(CopyPace pace)
    {
        return new CopyEnvironment(this.axes, this.formSize, this.objects, this.path, this.form, this.bones, pace);
    }

    /**
     * Where a form is: in the world, and how what is in its own axes is turned.
     *
     * @param bodyYaw in degrees
     * @param group   what the groups of its replay do to its axes, inside of its turn; {@code null} for nothing
     */
    public record FormPlace(double x, double y, double z, double bodyYaw, Matrix3f group)
    {
        /**
         * @param own   how far the form is from its replay
         * @param group what the groups do, inside of the turn of the body, as where the actor is drawn; {@code null} for nothing
         */
        public static FormPlace of(double x, double y, double z, Vector3f own, double bodyYaw, Matrix4f group)
        {
            if (group == null)
            {
                return new FormPlace(x + own.x, y + own.y, z + own.z, bodyYaw, null);
            }

            Vector3f moved = group.transformPosition(new Vector3f(own)).sub(own).rotateY((float) Math.toRadians(-bodyYaw)).add(own);

            return new FormPlace(x + moved.x, y + moved.y, z + moved.z, bodyYaw, group.get3x3(new Matrix3f()));
        }

        /** @return how far something of its own axes is, in the axes of the world */
        public double[] toWorld(double x, double y, double z)
        {
            Vector3d way = new Vector3d(x, y, z);

            if (this.group != null)
            {
                way.mul(this.group);
            }

            /* The rotation about Y the matrix of the entity applies */
            way.rotateY(Math.toRadians(-this.bodyYaw));

            return new double[] {way.x, way.y, way.z};
        }
    }

    /** Where the form has been. */
    @FunctionalInterface
    public interface FormPath
    {
        FormPlace at(double time);

        /** Whether a Trail was on at a time: it leaves nothing behind where it was off. */
        default boolean active(TrailModifier trail, double time)
        {
            return true;
        }

        /**
         * Keeps the path of a copy, from the first time there is, for the next frames.
         *
         * @param slot what the path is of; a path takes the place of the one its slot had
         * @param key  what the path depends on besides the film: with another key it is made again
         * @return the path, or {@code null} when the host keeps none
         */
        default TrailAxis kept(String slot, Object key, Supplier<TrailAxis> path)
        {
            return null;
        }
    }

    /** Gives the transform of the offset object of an Array relative to the form that carries it, at a time. */
    @FunctionalInterface
    public interface ObjectOffsets
    {
        /**
         * @param context the keys the options of the generator are read from, with the tick they are read at
         * @return the object over time, or {@code null} when the generator has none
         */
        DoubleFunction<ArrayTransform> of(Modifier generator, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick);
    }
}
