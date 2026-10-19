package mchorse.bbs_mod.film;

import mchorse.bbs_mod.client.renderer.ModelBlockEntityRenderer;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
import mchorse.bbs_mod.modifiers.trail.TrailAnchor;
import mchorse.bbs_mod.modifiers.trail.TrailHost;
import mchorse.bbs_mod.modifiers.trail.TrailInstance;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.trail.TrailPlanner;
import mchorse.bbs_mod.modifiers.trail.TrailSettings;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleEvaluator;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.LightType;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws the copies of a Trail around a replay's form in the film view (adapter
 * of {@link TrailPlanner}). The planner says which time each copy shows; here
 * the film is re-evaluated at that time (form properties, modifiers, entity
 * position and angles, all from the replay's keys), the form is drawn tinted
 * with the copy's opacity, and the present is put back. Copies are drawn from
 * the oldest to the newest, before the original, so the original stays on top.
 *
 * <p>Limits of this adapter: copies are re-evaluated (exact for keyed state,
 * without simulated IK / physics history); anchors to other entities are not
 * applied to copies; every modifier (before and after the Trail) is evaluated at
 * the copy's time; live forms and the form editor are not covered yet.</p>
 */
public final class TrailFilmRenderer
{
    private TrailFilmRenderer()
    {
    }

    /**
     * @param form the entity's form (the one the original is about to draw)
     * @param cx   camera position the film matrices are relative to (or the relative-mode origin)
     */
    public static void renderCopies(FilmControllerContext context, Form form, double cx, double cy, double cz, boolean relative)
    {
        Replay replay = context.replay;
        IEntity entity = context.entity;

        if (replay == null || entity == null || context.map != null || Float.isNaN(context.animationTick)
            || !ModifiersFeatures.isEnabled() || context.stack == null)
        {
            return;
        }

        float now = context.animationTick + context.transition;
        ModifierKeyframeMaps maps = replay.modifierKeyframes;
        List<Modifier> ordered = ModifierEvaluationOrder.merge(form.modifiers, replay.contextModifiers);
        TrailModifier trail = findTrail(ordered, maps, now);

        if (trail == null)
        {
            return;
        }

        TrailSettings settings = trail.settings(ModifierKeyframeContext.FILM_REPLAY, maps, now);

        if (settings.copies() <= 0)
        {
            return;
        }

        TrailHost host = trail.host(
            0D,
            ModifierKeyframeContext.FILM_REPLAY,
            maps,
            (instance, tick) -> ModifierRuleEvaluator.evaluate(
                ordered, instance, ModifierKeyframeContext.FILM_REPLAY, maps, tick.floatValue()
            )
        );
        List<TrailInstance> plan = TrailPlanner.plan(settings, host, now);
        EntityState saved = EntityState.capture(entity);

        try
        {
            /* Oldest first: the newest copies and the original end up on top. */
            for (int i = plan.size() - 1; i >= 1; i--)
            {
                TrailInstance instance = plan.get(i);

                if (instance.visible() && instance.alpha() > 0.001D)
                {
                    drawCopy(context, form, replay, entity, saved, trail, instance, cx, cy, cz, relative, now);
                }
            }
        }
        finally
        {
            saved.restore(entity);
            replay.properties.applyProperties(form, now);
            FilmModifierPlayback.apply(form, replay, now);
        }
    }

    private static TrailModifier findTrail(List<Modifier> ordered, ModifierKeyframeMaps maps, float tick)
    {
        for (Modifier modifier : ordered)
        {
            if (modifier instanceof TrailModifier trail
                && ModifierParamResolver.resolveBooleanHost(
                    ModifierKeyframeContext.FILM_REPLAY, maps, trail.instanceId.get(), "enabled", tick, trail.enabled.get()
                ))
            {
                return trail;
            }
        }

        return null;
    }

    private static void drawCopy(
        FilmControllerContext context,
        Form form,
        Replay replay,
        IEntity entity,
        EntityState present,
        TrailModifier trail,
        TrailInstance instance,
        double cx,
        double cy,
        double cz,
        boolean relative,
        float now
    )
    {
        float time = (float) instance.time();
        int whole = (int) Math.floor(time);

        replay.properties.applyProperties(form, time);
        FilmModifierPlayback.apply(form, replay, time);
        FilmModifierPlayback.applyEntityTransformOverlays(entity, replay, time);

        if (instance.frozen() && instance.getAnchor() != TrailAnchor.WORLD)
        {
            /* Frozen pose, but it travels with the form (and turns with it for follow all). */
            present.follow(entity, instance.getAnchor() == TrailAnchor.FOLLOW_ALL);
        }

        double x = entity.getX() + instance.offsetX();
        double y = entity.getY() + instance.offsetY();
        double z = entity.getZ() + instance.offsetZ();
        BlockPos pos = BlockPos.ofFloored(x, y + 0.5D, z);
        int sky = entity.getWorld().getLightLevel(LightType.SKY, pos);
        int torch = entity.getWorld().getLightLevel(LightType.BLOCK, pos);
        int light = LightmapTextureManager.pack(torch, sky);
        int overlay = OverlayTexture.packUv(OverlayTexture.getU(0F), OverlayTexture.getV(entity.getHurtTimer() > 0));
        Matrix4f target = BaseFilmController.getMatrixForRenderWithRotation(
            entity, cx - instance.offsetX(), cy - instance.offsetY(), cz - instance.offsetZ(), 0F
        );
        MatrixStack stack = context.stack;
        LimbFilter limbs = LimbFilter.apply(trail, form, replay.modifierKeyframes, now);

        stack.push();

        if (relative)
        {
            stack.peek().getPositionMatrix().rotate(context.camera.getRotation());
            stack.peek().getNormalMatrix().rotate(context.camera.getRotation());
        }

        MatrixStackUtils.multiply(stack, target);

        if (instance.scaleX() != 1D || instance.scaleY() != 1D || instance.scaleZ() != 1D)
        {
            stack.scale((float) instance.scaleX(), (float) instance.scaleY(), (float) instance.scaleZ());
        }

        FormRenderingContext formContext = new FormRenderingContext()
            .set(FormRenderType.ENTITY, entity, stack, light, overlay, time - whole)
            .camera(context.camera)
            .animationTick(whole)
            .color(Colors.mulA(context.color, (float) instance.alpha()));

        try
        {
            FormUtilsClient.render(form, formContext);
        }
        finally
        {
            limbs.restore();
        }

        stack.pop();

        if (!relative && instance.shadow() && context.shadowRadius > 0F)
        {
            stack.push();
            stack.translate(x - cx, y - cy, z - cz);
            ModelBlockEntityRenderer.renderShadow(
                context.consumers, stack, context.transition, x, y, z, 0F, 0F, 0F, context.shadowRadius, (float) instance.alpha()
            );
            stack.pop();
        }
    }

    /** Entity pose to put back after the copies have moved it through the past. */
    private record EntityState(
        double x, double y, double z, double prevX, double prevY, double prevZ,
        float yaw, float pitch, float headYaw, float bodyYaw,
        float prevYaw, float prevPitch, float prevHeadYaw, float prevBodyYaw
    )
    {
        static EntityState capture(IEntity entity)
        {
            return new EntityState(
                entity.getX(), entity.getY(), entity.getZ(), entity.getPrevX(), entity.getPrevY(), entity.getPrevZ(),
                entity.getYaw(), entity.getPitch(), entity.getHeadYaw(), entity.getBodyYaw(),
                entity.getPrevYaw(), entity.getPrevPitch(), entity.getPrevHeadYaw(), entity.getPrevBodyYaw()
            );
        }

        void follow(IEntity entity, boolean rotation)
        {
            entity.setPosition(this.x, this.y, this.z);
            entity.setPrevX(this.x);
            entity.setPrevY(this.y);
            entity.setPrevZ(this.z);

            if (rotation)
            {
                entity.setYaw(this.yaw);
                entity.setPitch(this.pitch);
                entity.setHeadYaw(this.headYaw);
                entity.setBodyYaw(this.bodyYaw);
                entity.setPrevYaw(this.yaw);
                entity.setPrevPitch(this.pitch);
                entity.setPrevHeadYaw(this.headYaw);
                entity.setPrevBodyYaw(this.bodyYaw);
            }
        }

        void restore(IEntity entity)
        {
            entity.setPosition(this.x, this.y, this.z);
            entity.setPrevX(this.prevX);
            entity.setPrevY(this.prevY);
            entity.setPrevZ(this.prevZ);
            entity.setYaw(this.yaw);
            entity.setPitch(this.pitch);
            entity.setHeadYaw(this.headYaw);
            entity.setBodyYaw(this.bodyYaw);
            entity.setPrevYaw(this.prevYaw);
            entity.setPrevPitch(this.prevPitch);
            entity.setPrevHeadYaw(this.prevHeadYaw);
            entity.setPrevBodyYaw(this.prevBodyYaw);
        }
    }

    /**
     * Scope Limbs: the copy shows only the selected bones of a model form. The
     * pose of the (entity's) form is edited in place for the draw: unselected
     * bones are hidden and the others get the bone's weight as an opacity
     * multiplier; {@link #restore()} puts every touched transform back.
     */
    private static final class LimbFilter
    {
        private static final LimbFilter NONE = new LimbFilter(null, new HashMap<>(), new ArrayList<>());

        private final Pose pose;
        private final Map<String, float[]> previous;
        private final List<String> created;

        private LimbFilter(Pose pose, Map<String, float[]> previous, List<String> created)
        {
            this.pose = pose;
            this.previous = previous;
            this.created = created;
        }

        static LimbFilter apply(TrailModifier trail, Form form, ModifierKeyframeMaps maps, float tick)
        {
            if (trail.targetFilter.getScope() != ModifierScope.LIMB || !(form instanceof ModelForm model))
            {
                return NONE;
            }

            Pose pose = model.pose.get();
            LimbFilter filter = new LimbFilter(pose, new HashMap<>(), new ArrayList<>());

            for (String bone : FormUtilsClient.getBones(form))
            {
                float weight = ModifierTargetWeights.resolve(
                    ModifierKeyframeContext.FILM_REPLAY, maps, trail.instanceId.get(),
                    LimbTarget.boneId(bone), tick, trail.targetFilter.targets.get()
                );
                PoseTransform transform = pose.transforms.get(bone);

                if (transform == null)
                {
                    transform = new PoseTransform();
                    pose.transforms.put(bone, transform);
                    filter.created.add(bone);
                }
                else
                {
                    filter.previous.put(bone, new float[] {transform.visible ? 1F : 0F, transform.color.a});
                }

                transform.visible = weight > 0.001F && transform.visible;
                transform.color.a *= weight;
            }

            return filter;
        }

        void restore()
        {
            if (this.pose == null)
            {
                return;
            }

            for (String bone : this.created)
            {
                this.pose.transforms.remove(bone);
            }

            for (Map.Entry<String, float[]> entry : this.previous.entrySet())
            {
                PoseTransform transform = this.pose.transforms.get(entry.getKey());

                if (transform != null)
                {
                    transform.visible = entry.getValue()[0] != 0F;
                    transform.color.a = entry.getValue()[1];
                }
            }
        }
    }
}
