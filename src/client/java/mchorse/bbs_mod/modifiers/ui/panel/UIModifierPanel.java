package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.interaction.InstancePickState;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierBindingChrome;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerRole;
import mchorse.bbs_mod.modifiers.types.variables.RuleReach;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierReplayBindingPickLauncher;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickInteraction;
import mchorse.bbs_mod.modifiers.ui.limb.UIModifierLimbSelector;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragEndEvent;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragStartEvent;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.values.UIValues;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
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
    /** Says that the form (or the form picked in the Limb tree) does not show this modifier; out of the column when it does. */
    final UIText formNotice = new UIText().color(Colors.ORANGE, true);
    public final UIModifierComponentMaskSection componentMask;
    public final UISection limbSection;
    public final UIBoneTreeList bones;
    public final UIModifierLimbSelector limbSelector;
    public final UITrackpad limbWeight;
    public final UIButton addReplayBinding;
    public final UIModifierReplayBindingsSection replayBindings;

    /** The render layers: the first section of the inspector, shown only by the types that draw or repaint. */
    private final UIModifierRenderLayersSection renderLayers = new UIModifierRenderLayersSection(this::relayoutInspector);
    private boolean hasRenderLayers;
    private boolean hasActorGate;

    protected Form form;
    protected Modifier modifier;
    /** Non-null when mounted from film/state Modifiers timeline (keys, not form defaults). */
    protected ModifierAnimatableSink animatableSink;
    /** Film Replay track-pick session; null in form editor (PROPERTIES picker is R4). */
    protected ModifierTrackPickInteraction trackPickInteraction;
    /** The mode that chooses modifier instances on the timeline, or {@code null} where there is no timeline. */
    protected InstancePickState instancePick;
    /** Film Add-binding wizard launcher. */
    protected ModifierReplayBindingPickLauncher bindingPickLauncher;
    /** Marks film undo unmergeable around structural binding writes. */
    protected Runnable markUndoUnmergeable;

    final ModifierPanelLimbChrome limbChrome;
    final ModifierPanelScopeChrome scopeChrome;

    private Supplier<List<Modifier>> hostModifiers = List::of;
    /** Changes several modifiers of the host at once; {@code null} where nobody can. */
    protected ModifierStackEditor stackEditor;
    boolean suppressTargetSync;
    boolean commonChromeOnly;
    final List<UIElement> typeControlElements = new ArrayList<>();
    /* Colours of the keyed expressions shown in the trackpads; one per panel (it is not thread-safe, the UI thread only) */
    private final ModifierFormulaHighlighter formulaHighlighter = new ModifierFormulaHighlighter();
    /* The sections that hold keyed parameters, marked in a timeline */
    private final ModifierKeyMarkers keyMarkers = new ModifierKeyMarkers();
    /** Stable header rows so filter chrome can be remounted in canonical order. */
    UIElement envelopeRow;
    UIElement scopeRow;
    /** Scope Form of a type that can reach the body parts: the option that includes them. */
    final UIToggle includeBodyParts;
    /** Compact-only limb weight row under the bone tree. */
    UIElement limbWeightRow;
    /* Timeline track stored in a nested body-part form: root form and the owner's id path. */
    Form ownerRoot;
    String ownerPath = "";
    /** Last bound modifier instance — focus resets when this changes. */
    private String boundInstanceId = "";
    /** The scroll of the inspector to put back after a change of the bone tree, which must not move it. */
    private double pendingScroll = Double.NaN;
    private int pendingScrollFrames;

    protected UIModifierPanel()
    {
        this.limbChrome = new ModifierPanelLimbChrome(this);
        this.scopeChrome = new ModifierPanelScopeChrome(this);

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
        this.wireAnimatableTrackpad(this.envelope, "envelope");

        this.scopeButton = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_FORM, (b) -> this.scopeChrome.cycleScope());
        this.includeBodyParts = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_INCLUDE_BODY_PARTS, true, (b) ->
        {
            if (this.modifier != null && !this.suppressTargetSync)
            {
                this.modifier.targetFilter.includeBodyParts.set(b.getValue());
            }
        });
        this.includeBodyParts.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_INCLUDE_BODY_PARTS_TOOLTIP);
        this.componentMask = new UIModifierComponentMaskSection();
        this.addReplayBinding = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK, (b) -> this.scopeChrome.beginAddBinding());
        this.replayBindings = new UIModifierReplayBindingsSection();

        this.bones = new UIBoneTreeList((selected) -> this.keepScroll(() ->
        {
            this.limbChrome.writeTargets(selected);
            this.limbChrome.refreshLimbWeightChrome();
            this.onLimbSelectionChanged();
        }));
        this.bones.checks();
        this.bones.rowFocus((id) -> this.keepScroll(() ->
        {
            this.limbChrome.refreshLimbWeightChrome();
            this.onLimbSelectionChanged();
        }));
        this.bones.background();
        this.bones.context(this.limbChrome::fillBoneContextMenu);
        this.limbSelector = new UIModifierLimbSelector(
            this.bones, UIStringList.DEFAULT_HEIGHT * BONE_ROWS, this.limbChrome::onLimbNodeSelected, this.limbChrome.createActions()
        );

        this.limbSection = UIModifierSections.section("limbs", UIKeys.FORMS_EDITORS_MODIFIERS_LIMBS, true, this.limbSelector);

        this.limbWeight = new UITrackpad((v) -> this.limbChrome.writeFocusedLimbWeight(v.floatValue()));
        this.limbWeight.limit(0D, 1D);
        this.wireAnimatableTrackpad(this.limbWeight, () ->
        {
            String focus = this.bones.getFocusedId();

            return focus.isEmpty() || !this.isLimbChecked(focus) ? "" : "targets/" + focus;
        });
        this.limbWeightRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_WEIGHT, this.limbWeight);

        this.column(4).vertical().stretch();
    }

    /**
     * Builds the column after the subclass has created type-specific widgets.
     * Subclasses must call this at the end of their constructor.
     */
    protected final void mountLayout()
    {
        this.limbSection.title(this.limbSectionTitle());
        this.envelopeRow = UI.labelRow(this.envelopeLabel(), this.envelope);
        this.scopeRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE, this.scopeButton);

        if (this.usesTargetChrome())
        {
            this.add(this.enabled, this.envelopeRow, this.scopeRow);
        }
        else
        {
            this.add(this.enabled);
        }

        this.addTypeControls();
        this.remountFilterChrome(false);
    }

    /**
     * Type-specific rows go between component mask and the limb tree.
     * Prefer {@link #addTypeControl(UIElement)} so common-chrome mode can hide them.
     */
    protected void addTypeControls()
    {}

    /** What the type calls its strength. */
    protected IKey envelopeLabel()
    {
        return UIKeys.FORMS_EDITORS_MODIFIERS_ENVELOPE;
    }

    /**
     * Whether the envelope, scope, mask and limb rows apply to this type.
     */
    protected boolean usesTargetChrome()
    {
        return true;
    }

    /**
     * Whether a type control (a section given to {@link #addTypeControl(UIElement)}) is mounted: a panel leaves out the
     * sections its stored mode does not use, and calls {@link #remountTypeControls()} when that changes.
     */
    protected boolean showsTypeControl(UIElement element)
    {
        return true;
    }

    /** Mounts the type controls again after {@link #showsTypeControl(UIElement)} changed, keeping the scroll. */
    protected final void remountTypeControls()
    {
        this.keepScroll(() ->
        {
            ModifierScope scope = this.modifier == null ? null : this.scopeChrome.displayedScope();
            boolean channelOverlay = scope != null && scope.isChannelOverlay();

            this.remountFilterChrome(scope == ModifierScope.LIMB, channelOverlay);
            this.relayoutInspector();
        });
    }

    /** A button that picks an image, with an X beside it that takes the image off. */
    protected static UIElement imageRow(UIButton pick, Runnable clear)
    {
        UIElement row = new UIElement().h(20);
        UIIcon remove = new UIIcon(Icons.CLOSE, (b) -> clear.run());

        remove.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_CLEAR_TEXTURE);
        pick.relative(row).xy(0, 0).w(1F, -22).h(20);
        remove.relative(row).x(1F, -20).y(0).wh(20, 20);
        row.add(pick, remove);

        return row;
    }

    /**
     * Tells the key markers which parameters a keyed control writes (toggles, colors, choices: the trackpads wired with
     * {@link #wireAnimatableTrackpad(UITrackpad, String)} are known already), so its section shows when they have keys.
     */
    protected final <T extends UIElement> T keyedParams(T control, String... params)
    {
        List<String> list = List.of(params);

        this.keyMarkers.register(control, () -> list);

        return control;
    }

    protected final void addTypeControl(UIElement element)
    {
        if (element == null)
        {
            return;
        }

        this.typeControlElements.add(element);
    }

    private void syncEnvelopeRow()
    {
        if (this.envelopeRow == null || this.modifier == null || !this.usesTargetChrome())
        {
            return;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(this.modifier.getType());
        boolean show = type != null && type.supportsEnvelope();
        boolean mounted = this.envelopeRow.getParent() == this;

        if (show == mounted)
        {
            return;
        }

        if (show)
        {
            this.addAfter(this.enabled, this.envelopeRow);
        }
        else
        {
            this.envelopeRow.removeFromParent();
        }
    }

    private void syncRenderLayers()
    {
        IModifierType type = this.modifier == null ? null : ModifierRegistry.INSTANCE.get(this.modifier.getType());
        RenderLayerRole role = type == null ? RenderLayerRole.NONE : type.getRenderLayerRole();

        this.renderLayers.bind(this.modifier, role, this::hostModifiers);
        this.hasRenderLayers = this.modifier != null && role.hasSection();
    }

    private void syncActorGate()
    {
        IModifierType type = this.modifier == null ? null : ModifierRegistry.INSTANCE.get(this.modifier.getType());

        this.hasActorGate = type != null && type.supportsActorGate();
    }

    /** Whether the header shows the option to do nothing on actors: the type declares it. */
    public boolean hasActorGate()
    {
        return this.hasActorGate;
    }

    /** The icons the header shows besides the common ones. */
    final List<ModifierHeaderAction> headerActions()
    {
        return this.modifier == null || this.commonChromeOnly ? List.of() : this.createHeaderActions();
    }

    /** Icons of the type for the header, from left to right. They are asked for once, when the panel is filled and knows its editor. */
    protected List<ModifierHeaderAction> createHeaderActions()
    {
        return List.of();
    }

    public boolean hasRenderLayers()
    {
        return this.hasRenderLayers;
    }

    public UIModifierRenderLayersSection getRenderLayers()
    {
        return this.renderLayers;
    }

    /**
     * Parent multi-track inspector: common mask/scope/limbs only (no amount/speed rows).
     */
    public void setCommonChromeOnly(boolean commonChromeOnly)
    {
        this.commonChromeOnly = commonChromeOnly;

        ModifierScope scope = this.modifier == null ? null : this.scopeChrome.displayedScope();
        boolean channelOverlay = scope != null && scope.isChannelOverlay();
        boolean wantLimb = scope == ModifierScope.LIMB;

        this.remountFilterChrome(wantLimb, channelOverlay);
        this.relayoutInspector();
    }

    private void remountFilterChrome(boolean wantLimb)
    {
        ModifierScope scope = this.modifier == null ? null : this.scopeChrome.displayedScope();
        boolean channelOverlay = scope != null && scope.isChannelOverlay();

        this.remountFilterChrome(wantLimb && !channelOverlay, channelOverlay);
    }

    void remountFilterChrome(boolean wantLimb, boolean channelOverlay)
    {
        this.scopeChrome.remountFilterChrome(wantLimb, channelOverlay);
    }

    protected boolean listsBones()
    {
        return true;
    }

    private UIScrollView scrollOwner()
    {
        for (UIElement node = this.getParent(); node != null; node = node.getParent())
        {
            if (node instanceof UIScrollView view)
            {
                return view;
            }
        }

        return null;
    }

    void keepScroll(Runnable change)
    {
        UIScrollView view = this.scrollOwner();
        double before = view == null ? Double.NaN : view.scroll.getScroll();

        change.run();

        if (view != null)
        {
            view.scroll.setScroll(before);
            this.pendingScroll = before;
            this.pendingScrollFrames = 6;
        }
    }

    @Override
    public void render(UIContext context)
    {
        this.keyMarkers.update(this, this.animatableSink);

        if (!Double.isNaN(this.pendingScroll))
        {
            UIScrollView view = this.scrollOwner();

            if (view != null)
            {
                view.scroll.setScroll(this.pendingScroll);
            }

            this.pendingScrollFrames -= 1;

            if (this.pendingScrollFrames <= 0)
            {
                this.pendingScroll = Double.NaN;
            }
        }

        super.render(context);

        this.keyMarkers.reveal(this.scrollOwner());
    }

    protected final Form selectedLimbForm()
    {
        return this.limbChrome.selectedLimbForm();
    }

    protected final String selectedLimbPrefix()
    {
        return this.limbChrome.selectedLimbPrefix();
    }

    protected final void selectLimbs(Predicate<String> accept)
    {
        this.limbChrome.selectLimbs(accept);
    }

    protected void onLimbTreeMounted()
    {}

    protected void onLimbTreeRemoved()
    {}

    protected void onLimbSelectionChanged()
    {}

    /** A drag over a color picker, or any other action that writes many times: one step of the history until it ends. */
    public final void beginGesture()
    {
        if (this.animatableSink != null)
        {
            this.animatableSink.beginEdit();
        }
    }

    public final void endGesture()
    {
        if (this.animatableSink != null)
        {
            this.animatableSink.endEdit();
        }
    }

    /** Several keys written at once are one step of the history; inside a drag, they are part of the step of the drag. */
    public final void oneStep(Runnable writes)
    {
        boolean own = this.animatableSink != null && !this.animatableSink.isEditing();

        if (own)
        {
            this.beginGesture();
        }

        try
        {
            writes.run();
        }
        finally
        {
            if (own)
            {
                this.endGesture();
            }
        }
    }

    public void resyncTimelineChrome()
    {
        if (this.modifier == null || this.animatableSink == null || this.animatableSink.isEditing())
        {
            return;
        }

        ModifierScope scope = this.scopeChrome.displayedScope();
        boolean channelOverlay = scope.isChannelOverlay();
        boolean clipScope = scope == ModifierScope.CLIP;
        boolean wantLimb = scope == ModifierScope.LIMB;
        boolean hasLimb = this.limbSection.getParent() == this;
        boolean hasReplayAdd = this.addReplayBinding.getParent() == this;
        boolean hasBindings = this.replayBindings.getParent() == this;
        boolean hasScopeRow = this.scopeRow != null && this.scopeRow.getParent() == this;
        boolean showBindings = ModifierBindingChrome.shown(this.modifier);
        boolean wantReplayAdd = showBindings && (
            this.bindingPickLauncher != null
                || this.trackPickInteraction != null
                || (!clipScope && this.form != null)
        );
        boolean wantScopeRow = !clipScope;

        this.scopeButton.label = this.scopeChrome.scopeLabel(scope);

        if (wantLimb != hasLimb
            || wantReplayAdd != hasReplayAdd
            || showBindings != hasBindings
            || wantScopeRow != hasScopeRow)
        {
            this.suppressTargetSync = true;

            try
            {
                this.scopeChrome.refreshScopeChrome();
            }
            finally
            {
                this.suppressTargetSync = false;
            }
        }
        else
        {
            if (!channelOverlay)
            {
                this.componentMask.refreshToggleStates();
            }

            if (showBindings)
            {
                this.replayBindings.resyncFromSink();
            }

            if (wantLimb)
            {
                this.limbChrome.applySinkBoneChecks();
                this.limbChrome.refreshLimbWeightChrome();
                this.onLimbSelectionChanged();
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

    public void setNestedOwner(Form root, String ownerPath)
    {
        this.ownerRoot = root;
        this.ownerPath = ownerPath == null ? "" : ownerPath;
    }

    public void setForm(Form form)
    {
        this.form = form;
        this.limbChrome.resetPrefix();
    }

    public void setCameraClips(Supplier<Clips> cameraClips)
    {
        this.replayBindings.setCameraClips(cameraClips);
    }

    public void setAnimatableSink(ModifierAnimatableSink sink)
    {
        this.animatableSink = sink;
    }

    public void setHostModifiers(Supplier<List<Modifier>> hostModifiers)
    {
        this.hostModifiers = hostModifiers == null ? List::of : hostModifiers;
    }

    public void setStackEditor(ModifierStackEditor stackEditor)
    {
        this.stackEditor = stackEditor;
    }

    public void setInstancePick(InstancePickState instancePick)
    {
        this.instancePick = instancePick;
    }

    protected final List<Modifier> hostModifiers()
    {
        return this.hostModifiers.get();
    }

    /** The ones of the host, after the ones of the forms this one hangs from, whose rules and variables reach it too ({@link RuleReach}). */
    protected final List<Modifier> ruleModifiers()
    {
        List<Modifier> host = this.hostModifiers();
        List<Modifier> modifiers = RuleReach.above(this.form);

        /* A timeline has all of them */
        modifiers.removeIf((above) -> host.stream().anyMatch((modifier) -> modifier == above));
        modifiers.addAll(host);

        return modifiers;
    }

    public void setTrackPickInteraction(ModifierTrackPickInteraction interaction, Runnable markUndoUnmergeable)
    {
        this.setTrackPickInteraction(interaction, markUndoUnmergeable, null);
    }

    public void setTrackPickInteraction(
        ModifierTrackPickInteraction interaction,
        Runnable markUndoUnmergeable,
        ModifierReplayBindingPickLauncher bindingPickLauncher
    )
    {
        this.trackPickInteraction = interaction;
        this.markUndoUnmergeable = markUndoUnmergeable;
        this.bindingPickLauncher = bindingPickLauncher;
        this.replayBindings.setMarkUndoUnmergeable(markUndoUnmergeable);
    }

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

    /**
     * A trackpad for a keyed float parameter of a modifier of type {@code type}: while the panel edits keys it writes a key through
     * the animatable sink, otherwise the stored value through {@code write}. Wired for the key markers like the other keyed controls.
     */
    protected final <M extends Modifier> UITrackpad keyedFloat(Class<M> type, String param, BiConsumer<M, Float> write)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            if (!type.isInstance(this.modifier))
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeFloat(param, v.floatValue());
            }
            else
            {
                write.accept(type.cast(this.modifier), v.floatValue());
            }
        });

        this.wireAnimatableTrackpad(trackpad, param);

        return trackpad;
    }

    /** The same for a keyed boolean parameter, as a toggle with {@code label}. */
    protected final <M extends Modifier> UIToggle keyedToggle(Class<M> type, IKey label, String param, BiConsumer<M, Boolean> write)
    {
        UIToggle toggle = new UIToggle(label, false, (b) ->
        {
            if (!type.isInstance(this.modifier))
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeBoolean(param, b.getValue());
            }
            else
            {
                write.accept(type.cast(this.modifier), b.getValue());
            }
        });

        this.keyedParams(toggle, param);

        return toggle;
    }

    protected final void wireAnimatableTrackpad(UITrackpad trackpad, String paramId)
    {
        this.wireAnimatableTrackpad(trackpad, () -> paramId);
    }

    protected final void wireAnimatableTrackpad(UITrackpad trackpad, Supplier<String> paramId)
    {
        this.wireAnimatableTrackpad(trackpad);

        if (trackpad == null || paramId == null)
        {
            return;
        }

        this.keyMarkers.register(trackpad, () -> List.of(paramId.get()));

        trackpad.expression(
            () -> this.animatableSink != null && this.animatableSink.supportsExpressions()
                ? this.animatableSink.readExpression(paramId.get())
                : null,
            (text) ->
            {
                if (this.animatableSink != null)
                {
                    this.animatableSink.writeExpression(paramId.get(), text);
                }
            }
        );
        trackpad.expressionIssue(() -> this.animatableSink != null
            && !this.animatableSink.unknownVariables(this.animatableSink.readExpression(paramId.get())).isEmpty());
        trackpad.expressionHighlighter(this.formulaHighlighter);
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
        this.limbChrome.restorePrefixForInstance(nextId);
        this.suppressTargetSync = true;

        try
        {
            this.enabled.setValue(this.readEnabled());
            this.envelope.setValue(this.readEnvelope());
            this.syncEnvelopeRow();
            this.syncRenderLayers();
            this.syncActorGate();
            this.scopeChrome.refreshScopeChrome();
            this.fillTypeFields();
        }
        finally
        {
            this.suppressTargetSync = false;
        }
    }

    protected abstract void fillTypeFields();

    public final String getFocusedLimb()
    {
        return this.limbChrome.getFocusedLimb();
    }

    public final void restoreFocusedLimb(String id)
    {
        this.limbChrome.restoreFocusedLimb(id);
    }

    protected boolean isLimbChecked(String limbPath)
    {
        return this.limbChrome.isLimbChecked(limbPath);
    }

    protected final void relayoutInspectorKeepingScroll()
    {
        this.keepScroll(this::relayoutInspector);
    }

    protected final void relayoutInspector()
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

    public final boolean getShowHiddenBones()
    {
        return this.limbChrome.getShowHiddenBones();
    }

    public final void restoreShowHiddenBones(boolean shown)
    {
        this.limbChrome.restoreShowHiddenBones(shown);
    }

    public final double getBoneListScroll()
    {
        return this.limbChrome.getBoneListScroll();
    }

    public final void restoreBoneListScroll(double scroll)
    {
        this.limbChrome.restoreBoneListScroll(scroll);
    }

    protected IKey limbScopeLabel()
    {
        return UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_LIMB;
    }

    private IKey limbSectionTitle()
    {
        return this.limbScopeLabel() == UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_LIMB ? UIKeys.FORMS_EDITORS_MODIFIERS_LIMBS : this.limbScopeLabel();
    }

    protected IKey limbSelfLabel()
    {
        return UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_SELF;
    }
}
