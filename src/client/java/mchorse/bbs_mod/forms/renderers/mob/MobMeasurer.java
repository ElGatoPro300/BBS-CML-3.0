package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.cubic.EntityAngleOffsets;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.model.ModelFormWorldDraw;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.trail.MobAnimationState;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.pose.Pose;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;

import java.util.List;
import java.util.function.Predicate;

/** Finds out where the bones of a mob form are, in the draw that comes next or at another moment. */
public final class MobMeasurer
{
    /** What the renderer of the form knows. */
    public interface Host
    {
        /** The pose of the form with its modifiers. */
        Pose pose();

        /** See {@link MobDrawSpec#only}. */
        Link laidOver(Link texture);

        ColorBounds bounds();
    }

    private final MobForm form;
    private final MobEffectDraw draw;
    private final Host host;

    /** The part of the tick a group of bones is drawn with: the one of the mob, unless a Step holds them at another time. */
    public static float stepDelta(MobStepGroup group, MobAnimationState baked, float delta)
    {
        if (group != null && group.baked() != null)
        {
            return baked.delta();
        }

        return group == null || group.motion() == null || Float.isNaN(group.motion().delta()) ? delta : group.motion().delta();
    }

    public static boolean isDragon(MobForm form)
    {
        return form.mobID.get().equals("minecraft:ender_dragon");
    }

    public MobMeasurer(MobForm form, MobEffectDraw draw, Host host)
    {
        this.form = form;
        this.draw = draw;
        this.host = host;
    }

    /** As the draw that comes next will place them, with the ones a Step shows at another time as they are then. */
    public MobMeasure measure(FormRenderingContext context)
    {
        EntityAngleOffsets offsets = ModelFormWorldDraw.angleOffsets(context);
        MobAnimationState baked = context.mobStates == null ? null : context.mobStates.get(this.form);
        MobAnimationState state = baked == null ? null : baked.withOffsets(offsets);
        float delta = state == null ? context.getTransition() : state.delta();
        Predicate<String> limbs = context.limbBones == null ? null : MobLimbFilter.only(context.limbBones);
        MobMeasure measure = this.measure(context.entity, context.overlay, context.ui, state, delta, limbs, null);

        for (MobStepGroup group : context.isPicking() || context.stepGroups == null ? List.<MobStepGroup>of() : context.stepGroups)
        {
            MobAnimationState held = group.baked() == null ? state : group.baked().withOffsets(offsets);

            measure.take(this.measure(context.entity, context.overlay, context.ui, held, stepDelta(group, held, delta), limbs, group.motion()), group.bones());
        }

        return measure;
    }

    /** At the moment the entity and the form are at now, with nothing of a draw. */
    public MobMeasure measure(IEntity target, float transition)
    {
        return this.measure(target, OverlayTexture.DEFAULT_UV, false, null, transition, null, null);
    }

    private MobMeasure measure(IEntity target, int overlay, boolean ui, MobAnimationState baked, float delta, Predicate<String> limbs, MobMotion motion)
    {
        Link texture = this.form.texture.get();

        return this.draw.measure(new MobDrawSpec(
            new MatrixStack(), LightmapTextureManager.MAX_LIGHT_COORDINATE, overlay, target, null, baked, delta, null, false, ui,
            MobAnimationValues.of(this.form), this.host.pose(), this.form.poseOverlay.get(), texture, this.host.laidOver(texture), isDragon(this.form),
            null, ColorPassPlan.EMPTY, this.host.bounds(), null, -1, limbs, motion, null
        ));
    }
}
