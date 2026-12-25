package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryBlock;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryEdge;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;

import org.joml.Vector3f;

import java.util.List;

/** What is left of the end of a smear once it dissolves: which blocks of a limb are drawn. Zero-UI. */
final class SmearTip
{
    private final SmearDissolve dissolve;
    private final List<SmearPull> pulls;
    private final List<SmearSpan> spans;
    private final boolean sticks;

    /**
     * @param pulls what each motion does to the limb
     * @param spans how much of each one the points of the limb are left behind by
     * @param sticks whether what hangs from a limb loses the blocks the limb has there
     */
    SmearTip(SmearDissolve dissolve, List<SmearPull> pulls, List<SmearSpan> spans, boolean sticks)
    {
        this.dissolve = dissolve;
        this.pulls = pulls;
        this.spans = spans;
        this.sticks = sticks;
    }

    SmearDissolve dissolve()
    {
        return this.dissolve;
    }

    boolean sticks()
    {
        return this.sticks;
    }

    int blocks(GeometryEdge edge)
    {
        return this.dissolve.blocks(edge);
    }

    boolean keeps(GeometryBlock block, BoneDeform bone)
    {
        Vector3f point = bone.toRoot().transformPosition(block.centre(), new Vector3f());
        Vector3f normal = bone.toRoot().transformDirection(block.normal(), new Vector3f());
        Vector3f spare = new Vector3f();
        float behind = 0F;

        for (int i = 0; i < this.pulls.size(); i++)
        {
            SmearPull pull = this.pulls.get(i);
            SmearSpan span = this.spans.get(i);
            float goes = pull.turn().goes(point, spare).length();

            /* A smear that is shorter than what it is of has almost no end: a limb that starts or stops is whole */
            behind = Math.max(behind, span.back(point, goes) * Math.min(1F, pull.length() / span.width()));
        }

        float part = this.dissolve.part(behind);

        if (!(part > 0F))
        {
            return true;
        }

        BoneDeform limb = this.sticks && bone.limb() != null ? bone.limb() : bone;

        if (block.rest() == null || limb != bone)
        {
            limb.rest(point, normal);
        }
        else
        {
            point.set(block.rest().point());
            normal.set(block.rest().normal());
        }

        return this.dissolve.noise(point, normal, limb.body().box()) >= part;
    }

    void key(GeometryKey key)
    {
        this.dissolve.key(key);
        key.add(this.sticks);
        this.pulls.forEach((pull) -> pull.key(key));
        this.spans.forEach((span) -> span.key(key));
    }
}
