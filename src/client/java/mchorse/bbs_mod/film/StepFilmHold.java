package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.mob.MobMotion;
import mchorse.bbs_mod.forms.renderers.mob.MobStepGroup;
import mchorse.bbs_mod.mixin.LimbAnimatorAccessor;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.step.StepAgeShift;
import mchorse.bbs_mod.modifiers.step.StepTimeline;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * What a Step Interpolation changes for the draw of an entity of a film, and puts back after it. The channels the Step covers are
 * drawn at their current value (the previous one is pinned to it for the draw only: the previous value is what the walk animation
 * reads in the update, so it is left as the keys give it), and the procedural animation of the form (the age the animators read and
 * the animation time) is held at the stepped time of the Pose group. Nothing is kept: the entity is as before when the draw ends.
 */
public final class StepFilmHold
{
    /* The limb swing a stub entity had at the step it is held at, by entity (weak: the entity owns it): time, position, speed, previous speed */
    private static final Map<IEntity, float[]> LIMBS = new WeakHashMap<>();
    /* The same for the bones of a mob that a Step shows at a time of their own: by entity, then by stepped time */
    private static final Map<IEntity, Map<Float, float[]>> GROUP_LIMBS = new WeakHashMap<>();

    private StepFilmHold()
    {}

    /** The previous values and the age of the entity before the draw. */
    public static final class Pin
    {
        private final IEntity entity;
        private final double prevX;
        private final double prevY;
        private final double prevZ;
        private final float prevYaw;
        private final float prevPitch;
        private final float prevHeadYaw;
        private final float prevBodyYaw;
        private final int age;
        private final int textureOffset;
        private final float limbPos;
        private final float limbSpeed;
        private final float limbPrevSpeed;
        private final FilmControllerContext context;

        private Pin(IEntity entity, FilmControllerContext context)
        {
            this.entity = entity;
            this.context = context;
            this.prevX = entity.getPrevX();
            this.prevY = entity.getPrevY();
            this.prevZ = entity.getPrevZ();
            this.prevYaw = entity.getPrevYaw();
            this.prevPitch = entity.getPrevPitch();
            this.prevHeadYaw = entity.getPrevHeadYaw();
            this.prevBodyYaw = entity.getPrevBodyYaw();
            this.age = entity.getAge();
            this.textureOffset = BBSModClient.getTextures().getTickOffset();
            this.limbPos = entity.getLimbAnimator() instanceof LimbAnimatorAccessor a ? a.getPos() : 0F;
            this.limbSpeed = entity.getLimbAnimator() instanceof LimbAnimatorAccessor a ? a.getSpeed() : 0F;
            this.limbPrevSpeed = entity.getLimbAnimator() instanceof LimbAnimatorAccessor a ? a.getPrevSpeed() : 0F;
        }

        public void restore()
        {
            BBSModClient.getTextures().setTickOffset(this.textureOffset);

            this.entity.setPrevX(this.prevX);
            this.entity.setPrevY(this.prevY);
            this.entity.setPrevZ(this.prevZ);
            this.entity.setPrevYaw(this.prevYaw);
            this.entity.setPrevPitch(this.prevPitch);
            this.entity.setPrevHeadYaw(this.prevHeadYaw);
            this.entity.setPrevBodyYaw(this.prevBodyYaw);
            this.entity.setAge(this.age);

            if (this.entity.getLimbAnimator() instanceof LimbAnimatorAccessor accessor)
            {
                accessor.setPos(this.limbPos);
                accessor.setSpeed(this.limbSpeed);
                accessor.setPrevSpeed(this.limbPrevSpeed);
            }

            this.context.heldAnimationTick = Float.NaN;
            this.context.heldTransition = Float.NaN;
            this.context.stepGroups = null;
            StepAgeShift.clear(this.entity);
        }
    }

    /**
     * The values of the entity for each group of bones a Step shows at a time of its own, taken before the entity is held at the time of the
     * rest of the mob. The age is the one of the entity at that time; the swing of the limbs is, as for the whole mob, the one the entity had
     * when that step began, kept until the stepped time changes.
     */
    private static List<MobStepGroup> mobGroups(Replay replay, Form form, IEntity entity, float tick, float time, float posed)
    {
        if (!(form instanceof MobForm))
        {
            GROUP_LIMBS.remove(entity);

            return List.of();
        }

        StepTimeline.ProceduralSplit split = FilmModifierPlayback.proceduralSplit(replay, form, FormUtilsClient.getBones(form), time);

        if (split.isUniform())
        {
            GROUP_LIMBS.remove(entity);

            return List.of();
        }

        Map<Float, float[]> held = GROUP_LIMBS.computeIfAbsent(entity, (key) -> new HashMap<>());
        List<MobStepGroup> groups = new ArrayList<>();

        held.keySet().retainAll(split.bones().keySet());

        for (Map.Entry<Float, Set<String>> entry : split.bones().entrySet())
        {
            float at = entry.getKey();
            float heldTick = (float) Math.floor(at);
            int age = at == time ? entity.getAge() : entity.getAge() - (int) (tick - heldTick);
            float[] limbs = {0F, 0F, 0F};

            if (entity.getLimbAnimator() instanceof LimbAnimatorAccessor accessor)
            {
                float[] snapshot = at == time ? null : held.get(at);

                if (snapshot == null)
                {
                    snapshot = new float[] {accessor.getPos(), accessor.getSpeed(), accessor.getPrevSpeed()};

                    if (at != time)
                    {
                        held.put(at, snapshot);
                    }
                }

                limbs = snapshot;
            }

            groups.add(new MobStepGroup(entry.getValue(), new MobMotion(age, limbs[0], limbs[1], limbs[2], at == time ? Float.NaN : at - heldTick)));
        }

        return groups;
    }

    /** @return what has to be put back, or {@code null} when no Step changes this draw */
    public static Pin begin(FilmControllerContext context)
    {
        Replay replay = context.replay;
        IEntity entity = context.entity;

        /* The draws of the film have an animation tick; the actors (real entities drawn with the sample of the film) have the step tick */
        float tick = Float.isNaN(context.animationTick) ? context.stepTick : context.animationTick;

        if (replay == null || entity == null || !ModifiersFeatures.isEnabled() || Float.isNaN(tick))
        {
            return null;
        }

        Form form = entity.getForm();

        if (form == null)
        {
            return null;
        }

        float time = tick + context.transition;
        ReplayKeyframes.ChannelTime movement = FilmModifierPlayback.movementTime(replay, form);
        float posed = FilmModifierPlayback.poseTime(replay, form, time);
        boolean pinned = movement.steps("x", time) || movement.steps("y", time) || movement.steps("z", time)
            || movement.steps("yaw", time) || movement.steps("pitch", time) || movement.steps("headYaw", time) || movement.steps("bodyYaw", time);

        int textureShift = FilmModifierPlayback.textureShift(replay, form, time);
        /* The bones of a mob that the Limb scope of a Step shows at another time are drawn apart, with the values of that time */
        List<MobStepGroup> groups = mobGroups(replay, form, entity, tick, time, posed);

        if (!pinned && posed == time && textureShift == 0 && groups.isEmpty())
        {
            return null;
        }

        Pin pin = new Pin(entity, context);

        context.stepGroups = groups.isEmpty() ? null : groups;

        /* The animated textures show the frame of the stepped time */
        if (textureShift != 0)
        {
            BBSModClient.getTextures().setTickOffset(textureShift);
        }

        if (movement.steps("x", time))
        {
            entity.setPrevX(entity.getX());
        }

        if (movement.steps("y", time))
        {
            entity.setPrevY(entity.getY());
        }

        if (movement.steps("z", time))
        {
            entity.setPrevZ(entity.getZ());
        }

        if (movement.steps("yaw", time))
        {
            entity.setPrevYaw(entity.getYaw());
        }

        if (movement.steps("pitch", time))
        {
            entity.setPrevPitch(entity.getPitch());
        }

        if (movement.steps("headYaw", time))
        {
            entity.setPrevHeadYaw(entity.getHeadYaw());
        }

        if (movement.steps("bodyYaw", time))
        {
            entity.setPrevBodyYaw(entity.getBodyYaw());
        }

        if (posed != time)
        {
            /* The animators read the age of the entity and the animation time: both are the ones of the stepped time */
            float heldTick = (float) Math.floor(posed);

            entity.setAge(entity.getAge() - (int) (tick - heldTick));

            /* The swing of the limbs is measured by the update of the entity every real tick: it is held at the step like the age */
            if (entity.getLimbAnimator() instanceof LimbAnimatorAccessor accessor)
            {
                float[] held = LIMBS.get(entity);

                if (held == null || held[0] != posed)
                {
                    held = new float[] {posed, accessor.getPos(), accessor.getSpeed(), accessor.getPrevSpeed()};
                    LIMBS.put(entity, held);
                }

                accessor.setPos(held[1]);
                accessor.setSpeed(held[2]);
                accessor.setPrevSpeed(held[3]);
            }
            /* An actor has no animation tick and does not get one (the particles and videos read it) */
            context.heldAnimationTick = Float.isNaN(context.animationTick) ? Float.NaN : heldTick;
            context.heldTransition = posed - heldTick;
            StepAgeShift.set(entity, time - posed);
        }

        if (posed == time)
        {
            LIMBS.remove(entity);
        }

        return pin;
    }
}
