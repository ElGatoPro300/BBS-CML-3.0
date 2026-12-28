package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.path.PathCurve;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.settings.values.core.ValuePathPoints;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

import org.joml.Matrix4f;

/** A curve in the world. What is anchored to it goes along it as far as its own {@link Form#pathProgress} says. */
public class PathForm extends Form
{
    /** The points have the names of bones, so that the gizmo can hold them and something can be anchored to one. */
    public static final String POINT = "point_";

    public final ValuePathPoints points = new ValuePathPoints("points", PathPoints.createDefault());
    public final ValueBoolean closed = new ValueBoolean("closed", false);
    public final ValueBoolean smooth = new ValueBoolean("smooth", true);
    /** Whether what goes along keeps its head up instead of leaning with the curve. */
    public final ValueBoolean upright = new ValueBoolean("upright", true);
    /** How many samples each piece of the curve has. */
    public final ValueInt detail = new ValueInt("detail", 12, 1, 64);

    private PathCurve curve;
    private PathPoints curvePoints;
    private int curveOptions;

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

        this.add(this.points);
        this.add(this.closed);
        this.add(this.smooth);
        this.add(this.upright);
        this.add(this.detail);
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
            this.curve = PathCurve.create(points, this.closed.get(), this.smooth.get(), this.detail.get(), this.upright.get());
        }

        return this.curve;
    }
}
