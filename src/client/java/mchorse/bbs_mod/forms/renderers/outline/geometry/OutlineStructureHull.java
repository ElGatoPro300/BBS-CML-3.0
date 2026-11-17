package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.structure.BakedStructure;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;

import net.minecraft.client.util.math.MatrixStack;

/**
 * The Outline (Geometry) of the blocks of a structure form. The structure is already one static mesh ({@link BakedStructure}: the faces on its surface, the faces between two blocks are not
 * baked), so its hull is made from those faces once, when the mesh is baked, and kept by the renderer that owns it (see {@link OutlineRecordedHulls#own}); drawing it is the same as for a block.
 * A structure with more faces than the limit of the settings is drawn without outline and says so to the panel ({@link OutlineStructureNotices}). The block entities are the scope of
 * {@link OutlineMobShells}, not this. Render thread only.
 */
public final class OutlineStructureHull
{
    private BakedStructure source;
    private int limit;
    private OutlineRecordedHulls.Handle handle;

    /**
     * Draws the outline of the blocks of a structure, after them.
     *
     * @param baked      the mesh the structure is drawn from
     * @param bounds     the box of the structure, where the gradient and the rainbow are measured
     * @param stack      the stack the structure is drawn with
     * @param writeDepth whether the hull writes depth (a draw replayed from a queue leaves it to the queue)
     * @param picking    whether the draw is a picking pass: nothing is drawn
     */
    public void draw(Form form, BakedStructure baked, ColorBounds bounds, MatrixStack stack, float opacity, float formOpacity, int light, boolean writeDepth, boolean picking)
    {
        if (baked == null || opacity <= 0F || OutlineImmediateLayers.layersOf(form, picking).isEmpty())
        {
            return;
        }

        this.ensure(form, baked);

        if (this.handle != null)
        {
            OutlineRecordedHulls.draw(form, this.handle, bounds, stack, opacity, formOpacity, light, writeDepth, false);
        }
    }

    /** The hull of the structure drawn flat into the silhouette of a group of forms that is being made. */
    public void drawIntoMask(Form form, BakedStructure baked, MatrixStack stack)
    {
        if (baked == null || OutlineImmediateLayers.layersOf(form, false).isEmpty())
        {
            return;
        }

        this.ensure(form, baked);

        if (this.handle != null)
        {
            OutlineRecordedHulls.drawIntoMask(this.handle, stack);
        }
    }

    /** The hull of the structure in the silhouette of the Visual outlines, when the form submits its draw (see {@link OutlineRecordedHulls#capture}). */
    public void capture(Form form, BakedStructure baked, MatrixStack stack)
    {
        if (baked == null || OutlineImmediateLayers.layersOf(form, false).isEmpty())
        {
            return;
        }

        this.ensure(form, baked);

        if (this.handle != null)
        {
            OutlineRecordedHulls.capture(form, this.handle, stack, false);
        }
    }

    private void ensure(Form form, BakedStructure baked)
    {
        int max = BBSSettings.outlineStructureFaces.get();

        if (baked != this.source || max != this.limit)
        {
            this.rebuild(form, baked, max);
        }
    }

    private void rebuild(Form form, BakedStructure baked, int max)
    {
        this.delete();
        this.source = baked;
        this.limit = max;

        int faces = baked.quadCount();
        boolean over = faces > max;

        OutlineRecordedMesh surface = over || faces == 0 ? null : baked.surface();

        this.handle = surface == null ? null : OutlineRecordedHulls.own(surface);
        OutlineStructureNotices.facesOver(form, over ? max : 0);
    }

    /** Frees the hull (the structure was baked again, or the form is not drawn any more). */
    public void delete()
    {
        if (this.handle != null)
        {
            this.handle.delete();
            this.handle = null;
        }

        this.source = null;
    }
}
