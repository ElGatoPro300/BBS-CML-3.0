package mchorse.bbs_mod.ui.film.path;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.PathCurve;
import mchorse.bbs_mod.forms.path.PathCurveKind;
import mchorse.bbs_mod.forms.path.PathDrawStep;
import mchorse.bbs_mod.forms.path.PathHandles;
import mchorse.bbs_mod.forms.path.PathHit;
import mchorse.bbs_mod.forms.path.PathPointTracks;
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
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Draws a path in a view: clicks add, insert and remove points, and dragging one moves it. Dragging where there is no point is left to the
 * view, which turns its camera. {@link PathDrawStep} says what each click means, and the {@link Host} is the view.
 */
public class PathDrawTool
{
    public interface Host
    {
        /** The tool goes on: the path there is now is the one that is drawn. */
        default void start()
        {}

        /** The tool goes off. */
        default void stop()
        {}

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

        /** Picks a point to move it. */
        void startMove(String id);

        /** Moves the point that {@link #startMove} picked. */
        void move(Vector3f place);

        /** The point stays where it is, and what moves later is another undo step. */
        void endMove();

        /** Puts a point in the middle of a Bezier curve, which stays as it is, and picks it. */
        void split(int index, float x);

        /** Picks a handle of a point to move it, which {@link #move} does then from the point. */
        void startHandle(String id, PathHandles.Side side);

        /** Pulls the two handles out of the picked point. */
        void pullHandles(PathHandles.Side side, Vector3f place);

        /** Gives the picked point its next kind of handles. */
        void changeHandles();

        /** The place in the path of what is solid under the pointer, or null when there is nothing or points go in the air. */
        default Vector3f getSurface(UIContext context)
        {
            return null;
        }

        /** The closest place to put a point at with the key to snap. */
        default Vector3f snap(Vector3f place)
        {
            return place.mul((float) SNAP).round().div((float) SNAP);
        }

        /** Whether the points are the ones a new form has, which go away when a path is drawn. */
        default boolean isFresh(PathForm form)
        {
            return form.points.isDefault();
        }
    }

    /** How many places there are to snap to in a block. */
    public static final double SNAP = 2D;

    /** Moving the pointer farther than this, in pixels, is a drag and not a click. */
    private static final int DRAG = 3;
    private static final int MARGIN = 10;
    private static final int LINE = 14;
    /** How near a handle the pointer has to be, in pixels, and how long two clicks are one double click, in milliseconds. */
    private static final float HANDLE = 7F;
    private static final long DOUBLE = 300L;

    private final Host host;
    private PathForm form;

    private boolean pressed;
    private boolean dragged;
    private int pressX;
    private int pressY;
    /** The point that was pressed, or null when it was something else, and how far from the pointer it is. */
    private String grabbed;
    private final Vector2f grabbedOffset = new Vector2f();
    /** The handle that was pressed, or null, and whether both are being pulled out of a point that was just put. */
    private PathHandles.Side handle;
    private boolean pulled;

    private String clicked;
    private long clickedAt;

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
        this.host.start();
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
        this.host.stop();
        this.form = null;
    }

    private void release()
    {
        if (this.pressed && this.dragged && this.grabbed != null && this.isAvailable())
        {
            this.host.endMove();

            if (this.handle != null)
            {
                this.host.pickPoint(this.grabbed);
            }
        }

        this.pressed = false;
        this.dragged = false;
        this.grabbed = null;
        this.handle = null;
        this.pulled = false;
    }

    /** Whether the points of the path have handles. */
    private boolean isBezier()
    {
        return this.form.getCurveKind() == PathCurveKind.BEZIER;
    }

    /** The path of the point that is picked, as a bone of the actor. */
    public String getBone()
    {
        return StringUtils.combinePaths(FormUtils.getPath(this.form), PathPointTracks.getBone(this.host.getPoint()));
    }

    /** A point more in the middle of a Bezier curve cuts it, as it has to stay as it is. */
    private void apply(PathDrawStep step, Vector3f place)
    {
        if (step.kind() == PathDrawStep.Kind.INSERT && this.isBezier())
        {
            this.host.split(step.index() - 1, step.mark() - (step.index() - 1));
        }
        else
        {
            this.host.edit((points) -> step.apply(points, place));
        }
    }

    /** Where a handle of the picked point is, or null when it has none there. */
    private Vector3f getHandle(PathHandles.Side side)
    {
        int picked = this.getPicked();
        PathPoints points = this.form.getPoints();
        boolean there = picked >= 0 && this.isBezier() && PathHandles.exists(points.size(), picked, this.form.closed.get(), side);

        return there ? PathHandles.get(points, picked, this.form.closed.get(), side).add(points.get(picked).getPlace()) : null;
    }

    /** The handle of the picked point that is under the pointer, or null. One that is over its point is behind it. */
    private PathHandles.Side findHandle(UIContext context, PathView view)
    {
        PathHandles.Side found = null;
        float best = HANDLE;

        for (PathHandles.Side side : PathHandles.Side.values())
        {
            Vector3f place = Window.isCtrlPressed() ? null : this.getHandle(side);
            Vector2f seen = place == null ? null : view.project(place);
            Vector2f point = seen == null ? null : view.project(this.form.getPoints().get(this.getPicked()).getPlace());

            if (seen != null && seen.distance(context.mouseX, context.mouseY) <= best && (point == null || point.distance(seen) > HANDLE))
            {
                best = seen.distance(context.mouseX, context.mouseY);
                found = side;
            }
        }

        return found;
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
        return PathDrawStep.get(this.form.getPoints(), this.form.closed.get(), this.host.isFresh(this.form), this.getPicked(), hit, Window.isCtrlPressed());
    }

    private Vector3f snap(Vector3f place)
    {
        return place == null || !Window.isShiftPressed() ? place : this.host.snap(place);
    }

    /** Where the point of a step goes: on what is under the pointer, or as far as the one the path goes on from. */
    private Vector3f getPlace(UIContext context, PathView view, PathDrawStep step, PathHit hit)
    {
        if (!step.isNew())
        {
            return hit == null ? null : hit.place();
        }

        Vector3f surface = this.host.getSurface(context);

        return this.snap(surface != null ? surface : view.getPlace(context.mouseX, context.mouseY, this.form.getPoints().get(step.getFrom()).getPlace()));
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
        this.pulled = false;
        this.handle = this.findHandle(context, view);

        if (this.handle != null)
        {
            this.grabbed = this.host.getPoint();
            this.grabbedOffset.set(view.project(this.getHandle(this.handle))).sub(context.mouseX, context.mouseY);

            return true;
        }

        if (step.isNew() && this.isBezier() && Window.isAltPressed())
        {
            this.startPull(step, context, view);

            return true;
        }

        if (hit != null && hit.isPoint() && !Window.isCtrlPressed())
        {
            this.grabbed = this.getId(hit.point());
            this.grabbedOffset.set(view.project(hit.place())).sub(context.mouseX, context.mouseY);
        }

        return step.kind() != PathDrawStep.Kind.NONE && !step.isNew();
    }

    /** Puts the point at once, so what the pointer does until the button is released pulls its handles. */
    private void startPull(PathDrawStep step, UIContext context, PathView view)
    {
        Vector3f place = this.getPlace(context, view, step, null);

        if (place == null)
        {
            this.pressed = false;

            return;
        }

        this.apply(step, place);

        /* A path that starts is at both of its points, and the one that stays there is the first one */
        if (step.kind() == PathDrawStep.Kind.START)
        {
            this.host.pickPoint(this.getId(0));
        }

        this.grabbed = this.host.getPoint();
        this.grabbedOffset.set(0F);
        /* The curve goes to where the pointer does: out of the path */
        this.handle = step.kind() == PathDrawStep.Kind.ADD && step.index() == 0 ? PathHandles.Side.BEFORE : PathHandles.Side.AFTER;
        this.pulled = true;
    }

    /** A click is done when the button is released, as until then it may be a drag. */
    public void mouseReleased(UIContext context)
    {
        if (!this.pressed || context.mouseButton != 0)
        {
            return;
        }

        this.update(context);

        boolean click = !this.dragged && this.handle == null;
        boolean started = this.pulled && PathDrawStep.isStarted(this.form.getPoints());

        this.release();

        if (started)
        {
            this.host.pickPoint(this.getId(1));
        }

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
                this.pick(this.getId(step.index()));
                break;

            case CLOSE:
                this.host.close();
                break;

            default:
                Vector3f place = this.getPlace(context, view, step, hit);

                if (place != null)
                {
                    this.apply(step, place);
                }
        }
    }

    /** Two clicks on a point change how its handles work. */
    private void pick(String id)
    {
        long now = System.currentTimeMillis();
        boolean twice = id.equals(this.clicked) && now - this.clickedAt < DOUBLE;

        this.clicked = twice ? null : id;
        this.clickedAt = now;
        this.host.pickPoint(id);

        if (twice && this.isBezier())
        {
            this.host.changeHandles();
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

            if (this.grabbed != null && this.handle == null)
            {
                this.host.startMove(this.grabbed);
            }
            else if (this.grabbed != null && !this.pulled)
            {
                this.host.startHandle(this.grabbed, this.handle);

                /* It moves from the next frame on: another kind of handles is then a step of undo of its own, and undoing the drag puts it back where it was */
                return;
            }
        }

        if (this.dragged && this.handle != null)
        {
            this.updateHandle(context);
        }
        else if (this.dragged && this.grabbed != null)
        {
            PathView view = this.host.getView(context);
            int index = this.form.points.indexOf(this.grabbed);
            Vector3f from = index < 0 || view == null ? null : this.form.getPoints().get(index).getPlace();
            Vector3f place = from == null ? null : this.snap(view.getPlace(context.mouseX + this.grabbedOffset.x, context.mouseY + this.grabbedOffset.y, from));

            if (place != null && !place.equals(from, 1.0e-5F))
            {
                this.host.move(place);
            }
        }
    }

    private void updateHandle(UIContext context)
    {
        PathView view = this.host.getView(context);
        int index = this.form.points.indexOf(this.grabbed);
        Vector3f point = index < 0 || view == null ? null : this.form.getPoints().get(index).getPlace();
        Vector3f from = point == null ? null : this.pulled ? point : this.getHandle(this.handle);
        Vector3f place = from == null ? null : this.snap(view.getPlace(context.mouseX + this.grabbedOffset.x, context.mouseY + this.grabbedOffset.y, from));

        if (place == null)
        {
            return;
        }

        place = new Vector3f(place).sub(point);

        if (this.pulled)
        {
            this.host.pullHandles(this.handle, place);
        }
        else if (!place.equals(new Vector3f(from).sub(point), 1.0e-5F))
        {
            this.host.move(place);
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

        if (area.isInside(context) && !this.dragged && this.findHandle(context, view) != null)
        {
            this.renderMark(context, view, this.getHandle(this.findHandle(context, view)), Colors.ORANGE, null);
        }
        else if (area.isInside(context) && !this.dragged)
        {
            PathHit hit = this.getHit(context, view);

            this.renderStep(context, view, this.getStep(hit), hit);
        }
    }

    private void renderHint(UIContext context, Area area)
    {
        List<IKey> lines = new ArrayList<>(List.of(UIKeys.FORMS_PATH_DRAW_HINT, UIKeys.FORMS_PATH_DRAW_HINT_KEYS));

        if (this.isBezier())
        {
            lines.add(UIKeys.FORMS_PATH_DRAW_HINT_HANDLES);
        }

        for (int i = 0; i < lines.size(); i++)
        {
            String line = lines.get(i).get();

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
