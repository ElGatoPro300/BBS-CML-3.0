package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.PathCurveKind;
import mchorse.bbs_mod.forms.path.PathPoint;
import mchorse.bbs_mod.forms.path.PathPoints;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** The points of a path of a project, as the ones of a path of this mod. */
final class MineimatorCurve
{
    /** How many numbers each point has. */
    static final int NUMBERS = 5;

    private static final double UNITS = 16D;
    /** What goes along a path here goes from sample to sample, and in Mine-imator it is smoothed between them. */
    private static final int DETAIL = 24;

    private final MineimatorNode node;
    private final PathForm form;
    private final List<MineimatorPoint> tracks = new ArrayList<>();

    /** @return {@code null} when the path has no curve, or shows something that the form cannot */
    static MineimatorCurve create(MineimatorNode node)
    {
        double[] points = node.getPathPoints();
        JsonObject settings = node.getPathSettings();

        if (points == null || points.length / NUMBERS > PathPoints.MAX || node.isTube() && !canShow(settings))
        {
            return null;
        }

        PathForm form = new PathForm();
        double detail = MineimatorProjectReader.number(settings, "detail", 6D);

        form.closed.set(MineimatorProjectReader.flag(settings, "closed", false));
        form.curveKind.set((MineimatorProjectReader.flag(settings, "smooth", true) ? PathCurveKind.ATTRACTED : PathCurveKind.STRAIGHT).id);
        form.upright.set(false);
        form.detail.set((int) Math.max(DETAIL, detail));
        form.points.set(createPoints(points));

        if (node.isTube())
        {
            setShape(form, settings);
        }

        return new MineimatorCurve(node, form);
    }

    private static boolean canShow(JsonObject settings)
    {
        return !MineimatorProjectReader.flag(settings, "shape_invert", false)
            && !MineimatorProjectReader.flag(settings, "shape_tex_mapped", false)
            && MineimatorProjectReader.number(settings, "shape_detail", 6D) <= 32D
            && MineimatorProjectReader.flag(settings, "shape_smooth_segments", true);
    }

    private static void setShape(PathForm form, JsonObject settings)
    {
        boolean band = MineimatorProjectReader.string(settings, "shape", "").equals("flat");
        float repeatX = (float) MineimatorProjectReader.number(settings, "shape_tex_hrepeat", 1D);
        float repeatY = (float) MineimatorProjectReader.number(settings, "shape_tex_vrepeat", 1D);
        float offsetX = (float) MineimatorProjectReader.number(settings, "shape_tex_hoffset", 0D);
        float offsetY = (float) MineimatorProjectReader.number(settings, "shape_tex_voffset", 0D);
        /* The image is as long as the settings say, or as the whole path */
        double length = MineimatorProjectReader.flag(settings, "shape_tex_fixed", true)
            ? MineimatorProjectReader.number(settings, "shape_tex_length", UNITS) / UNITS
            : form.getCurve().getLength() / repeatY;

        form.shape.set(band ? PathForm.SHAPE_BAND : PathForm.SHAPE_TUBE);
        form.width.set((float) (MineimatorProjectReader.number(settings, "shape_radius", 8D) * 2D / UNITS));
        form.sides.set((int) MineimatorProjectReader.number(settings, "shape_detail", 6D));
        form.smoothSides.set(MineimatorProjectReader.flag(settings, "shape_smooth_ring", false));
        /* A mirrored image goes the other way */
        form.repeatX.set(MineimatorProjectReader.flag(settings, "shape_tex_hmirror", false) ? -repeatX : repeatX);
        form.repeatY.set((float) (1D / Math.max(0.001D, length)) * (MineimatorProjectReader.flag(settings, "shape_tex_vmirror", false) ? -1F : 1F));
        form.offsetX.set(offsetX * repeatX);
        form.offsetY.set(-offsetY);
    }

    private static PathPoints createPoints(double[] numbers)
    {
        PathPoints points = new PathPoints();

        for (int i = 0; i < numbers.length; i += NUMBERS)
        {
            points.add(createPoint(numbers, i));
        }

        return points;
    }

    static PathPoint createPoint(double[] numbers, int from)
    {
        PathPoint point = new PathPoint((float) numbers[from], (float) numbers[from + 1], (float) numbers[from + 2]);

        point.setTurn((float) numbers[from + 3]);
        point.setSize((float) numbers[from + 4]);

        return point;
    }

    private MineimatorCurve(MineimatorNode node, PathForm form)
    {
        this.node = node;
        this.form = form;

        List<MineimatorNode> points = node.getPathNodes();

        for (int i = 0; i < points.size(); i++)
        {
            this.tracks.add(new MineimatorPoint(this, points.get(i), i));
        }
    }

    PathForm getForm()
    {
        return this.form;
    }

    /** Puts the points of the form where they are at the frame of the project. */
    void update()
    {
        this.show(this.node.getPathPoints());
    }

    /** @param points what {@link #getNumbers} said at some frame */
    void show(double[] points)
    {
        if (points != null)
        {
            this.form.points.set(createPoints(points));
        }
    }

    /** One for each point. */
    List<MineimatorPoint> getTracks()
    {
        return this.tracks;
    }

    /** The numbers of all the points at the frame of the project, or {@code null}. */
    double[] getNumbers()
    {
        return this.node.getPathPoints();
    }
}
