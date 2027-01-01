package mchorse.bbs_mod.modifiers.geometry;

import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;

import net.minecraft.client.renderer.rendertype.RenderType;

import org.joml.Vector3f;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * The quads that were cut to write the ones of a layer, for an outline that goes around every cube: it finds the cubes by their faces, and a piece of a face
 * says nothing. They are only kept while there is an outline. Render thread only.
 */
public final class CutQuads
{
    private static final int QUAD = 12;
    private static final Map<RenderType, CutQuads> LAYERS = new IdentityHashMap<>();

    private float[] corners = new float[QUAD * 32];
    /** How many quads each one is now. */
    private int[] pieces = new int[32];
    private int count;
    private int total;

    /** @return where the quads that are written to a layer are noted until it is drawn, or {@code null} when nobody asks for them */
    public static CutQuads of(RenderType layer)
    {
        return ModelOutlineRenderer.get().isActive() ? LAYERS.computeIfAbsent(layer, (key) -> new CutQuads()) : null;
    }

    /** @return the quads of a layer that is being drawn, or {@code null} when none was cut */
    public static CutQuads take(RenderType layer)
    {
        return LAYERS.isEmpty() ? null : LAYERS.remove(layer);
    }

    /** Starts another quad, by its corners before it is cut or moved. */
    public void quad(Vector3f a, Vector3f b, Vector3f c, Vector3f d)
    {
        if (this.count == this.pieces.length)
        {
            this.corners = Arrays.copyOf(this.corners, this.corners.length * 2);
            this.pieces = Arrays.copyOf(this.pieces, this.pieces.length * 2);
        }

        Vector3f[] quad = {a, b, c, d};

        for (int i = 0; i < QUAD; i++)
        {
            this.corners[this.count * QUAD + i] = quad[i / 3].get(i % 3);
        }

        this.pieces[this.count] = 0;
        this.count += 1;
    }

    /** What the last quad is now. */
    public void pieces(int pieces)
    {
        this.pieces[this.count - 1] += pieces;
        this.total += pieces;
    }

    public int count()
    {
        return this.count;
    }

    /** How many quads there are now. If the layer has another number of them, it was written by somebody else too. */
    public int total()
    {
        return this.total;
    }

    /** @return the corners of the quads before they were cut */
    public float[] corners()
    {
        return Arrays.copyOf(this.corners, this.count * QUAD);
    }

    /** @return a number for each quad there is now, the one of the quad it was cut from */
    public int[] spread(int[] values)
    {
        int[] spread = new int[this.total];
        int at = 0;

        for (int i = 0; i < this.count; i++)
        {
            Arrays.fill(spread, at, at + this.pieces[i], values[i]);
            at += this.pieces[i];
        }

        return spread;
    }
}
