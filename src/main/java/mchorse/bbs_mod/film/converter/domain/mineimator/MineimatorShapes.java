package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.forms.shape.ShapeKind;
import mchorse.bbs_mod.forms.shape.ShapeMesh;
import mchorse.bbs_mod.forms.shape.ShapeSpec;

import com.google.gson.JsonObject;

import java.util.Locale;
import java.util.Map;

/** The shapes that Mine-imator makes by itself (cube, sphere...), as the ones of this mod, and the ground as the text of an OBJ model. */
public final class MineimatorShapes
{
    /** The parts of a side of the ground, the blocks of each and how much it is over the one of the world. */
    private static final int GROUND_PARTS = 48;
    private static final double GROUND_PART = 16D;
    private static final double GROUND_HEIGHT = 0.01D;
    private static final Map<String, ShapeKind> KINDS = Map.of(
        "cube", ShapeKind.CUBE, "cone", ShapeKind.CONE, "cylinder", ShapeKind.CYLINDER, "sphere", ShapeKind.SPHERE, "torus", ShapeKind.RING, "surface", ShapeKind.PLANE
    );
    private static final double UNITS = 16D;

    private MineimatorShapes()
    {}

    public static boolean isShape(String type)
    {
        return KINDS.containsKey(type);
    }

    public static ShapeSpec read(String type, JsonObject shape)
    {
        ShapeKind kind = KINDS.getOrDefault(type, ShapeKind.PLANE);
        boolean inside = MineimatorProjectReader.flag(shape, "invert", false);
        boolean mirrorX = MineimatorProjectReader.flag(shape, "tex_hmirror", false) != inside;
        boolean mirrorY = MineimatorProjectReader.flag(shape, "tex_vmirror", false);
        double repeatX = MineimatorProjectReader.number(shape, "tex_hrepeat", 1D);
        double repeatY = MineimatorProjectReader.number(shape, "tex_vrepeat", 1D);
        double offsetX = MineimatorProjectReader.number(shape, "tex_hoffset", 0D);
        double offsetY = MineimatorProjectReader.number(shape, "tex_voffset", 0D);
        boolean mapped = kind.isMappable() && MineimatorProjectReader.flag(shape, "tex_mapped", false);

        /* A picture in parts only tells whether it is mirrored */
        repeatX = mapped ? 1D : repeatX;
        repeatY = mapped ? 1D : repeatY;

        return new ShapeSpec(
            kind,
            (int) MineimatorProjectReader.number(shape, "detail", 32D),
            (int) MineimatorProjectReader.number(shape, "ring_detail", 32D),
            (float) MineimatorProjectReader.number(shape, "interior_radius", 0.5D),
            MineimatorProjectReader.flag(shape, "closed", true),
            MineimatorProjectReader.flag(shape, "smooth", true),
            inside,
            false,
            mapped,
            (float) (mirrorX ? -repeatX : repeatX),
            (float) (mirrorY ? -repeatY : repeatY),
            (float) (mirrorX ? 1D - offsetX : offsetX),
            (float) (mirrorY ? 1D - offsetY : offsetY),
            0F,
            0
        );
    }

    /**
     * A wide plane where every block repeats a whole texture, in parts as the fog of the game is measured at the corners.
     *
     * @param direction the turn of the texture in degrees
     */
    public static String createGround(double direction)
    {
        StringBuilder text = new StringBuilder();
        StringBuilder faces = new StringBuilder("g ground\n");
        double turn = Math.toRadians(90D - direction);
        double cosine = Math.cos(turn);
        double sine = Math.sin(turn);
        int index = 0;

        append(text, "vn", 0D, 1D, 0D);

        for (int i = 0; i <= GROUND_PARTS; i++)
        {
            for (int j = 0; j <= GROUND_PARTS; j++)
            {
                double x = (i - GROUND_PARTS / 2D) * GROUND_PART;
                double y = (j - GROUND_PARTS / 2D) * GROUND_PART;

                append(text, "v", -(x * cosine + y * sine), GROUND_HEIGHT, x * sine - y * cosine);
                append(text, "vt", x, 1D - y);
                index += 1;

                if (i > 0 && j > 0)
                {
                    int left = index - GROUND_PARTS - 1;

                    faces.append(String.format(Locale.ROOT, "f %1$d/%1$d/1 %2$d/%2$d/1 %3$d/%3$d/1 %4$d/%4$d/1\n", left - 1, left, index, index - 1));
                }
            }
        }

        return text.append(faces).toString();
    }

    /** The text of the OBJ model of some triangles, in blocks and in the axes of the models of this mod. */
    static String write(ShapeMesh mesh, String name)
    {
        StringBuilder places = new StringBuilder("o " + name + "\n");
        StringBuilder faces = new StringBuilder();
        double side = mesh.getSide();
        int index = 0;

        for (ShapeMesh.Vertex[] triangle : mesh.getTriangles())
        {
            faces.append('f');

            for (ShapeMesh.Vertex vertex : triangle)
            {
                index += 1;
                append(places, "v", -vertex.place().x / UNITS, vertex.place().z / UNITS, -vertex.place().y / UNITS);
                append(places, "vt", vertex.u(), 1D - vertex.v());
                append(places, "vn", -vertex.normal().x * side, vertex.normal().z * side, -vertex.normal().y * side);
                faces.append(' ').append(index).append('/').append(index).append('/').append(index);
            }

            faces.append('\n');
        }

        return places.append(faces).toString();
    }

    private static void append(StringBuilder builder, String key, double... values)
    {
        builder.append(key);

        for (double value : values)
        {
            /* The sum takes the sign away from a zero */
            builder.append(' ').append(String.format(Locale.ROOT, "%.6f", value + 0D));
        }

        builder.append('\n');
    }
}
