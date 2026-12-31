package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.path.PathCurve;
import mchorse.bbs_mod.forms.path.PathMesh;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValuePathPoints;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;

import org.joml.Matrix4f;

import java.util.List;

/** A curve in the world, which can show a tube or a band along it. What is anchored to it goes along it as far as its own {@link Form#pathProgress} says. */
public class PathForm extends Form
{
    /** The points have the names of bones, so that the gizmo can hold them and something can be anchored to one. */
    public static final String POINT = "point_";
    public static final int SHAPE_NONE = 0;
    public static final int SHAPE_TUBE = 1;
    public static final int SHAPE_BAND = 2;

    public final ValuePathPoints points = new ValuePathPoints("points", PathPoints.createDefault());
    public final ValueBoolean closed = new ValueBoolean("closed", false);
    public final ValueBoolean smooth = new ValueBoolean("smooth", true);
    /** Whether what goes along keeps its head up instead of leaning with the curve. */
    public final ValueBoolean upright = new ValueBoolean("upright", true);
    /** How many samples each piece of the curve has. */
    public final ValueInt detail = new ValueInt("detail", 12, 1, 64);

    public final ValueInt shape = new ValueInt("shape", SHAPE_NONE, SHAPE_NONE, SHAPE_BAND);
    public final ValueInt sides = new ValueInt("sides", 8, 3, 32);
    /** Whether the light goes around a tube, or each of its sides is flat. */
    public final ValueBoolean smoothSides = new ValueBoolean("smooth_sides", true);
    public final ValueBoolean shading = new ValueBoolean("shading", true);
    public final ValueFloat width = new ValueFloat("width", 0.5F, 0F, 64F);
    public final ValueLink texture = new ValueLink("texture", null);
    public final ValueColor color = new ValueColor("color", Color.white());
    /** Around the shape, and along it for each block. */
    public final ValueFloat repeatX = new ValueFloat("repeat_x", 1F);
    public final ValueFloat repeatY = new ValueFloat("repeat_y", 1F);
    /** In images. */
    public final ValueFloat offsetX = new ValueFloat("offset_x", 0F);
    public final ValueFloat offsetY = new ValueFloat("offset_y", 0F);

    private final List<BaseValue> look = List.of(this.width, this.texture, this.color, this.repeatX, this.repeatY, this.offsetX, this.offsetY);
    private PathCurve curve;
    private PathPoints curvePoints;
    private int curveOptions;
    private PathMesh mesh;
    private PathCurve meshCurve;
    private PathMesh.Style meshStyle;

    /** The matrix, in the space of the form, of what is so far along a path that is somewhere in a form, or null when there is none at that place. */
    public static Matrix4f getMatrix(Form root, String path, float progress)
    {
        if (root == null)
        {
            return null;
        }

        Form form = path.isEmpty() ? root : FormUtils.getForm(root, path);

        return form instanceof PathForm pathForm && FormUtils.getPath(form).equals(path) ? pathForm.getCurve().getMatrix(progress) : null;
    }

    /** The index of the point that has that name, or -1. */
    public static int getPointIndex(String bone)
    {
        try
        {
            return bone.startsWith(POINT) ? Integer.parseInt(bone.substring(POINT.length())) : -1;
        }
        catch (NumberFormatException exception)
        {
            return -1;
        }
    }

    public PathForm()
    {
        super();

        this.detail.invisible();
        this.upright.invisible();
        this.shape.invisible();
        this.sides.invisible();
        this.smoothSides.invisible();
        this.shading.invisible();

        this.add(this.points);
        this.add(this.closed);
        this.add(this.smooth);
        this.add(this.upright);
        this.add(this.detail);
        this.add(this.shape);
        this.add(this.sides);
        this.add(this.smoothSides);
        this.add(this.shading);
        this.look.forEach(this::add);
    }

    private PathCurve createCurve(boolean upright)
    {
        return PathCurve.create(this.points.get(), this.closed.get(), this.smooth.get(), this.detail.get(), upright);
    }

    public boolean hasShape()
    {
        return this.shape.get() != SHAPE_NONE;
    }

    /** Whether a value does something now: how the shape looks does not when there is none. */
    @Override
    public boolean isUsed(BaseValue value)
    {
        return this.hasShape() || !this.look.contains(value);
    }

    /** What is along the curve now, or null when there is nothing. It is made again only when it changes. */
    public PathMesh getMesh()
    {
        if (!this.hasShape() || this.width.get() <= 0F)
        {
            return null;
        }

        PathCurve curve = this.getCurve();
        PathMesh.Style style = new PathMesh.Style(this.shape.get() == SHAPE_BAND, this.width.get(), this.sides.get(), this.smoothSides.get(), this.repeatX.get(), this.repeatY.get(), this.offsetX.get(), this.offsetY.get());

        if (this.mesh == null || this.meshCurve != curve || !style.equals(this.meshStyle))
        {
            /* A tube is round: nothing in it has to be up, and it would twist where the curve goes over */
            this.mesh = PathMesh.create(style.band() || !this.upright.get() ? curve : this.createCurve(false), style);
            this.meshCurve = curve;
            this.meshStyle = style;
        }

        return this.mesh;
    }

    /** The curve of the points as they are now; it is made again only when they change. */
    public PathCurve getCurve()
    {
        PathPoints points = this.points.get();
        int options = this.detail.get() << 3 | (this.closed.get() ? 1 : 0) | (this.smooth.get() ? 2 : 0) | (this.upright.get() ? 4 : 0);

        if (this.curve == null || this.curveOptions != options || !points.equals(this.curvePoints))
        {
            this.curvePoints = points.copy();
            this.curveOptions = options;
            this.curve = this.createCurve(this.upright.get());
        }

        return this.curve;
    }
}
