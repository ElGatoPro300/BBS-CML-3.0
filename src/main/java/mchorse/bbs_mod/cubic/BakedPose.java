package mchorse.bbs_mod.cubic;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The final state of every bone of a model after the animation, the pose and
 * the IK and physics solvers have run: what the renderer reads. Baked once per
 * tick (or frame), it lets a Trail copy show exactly what the solvers produced
 * at a past time, without simulating again. Memory only; it is never saved.
 * Immutable once captured.
 */
public final class BakedPose
{
    private final String[] ids;
    private final Transform[] current;
    private final float[] lighting;
    private final Color[] color;
    private final boolean[] visible;
    private final Quaternionf[] orient;
    private final Vector3f[] offset;
    private final Vector3f[] bend;
    private final boolean[] ownScale;
    private final Map<String, Integer> index = new HashMap<>();
    /** What the film modifiers added to the angles of the entity in the draw this was baked from (none when there was nothing). */
    private EntityAngleOffsets offsets = EntityAngleOffsets.NONE;

    private BakedPose(int size)
    {
        this.ids = new String[size];
        this.current = new Transform[size];
        this.lighting = new float[size];
        this.color = new Color[size];
        this.visible = new boolean[size];
        this.orient = new Quaternionf[size];
        this.offset = new Vector3f[size];
        this.bend = new Vector3f[size];
        this.ownScale = new boolean[size];
    }

    public static BakedPose capture(Collection<ModelGroup> groups)
    {
        return capture(groups, List.of());
    }

    /**
     * The state of the groups of a cubic model, or of the bones of a BOBJ model (they have no groups): the bone transform,
     * its orientation, offset and visibility, and its alpha as the alpha of the color.
     */
    public static BakedPose capture(Collection<ModelGroup> groups, Collection<BOBJBone> bones)
    {
        return capture(groups, bones, EntityAngleOffsets.NONE);
    }

    /**
     * @param offsets what the film modifiers added to the angles of the entity in this draw: the head of a model that turns it from
     *                {@code headYaw - bodyYaw} and the pitch holds them, so a copy that has others has to correct the head
     */
    public static BakedPose capture(Collection<ModelGroup> groups, Collection<BOBJBone> bones, EntityAngleOffsets offsets)
    {
        BakedPose pose = new BakedPose(groups.size() + bones.size());

        pose.offsets = offsets;
        int i = 0;

        for (ModelGroup group : groups)
        {
            pose.ids[i] = group.id;
            pose.current[i] = group.current.copy();
            pose.lighting[i] = group.lighting;
            pose.color[i] = new Color(group.color.r, group.color.g, group.color.b, group.color.a);
            pose.visible[i] = group.visible;
            pose.orient[i] = group.orient == null ? null : new Quaternionf(group.orient);
            pose.offset[i] = group.offset == null ? null : new Vector3f(group.offset);
            pose.bend[i] = new Vector3f(group.bend);
            pose.ownScale[i] = group.ownScale;
            pose.index.put(group.id, i);
            i += 1;
        }

        for (BOBJBone bone : bones)
        {
            pose.ids[i] = bone.name;
            pose.current[i] = bone.transform.copy();
            pose.lighting[i] = 0F;
            pose.color[i] = new Color(1F, 1F, 1F, bone.alpha);
            pose.visible[i] = bone.visible;
            pose.orient[i] = bone.orient == null ? null : new Quaternionf(bone.orient);
            pose.offset[i] = bone.offset == null ? null : new Vector3f(bone.offset);
            pose.bend[i] = new Vector3f();
            pose.ownScale[i] = bone.ownScale;
            pose.index.put(bone.name, i);
            i += 1;
        }

        return pose;
    }

    public int size()
    {
        return this.ids.length;
    }

    public EntityAngleOffsets offsets()
    {
        return this.offsets;
    }

    /**
     * Writes the baked state onto the groups (matched by id).
     *
     * @return {@code true} when every group had a baked entry
     */
    public boolean apply(Collection<ModelGroup> groups)
    {
        return this.apply(groups, List.of());
    }

    /** Same, for a model that has bones instead of groups (matched by name). */
    public boolean apply(Collection<ModelGroup> groups, Collection<BOBJBone> bones)
    {
        boolean all = true;

        for (ModelGroup group : groups)
        {
            Integer found = this.index.get(group.id);

            if (found == null)
            {
                all = false;

                continue;
            }

            int i = found;

            group.current.copy(this.current[i]);
            group.lighting = this.lighting[i];
            group.color.copy(this.color[i]);
            group.visible = this.visible[i];
            group.orient = this.orient[i] == null ? null : new Quaternionf(this.orient[i]);
            group.offset = this.offset[i] == null ? null : new Vector3f(this.offset[i]);
            group.bend.set(this.bend[i]);
            group.ownScale = this.ownScale[i];
        }

        for (BOBJBone bone : bones)
        {
            Integer found = this.index.get(bone.name);

            if (found == null)
            {
                all = false;

                continue;
            }

            int i = found;

            bone.transform.copy(this.current[i]);
            bone.alpha = this.color[i].a;
            bone.visible = this.visible[i];
            bone.orient = this.orient[i] == null ? null : new Quaternionf(this.orient[i]);
            bone.offset = this.offset[i] == null ? null : new Vector3f(this.offset[i]);
            bone.ownScale = this.ownScale[i];
        }

        return all;
    }

    /**
     * A copy where each bone is weighted: bones with a weight of (almost) 0 are
     * hidden and the others get the weight as an opacity multiplier. Bones not in
     * {@code weights} are left alone.
     */
    public BakedPose filtered(Map<String, Float> weights)
    {
        BakedPose pose = new BakedPose(this.ids.length);

        for (int i = 0; i < this.ids.length; i++)
        {
            pose.ids[i] = this.ids[i];
            pose.current[i] = this.current[i].copy();
            pose.lighting[i] = this.lighting[i];
            pose.color[i] = new Color(this.color[i].r, this.color[i].g, this.color[i].b, this.color[i].a);
            pose.visible[i] = this.visible[i];
            pose.orient[i] = this.orient[i] == null ? null : new Quaternionf(this.orient[i]);
            pose.offset[i] = this.offset[i] == null ? null : new Vector3f(this.offset[i]);
            pose.bend[i] = new Vector3f(this.bend[i]);
            pose.ownScale[i] = this.ownScale[i];
            pose.index.put(pose.ids[i], i);

            Float weight = weights.get(this.ids[i]);

            if (weight != null)
            {
                pose.visible[i] = pose.visible[i] && weight > 0.001F;
                pose.color[i].a *= weight;
            }
        }

        return pose;
    }

    /**
     * Interpolation between two baked poses of the same model; when the bones
     * differ the nearer pose is returned unchanged.
     */
    public static BakedPose blend(BakedPose a, BakedPose b, double t)
    {
        if (t <= 0D || a.size() != b.size())
        {
            return a;
        }

        if (t >= 1D)
        {
            return b;
        }

        for (int i = 0; i < a.ids.length; i++)
        {
            if (!a.ids[i].equals(b.ids[i]))
            {
                return t < 0.5D ? a : b;
            }
        }

        BakedPose pose = new BakedPose(a.ids.length);
        float x = (float) t;

        pose.offsets = EntityAngleOffsets.lerp(a.offsets, b.offsets, x);

        for (int i = 0; i < a.ids.length; i++)
        {
            pose.ids[i] = a.ids[i];
            pose.current[i] = a.current[i].copy();
            pose.current[i].lerp(b.current[i], x);
            pose.lighting[i] = a.lighting[i] + (b.lighting[i] - a.lighting[i]) * x;
            pose.color[i] = new Color(
                a.color[i].r + (b.color[i].r - a.color[i].r) * x,
                a.color[i].g + (b.color[i].g - a.color[i].g) * x,
                a.color[i].b + (b.color[i].b - a.color[i].b) * x,
                a.color[i].a + (b.color[i].a - a.color[i].a) * x
            );
            pose.visible[i] = t < 0.5D ? a.visible[i] : b.visible[i];
            pose.orient[i] = blendOrient(a.orient[i], b.orient[i], x, t);
            pose.offset[i] = blendOffset(a.offset[i], b.offset[i], x, t);
            pose.bend[i] = new Vector3f(a.bend[i]).lerp(b.bend[i], x);
            pose.ownScale[i] = t < 0.5D ? a.ownScale[i] : b.ownScale[i];
            pose.index.put(pose.ids[i], i);
        }

        return pose;
    }

    private static Quaternionf blendOrient(Quaternionf a, Quaternionf b, float x, double t)
    {
        if (a != null && b != null)
        {
            return new Quaternionf(a).slerp(b, x);
        }

        Quaternionf nearer = t < 0.5D ? a : b;

        return nearer == null ? null : new Quaternionf(nearer);
    }

    private static Vector3f blendOffset(Vector3f a, Vector3f b, float x, double t)
    {
        if (a != null && b != null)
        {
            return new Vector3f(a).lerp(b, x);
        }

        Vector3f nearer = t < 0.5D ? a : b;

        return nearer == null ? null : new Vector3f(nearer);
    }
}
