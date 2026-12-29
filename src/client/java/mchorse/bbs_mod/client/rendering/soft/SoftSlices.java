package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.rendering.soft.SoftBatch;
import mchorse.bbs_mod.rendering.soft.SoftRange;
import mchorse.bbs_mod.rendering.soft.SoftSlicing;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A form that waits in the queue as several entries, one for each slice of it across the view ({@link SoftSlicing}), and a last one for what closes it (its depth). The slices that end up with nothing
 * among them are joined into one draw ({@link #joined}).
 */
public final class SoftSlices
{
    private final Object form;
    /** Where each slice starts, from the farthest, and where the last one ends. */
    private final double[] cuts;
    /** The first slice that is drawn with each one: itself, until some are joined to it. */
    private final int[] first;

    /**
     * @param form  what is drawn: its copies have the same one
     * @param eye   from the space of the form to the one of the camera
     * @param size  the box of the form, which starts at 0
     * @param whole whether it cannot be cut
     */
    public static SoftSlices ofBox(Object form, Matrix4f eye, Vector3f size, boolean whole)
    {
        Vector3f nearest = new Matrix4f(eye).invert().transformPosition(new Vector3f());
        Vector3f corner = new Vector3f();
        double far = 0D;

        nearest = nearest.isFinite() ? nearest.max(new Vector3f()).min(size) : nearest.set(size).mul(0.5F);

        double near = eye.transformPosition(nearest).length();

        for (int i = 0; i < 8; i++)
        {
            corner.set((i & 1) == 0 ? 0F : size.x, (i & 2) == 0 ? 0F : size.y, (i & 4) == 0 ? 0F : size.z);
            far = Math.max(far, eye.transformPosition(corner).length());
        }

        return new SoftSlices(form, whole ? new double[] {far, near} : SoftSlicing.cuts(near, far));
    }

    /**
     * @param entries what waits, from the farthest
     * @return the same with as few draws as there can be. What is among two slices keeps its place among them, but for the slices of other copies of the same form: they look the same, so there each copy
     *         is drawn whole, and its slices cost no more than one draw
     */
    static List<SoftBatch.Entry<SoftDrawEntry>> joined(List<SoftBatch.Entry<SoftDrawEntry>> entries)
    {
        List<SoftBatch.Entry<SoftDrawEntry>> joined = new ArrayList<>(entries.size());
        /* The last slice of each copy since something else came */
        Map<SoftSlices, SoftBatch.Entry<SoftDrawEntry>> copies = new LinkedHashMap<>();
        Object form = null;

        for (SoftBatch.Entry<SoftDrawEntry> entry : entries)
        {
            SoftSlices slices = entry.payload().slices();

            if (slices == null || slices.form != form)
            {
                joined.addAll(copies.values());
                copies.clear();
                form = slices == null ? null : slices.form;
            }

            if (slices == null)
            {
                joined.add(entry);

                continue;
            }

            SoftBatch.Entry<SoftDrawEntry> before = copies.put(slices, entry);

            if (before != null)
            {
                slices.join(before.payload().slice());
                before.payload().release();
            }
        }

        joined.addAll(copies.values());

        return joined;
    }

    private SoftSlices(Object form, double[] cuts)
    {
        this.form = form;
        this.cuts = cuts;
        this.first = new int[cuts.length - 1];

        for (int i = 0; i < this.first.length; i++)
        {
            this.first[i] = i;
        }
    }

    int count()
    {
        return this.first.length;
    }

    /** Sorted by its middle. */
    SoftSortKey key(int slice)
    {
        double middle = (this.cuts[slice] + this.cuts[slice + 1]) * 0.5D;

        return SoftSortKey.of(0D, middle * middle);
    }

    /** After all the slices, and before what is nearer than all of the form. */
    SoftSortKey end()
    {
        double near = this.cuts[this.cuts.length - 1];

        return SoftSortKey.of(0D, near * near).withTieBreak(1);
    }

    /** Draws a slice with the one after it, and not by itself. */
    private void join(int slice)
    {
        this.first[slice + 1] = this.first[slice];
    }

    /** What is drawn with a slice. The first and the last ones also have what is out of the box: a smear goes past it. */
    SoftRange range(int slice)
    {
        double far = this.first[slice] == 0 ? Double.POSITIVE_INFINITY : this.cuts[this.first[slice]];
        double near = slice == this.count() - 1 ? 0D : this.cuts[slice + 1];

        return new SoftRange(near * near, far * far);
    }
}
