package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.cubic.BakedPose;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.modifiers.effects.ICopyModifier;
import mchorse.bbs_mod.modifiers.effects.InstanceDrawState;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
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

    /** Whether a copy is not part of what is drawn now: the shadow map of a shader pack only takes the ones that cast a shadow. */
    public static boolean isLeftOut(InstanceDrawState state)
    {
        return !state.shadow() && BBSRendering.isIrisShadowPass();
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
     * @param source    what the copy is of; a body part takes the transform of the copy when it is drawn ({@link #placeBodyPart})
     * @param reach     what the copy shows of each form ({@link CopyLimbFilter#reach}), or {@code null} for everything
     */
    public static void configure(FormRenderingContext copy, int baseColor, CopySource source, InstanceDrawState state, Map<Form, BakedPose> baked, CopyReach reach)
    {
        int color = Colors.mulA(baseColor, (float) state.alpha());

        if (state.isTinted())
        {
            color = tint(color, state);
        }

        copy.color = color;
        copy.bakedPoses = baked;
        copy.reach = reach;
        copy.limbDeltas = limbDeltas(source.form(), state);
        /* A body part without its own is told by what the copy shows */
        copy.skipBodyParts = source.isRoot() && state.skipBodyParts();
        copy.copied = source.isRoot() ? null : source.form();
        copy.copiedState = source.isRoot() ? null : state;
        copy.drawEffects = state.effects().isEmpty() ? null : new ArrayList<>(state.effects());
    }

    /** Places the copy of an actor in the stack, once it is where the actor was. The one of a body part is placed later ({@link #placeBodyPart}). */
    public static void place(MatrixStack stack, CopySource source, InstanceDrawState state)
    {
        if (source.isRoot())
        {
            applyGroupPose(stack, source.form());
            applyLocalTransform(stack, state);
        }
    }

    /** The same for the copy of a body part, before its own transform: it is moved along the axes of what it hangs from, and turns and grows around its own place there. */
    public static void placeBodyPart(FormRenderingContext context, Form form)
    {
        if (context.copied == form && context.copiedState != null)
        {
            InstanceDrawState state = context.copiedState;

            context.stack.translate(state.translateX(), state.translateY(), state.translateZ());
            applyGroupPose(context.stack, form);
            applyLocalTransform(context.stack, state);
        }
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

        collectDeltas(form, "", state.limbs(), map);

        return map;
    }

    private static void collectDeltas(Form form, String prefix, CopyLimbDeltas all, Map<Form, CopyLimbDeltas> out)
    {
        CopyLimbDeltas own = all.of(prefix);

        if (!own.isEmpty())
        {
            out.put(form, own);
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                collectDeltas(part.getForm(), LimbTarget.childPrefix(prefix, part.getUid()), all, out);
            }
        }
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
