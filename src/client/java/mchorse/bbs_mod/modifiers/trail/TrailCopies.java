package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;

import java.util.ArrayList;
import java.util.List;

/**
 * Pieces shared by the Trail render adapters (film view, form editor, live
 * forms): finding the Trail, cloning a render context, and shifting the
 * modifier frames of a form in time for the draw of a copy.
 */
public final class TrailCopies
{
    private TrailCopies()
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
                && ModifierParamResolver.resolveBooleanHost(context, maps, trail.instanceId.get(), "enabled", tick, trail.enabled.get()))
            {
                return trail;
            }
        }

        return null;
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

        return copy;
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
            ShiftedFrames frames = new ShiftedFrames(root);

            frames.collect(root);

            for (Saved entry : frames.saved)
            {
                ModifierPlaybackFrame frame = entry.form().modifierPlayback;

                if (entry.explicit())
                {
                    frame.set(entry.context(), entry.maps(), (float) (entry.tick() - offset), entry.contextModifiers());
                }
                else
                {
                    frame.set(ModifierKeyframeContext.FORM_DEFAULTS, null, (float) (fallbackTick - offset));
                }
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

                if (entry.explicit())
                {
                    frame.set(entry.context(), entry.maps(), entry.tick(), entry.contextModifiers());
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
