package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierLimbPaths;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierFormPropertyCandidates;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierReplayBindingFromFormValue;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierReplayBindingFromSheet;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickInteraction;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragEndEvent;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragStartEvent;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;
import mchorse.bbs_mod.ui.utils.values.UIValues;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Shared inspector chrome for a modifier instance (enabled, envelope, scope,
 * limb targets). Type-specific fields live in subclasses.
 */
public abstract class UIModifierPanel extends UIElement
{
    private static final int BONE_ROWS = 8;

    public final UIToggle enabled;
    public final UITrackpad envelope;
    public final UIButton scopeButton;
    public final UIModifierComponentMaskSection componentMask;
    public final UILabel limbsLabel;
    public final UIBoneTreeList bones;
    public final UITrackpad limbWeight;
    public final UIButton addReplayBinding;
    public final UIModifierReplayBindingsSection replayBindings;

    protected Form form;
    protected Modifier modifier;
    /** Non-null when mounted from film/state Modifiers timeline (keys, not form defaults). */
    protected ModifierAnimatableSink animatableSink;
    /** Film Replay track-pick session; null in form editor (PROPERTIES picker is R4). */
    protected ModifierTrackPickInteraction trackPickInteraction;
    /**
     * Optional film supplier of overlayable replay sheets (id → sheet). When
     * present, {@link #beginAddBinding()} opens a list picker — required because
     * the Modifiers dock tab usually hides the Channels dope sheet.
     */
    protected Supplier<Map<String, UIKeyframeSheet>> replaySheetCandidates;
    /** Last sheet map shown by the film binding list (for accept). */
    private Map<String, UIKeyframeSheet> pendingSheetCandidates = Map.of();
    /** Marks film undo unmergeable around structural binding writes. */
    protected Runnable markUndoUnmergeable;
    private boolean suppressTargetSync;
    private boolean suppressLimbWeightSync;
    /** When true, hide type-specific rows (amount/speed, …) — parent multi-track chrome. */
    private boolean commonChromeOnly;
    private final List<UIElement> typeControlElements = new ArrayList<>();
    /** Stable header rows so filter chrome can be remounted in canonical order. */
    private UIElement envelopeRow;
    private UIElement scopeRow;
    /** Compact-only limb weight row under the bone tree. */
    private UIElement limbWeightRow;
    /** {@code null} at root; otherwise {@code limb/&lt;bone&gt;} for the drilled view. */
    private String limbNavPath;
    /** Last bound modifier instance — focus resets when this changes. */
    private String boundInstanceId = "";

    protected UIModifierPanel()
    {
        this.enabled = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_ENABLED, true, (b) ->
        {
            if (this.modifier == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeBoolean("enabled", b.getValue());
            }
            else
            {
                this.modifier.enabled.set(b.getValue());
            }
        });
        UIValues.resettable(this.enabled, () ->
            this.animatableSink != null || this.modifier == null ? null : this.modifier.enabled, () ->
        {
            if (this.modifier != null)
            {
                this.enabled.setValue(this.readEnabled());
            }
        });

        this.envelope = new UITrackpad((v) ->
        {
            if (this.modifier == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeFloat("envelope", v.floatValue());
            }
            else
            {
                this.modifier.envelope.set(v.floatValue());
            }
        });
        this.envelope.limit(0D, 1D);
        UIValues.resettable(this.envelope, () ->
            this.animatableSink != null || this.modifier == null ? null : this.modifier.envelope, () ->
        {
            if (this.modifier != null)
            {
                this.envelope.setValue(this.readEnvelope());
            }
        });
        this.wireAnimatableTrackpad(this.envelope);

        this.scopeButton = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_FORM, (b) -> this.cycleScope());
        this.componentMask = new UIModifierComponentMaskSection();
        this.addReplayBinding = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK, (b) -> this.beginAddBinding());
        this.replayBindings = new UIModifierReplayBindingsSection();

        this.limbsLabel = UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_LIMBS);
        this.bones = new UIBoneTreeList((selected) ->
        {
            this.writeTargets(selected);
            this.refreshLimbWeightChrome();
        });
        this.bones.checks();
        this.bones.rowFocus((id) -> this.refreshLimbWeightChrome());
        this.bones.background();
        this.bones.h(UIStringList.DEFAULT_HEIGHT * BONE_ROWS);

        this.limbWeight = new UITrackpad((v) -> this.writeFocusedLimbWeight(v.floatValue()));
        this.limbWeight.limit(0D, 1D);
        this.wireAnimatableTrackpad(this.limbWeight);
        this.limbWeightRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_WEIGHT, this.limbWeight);

        this.column(4).vertical().stretch();
    }

    /**
     * Builds the column after the subclass has created type-specific widgets.
     * Subclasses must call this at the end of their constructor.
     */
    protected final void mountLayout()
    {
        this.envelopeRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_ENVELOPE, this.envelope);
        this.scopeRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE, this.scopeButton);
        this.add(this.enabled, this.envelopeRow, this.scopeRow);
        this.addTypeControls();
        /* Mask / type / limbs are mounted by {@link #remountFilterChrome(boolean)}. */
        this.remountFilterChrome(false);
    }

    /**
     * Type-specific rows go between component mask and the limb tree.
     * Prefer {@link #addTypeControl(UIElement)} so common-chrome mode can hide them.
     */
    protected void addTypeControls()
    {
    }

    protected final void addTypeControl(UIElement element)
    {
        if (element == null)
        {
            return;
        }

        this.typeControlElements.add(element);
    }

    /**
     * Parent multi-track inspector: common mask/scope/limbs only (no amount/speed rows).
     */
    public void setCommonChromeOnly(boolean commonChromeOnly)
    {
        this.commonChromeOnly = commonChromeOnly;

        boolean replay = this.modifier != null
            && this.modifier.targetFilter.getScope() == ModifierScope.REPLAY;
        boolean wantLimb = !replay
            && this.modifier != null
            && this.readScopeLimbWeight() > this.readScopeFormWeight();

        this.remountFilterChrome(wantLimb, replay);
        this.relayoutInspector();
    }

    /**
     * Canonical column order (always remounted — never leave limbs above T/R/S/P):
     * enabled → envelope → scope → [mask | add-binding] → type rows → limbs.
     */
    private void remountFilterChrome(boolean wantLimb)
    {
        boolean replay = this.modifier != null
            && this.modifier.targetFilter.getScope() == ModifierScope.REPLAY;

        this.remountFilterChrome(wantLimb && !replay, replay);
    }

    private void remountFilterChrome(boolean wantLimb, boolean replay)
    {
        this.componentMask.removeFromParent();
        this.addReplayBinding.removeFromParent();
        this.replayBindings.removeFromParent();

        for (UIElement element : this.typeControlElements)
        {
            element.removeFromParent();
        }

        this.removeLimbChrome();

        if (this.scopeRow == null || this.scopeRow.getParent() != this)
        {
            return;
        }

        UIElement after = this.scopeRow;

        if (replay)
        {
            this.addAfter(after, this.addReplayBinding);
            this.addReplayBinding.setVisible(true);
            this.addReplayBinding.setEnabled(true);
            /* Film: sheet list (+ optional click-pick). Form PROPERTIES: value list. */
            this.addReplayBinding.label = this.trackPickInteraction != null || this.replaySheetCandidates != null
                ? UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK
                : UIKeys.FORMS_EDITORS_MODIFIERS_VALUE_PICK;
            after = this.addReplayBinding;
            this.replayBindings.bind(this.modifier, this.form, this.animatableSink);
            this.addAfter(after, this.replayBindings);
            after = this.replayBindings;
        }
        else
        {
            this.addAfter(after, this.componentMask);
            after = this.componentMask;
            this.addReplayBinding.setVisible(false);
            this.replayBindings.clearBindings();
        }

        if (!this.commonChromeOnly)
        {
            for (UIElement element : this.typeControlElements)
            {
                element.setVisible(true);
                this.addAfter(after, element);
                after = element;
            }
        }
        else
        {
            for (UIElement element : this.typeControlElements)
            {
                element.setVisible(false);
            }
        }

        if (wantLimb)
        {
            this.addAfter(after, this.limbsLabel);
            this.addAfter(this.limbsLabel, this.bones);
            this.limbsLabel.setVisible(true);
            this.bones.setVisible(true);
            this.mountLimbWeightRow();
        }
    }

    /**
     * Re-read timeline-bound mask/scope/type fields at the sink's current tick
     * without remounting the panel (playhead / selection sync).
     */
    public void resyncTimelineChrome()
    {
        if (this.modifier == null || this.animatableSink == null)
        {
            return;
        }

        if (this.animatableSink.isEditing())
        {
            return;
        }

        float wForm = this.readScopeFormWeight();
        float wLimb = this.readScopeLimbWeight();
        boolean replay = this.modifier.targetFilter.getScope() == ModifierScope.REPLAY;
        boolean wantLimb = !replay && wLimb > wForm;
        boolean hasLimb = this.limbsLabel.getParent() == this;
        boolean hasReplayAdd = this.addReplayBinding.getParent() == this;

        this.scopeButton.label = this.scopeLabel(wForm, wLimb);

        if (wantLimb != hasLimb || replay != hasReplayAdd)
        {
            this.suppressTargetSync = true;

            try
            {
                this.refreshScopeChrome();
            }
            finally
            {
                this.suppressTargetSync = false;
            }
        }
        else
        {
            /* Value-only sync while dragging keys — remount/relayout every tick
             * re-wraps ChildResizers and opens vertical gaps between rows. */
            if (!replay)
            {
                this.componentMask.refreshToggleStates();
            }

            if (wantLimb)
            {
                this.applySinkBoneChecks();
                this.refreshLimbWeightChrome();
            }
        }

        this.enabled.setValue(this.readEnabled());
        this.envelope.setValue(this.readEnvelope());
        this.fillTypeFields();
    }

    public Modifier getModifier()
    {
        return this.modifier;
    }

    private boolean readEnabled()
    {
        if (this.modifier == null)
        {
            return true;
        }

        if (this.animatableSink != null)
        {
            return this.animatableSink.readBoolean("enabled", this.modifier.enabled.get());
        }

        return this.modifier.enabled.get();
    }

    private float readEnvelope()
    {
        if (this.modifier == null)
        {
            return 1F;
        }

        if (this.animatableSink != null)
        {
            return this.animatableSink.readFloat("envelope", this.modifier.envelope.get());
        }

        return this.modifier.envelope.get();
    }

    public void setForm(Form form)
    {
        this.form = form;
        this.limbNavPath = null;
    }

    /**
     * Timeline hosts set this so animatable type fields write keyframes.
     * Form editor leaves it {@code null}.
     */
    public void setAnimatableSink(ModifierAnimatableSink sink)
    {
        this.animatableSink = sink;
    }

    /**
     * Film Modifiers timeline wires the shared pick interaction + undo marker.
     */
    public void setTrackPickInteraction(ModifierTrackPickInteraction interaction, Runnable markUndoUnmergeable)
    {
        this.setTrackPickInteraction(interaction, markUndoUnmergeable, null);
    }

    /**
     * @param sheetCandidates film overlayable sheets for the list picker; {@code null}
     *                        falls back to click-to-pick only (or form value picker)
     */
    public void setTrackPickInteraction(
        ModifierTrackPickInteraction interaction,
        Runnable markUndoUnmergeable,
        Supplier<Map<String, UIKeyframeSheet>> sheetCandidates
    )
    {
        this.trackPickInteraction = interaction;
        this.markUndoUnmergeable = markUndoUnmergeable;
        this.replaySheetCandidates = sheetCandidates;
        this.replayBindings.setMarkUndoUnmergeable(markUndoUnmergeable);
    }

    /**
     * Batch trackpad drags through {@link ModifierAnimatableSink#beginEdit()} /
     * {@link ModifierAnimatableSink#endEdit()} when a timeline sink is mounted.
     */
    protected final void wireAnimatableTrackpad(UITrackpad trackpad)
    {
        if (trackpad == null)
        {
            return;
        }

        trackpad.getEvents().register(UITrackpadDragStartEvent.class, (e) ->
        {
            if (this.animatableSink != null)
            {
                this.animatableSink.beginEdit();
            }
        });
        trackpad.getEvents().register(UITrackpadDragEndEvent.class, (e) ->
        {
            if (this.animatableSink != null)
            {
                this.animatableSink.endEdit();
            }
        });
    }

    public void fill(Modifier modifier)
    {
        String nextId = modifier == null ? "" : modifier.instanceId.get();

        if (!nextId.equals(this.boundInstanceId))
        {
            this.bones.clearFocus();
            this.boundInstanceId = nextId;
        }

        this.modifier = modifier;
        this.limbNavPath = null;
        this.suppressTargetSync = true;

        try
        {
            this.enabled.setValue(this.readEnabled());
            this.envelope.setValue(this.readEnvelope());
            this.refreshScopeChrome();
            this.fillTypeFields();
        }
        finally
        {
            this.suppressTargetSync = false;
        }
    }

    protected abstract void fillTypeFields();

    private void cycleScope()
    {
        if (this.modifier == null)
        {
            return;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(this.modifier.getType());
        List<ModifierScope> supported = type == null
            ? List.of(ModifierScope.FORM, ModifierScope.LIMB)
            : type.getSupportedScopes();

        if (supported == null || supported.isEmpty())
        {
            return;
        }

        ModifierScope current = this.effectiveScope();
        int index = supported.indexOf(current);
        ModifierScope next = supported.get((index + 1) % supported.size());

        this.applyScope(next);
        this.limbNavPath = null;
        this.refreshScopeChrome();
    }

    private ModifierScope effectiveScope()
    {
        if (this.modifier == null)
        {
            return ModifierScope.FORM;
        }

        if (this.modifier.targetFilter.getScope() == ModifierScope.REPLAY)
        {
            return ModifierScope.REPLAY;
        }

        float wForm = this.readScopeFormWeight();
        float wLimb = this.readScopeLimbWeight();

        return wLimb > wForm ? ModifierScope.LIMB : ModifierScope.FORM;
    }

    /**
     * Persists scope Value (undoable) and Form/Limb MTI weights when keyed.
     * Entering {@link ModifierScope#REPLAY} zeroes form/limb strengths.
     */
    private void applyScope(ModifierScope next)
    {
        if (this.modifier == null || next == null)
        {
            return;
        }

        if (this.markUndoUnmergeable != null)
        {
            this.markUndoUnmergeable.run();
        }

        if (next == ModifierScope.REPLAY)
        {
            this.modifier.targetFilter.scope.set(ModifierScope.REPLAY.id);

            if (this.animatableSink != null)
            {
                this.animatableSink.beginEdit();

                try
                {
                    this.animatableSink.writeFloat("scope/" + ModifierKeyframePaths.SCOPE_FORM, 0F);
                    this.animatableSink.writeFloat("scope/" + ModifierKeyframePaths.SCOPE_LIMB, 0F);
                }
                finally
                {
                    this.animatableSink.endEdit();
                }
            }

            return;
        }

        /* Leave Replay (or stay Form/Limb): persist structural scope as FORM/LIMB. */
        this.modifier.targetFilter.scope.set(next.id);

        if (this.animatableSink != null)
        {
            this.animatableSink.beginEdit();

            try
            {
                if (next == ModifierScope.LIMB)
                {
                    this.animatableSink.writeFloat("scope/" + ModifierKeyframePaths.SCOPE_FORM, 0F);
                    this.animatableSink.writeFloat("scope/" + ModifierKeyframePaths.SCOPE_LIMB, 1F);
                }
                else
                {
                    this.animatableSink.writeFloat("scope/" + ModifierKeyframePaths.SCOPE_FORM, 1F);
                    this.animatableSink.writeFloat("scope/" + ModifierKeyframePaths.SCOPE_LIMB, 0F);
                }
            }
            finally
            {
                this.animatableSink.endEdit();
            }
        }
    }

    private void beginAddBinding()
    {
        if (this.modifier == null
            || this.modifier.targetFilter.getScope() != ModifierScope.REPLAY)
        {
            return;
        }

        /* Film: open sheet list immediately (Channels tab is often hidden). */
        if (this.replaySheetCandidates != null)
        {
            this.openReplaySheetPicker();

            return;
        }

        if (this.trackPickInteraction != null)
        {
            this.trackPickInteraction.begin(
                this.modifier,
                (binding) -> this.refreshScopeChrome(),
                this.markUndoUnmergeable,
                null
            );
            this.refreshScopeChrome();

            return;
        }

        this.openFormValuePicker();
    }

    /**
     * Film Replay: list overlayable channel / property / pose sheets from the
     * active replay. Also arms click-to-pick when the Channels dope sheet is visible.
     */
    private void openReplaySheetPicker()
    {
        if (this.modifier == null || this.replaySheetCandidates == null)
        {
            return;
        }

        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        Map<String, UIKeyframeSheet> byId = this.replaySheetCandidates.get();

        if (byId == null)
        {
            byId = Map.of();
        }

        this.pendingSheetCandidates = byId.isEmpty() ? Map.of() : new LinkedHashMap<>(byId);

        if (this.pendingSheetCandidates.isEmpty())
        {
            context.notifyError(UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK_HINT);

            return;
        }

        if (this.trackPickInteraction != null)
        {
            this.trackPickInteraction.begin(
                this.modifier,
                (binding) -> this.refreshScopeChrome(),
                this.markUndoUnmergeable,
                null
            );
        }

        UIListOverlayPanel panel = new UIListOverlayPanel(
            UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK,
            this::acceptReplaySheetId
        );

        panel.addValues(this.pendingSheetCandidates.keySet());
        UIOverlay.addOverlay(context, panel, 280, 0.55F);
    }

    private void acceptReplaySheetId(String sheetId)
    {
        if (this.modifier == null || sheetId == null || sheetId.isEmpty())
        {
            return;
        }

        UIKeyframeSheet sheet = this.pendingSheetCandidates.get(sheetId);
        ModifierReplayBinding binding = ModifierReplayBindingFromSheet.create(sheet);

        if (binding == null)
        {
            return;
        }

        if (this.trackPickInteraction != null && this.trackPickInteraction.isActive())
        {
            this.trackPickInteraction.cancel();
        }

        if (this.markUndoUnmergeable != null)
        {
            this.markUndoUnmergeable.run();
        }

        this.modifier.replayBindings.addBinding(binding);
        this.pendingSheetCandidates = Map.of();
        this.refreshScopeChrome();
    }

    /**
     * Form-editor PROPERTIES: pick an overlayable Value path and append a binding.
     */
    private void openFormValuePicker()
    {
        if (this.form == null || this.modifier == null)
        {
            return;
        }

        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        List<String> paths = ModifierFormPropertyCandidates.collect(this.form);

        if (paths.isEmpty())
        {
            context.notifyError(UIKeys.FORMS_EDITORS_MODIFIERS_VALUE_PICK_EMPTY);

            return;
        }

        UIListOverlayPanel panel = new UIListOverlayPanel(
            UIKeys.FORMS_EDITORS_MODIFIERS_VALUE_PICK_TITLE,
            this::acceptFormValuePath
        );

        panel.addValues(paths);
        UIOverlay.addOverlay(context, panel, 240, 0.5F);
    }

    private void acceptFormValuePath(String path)
    {
        if (this.modifier == null || path == null || path.isEmpty())
        {
            return;
        }

        ModifierReplayBinding binding = ModifierReplayBindingFromFormValue.create(this.form, path);

        if (binding == null)
        {
            return;
        }

        if (this.markUndoUnmergeable != null)
        {
            this.markUndoUnmergeable.run();
        }

        this.modifier.replayBindings.addBinding(binding);
        this.refreshScopeChrome();
    }

    private void writeTargets(List<String> selected)
    {
        if (this.modifier == null || this.suppressTargetSync)
        {
            return;
        }

        Set<String> visible = ModifierLimbTreeFiller.visibleTargetIds(this.bones);

        if (this.animatableSink != null)
        {
            this.writeKeyedTargets(visible, selected);

            return;
        }

        Set<String> merged = ModifierLimbTreeFiller.mergeTargets(
            this.modifier.targetFilter.targets.get(),
            visible,
            selected
        );

        this.modifier.targetFilter.targets.set(merged);
    }

    /**
     * Timeline: for bones whose check state changed (threshold 0.5), either
     * insert weight {@code 1} or clear the {@code targets/*} channel (so the
     * Miembros track drops when empty). Batched as one undo step.
     */
    private void writeKeyedTargets(Set<String> visible, List<String> selected)
    {
        Set<String> selectedSet = selected == null
            ? Collections.emptySet()
            : new HashSet<>(selected);
        Set<String> formTargets = this.modifier.targetFilter.targets.get();
        boolean started = false;

        try
        {
            for (String id : visible)
            {
                if (id == null || id.isEmpty() || ModifierLimbPaths.isBack(id))
                {
                    continue;
                }

                boolean wantOn = selectedSet.contains(id);
                boolean wasOn = this.readTargetWeight(id, formTargets) >= ModifierTargetWeights.ON_THRESHOLD;

                if (wantOn == wasOn)
                {
                    continue;
                }

                if (!started)
                {
                    this.animatableSink.beginEdit();
                    started = true;
                }

                if (wantOn)
                {
                    this.animatableSink.writeFloat("targets/" + id, 1F);
                }
                else
                {
                    this.animatableSink.clearFloatChannel("targets/" + id);
                }
            }
        }
        finally
        {
            if (started)
            {
                this.animatableSink.endEdit();
            }
        }
    }

    private void refreshScopeChrome()
    {
        if (this.modifier == null)
        {
            return;
        }

        float wForm = this.readScopeFormWeight();
        float wLimb = this.readScopeLimbWeight();
        boolean replay = this.modifier.targetFilter.getScope() == ModifierScope.REPLAY;
        /* Match scope label: limb tree only when Limb is dominant (not mid-fade ε). */
        boolean wantLimb = !replay && wLimb > wForm;

        this.scopeButton.label = this.scopeLabel(wForm, wLimb);

        if (!wantLimb)
        {
            this.limbNavPath = null;
            this.bones.clear();
            this.bones.clearNavChrome();
        }

        this.remountFilterChrome(wantLimb, replay);

        if (replay)
        {
            this.componentMask.setVisible(false);
        }
        else
        {
            this.componentMask.setVisible(true);
            this.refreshComponentMask(this.maskOptionsScope(wForm, wLimb));
        }

        if (wantLimb)
        {
            this.fillBoneTree();
        }

        this.relayoutInspector();
    }

    private float readScopeFormWeight()
    {
        if (this.modifier == null)
        {
            return 1F;
        }

        if (this.animatableSink != null)
        {
            float fallback = ModifierScopeWeights.fallbackFormWeight(
                this.animatableSink.getMaps(),
                this.modifier.instanceId.get(),
                this.modifier.targetFilter
            );

            return this.animatableSink.readFloat("scope/" + ModifierKeyframePaths.SCOPE_FORM, fallback);
        }

        return ModifierScopeWeights.defaultFormWeight(this.modifier.targetFilter);
    }

    private float readScopeLimbWeight()
    {
        if (this.modifier == null)
        {
            return 0F;
        }

        if (this.animatableSink != null)
        {
            float fallback = ModifierScopeWeights.fallbackLimbWeight(
                this.animatableSink.getMaps(),
                this.modifier.instanceId.get(),
                this.modifier.targetFilter
            );

            return this.animatableSink.readFloat("scope/" + ModifierKeyframePaths.SCOPE_LIMB, fallback);
        }

        return ModifierScopeWeights.defaultLimbWeight(this.modifier.targetFilter);
    }

    private ModifierScope maskOptionsScope(float wForm, float wLimb)
    {
        return wLimb > wForm ? ModifierScope.LIMB : ModifierScope.FORM;
    }

    private void removeLimbChrome()
    {
        this.limbsLabel.removeFromParent();
        this.bones.removeFromParent();
        this.limbWeightRow.removeFromParent();
    }

    private void mountLimbWeightRow()
    {
        this.limbWeightRow.removeFromParent();

        if (!this.shouldOfferCompactLimbWeight() || this.bones.getParent() != this)
        {
            this.limbWeightRow.setVisible(false);

            return;
        }

        this.addAfter(this.bones, this.limbWeightRow);
        this.refreshLimbWeightChrome();
    }

    /**
     * Compact bank + companion-tracks setting: playhead weight for the focused
     * checked limb. Expanded mode uses Miembros companion tracks instead.
     */
    private boolean shouldOfferCompactLimbWeight()
    {
        if (this.animatableSink == null || this.modifier == null)
        {
            return false;
        }

        if (BBSSettings.modifiersShowCompanionTracks == null
            || !BBSSettings.modifiersShowCompanionTracks.get())
        {
            return false;
        }

        ModifierKeyframeMaps maps = this.animatableSink.getMaps();

        if (maps == null)
        {
            return false;
        }

        return maps.getActiveBank(this.modifier.instanceId.get()) == ModifierKeyframeBank.COMPACT;
    }

    private void refreshLimbWeightChrome()
    {
        if (this.limbWeightRow == null)
        {
            return;
        }

        boolean offer = this.shouldOfferCompactLimbWeight()
            && this.bones.getParent() == this;
        String focus = this.bones.getFocusedId();
        boolean checked = offer && !focus.isEmpty() && this.isLimbChecked(focus);

        if (offer && this.limbWeightRow.getParent() != this && this.bones.getParent() == this)
        {
            this.addAfter(this.bones, this.limbWeightRow);
        }

        if (!offer && this.limbWeightRow.getParent() == this)
        {
            this.limbWeightRow.removeFromParent();
            this.relayoutInspector();
        }

        boolean wasVisible = this.limbWeightRow.isVisible();

        this.limbWeightRow.setVisible(checked);

        if (wasVisible != checked)
        {
            this.relayoutInspector();
        }

        if (!checked)
        {
            return;
        }

        Set<String> formTargets = this.modifier == null
            ? Collections.emptySet()
            : this.modifier.targetFilter.targets.get();
        float weight = this.readTargetWeight(focus, formTargets);

        this.suppressLimbWeightSync = true;

        try
        {
            this.limbWeight.setValue(weight);
        }
        finally
        {
            this.suppressLimbWeightSync = false;
        }
    }

    private boolean isLimbChecked(String limbPath)
    {
        if (limbPath == null || limbPath.isEmpty())
        {
            return false;
        }

        for (String id : this.bones.getCurrent())
        {
            if (limbPath.equals(id))
            {
                return true;
            }
        }

        return false;
    }

    private void writeFocusedLimbWeight(float value)
    {
        if (this.suppressLimbWeightSync || this.animatableSink == null || this.modifier == null)
        {
            return;
        }

        String focus = this.bones.getFocusedId();

        if (focus.isEmpty() || !this.isLimbChecked(focus))
        {
            return;
        }

        this.animatableSink.writeFloat("targets/" + focus, value);
    }

    /**
     * Column + outer scroll (keyframe side panel) need a full resize pass after
     * scope-driven add/remove, or toggles vanish and gaps remain.
     */
    private void relayoutInspector()
    {
        this.resize();

        UIElement node = this.getParent();
        int depth = 0;

        while (node != null && depth < 5)
        {
            node.resize();
            node = node.getParent();
            depth += 1;
        }
    }

    private void refreshComponentMask(ModifierScope scope)
    {
        IModifierType type = ModifierRegistry.INSTANCE.get(this.modifier.getType());
        List<String> options = type == null ? List.of() : type.getComponentMaskOptions(scope);
        List<String> defaults = type == null ? List.of() : type.getDefaultComponentMask();

        if (options.isEmpty())
        {
            this.componentMask.clearMask();
            /* Keep out of the column so layout does not reserve an empty band. */
            this.componentMask.removeFromParent();
        }
        else
        {
            if (this.componentMask.getParent() != this && this.scopeRow != null && this.scopeRow.getParent() == this)
            {
                this.addAfter(this.scopeRow, this.componentMask);
            }

            this.componentMask.setVisible(true);
            this.componentMask.bind(this.modifier, options, defaults, this.animatableSink);
        }
    }

    private void fillBoneTree()
    {
        if (this.limbNavPath != null && ModifierLimbPaths.isLimbPath(this.limbNavPath))
        {
            this.fillLimbSubtree(this.limbNavPath);
        }
        else
        {
            this.fillLimbRoot();
        }
    }

    private void fillLimbRoot()
    {
        boolean previous = this.suppressTargetSync;

        this.suppressTargetSync = true;
        this.limbNavPath = null;

        try
        {
            Set<String> targets = this.modifier == null
                ? Collections.emptySet()
                : this.modifier.targetFilter.targets.get();

            if (this.form instanceof ModelForm modelForm)
            {
                ModelInstance instance = ModelFormRenderer.getModel(modelForm);

                if (instance != null && instance.model != null)
                {
                    ModifierLimbTreeFiller.fillRoot(
                        this.bones,
                        this.form,
                        instance.model,
                        instance.getEffectiveDisabledBones(),
                        targets,
                        this::drillIntoLimb
                    );
                    this.applySinkBoneChecks();

                    return;
                }
            }

            ModifierLimbTreeFiller.fillRoot(
                this.bones,
                this.form,
                null,
                targets,
                this::drillIntoLimb
            );
            this.applySinkBoneChecks();
        }
        finally
        {
            this.suppressTargetSync = previous;
        }
    }

    private void fillLimbSubtree(String limbPath)
    {
        boolean previous = this.suppressTargetSync;

        this.suppressTargetSync = true;
        this.limbNavPath = limbPath;

        try
        {
            Set<String> targets = this.modifier == null
                ? Collections.emptySet()
                : this.modifier.targetFilter.targets.get();

            ModifierLimbTreeFiller.fillSubtree(
                this.bones,
                this.form,
                limbPath,
                targets,
                this::navigateBack
            );
            this.applySinkBoneChecks();
        }
        finally
        {
            this.suppressTargetSync = previous;
        }
    }

    /**
     * Timeline: checkbox state follows keyed {@code targets/*} weights (threshold
     * 0.5). Form editor uses instance set from {@link ModifierLimbTreeFiller}.
     */
    private void applySinkBoneChecks()
    {
        if (this.animatableSink == null || this.modifier == null)
        {
            return;
        }

        Set<String> formTargets = this.modifier.targetFilter.targets.get();
        List<String> checked = new ArrayList<>();

        for (String id : ModifierLimbTreeFiller.visibleTargetIds(this.bones))
        {
            if (this.readTargetWeight(id, formTargets) >= ModifierTargetWeights.ON_THRESHOLD)
            {
                checked.add(id);
            }
        }

        boolean previous = this.suppressTargetSync;

        this.suppressTargetSync = true;

        try
        {
            this.bones.setCurrent(checked);
        }
        finally
        {
            this.suppressTargetSync = previous;
        }

        this.refreshLimbWeightChrome();
    }

    private float readTargetWeight(String limbPath, Set<String> formTargets)
    {
        float formDefault = ModifierTargetWeights.formDefaultWeight(formTargets, limbPath);

        if (this.animatableSink == null)
        {
            return formDefault;
        }

        return this.animatableSink.readFloat("targets/" + limbPath, formDefault);
    }

    private void drillIntoLimb(String limbPath)
    {
        if (limbPath == null || !ModifierLimbPaths.isLimbPath(limbPath))
        {
            return;
        }

        this.fillLimbSubtree(limbPath);
    }

    private void navigateBack()
    {
        this.fillLimbRoot();
    }

    /**
     * Scope chrome: Replay/Properties, or Form/Limb (dominant). Never a mixed label.
     */
    private IKey scopeLabel(float wForm, float wLimb)
    {
        if (this.modifier != null && this.modifier.targetFilter.getScope() == ModifierScope.REPLAY)
        {
            return this.animatableSink != null
                ? UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_REPLAY
                : UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_PROPERTIES;
        }

        if (wLimb > wForm)
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_LIMB;
        }

        return UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_FORM;
    }
}
