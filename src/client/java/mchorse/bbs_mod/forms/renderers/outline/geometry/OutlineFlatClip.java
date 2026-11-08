package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The shell of a flat form cut to what its image draws. The shell of a plane is a box of the whole rectangle, which would outline the rectangle of a
 * sprite and not the sprite; here the opaque texels are found as rectangles ({@link OutlineShellClip}, the same cut the faces of a cube get) and a
 * box is made for each, grown by the width. The union of those boxes is the silhouette grown by the width, a constant distance from it, and the body
 * covers what is opaque, so only the outline around the silhouette is left.
 *
 * <p>It reads the pixels of a texture that does not change (an image): a video or a framebuffer has no such pixels, and a form whose UV is turned
 * by an angle other than a quarter keeps its whole box. The result is kept by the texture, the UV, the rectangle and the width. Render thread only.</p>
 */
public final class OutlineFlatClip
{
    private static final int CAPACITY = 8;

    /** The meshes already made. A value with no mesh means the whole box is to be used. */
    private static final Map<Key, Holder> CACHE = new LinkedHashMap<>(CAPACITY, 0.75F, true);

    private record Holder(OutlineFlatShell.Mesh mesh)
    {}

    private record Key(String texture, List<Float> quad, List<Float> uv, float grow)
    {}

    private OutlineFlatClip()
    {}

    /**
     * @return the shell cut to the opaque texels of the image: a mesh with no vertices when none is opaque, or {@code null} when the whole box is to
     *         be used (the image is opaque, cannot be read, or its UV cannot be cut)
     */
    public static OutlineFlatShell.Mesh mesh(Link texture, float[] quadXY, float[] uvXY, float grow)
    {
        if (texture == null)
        {
            return null;
        }

        Key key = new Key(texture.toString(), floats(quadXY), floats(uvXY), grow);
        Holder holder = CACHE.get(key);

        if (holder == null)
        {
            holder = new Holder(compute(texture, quadXY, uvXY, grow));
            CACHE.put(key, holder);

            while (CACHE.size() > CAPACITY)
            {
                CACHE.remove(CACHE.keySet().iterator().next());
            }
        }

        return holder.mesh();
    }

    private static OutlineFlatShell.Mesh compute(Link texture, float[] quadXY, float[] uvXY, float grow)
    {
        Pixels pixels = OutlineShellBuilder.load(texture);

        if (pixels == null)
        {
            return null;
        }

        try
        {
            return build(OutlineShellBuilder.alphaOf(pixels), quadXY, uvXY, grow);
        }
        finally
        {
            pixels.delete();
        }
    }

    /**
     * The shell of each opaque rectangle of the image, as one mesh.
     *
     * @param quadXY the corners of the rectangle of the form: top left, top right, bottom left, bottom right
     * @param uvXY   the UV of the same corners
     * @return the mesh, one with no vertices when no texel is opaque, or {@code null} for the whole box
     */
    static OutlineFlatShell.Mesh build(OutlineFaceSelection.Alpha alpha, float[] quadXY, float[] uvXY, float grow)
    {
        /* The quad as a face of a cube is: the corners around it from the top left, so the first side runs left to right and the second top to bottom */
        ModelQuad face = new ModelQuad()
            .vertex(0F, 0F, 0F, uvXY[0], uvXY[1])
            .vertex(0F, 0F, 0F, uvXY[2], uvXY[3])
            .vertex(0F, 0F, 0F, uvXY[6], uvXY[7])
            .vertex(0F, 0F, 0F, uvXY[4], uvXY[5]);

        float[][] rects = OutlineShellClip.rects(face, alpha);

        if (rects == null)
        {
            return null;
        }

        List<OutlineFlatShell.Mesh> meshes = new ArrayList<>();

        for (float[] rect : rects)
        {
            float[] quad = new float[8];
            float[] uv = new float[8];
            /* The corners of the part, in the same order: top left, top right, bottom left, bottom right */
            float[][] at = {{rect[0], rect[2]}, {rect[1], rect[2]}, {rect[0], rect[3]}, {rect[1], rect[3]}};

            for (int corner = 0; corner < 4; corner++)
            {
                float s = at[corner][0];
                float t = at[corner][1];

                for (int channel = 0; channel < 2; channel++)
                {
                    quad[corner * 2 + channel] = point(quadXY, s, t, channel);
                    uv[corner * 2 + channel] = point(uvXY, s, t, channel);
                }
            }

            meshes.add(OutlineFlatShell.build(quad, uv, grow, false, false));
        }

        return OutlineFlatShell.Mesh.concat(meshes);
    }

    /** A point of the rectangle at {@code s} from the left and {@code t} down from the top, for the x (channel 0) or the y (channel 1). */
    private static float point(float[] corners, float s, float t, int channel)
    {
        return corners[channel] + s * (corners[2 + channel] - corners[channel]) + t * (corners[4 + channel] - corners[channel]);
    }

    private static List<Float> floats(float[] values)
    {
        List<Float> list = new ArrayList<>(values.length);

        for (float value : values)
        {
            list.add(value);
        }

        return list;
    }
}
