package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.modifiers.geometry.GeometrySource;

import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/**
 * Where a form was drawn, for the modifiers that follow its motion ({@link MotionBakes} says when). It lives in the renderer of the form, with the last
 * few ticks only, and is emptied when nothing asks for it. Render thread only.
 */
public final class MotionBake
{
    final MotionRecord<FormPlace> places = new MotionRecord<>(FormPlace::blend, FormPlace::turned, (a, b) -> 0D);
    /** Only of the form of an actor: where the actor was. */
    final MotionRecord<ActorPlace> actor = new MotionRecord<>(ActorPlace::blend, ActorPlace::turned, ActorPlace::moved);
    /** Only of the form of an actor, while it is drawn. */
    MotionScene scene;
    /** How big its limbs were the last time it was drawn while somebody asked for that, and whether it always faced the camera; {@code null} until then. */
    MotionShape shape;
    boolean facing;
    /** Whether that is asked for in the next draw. */
    boolean measured;
    /** Only of the form of an actor: how far back its copies look, until it is drawn. */
    double copies;
    /** Only of the form of an actor in a film: what the past was drawn and worked out from. */
    Object edition;
    /** The same: the present of the last film that was worked out. */
    double evaluatedAt = Double.NaN;

    private double time = Double.NaN;
    private double window;
    private Matrix4f hanging = new Matrix4f();
    private FormPlace last;

    /** What the capture of a model gives, as the places of its bones. */
    private static FormPlace withBones(Matrix4f own, Matrix4f rest, MatrixCache cache)
    {
        if (cache == null)
        {
            return new FormPlace(own, rest, Map.of(), Map.of());
        }

        Map<String, Matrix4f> bones = new HashMap<>();
        Map<String, Matrix4f> holds = new HashMap<>();

        for (Map.Entry<String, MatrixCacheEntry> entry : cache.entrySet())
        {
            bones.put(entry.getKey(), entry.getValue().matrix());

            if (entry.getValue().hasOwnAttachment())
            {
                holds.put(entry.getKey(), entry.getValue().attachment());
            }
        }

        return new FormPlace(own, rest, bones, holds);
    }

    /** The draws that come next are the one of a moment, and they are kept for some ticks. */
    void arm(double time, double window)
    {
        this.time = time;
        this.window = window;
        this.hanging = new Matrix4f();
        this.last = null;
    }

    void disarm()
    {
        this.time = Double.NaN;
        this.scene = null;
        this.last = null;
    }

    public boolean isArmed()
    {
        return !Double.isNaN(this.time);
    }

    /** What places the form on what it hangs from, for a body part that is about to be drawn. */
    void hang(Matrix4f matrix)
    {
        this.hanging = matrix;
    }

    public Matrix4f hanging()
    {
        return new Matrix4f(this.hanging);
    }

    /**
     * The form is being drawn.
     *
     * @param own  from its root to what it hangs from
     * @param rest from what hangs from no bone to its root
     */
    public void draw(Matrix4f own, Matrix4f rest)
    {
        this.last = withBones(own, rest, null);
        this.places.draw(this.time, this.last, this.window);
    }

    /** Its bones, once they are where they are drawn. */
    public void drawBones(MatrixCache bones)
    {
        if (this.last != null)
        {
            this.last = withBones(this.last.own(), this.last.rest(), bones);
            this.places.draw(this.time, this.last, this.window);
        }
    }

    /** The form is measured for a draw of the actor, once its bones are where they are drawn. */
    void measure(GeometrySource source, boolean facing)
    {
        if (this.measured && this.last != null && this.isArmed())
        {
            this.shape = MotionShape.of(source, this.last.bones());
            this.facing = facing;
            this.measured = false;
        }
    }

    /** Where the form would be at a moment that was not drawn. */
    public void evaluate(double time, Matrix4f own, Matrix4f rest, MatrixCache bones)
    {
        this.places.evaluate(time, withBones(own, rest, bones));
    }

    /** What was worked out for a moment since the last frame goes with what was drawn. */
    void join(double time, boolean bones)
    {
        if (bones)
        {
            this.places.join(time);
        }

        this.actor.join(time);
        this.keepEvaluated(time - this.window, Double.POSITIVE_INFINITY);
    }

    void clear()
    {
        this.clearDrawn();
        this.clearEvaluated();
        this.edition = null;
        this.shape = null;
        this.measured = false;
        this.copies = 0D;
        this.disarm();
    }

    void clearDrawn()
    {
        this.places.clearDrawn();
        this.actor.clearDrawn();
    }

    void keepEvaluated(double start, double end)
    {
        this.places.keepEvaluated(start, end);
        this.actor.keepEvaluated(start, end);
    }

    void clearEvaluated()
    {
        this.places.clearEvaluated();
        this.actor.clearEvaluated();
        this.evaluatedAt = Double.NaN;
    }

    boolean isEmpty()
    {
        return this.places.isEmpty() && this.actor.isEmpty() && !this.isArmed();
    }
}
