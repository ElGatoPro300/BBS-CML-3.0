package mchorse.bbs_mod.ui.forms.editors;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.FilmModifierPlayback;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.runtime.ModifierPreviewClock;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.modifiers.runtime.ModifierTimeline;
import mchorse.bbs_mod.modifiers.step.StepProperties;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.forms.editors.states.UIAnimationStatesOverlayPanel;
import mchorse.bbs_mod.ui.forms.editors.states.keyframes.UIAnimationStateEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

/**
 * Collaborator owning the bottom animation-states strip, playhead/preview clock,
 * and state/modifier sampling for {@link UIFormEditor}.
 */
public class FormEditorStatesController
{
    private static final float NANOS_PER_TICK = 50_000_000F;
    private static final float MAX_PREVIEW_FRAME_TICKS = 5F;

    private final UIFormEditor editor;

    private ModifierPreviewClock previewClock = new ModifierPreviewClock();
    private int lastTick;
    private int cursor;
    private boolean playing;
    private long previousPreviewNanos;

    public FormEditorStatesController(UIFormEditor editor)
    {
        this.editor = editor;
    }

    /** Builds the bottom states editor chrome and wires it onto {@link UIFormEditor}'s fields. */
    public void mount()
    {
        UIFormEditor ed = this.editor;

        ed.statesEditor = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                int outline = BBSSettings.outlineFor(BBSSettings.surfaceDark());

                if (BBSSettings.isSurfaceBlur())
                {
                    UIHomeBackground.renderAuroraSurface(context, this.area);
                }
                else
                {
                    this.area.render(context.batcher, BBSSettings.surfaceDark());
                }

                context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.y + 1, outline);
                context.batcher.box(this.area.x + 20, this.area.y, this.area.x + 21, this.area.ey(), outline);

                super.render(context);
            }
        };
        ed.statesEditor.setVisible(false);

        ed.openStates = new UIIcon(Icons.MORE, (b) ->
        {
            UIAnimationStatesOverlayPanel panel = new UIAnimationStatesOverlayPanel(ed.form.states, ed.statesKeyframes.getState(), this::pickState);

            panel.setUndoId("animation_states_overlay_panel");
            UIOverlay.addOverlay(ed.getContext(), panel, 280, 0.5F).eventPropagataion(EventPropagation.PASS);
        });
        ed.openStates.relative(ed.statesEditor).x(0).y(1).w(20).h(20);
        ed.openStates.tooltip(UIKeys.FORMS_EDITOR_STATES_OPEN, Direction.RIGHT);

        ed.plause = new UIIcon(() -> this.playing ? Icons.PAUSE : Icons.PLAY, (b) -> this.plause());
        ed.plause.relative(ed.statesEditor).x(0).y(21).w(20).h(20);
        ed.plause.tooltip(UIKeys.CAMERA_EDITOR_KEYS_EDITOR_PLAUSE, Direction.RIGHT);

        ed.shiftDuration = new UIIcon(Icons.SHIFT_TO, (b) ->
        {
            AnimationState state = ed.statesKeyframes.getState();

            if (state != null)
            {
                state.duration.set(this.cursor);
            }
        });
        ed.shiftDuration.relative(ed.statesEditor).x(0).y(41).w(20).h(20);
        ed.shiftDuration.tooltip(UIKeys.CAMERA_TIMELINE_CONTEXT_SHIFT_DURATION, Direction.RIGHT);
        ed.shiftDuration.keys().register(Keys.CLIP_SHIFT, () -> ed.shiftDuration.clickItself());

        ed.statesKeyframes = new UIAnimationStateEditor(ed);
        ed.statesKeyframes.relative(ed.statesEditor).x(21).y(1).w(1F, -21).h(1F, -1);

        ed.statesEditor.add(ed.openStates, ed.plause, ed.shiftDuration, ed.statesKeyframes);
    }

    public void registerKeys()
    {
        UIFormEditor ed = this.editor;

        ed.keys().register(Keys.FORMS_OPEN_STATES_EDITOR, () ->
        {
            if (!ed.statesEditor.isVisible())
            {
                this.toggleStateEditor();
            }

            if (!UIOverlay.has(ed.getContext()))
            {
                ed.openStates.clickItself();
            }
        }).active(() -> !ed.modelSettings.isOpen());
        ed.plause.keys().register(Keys.PLAUSE, () ->
        {
            this.plause();
            UIUtils.playClick();
        });
    }

    public void refillState()
    {
        if (this.editor.statesKeyframes.getState() != null)
        {
            this.pickState(this.editor.statesKeyframes.getState());
        }
    }

    public void pickState(AnimationState state)
    {
        this.editor.statesKeyframes.setState(state);
    }

    public void plause()
    {
        this.playing = !this.playing;
    }

    public void toggleStateEditor()
    {
        this.editor.statesEditor.toggleVisible();
        this.editor.updateStatesEditorLayout();
        this.editor.resize();
    }

    /** Session-only clock: a fresh one for every opened and closed form editor session. */
    public void resetPreviewClock()
    {
        this.previewClock = new ModifierPreviewClock();
        this.previousPreviewNanos = 0L;
    }

    public ModifierPreviewClock getPreviewClock()
    {
        return this.previewClock;
    }

    public float getPreviewTick(UIContext context)
    {
        if (this.editor.statesEditor.isVisible() && this.editor.statesKeyframes.getState() != null)
        {
            return this.getCursor(this.editor.renderer.getPreviewTransition(context));
        }

        if (this.editor.form != null && this.editor.form.playsOnPreviewClock())
        {
            return this.previewClock.getTime();
        }

        return this.editor.renderer.getPreviewTick(context);
    }

    public void preFormRender(UIContext context, Form form)
    {
        int tick = (int) this.editor.renderer.getPreviewTick(context);
        long now = System.nanoTime();

        if (this.editor.statesEditor.isVisible())
        {
            /* Like StatePlayer: only the root is re-armed below; without a picked state nothing stays armed. */
            FilmModifierPlayback.clearTree(form);

            AnimationState state = this.editor.statesKeyframes.getState();

            if (state != null)
            {
                if (this.playing)
                {
                    if (tick != this.lastTick)
                    {
                        this.cursor += 1;
                    }

                    if (this.cursor >= state.duration.get())
                    {
                        this.playing = false;
                        this.cursor = 0;
                    }
                }

                float stateTick = this.cursor + (this.playing ? this.editor.renderer.getPreviewTransition(context) : 0);

                this.applyState(form, state, stateTick);
            }
        }
        else if (form != null)
        {
            /* Offline form editor: animate from form defaults on the render pose copy. */
            float delta = this.previousPreviewNanos == 0L ? 0F : (now - this.previousPreviewNanos) / NANOS_PER_TICK;

            /* A long gap means the preview was hidden (or a stall): resume without a jump. */
            this.previewClock.advance(delta > MAX_PREVIEW_FRAME_TICKS ? 0F : delta);

            this.armPreviewTree(form, this.previewClock.getTime());
        }

        this.previousPreviewNanos = now;
        this.lastTick = tick;
    }

    public void applyStateForSampling(float tick)
    {
        if (!this.editor.statesEditor.isVisible())
        {
            return;
        }

        AnimationState state = this.editor.statesKeyframes.getState();

        if (state != null && this.editor.renderer.form != null)
        {
            this.applyState(this.editor.renderer.form, state, tick);
        }
    }

    public float getCursor(float transition)
    {
        return this.cursor + (this.playing ? transition : 0F);
    }

    public float getSamplingTick()
    {
        UIContext context = this.editor.getContext();

        return this.getCursor(context == null ? 0F : context.getTransition());
    }

    public int getCursor()
    {
        return this.cursor;
    }

    public void setCursor(int tick)
    {
        this.cursor = tick;
    }

    private void applyState(Form form, AnimationState state, float tick)
    {
        ModifierTimeline timeline = ModifierTimeline.of(form.modifiers, state.contextModifiers, ModifierKeyframeContext.ANIMATION_STATE, state.modifierKeyframes);

        StepProperties.apply(state.properties, form, form, timeline, tick, 1F);
        form.modifierPlayback.set(
            ModifierKeyframeContext.ANIMATION_STATE,
            state.modifierKeyframes,
            tick,
            state.contextModifiers
        );
        ModifierReplayOverlay.applyPropertyOverlays(
            form,
            ModifierKeyframeContext.ANIMATION_STATE,
            state.modifierKeyframes,
            tick,
            state.contextModifiers
        );
    }

    /**
     * Arms the preview clock tick on the form and every nested body-part form, so
     * child modifiers do not fall back to the world clock in the offline preview.
     */
    private void armPreviewTree(Form form, float formTick)
    {
        this.armPreviewFrames(form, formTick);
        ModifierReplayOverlay.applyPropertyOverlays(
            form,
            ModifierKeyframeContext.FORM_DEFAULTS,
            null,
            formTick,
            null
        );
    }

    private void armPreviewFrames(Form form, float formTick)
    {
        form.modifierPlayback.set(
            ModifierKeyframeContext.FORM_DEFAULTS,
            null,
            formTick
        );

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                this.armPreviewFrames(part.getForm(), formTick);
            }
        }
    }
}
