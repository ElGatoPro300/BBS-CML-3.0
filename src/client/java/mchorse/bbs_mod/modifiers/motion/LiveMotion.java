package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;
import mchorse.bbs_mod.modifiers.step.StepLiveHold;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;

import org.joml.Matrix4f;
import org.joml.Vector3d;

/**
 * The motion of what is not in a film: a form somebody wears, the form of an entity or a model block, and the previews. Nobody can tell where they would
 * have been, so their past is only what was drawn. Every method that opens a draw is closed with {@link MotionBakes#end}.
 */
public final class LiveMotion
{
    private LiveMotion()
    {}

    /**
     * @param held    what a Step Interpolation holds of the entity in this draw, or {@code null}
     * @param bodyYaw the angle it is drawn at, in degrees
     */
    public static void begin(Form form, LivingEntity entity, float transition, StepLiveHold.Frame held, float bodyYaw)
    {
        Vector3d position = new Vector3d(
            Lerps.lerp(entity.prevX, entity.getX(), transition),
            Lerps.lerp(entity.prevY, entity.getY(), transition),
            Lerps.lerp(entity.prevZ, entity.getZ(), transition)
        );

        if (held != null)
        {
            position.add(held.dx, held.dy, held.dz);
        }

        begin(form, entity.age + transition, position, new Matrix4f().rotateY(MathUtils.toRad(-bodyYaw)));
    }

    /**
     * An entity that is only its form (an actor with no film, a projectile).
     *
     * @param stack  the stack the form is drawn with
     * @param before the matrix that stack had at the place of the entity
     */
    public static void begin(Form form, Entity entity, float transition, MatrixStack stack, Matrix4f before)
    {
        Vector3d position = new Vector3d(
            Lerps.lerp(entity.prevX, entity.getX(), transition),
            Lerps.lerp(entity.prevY, entity.getY(), transition),
            Lerps.lerp(entity.prevZ, entity.getZ(), transition)
        );

        begin(form, entity.age + transition, position, new Matrix4f(before).invert().mul(stack.peek().getPositionMatrix()));
    }

    /**
     * @param clock  the moment, in ticks of whatever goes on with the form
     * @param matrix the way the form is placed around the position
     */
    public static void begin(Form form, double clock, Vector3d position, Matrix4f matrix)
    {
        begin(form, MotionScene.live(clock), new ActorPlace(position, matrix));
    }

    /** A preview: only what the form does by itself moves, on the clock of the preview. */
    public static void beginPreview(Form form)
    {
        if (form.modifierPlayback.isExplicit())
        {
            begin(form, previewScene(form), ActorPlace.REST);
        }
    }

    /** The draw of a preview, for the frame it has now. */
    public static MotionScene previewScene(Form form)
    {
        ModifierPlaybackFrame frame = form.modifierPlayback;

        return new MotionScene(
            frame.getTick(), Double.NEGATIVE_INFINITY, false, false, frame.getContext(), frame.getMaps(), frame.getContextModifiers()
        );
    }

    private static void begin(Form form, MotionScene scene, ActorPlace place)
    {
        float window = MotionBakes.window(form);

        if (window < 0F)
        {
            MotionBakes.forget(form);
        }
        else
        {
            MotionBakes.begin(form, scene, place, window);
        }
    }
}
