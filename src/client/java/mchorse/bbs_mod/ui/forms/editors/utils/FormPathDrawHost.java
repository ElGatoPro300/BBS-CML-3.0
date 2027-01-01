package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.PathHandles;
import mchorse.bbs_mod.forms.path.PathView;
import mchorse.bbs_mod.forms.path.ValuePathPoints;
import mchorse.bbs_mod.ui.film.path.PathDrawTool;
import mchorse.bbs_mod.ui.forms.editors.UIFormEditor;
import mchorse.bbs_mod.ui.forms.editors.forms.UIPathForm;
import mchorse.bbs_mod.ui.forms.editors.panels.UIPathFormPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.function.Function;

/** The view of the form editor for drawing the path that is edited in it. */
public class FormPathDrawHost implements PathDrawTool.Host
{
    private final UIFormEditor editor;

    public FormPathDrawHost(UIFormEditor editor)
    {
        this.editor = editor;
    }

    /** The timeline of the animation states has its own way to edit the points. */
    private UIPathFormPanel getPanel()
    {
        return this.editor.editor instanceof UIPathForm form && !this.editor.statesEditor.isVisible() && form.path.points != null ? form.path : null;
    }

    @Override
    public PathForm getForm()
    {
        return this.getPanel() == null ? null : (PathForm) this.editor.editor.form;
    }

    @Override
    public PathView getView(UIContext context)
    {
        UIPickableFormRenderer renderer = this.editor.renderer;
        PathForm form = this.getForm();
        Matrix4f path = form == null || renderer.form == null ? null
            : renderer.collectMatrices(renderer.form, renderer.getPreviewTransition(context)).get(FormUtils.getPath(form)).matrix();

        if (path == null)
        {
            return null;
        }

        Area area = renderer.area;
        Matrix4f matrix = new Matrix4f(renderer.camera.projection).mul(renderer.camera.view)
            .translate((float) -renderer.camera.position.x, (float) -renderer.camera.position.y, (float) -renderer.camera.position.z)
            .mul(renderer.toSceneMatrix(path));

        return new PathView(matrix, area.x, area.y, area.w, area.h);
    }

    @Override
    public String getPoint()
    {
        return this.getPanel().points.getPoint();
    }

    @Override
    public void pickPoint(String id)
    {
        this.getPanel().points.pickPoint(id);
    }

    @Override
    public void edit(Function<ValuePathPoints, String> edit)
    {
        this.getPanel().points.edit(edit);
    }

    @Override
    public void close()
    {
        this.getForm().closed.set(true);
    }

    @Override
    public void startMove(String id)
    {
        this.pickPoint(id);
        this.endMove();
    }

    @Override
    public void move(Vector3f place)
    {
        this.getPanel().points.transform.setT(null, place.x, place.y, place.z);
        this.getPanel().points.transform.refillTransform();
    }

    @Override
    public void split(int index, float x)
    {
        boolean closed = this.getForm().closed.get();

        this.edit((points) -> points.split(index, x, closed));
    }

    @Override
    public void startHandle(String id, PathHandles.Side side)
    {
        this.getPanel().points.pickHandle(id, side);
        this.endMove();
    }

    @Override
    public void pullHandles(PathHandles.Side side, Vector3f place)
    {
        this.getPanel().points.pullHandles(side, place);
    }

    @Override
    public void changeHandles()
    {
        this.getPanel().points.setHandles(this.getPanel().points.getHandles().next());
    }

    @Override
    public void endMove()
    {
        this.getPanel().points.transform.endGesture();
    }
}
