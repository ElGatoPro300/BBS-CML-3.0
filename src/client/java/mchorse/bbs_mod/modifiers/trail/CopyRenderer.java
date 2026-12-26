package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.cubic.BakedPose;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.modifiers.effects.ICopyModifier;
import mchorse.bbs_mod.modifiers.effects.InstanceDrawState;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.motion.MotionScene;
import mchorse.bbs_mod.modifiers.runtime.ModifierClock;
import mchorse.bbs_mod.modifiers.runtime.ModifierGate;
import mchorse.bbs_mod.modifiers.runtime.ModifierTimeline;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleHost;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The one place that turns the draw state of a copy into what the renderer
 * reads: the colour (opacity and tint), the baked poses, the per-bone changes,
 * the body-part switch and the local transform on the matrix stack. The film,
 * live and preview adapters only decide where the copy goes, which time it
 * shows and how it is lit; everything else about how a copy looks is written
 * here, once.
 */
public final class CopyRenderer
{
    private CopyRenderer()
    {
    }

    /** The draw state of a copy as the Trail planned it. */
    public static InstanceDrawState stateOf(
        CopyGenerator generator, CopyInstance instance, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick
    )
    {
        InstanceDrawState state = InstanceDrawState.of(instance);

        if (CopyAdapters.skipsBodyParts(generator, context, maps, tick))
        {
            state.hideBodyParts();
        }

        return state;
    }

    /**
     * The draw state of a copy after the modifiers that come behind the
     * generator had their say: every {@link ICopyModifier} placed after the
     * outermost Trail runs, in stack order, with its own tick (the Trail timing
     * applies), the instance of the copy and the rule overrides of that copy.
     * The state composes what they write, so they never look at each other.
     *
     * @param trails the Trails of the nesting, outermost first
     * @param now    the current time the Trails were planned at
     */
    public static InstanceDrawState stateOf(
        CopyGenerator generator,
        CopyInstance instance,
        List<Modifier> ordered,
        List<CopyGenerator> trails,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        double now
    )
    {
        InstanceDrawState state = stateOf(generator, instance, context, maps, (float) now);
        int from = -1;

        for (int i = 0; i < ordered.size(); i++)
        {
            if (ordered.get(i) == generator.modifier())
            {
                from = i;

                break;
            }
        }

        ModifierClock clock = null;

        for (int i = from + 1; from >= 0 && i < ordered.size(); i++)
        {
            if (!(ordered.get(i) instanceof ICopyModifier effect))
            {
                continue;
            }

            if (clock == null)
            {
                /* The rules are evaluated once for this copy, then every modifier reads them. */
                ModifierRuleHost.prepareAtPresent(maps, context, (float) now, ordered, instance.context());
                clock = new ModifierClock(
                    new ModifierEnv((float) instance.time(), context, maps, instance.context()),
                    CopyTiming.modifierTicks(ordered, trails, instance, now, context, maps),
                    ModifierTimeline.of(ordered, context, maps),
                    TimeTarget.MODIFIER
                );
            }

            ModifierEnv env = clock.envOf(ordered.get(i));

            if (ModifierGate.open(ordered.get(i), env))
            {
                effect.applyToCopy(state, env);
            }
        }

        return state;
    }

    /**
     * The modifiers below the Trail, applied to the group: call it after the
     * position of the copy and before {@link #applyLocalTransform}, with the
     * result side armed (see {@code CopyAdapters#setResultSide}).
     */
    public static void applyGroupPose(MatrixStack stack, Form form)
    {
        FormUtilsClient.applyGroupPose(form, stack);
    }

    /**
     * Fills the render context of a copy from its state.
     *
     * @param baseColor the colour the original is drawn with (opacity and tint multiply onto it)
     * @param baked     the baked poses to draw instead of solving again, or {@code null}
     */
    public static void configure(FormRenderingContext copy, int baseColor, Form form, InstanceDrawState state, Map<Form, BakedPose> baked)
    {
        int color = Colors.mulA(baseColor, (float) state.alpha());

        if (state.isTinted())
        {
            color = tint(color, state);
        }

        copy.color = color;
        copy.bakedPoses = baked;
        copy.limbDeltas = limbDeltas(form, state);
        copy.skipBodyParts = state.skipBodyParts();
        copy.drawEffects = state.effects().isEmpty() ? null : new ArrayList<>(state.effects());
    }

    /**
     * The same, for a Trail in the Limb scope: a copy shows only the body parts of the bones the trail reaches, and the one of a mob only those bones.
     *
     * @param weights the weights of the bones of the root form ({@link CopyLimbFilter#weights}), or {@code null}
     */
    public static void configure(FormRenderingContext copy, int baseColor, Form form, InstanceDrawState state, Map<Form, BakedPose> baked, Map<String, Float> weights)
    {
        configure(copy, baseColor, form, state, baked);

        copy.partBones = CopyLimbFilter.reached(weights);
        copy.limbBones = form instanceof MobForm ? copy.partBones : null;
        /* A bone of a mob is there or not: its weight does not fade it, nor its lines */
        copy.shownBones = copy.limbBones == null ? weights : copy.limbBones.stream().collect(Collectors.toMap((bone) -> bone, (bone) -> 1F));
    }

    /**
     * Rotation, scale and pivot of a copy, applied after its position: the
     * form turns and grows around the pivot (a point of the form, in blocks).
     */
    public static void applyLocalTransform(MatrixStack stack, InstanceDrawState state)
    {
        if (!state.hasLocalTransform())
        {
            return;
        }

        float px = (float) state.pivotX();
        float py = (float) state.pivotY();
        float pz = (float) state.pivotZ();

        stack.translate((float) state.localX(), (float) state.localY(), (float) state.localZ());
        stack.translate(px, py, pz);

        if (state.rotateX() != 0D || state.rotateY() != 0D || state.rotateZ() != 0D)
        {
            stack.multiply(new Quaternionf().rotationXYZ(
                (float) Math.toRadians(state.rotateX()), (float) Math.toRadians(state.rotateY()), (float) Math.toRadians(state.rotateZ())
            ));
        }

        stack.scale((float) state.scaleX(), (float) state.scaleY(), (float) state.scaleZ());
        stack.translate(-px, -py, -pz);
    }

    /**
     * How a copy goes with the actor it was taken from, for the modifiers that follow the motion.
     *
     * @param actor where the stack was for the actor at the moment of the copy
     * @param stack where it is for the form of the copy
     */
    public static MotionScene.Copy motionOf(CopyInstance instance, Matrix4f actor, MatrixStack stack)
    {
        return new MotionScene.Copy(
            new Matrix4f(actor).invert().mul(stack.peek().getPositionMatrix()),
            instance.frozen() && instance.livePose() && !instance.getAnchor().followsPosition()
        );
    }

    private static Map<Form, CopyLimbDeltas> limbDeltas(Form form, InstanceDrawState state)
    {
        if (state.limbs().isEmpty())
        {
            return null;
        }

        Map<Form, CopyLimbDeltas> map = new IdentityHashMap<>();

        map.put(form, state.limbs());

        return map;
    }

    private static int tint(int color, InstanceDrawState state)
    {
        int a = color >>> 24 & 255;
        int r = Math.round((color >> 16 & 255) * (float) Math.max(0D, Math.min(1D, state.tintR())));
        int g = Math.round((color >> 8 & 255) * (float) Math.max(0D, Math.min(1D, state.tintG())));
        int b = Math.round((color & 255) * (float) Math.max(0D, Math.min(1D, state.tintB())));

        return a << 24 | r << 16 | g << 8 | b;
    }
}
