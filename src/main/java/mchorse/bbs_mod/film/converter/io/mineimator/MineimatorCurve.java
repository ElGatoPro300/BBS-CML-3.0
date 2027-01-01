package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.PathPoint;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

import com.google.gson.JsonObject;

/** The points of a path of a project, as the ones of a path of this mod. */
final class MineimatorCurve implements MineimatorTrack<PathPoints>
{
    private static final double UNITS = 16D;
    private static final int NUMBERS = 5;
    /** What goes along a path here goes from sample to sample, and in Mine-imator it is smoothed between them. */
    private static final int DETAIL = 24;

    private final MineimatorNode node;
    private final PathForm form;
    private final MineimatorRecording recording;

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
        form.smooth.set(MineimatorProjectReader.flag(settings, "smooth", true));
        form.upright.set(false);
        form.detail.set((int) Math.max(DETAIL, detail));
        form.points.set(createPoints(points));

        if (node.isTube())
        {
            setShape(form, settings);
        }

        return new MineimatorCurve(node, form, points.length / NUMBERS);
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
            PathPoint point = new PathPoint((float) numbers[i], (float) numbers[i + 1], (float) numbers[i + 2]);

            point.setTurn((float) numbers[i + 3]);
            point.setSize((float) numbers[i + 4]);
            points.add(point);
        }

        return points;
    }

    private MineimatorCurve(MineimatorNode node, PathForm form, int count)
    {
        this.node = node;
        this.form = form;
        this.recording = MineimatorRecording.ofPoints(node, count);
    }

    PathForm getForm()
    {
        return this.form;
    }

    /** Puts the points of the form where they are at the frame of the project. */
    void update()
    {
        double[] points = this.node.getPathPoints();

        if (points != null)
        {
            this.form.points.set(createPoints(points));
        }
    }

    @Override
    public BaseValueBasic<PathPoints> getProperty()
    {
        return this.form.points;
    }

    @Override
    public MineimatorRecording getRecording()
    {
        return this.recording;
    }

    @Override
    public void record()
    {
        double[] points = this.node.getPathPoints();

        this.recording.add(points == null ? this.recording.getLast() : points);
    }

    @Override
    public PathPoints create(double[] value)
    {
        return createPoints(value);
    }
}
