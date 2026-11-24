package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ModifierTargetRelink;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.adapter.FormCapabilitiesBuilder;
import mchorse.bbs_mod.modifiers.interaction.InstancePickState;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierReplayCompanionWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierBindingChrome;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerRole;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierFormPropertyCandidates;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierReplayBindingFromFormValue;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierReplayBindingPickLauncher;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickInteraction;
import mchorse.bbs_mod.modifiers.ui.limb.UIFormTreeSelector;
import mchorse.bbs_mod.modifiers.ui.limb.UIModifierLimbSelector;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierCompanionFoldPolicy;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragEndEvent;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragStartEvent;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.values.UIValues;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
    /** Prefix of the entity channels in the list of the form value picker. */
    private static final String ENTITY_PREFIX = "entity/";

    public final UIButton scopeButton;
    /** Says that the form (or the form picked in the Limb tree) does not show this modifier; out of the column when it does. */
    private final UIText formNotice = new UIText().color(Colors.ORANGE, true);
    public final UIModifierComponentMaskSection componentMask;
    public final UISection limbSection;
    public final UIBoneTreeList bones;
    public final UIModifierLimbSelector limbSelector;

    /** Whether the bones that the form hides are listed in the tree (the eye of the widget). */
    private boolean showHiddenBones;

    /** The scroll of the inspector to put back after a change of the bone tree, which must not move it. */
    private double pendingScroll = Double.NaN;
    private int pendingScrollFrames;
    public final UITrackpad limbWeight;
    public final UIButton addReplayBinding;
    public final UIModifierReplayBindingsSection replayBindings;
    /** The render layers: the first section of the inspector, shown only by the types that draw or repaint. */
    private final UIModifierRenderLayersSection renderLayers = new UIModifierRenderLayersSection(this::relayoutInspector);
    private boolean hasRenderLayers;

    protected Form form;
    protected Modifier modifier;
    /** Non-null when mounted from film/state Modifiers timeline (keys, not form defaults). */
    protected ModifierAnimatableSink animatableSink;
    /** Film Replay track-pick session; null in form editor (PROPERTIES picker is R4). */
    protected ModifierTrackPickInteraction trackPickInteraction;
    /** The mode that chooses modifier instances on the timeline, or {@code null} where there is no timeline. */
    protected InstancePickState instancePick;
    /**
     * Film Add-binding wizard launcher. When present, {@link #beginAddBinding()}
     * opens family → category → Channels pick (not the form value list).
     */
    protected ModifierReplayBindingPickLauncher bindingPickLauncher;
    /** Marks film undo unmergeable around structural binding writes. */
    protected Runnable markUndoUnmergeable;
    private Supplier<List<Modifier>> hostModifiers = List::of;
    private boolean suppressTargetSync;
    private boolean suppressLimbWeightSync;
    /** When true, hide type-specific rows (amount/speed, …) — parent multi-track chrome. */
    private boolean commonChromeOnly;
    private final List<UIElement> typeControlElements = new ArrayList<>();
    /** Stable header rows so filter chrome can be remounted in canonical order. */
    private UIElement envelopeRow;
    private UIElement scopeRow;
    /** Scope Form of a type that can reach the body parts: the option that includes them. */
    private final UIToggle includeBodyParts;
    /** Compact-only limb weight row under the bone tree. */
    private UIElement limbWeightRow;
    /** Body-part chain of the form picked in the limb tree ({@code ""} = owner form). */
    private String limbNodePrefix = "";
    /**
     * The form of the tree each modifier had picked (instance id to body-part chain). The inspector is rebuilt around a change (a key
     * written by ticking a bone), and a new panel would start at the owner form again, losing the form the user was working in.
     */
    private static final Map<String, String> LIMB_NODE_MEMORY = new HashMap<>();
    /* Timeline track stored in a nested body-part form: root form and the owner's id path. */
    private Form ownerRoot;
    private String ownerPath = "";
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
        this.wireAnimatableTrackpad(this.envelope, "envelope");

        this.scopeButton = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_FORM, (b) -> this.cycleScope());
        this.includeBodyParts = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_INCLUDE_BODY_PARTS, true, (b) ->
        {
            if (this.modifier != null && !this.suppressTargetSync)
            {
                this.modifier.targetFilter.includeBodyParts.set(b.getValue());
            }
        });
        this.includeBodyParts.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_INCLUDE_BODY_PARTS_TOOLTIP);
        this.componentMask = new UIModifierComponentMaskSection();
        this.addReplayBinding = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK, (b) -> this.beginAddBinding());
        this.replayBindings = new UIModifierReplayBindingsSection();

        this.bones = new UIBoneTreeList((selected) -> this.keepScroll(() ->
        {
            this.writeTargets(selected);
            this.refreshLimbWeightChrome();
            this.onLimbSelectionChanged();
        }));
        this.bones.checks();
        this.bones.rowFocus((id) -> this.keepScroll(() ->
        {
            this.refreshLimbWeightChrome();
            this.onLimbSelectionChanged();
        }));
        this.bones.background();
        this.bones.context(this::fillBoneContextMenu);
        this.limbSelector = new UIModifierLimbSelector(
            this.bones, UIStringList.DEFAULT_HEIGHT * BONE_ROWS, this::onLimbNodeSelected, new UIModifierLimbSelector.Actions()
            {
                @Override
                public void hiddenBones(boolean shown)
                {
                    UIModifierPanel.this.showHiddenBones = shown;
                    UIModifierPanel.this.keepScroll(UIModifierPanel.this::fillBoneTree);
                }

                @Override
                public void selectAll()
                {
                    UIModifierPanel.this.keepScroll(() -> UIModifierPanel.this.selectLimbs((id) -> UIModifierPanel.this.isBoneRow(id) || UIModifierPanel.this.isLimbChecked(id)));
                }

                @Override
                public void deselectAll()
                {
                    UIModifierPanel.this.keepScroll(() -> UIModifierPanel.this.selectLimbs((id) -> !UIModifierPanel.this.isBoneRow(id) && UIModifierPanel.this.isLimbChecked(id)));
                }

                @Override
                public void selectGeometry()
                {
                    UIModifierPanel.this.keepScroll(() -> UIModifierPanel.this.selectLimbs((id) -> UIModifierPanel.this.isLimbChecked(id) || UIModifierPanel.this.isBoneRow(id) && UIModifierPanel.this.hasGeometry(id)));
                }

                @Override
                public void deselectGeometry()
                {
                    UIModifierPanel.this.keepScroll(() -> UIModifierPanel.this.selectLimbs((id) -> UIModifierPanel.this.isLimbChecked(id) && !(UIModifierPanel.this.isBoneRow(id) && UIModifierPanel.this.hasGeometry(id))));
                }
            }
        );

        /* The tree and its buttons are a foldable section of their own, titled like the scope */
        this.limbSection = UIModifierSections.section("limbs", UIKeys.FORMS_EDITORS_MODIFIERS_LIMBS, true, this.limbSelector);

        this.limbWeight = new UITrackpad((v) -> this.writeFocusedLimbWeight(v.floatValue()));
        this.limbWeight.limit(0D, 1D);
        /* The weight of the focused bone; no focused or unticked bone has no track, so no expression either */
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
        this.envelopeRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_ENVELOPE, this.envelope);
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

    /**
     * Whether the envelope, scope, mask and limb rows apply to this type. A
     * type that only declares data (Variables) returns {@code false}: its
     * inspector is the enabled toggle plus its own controls.
     */
    protected boolean usesTargetChrome()
    {
        return true;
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
     * The Envelope row is shown only for a type that reads the envelope ({@link IModifierType#supportsEnvelope()}); the
     * others would show a control that does nothing. The stored value is not touched.
     */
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

    /** Shows the render layers section when the type of the modifier takes part in them (see {@link IModifierType#getRenderLayerRole()}). */
    private void syncRenderLayers()
    {
        IModifierType type = this.modifier == null ? null : ModifierRegistry.INSTANCE.get(this.modifier.getType());

        RenderLayerRole role = type == null ? RenderLayerRole.NONE : type.getRenderLayerRole();

        this.renderLayers.bind(this.modifier, role, this::hostModifiers);
        this.hasRenderLayers = this.modifier != null && role.hasSection();
    }

    /** @return whether the type of the modifier takes part in the render layers: the frame of the header then offers the icon that unfolds {@link #getRenderLayers()} */
    public boolean hasRenderLayers()
    {
        return this.hasRenderLayers;
    }

    /** @return the render layers section; it is not part of the panel, the header of the modifier unfolds it (see {@code UIModifierInspectorFrame}) */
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

        ModifierScope scope = this.modifier == null ? null : this.displayedScope();
        boolean channelOverlay = scope != null && scope.isChannelOverlay();
        boolean wantLimb = scope == ModifierScope.LIMB;

        this.remountFilterChrome(wantLimb, channelOverlay);
        this.relayoutInspector();
    }

    /**
     * Canonical column order (always remounted — never leave limbs above T/R/S/P):
     * enabled → envelope → [scope] → [mask | add-binding | bindings] → type rows → limbs.
     * Clip scope hides the scope cycle row (workspace forces CLIP).
     */
    private void remountFilterChrome(boolean wantLimb)
    {
        ModifierScope scope = this.modifier == null ? null : this.displayedScope();
        boolean channelOverlay = scope != null && scope.isChannelOverlay();

        this.remountFilterChrome(wantLimb && !channelOverlay, channelOverlay);
    }

    private void remountFilterChrome(boolean wantLimb, boolean channelOverlay)
    {
        this.componentMask.removeFromParent();
        this.addReplayBinding.removeFromParent();
        this.replayBindings.removeFromParent();
        this.includeBodyParts.removeFromParent();

        for (UIElement element : this.typeControlElements)
        {
            element.removeFromParent();
        }

        this.removeLimbChrome();

        if (!this.usesTargetChrome())
        {
            for (UIElement element : this.typeControlElements)
            {
                this.add(element);
            }

            return;
        }

        /* The row after which the rest is placed: the envelope, or the enabled toggle for a type that has no envelope */
        UIElement anchor = this.envelopeRow != null && this.envelopeRow.getParent() == this ? this.envelopeRow : this.enabled;

        if (anchor.getParent() != this)
        {
            return;
        }

        boolean clipScope = this.modifier != null
            && this.modifier.targetFilter.getScope() == ModifierScope.CLIP;
        UIElement after = anchor;

        if (clipScope)
        {
            if (this.scopeRow != null)
            {
                this.scopeRow.removeFromParent();
            }
        }
        else if (this.scopeRow != null)
        {
            if (this.scopeRow.getParent() != this)
            {
                this.addAfter(anchor, this.scopeRow);
            }

            this.scopeRow.setVisible(true);
            after = this.scopeRow;

            /* Scope Form of a type that can reach the body parts of the form: the option to include them goes right under the scope */
            if (this.showsIncludeBodyParts())
            {
                this.includeBodyParts.setValue(this.modifier.targetFilter.includeBodyParts.get());
                this.addAfter(after, this.includeBodyParts);
                after = this.includeBodyParts;
            }
        }
        else
        {
            return;
        }

        if (!channelOverlay)
        {
            this.addAfter(after, this.componentMask);
            after = this.componentMask;
        }

        if (ModifierBindingChrome.shown(this.modifier))
        {
            boolean canAddBinding = this.bindingPickLauncher != null
                || this.trackPickInteraction != null
                || (!clipScope && this.form != null);

            if (canAddBinding)
            {
                this.addAfter(after, this.addReplayBinding);
                this.addReplayBinding.setVisible(true);
                this.addReplayBinding.setEnabled(true);
                /* Film: wizard / clip pick. Form PROPERTIES: value list. */
                this.addReplayBinding.label = clipScope
                    ? UIKeys.FORMS_EDITORS_MODIFIERS_CLIP_PICK
                    : (this.bindingPickLauncher != null || this.trackPickInteraction != null
                        ? UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK
                        : UIKeys.FORMS_EDITORS_MODIFIERS_VALUE_PICK);
                after = this.addReplayBinding;
            }
            else
            {
                this.addReplayBinding.setVisible(false);
            }

            /* Package multi-track chrome: collapse binding sections until the user
             * expands them (or a saved editorLayout state exists). */
            this.replayBindings.bind(
                this.modifier, this.form, this.animatableSink, this.commonChromeOnly
            );
            this.addAfter(after, this.replayBindings);
            after = this.replayBindings;
        }
        else
        {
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
            this.addAfter(after, this.limbSection);
            this.limbSection.setVisible(true);

            this.mountLimbWeightRow();
            this.onLimbTreeMounted();
        }
    }

    /** Whether a row of the tree is a bone of the model (not the {@code self} row of the form, nor a target that was lost). */
    /**
     * Whether the Limb list shows the bones of each form under its base transform. A type that only moves the base transform
     * of the forms and their body parts lists the base transform alone (its select-all then checks that row).
     */
    protected boolean listsBones()
    {
        return true;
    }

    private boolean isBoneRow(String target)
    {
        if (!this.listsBones())
        {
            return !this.bones.isOrphan(target);
        }

        String prefix = this.selectedLimbPrefix();
        String local = target.startsWith(prefix) ? target.substring(prefix.length()) : target;

        return local.startsWith(LimbTarget.LIMB_SEGMENT + "/") && !this.bones.isOrphan(target);
    }

    /** Whether a bone of the tree draws something: cubes or meshes, or for a BOBJ model, weights on the mesh. */
    private boolean hasGeometry(String target)
    {
        ModelInstance instance = this.selectedLimbForm() == null ? null : ModifierLimbTreeFiller.modelOf(this.selectedLimbForm());

        if (instance == null)
        {
            return false;
        }

        String prefix = this.selectedLimbPrefix();
        String local = target.startsWith(prefix) ? target.substring(prefix.length()) : target;

        if (instance.model instanceof Model cubic)
        {
            for (ModelGroup group : cubic.getAllGroups())
            {
                if (local.equals(LimbTarget.boneId(group.id)))
                {
                    return !group.cubes.isEmpty() || !group.meshes.isEmpty();
                }
            }
        }
        else if (instance.model instanceof BOBJModel bobj)
        {
            for (BOBJBone bone : bobj.getAllBOBJBones())
            {
                if (local.equals(LimbTarget.boneId(bone.name)))
                {
                    return bobj.boneHasWeightOf(bone.index, BBSSettings.modifiersGeometryMinWeight.get());
                }
            }
        }

        return false;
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

    /**
     * Runs a change of the bone tree and puts the scroll of the inspector back where it was: the layout that follows a
     * change would otherwise clamp it while the content is measured again, which sent the panel to the top.
     */
    private void keepScroll(Runnable change)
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
        if (!Double.isNaN(this.pendingScroll))
        {
            UIScrollView view = this.scrollOwner();

            if (view != null)
            {
                view.scroll.setScroll(this.pendingScroll);
            }

            /* Several frames: the layout that measures the new content can run after the first one */
            this.pendingScrollFrames -= 1;

            if (this.pendingScrollFrames <= 0)
            {
                this.pendingScroll = Double.NaN;
            }
        }

        super.render(context);
    }

    /** @return the form of the node picked in the tree of the Limb scope, or {@code null} */
    protected final Form selectedLimbForm()
    {
        UIFormTreeSelector.Node node = this.limbSelector.tree.getSelected();

        return node == null ? null : node.form();
    }

    /** @return the body-part chain from the owner form to {@link #selectedLimbForm()} ({@code ""} for the owner) */
    protected final String selectedLimbPrefix()
    {
        return this.limbNodePrefix == null ? "" : this.limbNodePrefix;
    }

    /**
     * Checks the limbs of the node shown in the tree that {@code accept} says yes to, and unchecks the other ones of
     * that node (the checks of other nodes stay). The id given to the predicate is the full target id (prefix included).
     */
    protected final void selectLimbs(Predicate<String> accept)
    {
        if (this.modifier == null)
        {
            return;
        }

        List<String> selected = new ArrayList<>();

        for (String id : ModifierLimbTreeFiller.visibleTargetIds(this.bones))
        {
            if (id != null && !id.isEmpty() && (accept.test(id) || this.bones.isOrphan(id) && this.isLimbChecked(id)))
            {
                selected.add(id);
            }
        }

        this.bones.setCurrent(selected);
        this.writeTargets(selected);
        this.refreshLimbWeightChrome();
        this.onLimbSelectionChanged();
    }

    /** Hook for type panels (e.g. Shake limb Phase) when the bone tree is shown. */
    protected void onLimbTreeMounted()
    {
    }

    /** Hook when limb chrome is torn down. */
    protected void onLimbTreeRemoved()
    {
    }

    /** Hook when checked limbs or row focus change. */
    protected void onLimbSelectionChanged()
    {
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

        ModifierScope scope = this.displayedScope();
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

        this.scopeButton.label = this.scopeLabel(scope);

        if (wantLimb != hasLimb
            || wantReplayAdd != hasReplayAdd
            || showBindings != hasBindings
            || wantScopeRow != hasScopeRow)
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
            if (!channelOverlay)
            {
                this.componentMask.refreshToggleStates();
            }

            if (showBindings)
            {
                /* Binding Phase / toggles / compact weight — undo must refresh UI. */
                this.replayBindings.resyncFromSink();
            }

            if (wantLimb)
            {
                this.applySinkBoneChecks();
                this.refreshLimbWeightChrome();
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

    /**
     * Timeline hosts tell the panel where the modifier lives: track picks are
     * made on sheets relative to {@code root}, and a modifier stored in a nested
     * body-part form binds paths relative to its owner.
     *
     * @param ownerPath persistent-id path from {@code root} to the owner form
     *                  ({@code ""} when the root owns it)
     */
    public void setNestedOwner(Form root, String ownerPath)
    {
        this.ownerRoot = root;
        this.ownerPath = ownerPath == null ? "" : ownerPath;
    }

    public void setForm(Form form)
    {
        this.form = form;
        this.limbNodePrefix = "";
    }

    /**
     * Film camera clips for Clip-binding orphan / display-name chrome.
     */
    public void setCameraClips(Supplier<Clips> cameraClips)
    {
        this.replayBindings.setCameraClips(cameraClips);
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
     * The modifiers of the host stack (form and film / state, merged), for
     * checks that look beyond this modifier (published variable names). Empty
     * until a host wires it.
     */
    public void setHostModifiers(Supplier<List<Modifier>> hostModifiers)
    {
        this.hostModifiers = hostModifiers == null ? List::of : hostModifiers;
    }

    public void setInstancePick(InstancePickState instancePick)
    {
        this.instancePick = instancePick;
    }

    protected final List<Modifier> hostModifiers()
    {
        return this.hostModifiers.get();
    }

    /**
     * Film Modifiers timeline wires the shared pick interaction + undo marker.
     */
    public void setTrackPickInteraction(ModifierTrackPickInteraction interaction, Runnable markUndoUnmergeable)
    {
        this.setTrackPickInteraction(interaction, markUndoUnmergeable, null);
    }

    /**
     * @param bindingPickLauncher film wizard → Channels pick; {@code null} falls
     *                            back to click-to-pick only (or form value picker)
     */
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

    /**
     * Same as {@link #wireAnimatableTrackpad(UITrackpad)}, and the field may also hold an expression with the variables of the
     * timeline when the host is a film ({@code 16 + bbs.global.x}). In the form editor it stays a plain number.
     */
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
        this.limbNodePrefix = LIMB_NODE_MEMORY.getOrDefault(nextId, "");
        this.suppressTargetSync = true;

        try
        {
            this.enabled.setValue(this.readEnabled());
            this.envelope.setValue(this.readEnvelope());
            this.syncEnvelopeRow();
            this.syncRenderLayers();
            this.refreshScopeChrome();
            this.fillTypeFields();
        }
        finally
        {
            this.suppressTargetSync = false;
        }
    }

    protected abstract void fillTypeFields();

    /**
     * The scope the chrome shows. On a keyed host (a film or a state) the scope of a type that keys it is the one chosen at
     * the parent key that holds at the playhead, so each parent key shows its own; the stored scope is only the last one
     * written and is what the form editor shows.
     */
    private ModifierScope displayedScope()
    {
        ModifierScope stored = this.modifier.targetFilter.getScope();

        if (this.animatableSink == null
            || this.animatableSink.getMaps() == null
            || this.animatableSink.getKeyContext() == ModifierKeyframeContext.FORM_DEFAULTS
            || (stored != ModifierScope.FORM && stored != ModifierScope.LIMB))
        {
            return stored;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(this.modifier.getType());

        if (type == null || !type.supportsKeyedScopeWeights())
        {
            return stored;
        }

        ModifierKeyframeContext context = this.animatableSink.getKeyContext();
        ModifierKeyframeMaps maps = this.animatableSink.getMaps();
        String id = this.modifier.instanceId.get();
        ModifierKeyframeBank bank = maps.getActiveBank(id);
        float tick = this.scopeKeyTick(maps, id, bank, this.animatableSink.getTick());

        if (Float.isNaN(tick))
        {
            return stored;
        }

        /* The scope chosen at that key, not a comparison of the blended weights: a key written by the button has one weight
         * on and the other ones off, and a mix (or nothing) keeps the stored scope */
        float epsilon = ModifierScopeWeights.applyEpsilon();
        boolean form = ModifierScopeWeights.resolveForm(context, maps, id, tick, this.modifier.targetFilter) > epsilon;
        boolean limb = ModifierScopeWeights.resolveLimb(context, maps, id, tick, this.modifier.targetFilter) > epsilon;

        if (limb != form)
        {
            return limb ? ModifierScope.LIMB : ModifierScope.FORM;
        }

        return stored;
    }

    /**
     * The tick of the scope key that holds at {@code tick}: the last one at or before it, or the first one when the playhead
     * is before all of them (the keys hold backward). {@code NaN} when the scope has no keys.
     */
    private float scopeKeyTick(ModifierKeyframeMaps maps, String id, ModifierKeyframeBank bank, float tick)
    {
        float best = Float.NaN;
        float first = Float.NaN;

        for (String path : new String[] {ModifierKeyframePaths.scopeFormPath(id, bank), ModifierKeyframePaths.scopeLimbPath(id, bank)})
        {
            KeyframeChannel<?> channel = maps.get(path);

            if (channel == null)
            {
                continue;
            }

            for (Object object : channel.getKeyframes())
            {
                float keyTick = ((Keyframe<?>) object).getTick();

                if (Float.isNaN(first) || keyTick < first)
                {
                    first = keyTick;
                }

                if (keyTick <= tick + 0.001F && (Float.isNaN(best) || keyTick > best))
                {
                    best = keyTick;
                }
            }
        }

        return Float.isNaN(best) ? first : best;
    }

    private boolean showsIncludeBodyParts()
    {
        if (this.modifier == null || this.displayedScope() != ModifierScope.FORM)
        {
            return false;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(this.modifier.getType());

        return type != null && type.supportsIncludeBodyParts();
    }

    private void cycleScope()
    {
        if (this.modifier == null)
        {
            return;
        }

        /* Clip workspace forces CLIP — never cycle into Form/Limb/Replay. */
        if (this.modifier.targetFilter.getScope() == ModifierScope.CLIP)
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

        ModifierScope current = this.displayedScope();
        int index = supported.indexOf(current);

        if (index < 0)
        {
            index = 0;
        }

        ModifierScope next = supported.get((index + 1) % supported.size());

        this.applyScope(next);
        this.setLimbPrefix("");
        this.refreshScopeChrome();
    }

    /**
     * Persists scope Value (undoable) and Form/Limb/Replay strength keys.
     * Cycling seeds the chosen scope at 1 and the other two at 0.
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

        this.modifier.targetFilter.scope.set(next.id);
        ModifierCompanionFoldPolicy.applyForScope(this.modifier.instanceId.get(), next);

        if (this.animatableSink == null)
        {
            return;
        }

        this.animatableSink.beginEdit();

        try
        {
            float form = next == ModifierScope.FORM ? 1F : 0F;
            float limb = next == ModifierScope.LIMB ? 1F : 0F;
            float replay = next == ModifierScope.REPLAY ? 1F : 0F;

            this.animatableSink.writeFloat("scope/" + ModifierKeyframePaths.SCOPE_FORM, form);
            this.animatableSink.writeFloat("scope/" + ModifierKeyframePaths.SCOPE_LIMB, limb);
            this.animatableSink.writeFloat("scope/" + ModifierKeyframePaths.SCOPE_REPLAY, replay);
        }
        finally
        {
            this.animatableSink.endEdit();
        }
    }

    private void beginAddBinding()
    {
        if (this.modifier == null)
        {
            return;
        }

        ModifierScope scope = this.modifier.targetFilter.getScope();

        if (!ModifierBindingChrome.shown(this.modifier))
        {
            return;
        }

        if (this.trackPickInteraction != null)
        {
            this.trackPickInteraction.bindForm(this.ownerRoot != null ? this.ownerRoot : this.form, this.ownerPath);
        }

        if (this.bindingPickLauncher != null)
        {
            this.bindingPickLauncher.launch(
                this.modifier,
                this::onBindingAdded,
                this.markUndoUnmergeable
            );

            return;
        }

        if (scope == ModifierScope.CLIP)
        {
            return;
        }

        if (this.trackPickInteraction != null)
        {
            this.trackPickInteraction.begin(
                this.modifier,
                this::onBindingAdded,
                this.markUndoUnmergeable,
                null
            );
            this.refreshScopeChrome();

            return;
        }

        this.openFormValuePicker();
    }

    /** After Replay/Clip binding append: seed weight keys at the playhead. */
    private void onBindingAdded(ModifierReplayBinding binding)
    {
        this.seedNewBindingWeights(binding);
        this.refreshScopeChrome();
    }

    /**
     * Insert companion weight {@code 1} for each leaf of a new binding so
     * Bindings tracks show a key when the group is unfolded.
     */
    private void seedNewBindingWeights(ModifierReplayBinding binding)
    {
        if (binding == null || this.animatableSink == null)
        {
            return;
        }

        List<String> params = ModifierReplayCompanionWeights.relativeWeightParams(binding);

        if (params.isEmpty())
        {
            return;
        }

        this.animatableSink.beginEdit();

        try
        {
            for (String param : params)
            {
                this.animatableSink.writeFloat(
                    param, ModifierReplayCompanionWeights.EMPTY_CHANNEL_FALLBACK
                );
            }
        }
        finally
        {
            this.animatableSink.endEdit();
        }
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
        IModifierType type = ModifierRegistry.INSTANCE.get(this.modifier.getType());

        /* The channels of the entity (position, angles) go in the same list with a prefix, for the types that bind them */
        if (type != null)
        {
            for (String channel : type.getEntityChannelCandidates())
            {
                paths.add(ENTITY_PREFIX + channel);
            }
        }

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

        ModifierReplayBinding binding = path.startsWith(ENTITY_PREFIX)
            ? ModifierReplayBindingFromFormValue.createEntityChannel(path.substring(ENTITY_PREFIX.length()))
            : ModifierReplayBindingFromFormValue.create(this.form, path);

        if (binding == null)
        {
            return;
        }

        if (this.markUndoUnmergeable != null)
        {
            this.markUndoUnmergeable.run();
        }

        this.modifier.replayBindings.addBinding(binding);
        this.onBindingAdded(binding);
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
                if (id == null || id.isEmpty())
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

        ModifierScope scope = this.displayedScope();
        boolean channelOverlay = scope.isChannelOverlay();
        /* Chrome follows the scope button enum, not resolved weights. */
        boolean wantLimb = scope == ModifierScope.LIMB;

        this.scopeButton.label = this.scopeLabel(scope);

        if (!wantLimb)
        {
            this.setLimbPrefix("");
            this.bones.clear();
            this.bones.clearNavChrome();
        }

        this.remountFilterChrome(wantLimb, channelOverlay);

        if (channelOverlay)
        {
            this.componentMask.setVisible(false);
        }
        else
        {
            this.componentMask.setVisible(true);
            this.refreshComponentMask(scope == ModifierScope.LIMB ? ModifierScope.LIMB : ModifierScope.FORM);
        }

        if (wantLimb)
        {
            this.fillBoneTree();
        }

        this.syncFormNotice();
        this.relayoutInspector();
    }

    /**
     * The notice that depends on the scope and on the form: in the Form scope, when the form does not show the type (it
     * says whether the form has body parts that could); in the Limb scope, when the form picked in the tree does not.
     *
     * @return the notice, or {@code null} when there is nothing to say
     */
    private IKey formNoticeKey()
    {
        boolean nested = this.ownerRoot != null && !this.ownerPath.isEmpty();

        if (this.modifier == null || this.form == null || nested)
        {
            return null;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(this.modifier.getType());
        ModifierScope scope = this.displayedScope();

        if (type == null)
        {
            return null;
        }

        if (scope == ModifierScope.FORM)
        {
            FormCapabilities capabilities = FormCapabilitiesBuilder.from(this.form);

            if (type.evaluateFormSupport(capabilities).isOk())
            {
                return null;
            }

            if (!capabilities.hasBodyParts)
            {
                return UIKeys.FORMS_EDITORS_MODIFIERS_NOTICE_FORM_NO_PARTS;
            }

            return type.reachesBodyPartsInFormScope(this.modifier)
                ? UIKeys.FORMS_EDITORS_MODIFIERS_NOTICE_FORM_REACHES_PARTS
                : UIKeys.FORMS_EDITORS_MODIFIERS_NOTICE_FORM_WITH_PARTS;
        }

        /* The Limb scope can always be chosen; a form with no limbs only gets told it has nothing to act on */
        if (scope == ModifierScope.LIMB && type.needsLimbsInLimbScope())
        {
            FormCapabilities capabilities = FormCapabilitiesBuilder.from(this.form);

            if (!capabilities.hasBoneRig && !capabilities.hasBodyParts)
            {
                return UIKeys.FORMS_EDITORS_MODIFIERS_NOTICE_LIMB_SCOPE_NO_LIMBS;
            }
        }

        Form picked = scope == ModifierScope.LIMB ? this.selectedLimbForm() : null;

        if (picked != null && !type.evaluateFormSupport(FormCapabilitiesBuilder.from(picked)).isOk())
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_NOTICE_LIMB_FORM;
        }

        return null;
    }

    private void syncFormNotice()
    {
        IKey key = this.formNoticeKey();

        if (key == null)
        {
            this.formNotice.removeFromParent();

            return;
        }

        this.formNotice.text(key);

        if (this.formNotice.getParent() != this)
        {
            this.prepend(this.formNotice);
        }
    }

    private void removeLimbChrome()
    {
        this.onLimbTreeRemoved();
        this.limbSection.removeFromParent();

        this.limbWeightRow.removeFromParent();
    }

    private void mountLimbWeightRow()
    {
        this.limbWeightRow.removeFromParent();

        if (!this.shouldOfferCompactLimbWeight() || this.limbSection.getParent() != this)
        {
            this.limbWeightRow.setVisible(false);

            return;
        }

        this.addAfter(this.limbSection, this.limbWeightRow);
        this.refreshLimbWeightChrome();
    }

    /**
     * Folded package + companion-tracks setting: playhead weight for the focused
     * checked limb. Unfolded groups use Miembros companion tracks instead.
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

        if (this.animatableSink.getMaps() == null)
        {
            return false;
        }

        if (BBSSettings.editorLayoutSettings == null)
        {
            return true;
        }

        return BBSSettings.editorLayoutSettings.isModifierTrackFolded(
            ModifiersConstants.modifierTrackFoldKey(this.modifier.instanceId.get()), true
        );
    }

    /** @return the bone row that has the focus in the bone tree ({@code ""} for none) */
    public final String getFocusedLimb()
    {
        return this.bones.getFocusedId();
    }

    /** Gives the focus back to a bone row, as a panel rebuilt around a change has none (the weight row follows it). */
    public final void restoreFocusedLimb(String id)
    {
        if (id != null && !id.isEmpty() && !id.equals(this.bones.getFocusedId()))
        {
            this.bones.setFocusedId(id);
        }
    }

    private void refreshLimbWeightChrome()
    {
        if (this.limbWeightRow == null)
        {
            return;
        }

        boolean offer = this.shouldOfferCompactLimbWeight()
            && this.limbSection.getParent() == this;
        String focus = this.bones.getFocusedId();
        boolean checked = offer && !focus.isEmpty() && this.isLimbChecked(focus);

        if (offer && this.limbWeightRow.getParent() != this && this.limbSection.getParent() == this)
        {
            this.addAfter(this.limbSection, this.limbWeightRow);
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

    protected boolean isLimbChecked(String limbPath)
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
     * The same relayout for a panel that rebuilds part of its content while it is filled (the fill runs again each time a key is written,
     * a bone ticked for one): the layout would clamp the scroll of the inspector while the content is measured again and send it to the top.
     */
    protected final void relayoutInspectorKeepingScroll()
    {
        this.keepScroll(this::relayoutInspector);
    }

    /**
     * Column + outer scroll (keyframe side panel) need a full resize pass after
     * scope-driven add/remove, or toggles vanish and gaps remain.
     */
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
        boolean previous = this.suppressTargetSync;

        this.suppressTargetSync = true;

        /* Filling the list clears it first, and clearing it clamps its own scroll to zero: the rows would start again from the top */
        double listScroll = this.bones.scroll.getScroll();

        try
        {
            Set<String> targets = this.modifier == null
                ? Collections.emptySet()
                : this.modifier.targetFilter.targets.get();

            this.limbSelector.tree.setForm(this.form, this.limbNodePrefix);
            UIFormTreeSelector.Node node = this.limbSelector.tree.getSelected();
            ModelInstance shownModel = node == null ? null : ModifierLimbTreeFiller.modelOf(node.form());
            boolean hidesBones = shownModel != null && !shownModel.getEffectiveDisabledBones().isEmpty();

            this.limbSelector.setBonesListed(this.listsBones(), hidesBones);

            this.setLimbPrefix(node == null ? "" : node.prefix());

            ModifierLimbTreeFiller.fillNode(
                this.bones,
                node == null ? null : node.form(),
                this.limbNodePrefix,
                targets,
                ModifierLimbTreeFiller.resolveTree(this.form),
                this.showHiddenBones,
                this.listsBones(),
                this.limbSelfLabel()
            );
            this.applySinkBoneChecks();
            this.restoreBoneListScroll(listScroll);
        }
        finally
        {
            this.suppressTargetSync = previous;
        }
    }

    /** @return whether the eye of the list of bones shows the bones the form hides */
    public final boolean getShowHiddenBones()
    {
        return this.showHiddenBones;
    }

    /** Takes the state of the eye from the panel this one replaces, and lists the bones again when it differs. */
    public final void restoreShowHiddenBones(boolean shown)
    {
        if (this.showHiddenBones == shown)
        {
            return;
        }

        this.showHiddenBones = shown;
        this.limbSelector.setShowingHidden(shown);

        if (this.limbSection.getParent() == this)
        {
            this.keepScroll(this::fillBoneTree);
        }
    }

    /** @return how far the list of bones is scrolled */
    public final double getBoneListScroll()
    {
        return this.bones.scroll.getScroll();
    }

    /** Scrolls the list of bones back (a panel that replaces another one starts it at the top). */
    public final void restoreBoneListScroll(double scroll)
    {
        this.bones.scroll.setScroll(scroll);
        this.bones.scroll.clamp();
    }

    /**
     * Red (orphan) rows: re-link them to the form picked in the tree. Only the
     * body part changes; a bone that does not exist there stays an orphan.
     */
    private void fillBoneContextMenu(ContextMenuManager menu)
    {
        UIContext context = this.getContext();
        UIFormTreeSelector.Node node = this.limbSelector.tree.getSelected();

        if (context == null || this.modifier == null || node == null)
        {
            return;
        }

        String id = this.bones.getIdAtCursor(context);
        String chain = ModifierTargetRelink.chainOf(id);

        if (!this.bones.isOrphan(id) || chain == null)
        {
            return;
        }

        Set<String> targets = this.modifier.targetFilter.targets.get();
        Set<String> resolved = ModifierLimbTreeFiller.resolveTree(this.form);
        Map<String, String> one = ModifierTargetRelink.plan(targets, resolved, chain, node.prefix(), id);
        Map<String, String> all = ModifierTargetRelink.plan(targets, resolved, chain, node.prefix(), null);

        if (!one.isEmpty())
        {
            menu.action(Icons.REFRESH, UIKeys.FORMS_EDITORS_MODIFIERS_RELINK_ONE, () -> this.relinkTargets(one));
        }

        if (all.size() > 1)
        {
            menu.action(Icons.REFRESH, UIKeys.FORMS_EDITORS_MODIFIERS_RELINK_ALL, () -> this.relinkTargets(all));
        }
    }

    private void relinkTargets(Map<String, String> renames)
    {
        if (this.modifier == null)
        {
            return;
        }

        if (this.markUndoUnmergeable != null)
        {
            this.markUndoUnmergeable.run();
        }

        ModifierKeyframeMaps maps = this.animatableSink == null ? null : this.animatableSink.getMaps();

        ModifierTargetRelink.apply(
            this.modifier.targetFilter, maps, this.modifier.instanceId.get(), renames
        );
        this.fillBoneTree();
    }

    private void setLimbPrefix(String prefix)
    {
        this.limbNodePrefix = prefix;

        if (this.modifier != null)
        {
            LIMB_NODE_MEMORY.put(this.modifier.instanceId.get(), prefix);
        }
    }

    private void onLimbNodeSelected(UIFormTreeSelector.Node node)
    {
        this.setLimbPrefix(node.prefix());
        this.bones.clearFocus();
        this.keepScroll(this::fillBoneTree);
        /* Another form of the tree is another list: it starts at the top */
        this.restoreBoneListScroll(0D);
        this.syncFormNotice();
        this.relayoutInspector();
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
        this.onLimbSelectionChanged();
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

    /**
     * Scope chrome label follows the structural enum (button), not weights.
     */
    private IKey scopeLabel(ModifierScope scope)
    {
        if (scope == ModifierScope.CLIP)
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_CLIP;
        }

        if (scope == ModifierScope.REPLAY)
        {
            return this.animatableSink != null
                ? UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_REPLAY
                : UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_PROPERTIES;
        }

        if (scope == ModifierScope.LIMB)
        {
            return this.limbScopeLabel();
        }

        return UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_FORM;
    }

    /** The name of the Limb scope on its button and over its list; a type whose targets are not limbs (tracks) says its own. */
    protected IKey limbScopeLabel()
    {
        return UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_LIMB;
    }

    /** The title of the foldable section that holds the list of the Limb scope. */
    private IKey limbSectionTitle()
    {
        return this.limbScopeLabel() == UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_LIMB ? UIKeys.FORMS_EDITORS_MODIFIERS_LIMBS : this.limbScopeLabel();
    }

    /** The name of the first row of the list of the Limb scope, the base of each form. */
    protected IKey limbSelfLabel()
    {
        return UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_SELF;
    }
}
