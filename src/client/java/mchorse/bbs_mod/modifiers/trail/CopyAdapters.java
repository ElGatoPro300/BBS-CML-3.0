package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.cubic.BakedPose;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pieces shared by the Trail render adapters (film view, form editor, live
 * forms): finding the Trail, cloning a render context, and shifting the
 * modifier frames of a form in time for the draw of a copy.
 */
public final class CopyAdapters
{
    private CopyAdapters()
    {
    }

    /** First enabled Trail of the modifiers in evaluation order, or {@code null}. */
    public static TrailModifier find(
        List<Modifier> ordered,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        for (Modifier modifier : ordered)
        {
            if (modifier instanceof TrailModifier trail
                && !trail.isMuted()
                && ModifierParamResolver.resolveBooleanHost(context, maps, trail.instanceId.get(), "enabled", tick, trail.enabled.get()))
            {
                return trail;
            }
        }

        return null;
    }

    /**
     * Trails of the stack that draw copies, in evaluation order (the nesting,
     * outermost first): enabled ones with copies, and ones that were disabled
     * a moment ago and are still fading out.
     */
    public static List<CopyGenerator> active(
        List<Modifier> ordered,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        List<CopyGenerator> generators = new ArrayList<>();

        for (Modifier modifier : ordered)
        {
            if (modifier instanceof CopyGenerator generator && generator.drawsCopies(ordered, context, maps, tick))
            {
                generators.add(generator);
            }
        }

        return generators;
    }

    /** Factor on the opacity of every copy of a Trail (the enabled fade times the envelope); see {@link TrailFactors#master}. */
    public static double master(TrailModifier trail, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return TrailFactors.master(trail, context, maps, tick);
    }

    /**
     * Planner levels of the nesting: one per generator, outermost first.
     *
     * @param allowDistance whether a path exists (false: Distance spacing falls back to Time)
     */
    public static List<CopyNesting.Level> levels(
        List<CopyGenerator> generators,
        List<Modifier> ordered,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        double firstTick,
        float tick,
        boolean allowDistance,
        TrailAxisProvider axes
    )
    {
        return levels(generators, ordered, context, maps, firstTick, tick, allowDistance, CopyEnvironment.of(axes));
    }

    /** The same, with the size of the form and the offset objects the adapter knows. */
    public static List<CopyNesting.Level> levels(
        List<CopyGenerator> generators,
        List<Modifier> ordered,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        double firstTick,
        float tick,
        boolean allowDistance,
        CopyEnvironment environment
    )
    {
        List<CopyNesting.Level> levels = new ArrayList<>();

        for (CopyGenerator generator : generators)
        {
            levels.add(generator.level(ordered, context, maps, firstTick, tick, allowDistance, environment));
        }

        return levels;
    }

    /**
     * Size of the form in blocks for the relative offset of an Array: its hitbox when it has one.
     *
     * @return {@code null} when the form has no clear size (the Array then uses 1 block)
     */
    public static double[] formSize(Form form)
    {
        if (!form.hitbox.get())
        {
            return null;
        }

        double width = hitboxSide(form.hitboxWidth.get());

        return new double[] {width, hitboxSide(form.hitboxHeight.get()), width};
    }

    /** A side of 0 is no size, so it counts as 1 block: a step of almost nothing would make a Fit length draw hundreds of copies. */
    private static double hitboxSide(float side)
    {
        return side <= 0F ? 1D : Math.max(0.01D, side);
    }

    /** Scope Form without Include body parts: the copies leave the body parts out. */
    public static boolean skipsBodyParts(CopyGenerator generator, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return generator.scope(context, maps, tick) == ModifierScope.FORM && !generator.copiesBodyParts(context, maps, tick);
    }

    /** Evaluates the modifiers of the whole tree at the given ticks and for the copy's instance while it draws; frames reset on the next set. */
    public static void setModifierTicks(Form root, Map<Modifier, Float> ticks, InstanceContext instance)
    {
        root.modifierPlayback.setModifierTicks(ticks);
        root.modifierPlayback.setInstance(instance);

        for (BodyPart part : root.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                setModifierTicks(part.getForm(), ticks, instance);
            }
        }
    }

    /** The modifiers below the Trail of the copy, for the whole tree: they are applied to the group, not inside the form. */
    public static void setResultSide(Form root, CopyGenerator generator, List<Modifier> ordered)
    {
        applyResultSide(root, CopyPhases.resultSide(ordered, generator.modifier()), true);
    }

    /**
     * The original: the modifiers after the Trail leave its solved pose and go on top of it, like in the copies, so the bake never
     * holds them. Its Form-scope transform keeps them inside (no group frame for the original).
     */
    public static void armPoseResultSide(Form root, CopyGenerator generator, List<Modifier> ordered)
    {
        applyResultSide(root, CopyPhases.resultSide(ordered, generator.modifier()), false);
    }

    private static void applyResultSide(Form form, Set<Modifier> resultSide, boolean group)
    {
        if (group)
        {
            form.modifierPlayback.setResultSide(resultSide);
        }

        form.modifierPlayback.setPoseResultSide(resultSide);

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                applyResultSide(part.getForm(), resultSide, group);
            }
        }
    }

    private static void clearPoseResultSide(Form form)
    {
        form.modifierPlayback.setPoseResultSide(null);

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                clearPoseResultSide(part.getForm());
            }
        }
    }

    /** A new context with the same fields (the camera is copied), ready to be tinted or shifted. */
    public static FormRenderingContext copyOf(FormRenderingContext source)
    {
        FormRenderingContext copy = new FormRenderingContext()
            .set(source.type, source.entity, source.stack, source.light, source.overlay, source.transition);

        copy.camera.copy(source.camera);
        copy.animationTick = source.animationTick;
        copy.previewTick = source.previewTick;
        copy.stencilMap = source.stencilMap;
        copy.ui = source.ui;
        copy.color = source.color;
        copy.modelRenderer = source.modelRenderer;
        copy.matchWorldLookAt = source.matchWorldLookAt;
        copy.bakedPoses = source.bakedPoses;
        copy.mobStates = source.mobStates;
        copy.limbDeltas = source.limbDeltas;
        copy.skipBodyParts = source.skipBodyParts;
        copy.drawEffects = source.drawEffects;

        return copy;
    }

    /** Every mob form of the tree (root and nested body parts), with its renderer. */
    private static void collectMobs(Form form, List<MobFormRenderer> out, List<Form> forms)
    {
        if (FormUtilsClient.getRenderer(form) instanceof MobFormRenderer renderer)
        {
            out.add(renderer);
            forms.add(form);
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                collectMobs(part.getForm(), out, forms);
            }
        }
    }

    /** Every model form of the tree (root and nested body parts), with its renderer. */
    private static void collectModels(Form form, List<ModelFormRenderer> out, List<Form> forms)
    {
        if (FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer)
        {
            out.add(renderer);
            forms.add(form);
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                collectModels(part.getForm(), out, forms);
            }
        }
    }

    /** The next draw of each model form and mob form records its solved pose, or its animation state, as the one of {@code time}. */
    public static void armBake(Form root, double time, double window)
    {
        List<ModelFormRenderer> renderers = new ArrayList<>();
        List<MobFormRenderer> mobs = new ArrayList<>();

        collectModels(root, renderers, new ArrayList<>());
        collectMobs(root, mobs, new ArrayList<>());

        for (ModelFormRenderer renderer : renderers)
        {
            renderer.poseBake.arm(time, window);
        }

        for (MobFormRenderer renderer : mobs)
        {
            renderer.stateBake.arm(time, window);
        }
    }

    /** Copies draw next: nothing may record until {@link #armBake} runs again. */
    public static void disarmBake(Form root)
    {
        List<ModelFormRenderer> renderers = new ArrayList<>();
        List<MobFormRenderer> mobs = new ArrayList<>();

        collectModels(root, renderers, new ArrayList<>());
        collectMobs(root, mobs, new ArrayList<>());

        for (ModelFormRenderer renderer : renderers)
        {
            renderer.poseBake.disarm();
        }

        for (MobFormRenderer renderer : mobs)
        {
            renderer.stateBake.disarm();
        }
    }

    /** Forgets every baked pose and state of the tree: the form has no Trail to feed. */
    public static void clearBake(Form root)
    {
        clearPoseResultSide(root);

        List<ModelFormRenderer> renderers = new ArrayList<>();
        List<MobFormRenderer> mobs = new ArrayList<>();

        collectModels(root, renderers, new ArrayList<>());
        collectMobs(root, mobs, new ArrayList<>());

        for (ModelFormRenderer renderer : renderers)
        {
            if (!renderer.poseBake.isEmpty() || renderer.poseBake.isArmed())
            {
                renderer.poseBake.clear();
            }
        }

        for (MobFormRenderer renderer : mobs)
        {
            if (!renderer.stateBake.isEmpty() || renderer.stateBake.isArmed())
            {
                renderer.stateBake.clear();
            }
        }
    }

    /**
     * The animation states of the mob forms of the tree at {@code time} for a copy's draw, or {@code null} when none is
     * covered (the copy then shows the live mob).
     */
    /** @return the animation state the mob of a form had at a time, or {@code null} when none was baked for it */
    public static MobAnimationState mobStateAt(Form form, double time)
    {
        return mobStateAt(form, time, false);
    }

    /** @param present whether {@code time} is the present of the frame (a copy that keeps only its position) */
    public static MobAnimationState mobStateAt(Form form, double time, boolean present)
    {
        Map<Form, MobAnimationState> states = mobStatesAt(form, time, present);

        return states == null ? null : states.get(form);
    }

    public static Map<Form, MobAnimationState> mobStatesAt(Form root, double time)
    {
        return mobStatesAt(root, time, false);
    }

    /** @param present whether {@code time} is the present of the frame (a copy that keeps only its position): the newest recorded state is enough */
    public static Map<Form, MobAnimationState> mobStatesAt(Form root, double time, boolean present)
    {
        List<MobFormRenderer> mobs = new ArrayList<>();
        List<Form> forms = new ArrayList<>();
        Map<Form, MobAnimationState> states = null;

        collectMobs(root, mobs, forms);

        for (int i = 0; i < mobs.size(); i++)
        {
            MobAnimationState state = present ? mobs.get(i).stateBake.atPresent(time) : mobs.get(i).stateBake.at(time);

            if (state == null)
            {
                continue;
            }

            if (states == null)
            {
                states = new IdentityHashMap<>();
            }

            states.put(forms.get(i), state);
        }

        return states;
    }

    /**
     * Baked poses of the tree at {@code time} for a copy's draw, or {@code null}
     * when none is covered (the copy is then solved the ordinary way).
     *
     * @param weights per-bone weights of the Trail's Limbs scope for the root form, or {@code null}
     */
    public static Map<Form, BakedPose> bakedAt(Form root, double time, Map<String, Float> weights)
    {
        return bakedAt(root, time, weights, false);
    }

    /** @param present whether {@code time} is the present of the frame (a copy that keeps only its position): the newest baked pose is enough */
    public static Map<Form, BakedPose> bakedAt(Form root, double time, Map<String, Float> weights, boolean present)
    {
        List<ModelFormRenderer> renderers = new ArrayList<>();
        List<Form> forms = new ArrayList<>();
        Map<Form, BakedPose> baked = null;

        collectModels(root, renderers, forms);

        for (int i = 0; i < renderers.size(); i++)
        {
            BakedPose pose = present ? renderers.get(i).poseBake.atPresent(time) : renderers.get(i).poseBake.at(time);

            if (pose == null)
            {
                continue;
            }

            if (weights != null && forms.get(i) == root)
            {
                pose = pose.filtered(weights);
            }

            if (baked == null)
            {
                baked = new IdentityHashMap<>();
            }

            baked.put(forms.get(i), pose);
        }

        return baked;
    }

    /**
     * The modifier frames of a form tree moved {@code offset} ticks into the
     * past: armed frames keep their context, keys and stack at the earlier tick,
     * the others evaluate at {@code fallbackTick - offset}. {@link #restore()}
     * puts every frame (and the root's property overlays) back.
     */
    public static final class ShiftedFrames
    {
        private record Saved(
            Form form,
            boolean explicit,
            ModifierKeyframeContext context,
            ModifierKeyframeMaps maps,
            float tick,
            ModifierStack contextModifiers
        )
        {
        }

        private final Form root;
        private final List<Saved> saved = new ArrayList<>();

        private ShiftedFrames(Form root)
        {
            this.root = root;
        }

        public static ShiftedFrames shift(Form root, double offset, float fallbackTick)
        {
            return shift(root, offset, fallbackTick, null, null);
        }

        /**
         * @param ticks    the tick of each modifier of the copy, armed before the Replay overlays run (may be {@code null})
         * @param instance the instance of the copy, armed with them (may be {@code null})
         */
        public static ShiftedFrames shift(Form root, double offset, float fallbackTick, Map<Modifier, Float> ticks, InstanceContext instance)
        {
            ShiftedFrames frames = new ShiftedFrames(root);

            frames.collect(root);

            for (Saved entry : frames.saved)
            {
                ModifierPlaybackFrame frame = entry.form().modifierPlayback;

                float blend = frame.getBlend();

                if (entry.explicit())
                {
                    frame.set(entry.context(), entry.maps(), (float) (entry.tick() - offset), entry.contextModifiers());
                    frame.setRealTick(entry.tick());
                }
                else
                {
                    frame.set(ModifierKeyframeContext.FORM_DEFAULTS, null, (float) (fallbackTick - offset));
                    frame.setRealTick(fallbackTick);
                }

                /* The fade of an animation state stays with the copy, and the states do not arm the frame again while it is drawn */
                frame.setBlend(blend);
                frame.hold(true);
            }

            if (ticks != null || instance != null)
            {
                setModifierTicks(root, ticks, instance);
            }

            Saved first = frames.saved.get(0);
            ModifierKeyframeContext context = first.explicit() ? first.context() : ModifierKeyframeContext.FORM_DEFAULTS;
            ModifierKeyframeMaps maps = first.explicit() ? first.maps() : null;
            float tick = (float) ((first.explicit() ? first.tick() : fallbackTick) - offset);

            ModifierReplayOverlay.applyPropertyOverlays(root, context, maps, tick, first.explicit() ? first.contextModifiers() : null);

            return frames;
        }

        public void restore()
        {
            for (Saved entry : this.saved)
            {
                ModifierPlaybackFrame frame = entry.form().modifierPlayback;
                float blend = frame.getBlend();

                frame.hold(false);

                if (entry.explicit())
                {
                    frame.set(entry.context(), entry.maps(), entry.tick(), entry.contextModifiers());
                    frame.setBlend(blend);
                }
                else
                {
                    frame.clear();
                }
            }

            Saved first = this.saved.get(0);

            if (first.explicit())
            {
                ModifierReplayOverlay.applyPropertyOverlays(
                    this.root, first.context(), first.maps(), first.tick(), first.contextModifiers()
                );
            }
        }

        private void collect(Form form)
        {
            ModifierPlaybackFrame frame = form.modifierPlayback;

            this.saved.add(new Saved(
                form, frame.isExplicit(), frame.getContext(), frame.getMaps(), frame.getTick(), frame.getContextModifiers()
            ));

            for (BodyPart part : form.parts.getAllTyped())
            {
                if (part.getForm() != null)
                {
                    this.collect(part.getForm());
                }
            }
        }
    }
}
