package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.path.PathCurve;
import mchorse.bbs_mod.forms.path.PathCurveKind;
import mchorse.bbs_mod.forms.path.PathMesh;
import mchorse.bbs_mod.forms.path.PathPointTracks;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.forms.path.ValuePathPoints;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;

import java.util.ArrayList;
import java.util.List;

/** A curve in the world, which can show a tube or a band along it. The constraints take others along it. */
public class PathForm extends Form
{
    public static final int SHAPE_NONE = 0;
    public static final int SHAPE_TUBE = 1;
    public static final int SHAPE_BAND = 2;

    /** They have the names of bones too ({@link PathPointTracks}), so that the gizmo can hold them and something can be anchored to one. */
    public final ValuePathPoints points = new ValuePathPoints(PathPointTracks.POINTS);
    public final ValueBoolean closed = new ValueBoolean("closed", false);
    /** The id of a {@link PathCurveKind}. */
    public final ValueString curveKind = new ValueString("curve", PathCurveKind.THROUGH.id);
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

    /** The point that is edited, whose handles are there to be moved, or empty. */
    public transient String editedPoint = "";
    /** The handle that the keyframes of its point move, as a bone ({@link PathPointTracks#getHandleBone}), or empty when they move the point. */
    public transient String editedHandle = "";

    private final List<BaseValue> look = List.of(this.width, this.texture, this.color, this.repeatX, this.repeatY, this.offsetX, this.offsetY);
    private PathCurve curve;
    private PathPoints curvePoints;
    private int curveOptions;
    private PathMesh mesh;
    private PathCurve meshCurve;
    private PathMesh.Style meshStyle;

    /** The path that is somewhere in a form, or null when there is none at that place. */
    public static PathForm find(Form root, String path)
    {
        if (root == null)
        {
            return null;
        }

        Form form = path.isEmpty() ? root : FormUtils.getForm(root, path);

        return form instanceof PathForm pathForm && FormUtils.getPath(form).equals(path) ? pathForm : null;
    }

    /** Where the paths of a form are in it: the form itself, empty, and its body parts. */
    public static List<String> findAll(Form root)
    {
        List<String> paths = new ArrayList<>();

        if (root != null)
        {
            collect(root, paths);
        }

        return paths;
    }

    private static void collect(Form form, List<String> paths)
    {
        if (form instanceof PathForm)
        {
            paths.add(FormUtils.getPath(form));
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                collect(part.getForm(), paths);
            }
        }
    }

    public PathForm()
    {
        super();

        this.curveKind.invisible();
        this.detail.invisible();
        this.upright.invisible();
        this.shape.invisible();
        this.sides.invisible();
        this.smoothSides.invisible();
        this.shading.invisible();

        this.add(this.points);
        this.add(this.closed);
        this.add(this.curveKind);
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
        return PathCurve.create(this.curvePoints, this.closed.get(), this.getCurveKind(), this.detail.get(), upright);
    }

    public PathCurveKind getCurveKind()
    {
        return PathCurveKind.of(this.curveKind.get());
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

    /** The points as they are now. They are the ones the curve was made of, so nobody changes them. */
    public PathPoints getPoints()
    {
        this.getCurve();

        return this.curvePoints;
    }

    /** The curve of the points as they are now; it is made again only when they change. */
    public PathCurve getCurve()
    {
        int options = this.detail.get() << 4 | this.getCurveKind().ordinal() << 2 | (this.closed.get() ? 1 : 0) | (this.upright.get() ? 2 : 0);

        if (this.curve == null || this.curveOptions != options || !this.points.matches(this.curvePoints))
        {
            this.curvePoints = this.points.get();
            this.curveOptions = options;
            this.curve = this.createCurve(this.upright.get());
        }

        return this.curve;
    }
}
