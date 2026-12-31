package mchorse.bbs_mod.ui.film.path;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.PathCurve;
import mchorse.bbs_mod.forms.path.PathDrawStep;
import mchorse.bbs_mod.forms.path.PathHit;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.forms.path.PathView;
import mchorse.bbs_mod.forms.path.ValuePathPoints;
import mchorse.bbs_mod.graphics.line.LineBuilder;
import mchorse.bbs_mod.graphics.line.SolidColorLineRenderer;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.function.Function;

/**
 * Draws a path in a view: clicks add, insert and remove points, and dragging one moves it. Dragging where there is no point is left to the
 * view, which turns its camera. {@link PathDrawStep} says what each click means, and the {@link Host} is the view.
 */
public class PathDrawTool
{
    public interface Host
    {
        /** The path that can be drawn now, or null. */
        PathForm getForm();

        /** How the path is seen now, or null when it is not. */
        PathView getView(UIContext context);

        /** The id of the point that is picked. */
        String getPoint();

        void pickPoint(String id);

        /** Changes the points in one undo step, and picks the one that the change gives. */
        void edit(Function<ValuePathPoints, String> edit);

        /** Joins the ends of the path. */
        void close();

        /** Moves the point that is picked. */
        void move(Vector3f place);

        /** What moves from here on is another undo step. */
        void endMove();
    }

    /** Moving the pointer farther than this, in pixels, is a drag and not a click. */
    private static final int DRAG = 3;
    private static final float SNAP = 2F;
    private static final int MARGIN = 10;
    private static final int LINE = 14;

    private final Host host;
    private PathForm form;

    private boolean pressed;
    private boolean dragged;
    private int pressX;
    private int pressY;
    /** The point that was pressed, or null when it was something else, and how far from the pointer it is. */
    private String grabbed;
    private final Vector2f grabbedOffset = new Vector2f();

    public PathDrawTool(Host host)
    {
        this.host = host;
    }

    public boolean isAvailable()
    {
        return this.host.getForm() != null;
    }

    /** Whether it is on. It turns itself off when its path is not the one that is edited any more. */
    public boolean isActive()
    {
        if (this.form == null)
        {
            return false;
        }

        PathForm form = this.host.getForm();

        if (form != this.form)
        {
            /* An undo can put another form in the place of the same one */
            if (form == null || !FormUtils.getPath(form).equals(FormUtils.getPath(this.form)))
            {
                this.stop();

                return false;
            }

            this.form = form;
        }

        return true;
    }

    public void toggle()
    {
        if (this.isActive())
        {
            this.stop();
        }
        else
        {
            this.start();
        }
    }

    private void start()
    {
        this.form = this.host.getForm();

        /* The first point is the one that is picked when nobody picked one, and a path goes on from its end */
        if (this.form != null && this.getPicked() == 0)
        {
            this.host.pickPoint(this.getId(this.form.points.getList().size() - 1));
        }
    }

    public void stop()
    {
        this.release();
        this.form = null;
    }

    private void release()
    {
        if (this.pressed && this.dragged && this.grabbed != null && this.isAvailable())
        {
            this.host.endMove();
        }

        this.pressed = false;
        this.dragged = false;
        this.grabbed = null;
    }

    private int getPicked()
    {
        return this.form.points.indexOf(this.host.getPoint());
    }

    private String getId(int index)
    {
        return this.form.points.getList().get(index).getId();
    }

    private PathHit getHit(UIContext context, PathView view)
    {
        return PathHit.find(view, this.form.getPoints().getList(), this.form.getCurve(), context.mouseX, context.mouseY);
    }

    private PathDrawStep getStep(PathHit hit)
    {
        return PathDrawStep.get(this.form.getPoints(), this.form.closed.get(), this.form.points.isDefault(), this.getPicked(), hit, Window.isCtrlPressed());
    }

    /** Where a point goes: under the pointer, as far as the one the path goes on from. */
    private Vector3f getPlace(PathView view, float x, float y, Vector3f reference)
    {
        Vector3f place = view.getPlace(x, y, reference);

        return place == null || !Window.isShiftPressed() ? place : place.mul(SNAP).round().div(SNAP);
    }

    private Vector3f getPlace(UIContext context, PathView view, PathDrawStep step, PathHit hit)
    {
        return step.isNew() ? this.getPlace(view, context.mouseX, context.mouseY, this.form.getPoints().get(step.getFrom()).getPlace()) : hit == null ? null : hit.place();
    }

    /** @return whether the view must not do anything with the click */
    public boolean mouseClicked(UIContext context)
    {
        if (context.mouseButton == 1)
        {
            this.stop();

            return true;
        }

        PathView view = context.mouseButton == 0 ? this.host.getView(context) : null;

        if (view == null)
        {
            return false;
        }

        PathHit hit = this.getHit(context, view);
        PathDrawStep step = this.getStep(hit);

        this.pressed = true;
        this.dragged = false;
        this.pressX = context.mouseX;
        this.pressY = context.mouseY;
        this.grabbed = null;

        if (hit != null && hit.isPoint() && !Window.isCtrlPressed())
        {
            this.grabbed = this.getId(hit.point());
            this.grabbedOffset.set(view.project(hit.place())).sub(context.mouseX, context.mouseY);
        }

        return step.kind() != PathDrawStep.Kind.NONE && !step.isNew();
    }

    /** A click is done when the button is released, as until then it may be a drag. */
    public void mouseReleased(UIContext context)
    {
        if (!this.pressed || context.mouseButton != 0)
        {
            return;
        }

        this.update(context);

        boolean click = !this.dragged;

        this.release();

        PathView view = click ? this.host.getView(context) : null;

        if (view != null)
        {
            PathHit hit = this.getHit(context, view);

            this.click(this.getStep(hit), context, view, hit);
        }
    }

    private void click(PathDrawStep step, UIContext context, PathView view, PathHit hit)
    {
        switch (step.kind())
        {
            case NONE:
                break;

            case PICK:
                this.host.pickPoint(this.getId(step.index()));
                break;

            case CLOSE:
                this.host.close();
                break;

            default:
                Vector3f place = this.getPlace(context, view, step, hit);

                if (place != null)
                {
                    this.host.edit((points) -> step.apply(points, place));
                }
        }
    }

    private void update(UIContext context)
    {
        if (!this.pressed)
        {
            return;
        }

        if (!this.dragged && Math.max(Math.abs(context.mouseX - this.pressX), Math.abs(context.mouseY - this.pressY)) > DRAG)
        {
            this.dragged = true;

            if (this.grabbed != null)
            {
                this.host.pickPoint(this.grabbed);
                this.host.endMove();
            }
        }

        if (this.dragged && this.grabbed != null)
        {
            PathView view = this.host.getView(context);
            int index = this.form.points.indexOf(this.grabbed);
            Vector3f from = index < 0 || view == null ? null : this.form.getPoints().get(index).getPlace();
            Vector3f place = from == null ? null : this.getPlace(view, context.mouseX + this.grabbedOffset.x, context.mouseY + this.grabbedOffset.y, from);

            if (place != null && !place.equals(from, 1.0e-5F))
            {
                this.host.move(place);
            }
        }
    }

    /** @param area the part of the view that nothing covers, where the text goes */
    public void render(UIContext context, Area area)
    {
        if (!Window.isMouseButtonPressed(0))
        {
            /* The release was taken by something that is over the view */
            this.release();
        }

        this.update(context);

        /* It is about going on with the path, and a closed one has no ends */
        if (!this.form.closed.get())
        {
            this.renderHint(context, area);
        }

        PathView view = this.host.getView(context);

        if (view == null)
        {
            return;
        }

        this.renderPicked(context, view);

        if (area.isInside(context) && !this.dragged)
        {
            PathHit hit = this.getHit(context, view);

            this.renderStep(context, view, this.getStep(hit), hit);
        }
    }

    private void renderHint(UIContext context, Area area)
    {
        IKey[] lines = {UIKeys.FORMS_PATH_DRAW_HINT, UIKeys.FORMS_PATH_DRAW_HINT_KEYS};

        for (int i = 0; i < lines.length; i++)
        {
            String line = lines[i].get();

            context.batcher.textCard(line, area.mx(context.batcher.getFont().getWidth(line)), area.y + MARGIN + i * LINE);
        }
    }

    private void renderPicked(UIContext context, PathView view)
    {
        int picked = this.getPicked();
        Vector2f seen = picked < 0 ? null : view.project(this.form.getPoints().get(picked).getPlace());

        if (seen != null)
        {
            context.batcher.outline(seen.x - 6F, seen.y - 6F, seen.x + 6F, seen.y + 6F, Colors.A100 | Colors.WHITE);
        }
    }

    private void renderStep(UIContext context, PathView view, PathDrawStep step, PathHit hit)
    {
        switch (step.kind())
        {
            case START:
            case END:
            case ADD:
                this.renderNew(context, view, step);
                break;

            case INSERT:
                this.renderMark(context, view, hit.place(), Colors.WHITE, UIKeys.FORMS_PATH_DRAW_INSERT);
                break;

            case REMOVE:
                this.renderMark(context, view, hit.place(), Colors.RED, UIKeys.FORMS_PATH_REMOVE);
                break;

            case CLOSE:
                this.renderMark(context, view, hit.place(), Colors.GREEN, UIKeys.FORMS_PATH_DRAW_CLOSE);
                break;

            default:
                break;
        }
    }

    /** The new point, and the part of the curve that it would change. */
    private void renderNew(UIContext context, PathView view, PathDrawStep step)
    {
        Vector3f place = this.getPlace(context, view, step, null);

        if (place == null)
        {
            return;
        }

        if (step.kind() != PathDrawStep.Kind.START)
        {
            PathPoints points = step.preview(this.form.getPoints(), place);
            PathCurve curve = PathCurve.create(points, false, this.form.getCurveKind(), this.form.detail.get(), this.form.upright.get());
            LineBuilder<Object> line = new LineBuilder<>(0.75F);
            Vector2f last = null;

            for (int i = 0; i < curve.getSize(); i++)
            {
                /* The piece before the new one bends too */
                boolean changed = step.index() == 0 ? curve.getMark(i) <= 2F : curve.getMark(i) >= step.index() - 2F;
                Vector2f seen = changed ? view.project(curve.getPoint(i)) : null;

                if (seen == null)
                {
                    last = null;
                }
                else if (last == null || last.distance(seen) > 0.5F)
                {
                    if (last == null)
                    {
                        line.push();
                    }

                    line.add(seen.x, seen.y);
                    last = seen;
                }
            }

            line.render(context.batcher, SolidColorLineRenderer.get(1F, 1F, 1F, 0.75F));
        }

        this.renderMark(context, view, place, Colors.WHITE, null);
    }

    private void renderMark(UIContext context, PathView view, Vector3f place, int color, IKey label)
    {
        Vector2f seen = view.project(place);

        if (seen != null)
        {
            context.batcher.box(seen.x - 4F, seen.y - 4F, seen.x + 4F, seen.y + 4F, Colors.A75);
            context.batcher.box(seen.x - 3F, seen.y - 3F, seen.x + 3F, seen.y + 3F, Colors.A100 | color);
        }

        if (label != null)
        {
            context.batcher.textCard(label.get(), context.mouseX + 12, context.mouseY + 8);
        }
    }
}
