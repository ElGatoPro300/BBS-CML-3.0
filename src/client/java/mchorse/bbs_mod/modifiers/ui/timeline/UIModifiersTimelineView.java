package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ModifierOwnershipTransfer;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.adapter.FormCapabilitiesBuilder;
import mchorse.bbs_mod.modifiers.keyframes.ModifierColumnInvariant;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBankSeeder;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeColumnSync;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeCompanionMove;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeCompanionRemove;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeChannelSeeder;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopePairSync;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.ui.ModifierKeyframeUiCleanup;
import mchorse.bbs_mod.modifiers.ui.ModifierOwnershipUi;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.picker.UIModifierPickerMenu;
import mchorse.bbs_mod.modifiers.ui.stack.UIModifierList;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragEndEvent;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragStartEvent;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIBooleanKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UINumericKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Shared Modifiers timeline: form stack mirrored + context stack owned here (4i).
 */
public class UIModifiersTimelineView extends UIElement
{
    private static final int VISIBLE_ROWS = 8;

    public final UILabel emptyHint;
    public final UIModifierList tracks;
    public final ModifierTrackListModel trackModel;
    public final UIKeyframeEditor keyframeEditor;

    private final ModifierTimelineHost host;
    private final ModifierTrackHeaderChrome headerChrome;

    private Form lastForm;
    private ModifierKeyframeMaps lastMaps;
    private ModifierStack lastContextStack;
    private String lastFingerprint = "";
    private UIModifierPanel boundTimelineInspector;
    private double lastInspectorSyncTick = Double.NaN;
    private String lastInspectorSyncToken = "";
    /**
     * Last tick from a selected keyframe of the active modifier. Survives
     * {@code pickKeyframe} remount when {@code editor} is briefly null (avoids
     * Form keys flashing the limb tree from the playhead tick).
     */
    private double stickyAnimatableTick = Double.NaN;
    private String stickyAnimatableInstanceId = "";

    public UIModifiersTimelineView(ModifierTimelineHost host)
    {
        this.host = host;
        this.trackModel = new ModifierTrackListModel();
        this.headerChrome = new ModifierTrackHeaderChrome(
            () -> this.trackModel,
            this::toggleModifierKeyframeBank,
            this::afterStackChange,
            this::openModifierInspectorFromHeader
        );

        this.emptyHint = UI.label(UIKeys.FILM_WORKSPACE_MODIFIERS_EMPTY).background();

        this.tracks = new UIModifierList((selected) ->
        {
        });
        this.tracks.h(UIStringList.DEFAULT_HEIGHT * VISIBLE_ROWS);
        this.tracks.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_REORDER_HINT, Direction.LEFT);

        UIKeyframeEditor editor = new UIKeyframeEditor(this.host.createKeyframesView())
            .target(this.host.getEditTarget())
            .editPanelTopOffset(this.host.getEditPanelTopOffset())
            .editPanelProvider(this::createModifierKeyframeSidePanel);

        if (this.host.getPickListener() != null)
        {
            editor.pickListener(this.host.getPickListener());
        }

        this.keyframeEditor = editor;
        this.keyframeEditor.setUndoId(this.host.getUndoId());
        this.keyframeEditor.view.duration(this.host.getDuration());
        this.keyframeEditor.view.trackHeaderChrome(this.headerChrome);
        this.keyframeEditor.view.pasteTickListener(this::onModifierDopeKeyPasted);
        this.keyframeEditor.view.keyframeInsertedListener(this::onModifierDopeKeyInserted);
        this.keyframeEditor.view.keyframeMovedListener(this::onModifierDopeKeyMoved);
        this.keyframeEditor.view.keyframeMovedCommittedListener(this::onModifierDopeKeyMovedCommitted);
        this.keyframeEditor.view.keyframeRemovedListener(this::onModifierDopeKeyRemoved);
        this.keyframeEditor.view.afterBulkTickMutation(this::onModifierBulkTickMutation);
        this.keyframeEditor.view.preSubmitKeyframes(this::finalizeModifierColumnMerges);
        this.keyframeEditor.view.groupCollapseListener(this::onModifierGroupCollapsed);
        this.keyframeEditor.view.cacheSheetExpander(new ModifierColumnCacheExpander(
            this.host::getModifierKeyframes,
            () -> this.trackModel
        ));
        this.headerChrome.setTopLevelHeights(this::measureTopLevelHeights);
        this.keyframeEditor.view.backgroundRenderer(context ->
            this.host.renderBackground(context, this.keyframeEditor.view)
        );

        this.context(this::fillContextMenu);
        this.tracks.context(this::fillContextMenu);
        this.emptyHint.context(this::fillContextMenu);
        this.keyframeEditor.view.context(this::fillContextMenu);

        this.keyframeEditor.relative(this).x(0).y(0).w(1F).h(1F);
        this.emptyHint.relative(this).x(0).y(0).w(1F).h(1F);
        this.tracks.setVisible(false);

        this.add(this.keyframeEditor, this.emptyHint, this.tracks);
        this.updateEmptyHint();
    }

    public int getLabelWidth()
    {
        return this.keyframeEditor.view.getLabelWidth();
    }

    /**
     * Re-bind tracks from the host form + context stacks and keyframe maps.
     */
    public void sync()
    {
        Form form = this.host.getForm();
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        ModifierStack contextStack = this.host.getContextModifierStack();

        this.trackModel.bind(form == null ? null : form.modifiers, contextStack);

        String fingerprint = this.trackModel.orderFingerprint() + "\0" + this.expandFingerprint();
        boolean identityChanged = form != this.lastForm
            || maps != this.lastMaps
            || contextStack != this.lastContextStack;

        if (!identityChanged && fingerprint.equals(this.lastFingerprint))
        {
            return;
        }

        /* Shared edit target keeps mounted panels across host swaps — drop stale ones. */
        if (identityChanged)
        {
            this.dismissEditPanel();
        }

        boolean resetView = this.lastForm == null || this.lastFingerprint.isEmpty();

        this.lastForm = form;
        this.lastMaps = maps;
        this.lastContextStack = contextStack;
        this.lastFingerprint = fingerprint;
        this.tracks.setStack(this.trackModel.getFormStack());
        this.updateEmptyHint();
        this.updateKeyframeSheets(maps);

        if (!identityChanged)
        {
            this.dismissEditPanelIfOrphaned();
        }

        if (resetView && !this.trackModel.isEmpty())
        {
            this.keyframeEditor.view.resetView();
        }
    }

    private void dismissEditPanel()
    {
        this.keyframeEditor.view.pickKeyframe(null);
    }

    /**
     * After a same-identity sheet rebuild (reorder / remove / expand), drop the
     * side panel if its keyframe channel is no longer present.
     */
    private void dismissEditPanelIfOrphaned()
    {
        if (this.keyframeEditor.editor == null)
        {
            return;
        }

        Keyframe keyframe = this.keyframeEditor.editor.getKeyframe();

        if (this.keyframeEditor.getSheet(keyframe) == null)
        {
            this.dismissEditPanel();
        }
    }

    public void forceResync()
    {
        this.lastFingerprint = "";
        this.sync();
    }

    /**
     * Compact ↔ expanded (approach B / P1): flip active bank on maps, S2-seed
     * the destination once if empty, mirror UI layout, rebuild sheets.
     */
    private void toggleModifierKeyframeBank(String instanceId)
    {
        if (instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (maps == null || modifier == null)
        {
            return;
        }

        ModifierKeyframeBank current = maps.getActiveBank(instanceId);
        ModifierKeyframeBank next = current == ModifierKeyframeBank.EXPANDED
            ? ModifierKeyframeBank.COMPACT
            : ModifierKeyframeBank.EXPANDED;
        Keyframe selected = this.keyframeEditor.view.getGraph() == null
            ? null
            : this.keyframeEditor.view.getGraph().getSelected();
        float tick = selected != null
            ? selected.getTick()
            : this.keyframeEditor.view.getTick();
        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        ModifierKeyframeBankSeeder.seedOnceIfEmpty(
            this.host.getKeyframeContext(),
            maps,
            instanceId,
            current,
            next,
            tick,
            modifier,
            type
        );
        maps.setActiveBank(instanceId, next);

        if (BBSSettings.editorLayoutSettings != null)
        {
            BBSSettings.editorLayoutSettings.setModifierTrackExpanded(
                instanceId,
                next == ModifierKeyframeBank.EXPANDED
            );
        }

        this.host.onModified();
        this.forceResync();
    }

    @Override
    public void render(UIContext context)
    {
        this.sync();
        this.syncBoundTimelineInspector();
        super.render(context);
    }

    /**
     * When the modifier inspector is open with a timeline sink, refresh mask /
     * scope / type fields if the resolved tick or selected key identity changed.
     */
    private void syncBoundTimelineInspector()
    {
        if (this.boundTimelineInspector == null || !this.boundTimelineInspector.hasParent())
        {
            this.boundTimelineInspector = null;
            this.lastInspectorSyncTick = Double.NaN;
            this.lastInspectorSyncToken = "";

            return;
        }

        Modifier modifier = this.boundTimelineInspector.getModifier();
        double tick = this.resolveAnimatableTick(modifier);
        String token = this.inspectorSyncToken(modifier);

        if (tick == this.lastInspectorSyncTick && token.equals(this.lastInspectorSyncToken))
        {
            return;
        }

        this.lastInspectorSyncTick = tick;
        this.lastInspectorSyncToken = token;
        this.boundTimelineInspector.resyncTimelineChrome();
    }

    private String inspectorSyncToken(Modifier modifier)
    {
        StringBuilder token = new StringBuilder();

        if (modifier != null)
        {
            token.append(modifier.instanceId.get());
        }

        token.append('@');

        Keyframe keyframe = null;

        if (this.keyframeEditor.editor != null)
        {
            keyframe = this.keyframeEditor.editor.getKeyframe();
        }

        if (keyframe == null && this.keyframeEditor.view.getGraph() != null)
        {
            keyframe = this.keyframeEditor.view.getGraph().getSelected();
        }

        if (keyframe != null)
        {
            token.append(System.identityHashCode(keyframe)).append(':').append(keyframe.getTick());
        }

        return token.toString();
    }

    private void updateKeyframeSheets(ModifierKeyframeMaps maps)
    {
        this.keyframeEditor.view.removeAllSheets();

        if (maps == null || this.trackModel.isEmpty())
        {
            return;
        }

        /* Mirror maps active-bank flags into layout chrome (UI affordance only). */
        if (BBSSettings.editorLayoutSettings != null)
        {
            for (ModifierTrackListModel.Entry entry : this.trackModel.getEntries())
            {
                String instanceId = entry.modifier().instanceId.get();

                BBSSettings.editorLayoutSettings.setModifierTrackExpanded(
                    instanceId,
                    maps.isExpandedBankActive(instanceId)
                );
            }
        }

        List<UIKeyframeElement> elements = ModifierKeyframeSheetBuilder.buildElements(
            this.trackModel.getEntries(),
            maps,
            maps::isExpandedBankActive,
            this::ownershipIcon
        );

        for (UIKeyframeElement element : elements)
        {
            this.keyframeEditor.view.addElement(element);
        }
    }

    private Icon ownershipIcon(ModifierTrackOwnership ownership)
    {
        if (ownership == ModifierTrackOwnership.CONTEXT)
        {
            return this.host.getContextOwnershipIcon();
        }

        return this.host.getFormOwnershipIcon();
    }

    private void onModifierGroupCollapsed(UIKeyframeGroup group)
    {
        if (BBSSettings.editorLayoutSettings == null || group == null)
        {
            return;
        }

        if (group instanceof ModifierTrackGroup modifierGroup)
        {
            BBSSettings.editorLayoutSettings.setModifierTrackFolded(
                ModifiersConstants.modifierTrackFoldKey(modifierGroup.instanceId),
                group.collapsed
            );

            return;
        }

        if (group instanceof ModifierCompanionTrackGroup companion)
        {
            BBSSettings.editorLayoutSettings.setModifierTrackFolded(
                companion.foldKey(),
                group.collapsed
            );
        }
    }

    private String expandFingerprint()
    {
        if (this.trackModel.isEmpty())
        {
            return "";
        }

        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        StringBuilder builder = new StringBuilder();

        builder.append(BBSSettings.modifiersShowCompanionTracks != null
            && BBSSettings.modifiersShowCompanionTracks.get() ? '1' : '0').append('\n');

        for (ModifierTrackListModel.Entry entry : this.trackModel.getEntries())
        {
            String id = entry.modifier().instanceId.get();

            if (maps != null && maps.isExpandedBankActive(id))
            {
                builder.append(id).append('\n');
            }
        }

        return builder.toString();
    }

    /**
     * Side panel when a keyframe is picked.
     * <ul>
     *   <li>Expanded package parent: common chrome only (enabled is in chrome).</li>
     *   <li>Expanded dope child: factory only (value field + param label).</li>
     *   <li>Expanded companion weight (mask/targets): factory only, clamped 0…1.</li>
     *   <li>Expanded unified Scope companion: factory chrome + Form/Limb cycle.</li>
     *   <li>Compact package track: factory (primary hidden) + full modifier inspector.</li>
     * </ul>
     */
    private UIElement createModifierKeyframeSidePanel(Keyframe keyframe)
    {
        /* pickKeyframe clears editor before this runs — pin sticky from the
         * picked key so fill()/scope chrome use the correct tick immediately. */
        if (keyframe != null)
        {
            UIKeyframeSheet earlySheet = this.keyframeEditor.getSheet(keyframe);
            String earlyId = earlySheet == null ? "" : ModifierKeyframePaths.extractInstanceId(earlySheet.id);

            if (!earlyId.isEmpty())
            {
                this.stickyAnimatableInstanceId = earlyId;
                this.stickyAnimatableTick = keyframe.getTick();
            }
        }

        UIKeyframeSheet sheet = this.keyframeEditor.getSheet(keyframe);

        if (this.isExpandedPackageSheet(sheet))
        {
            String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);

            return this.asScrollableSidePanel(
                this.createModifierInspectorForInstance(instanceId, true)
            );
        }

        if (this.isExpandedScopeCompanionSheet(sheet))
        {
            return this.createScopeCompanionSidePanel(keyframe, sheet);
        }

        UIKeyframeFactory factory = UIKeyframeFactory.createPanel(keyframe, this.keyframeEditor.view);
        boolean expandedChild = this.isExpandedDopeChildSheet(sheet);
        boolean companionWeight = this.isExpandedCompanionWeightSheet(sheet);

        if (factory == null)
        {
            return this.asScrollableSidePanel(
                expandedChild || companionWeight ? null : this.createModifierInspector(keyframe)
            );
        }

        if (expandedChild || companionWeight)
        {
            IKey paramLabel = this.paramLabelForSheet(sheet);

            if (factory instanceof UINumericKeyframeFactory numeric)
            {
                if (companionWeight)
                {
                    numeric.limitPrimaryValue(0D, 1D);
                }

                numeric.showPrimaryValueWithLabel(paramLabel);
            }
            else if (factory instanceof UIBooleanKeyframeFactory boolFactory)
            {
                boolFactory.showPrimaryValueWithLabel(paramLabel);
            }

            return factory;
        }

        if (factory instanceof UINumericKeyframeFactory numeric)
        {
            numeric.hidePrimaryValueField();
        }

        UIElement inspector = this.createModifierInspector(keyframe);

        if (inspector != null)
        {
            factory.scroll.add(inspector.marginTop(UIConstants.SECTION_GAP));
        }

        return factory;
    }

    /**
     * Unified Scope companion: tick/interp factory chrome without a free float,
     * Form↔Limb cycle, and independent 0…1 weight trackpads for each scope.
     */
    private UIElement createScopeCompanionSidePanel(Keyframe keyframe, UIKeyframeSheet sheet)
    {
        String instanceId = sheet == null ? "" : ModifierKeyframePaths.extractInstanceId(sheet.id);
        Modifier modifier = this.trackModel.findModifier(instanceId);
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        float[] weights = this.readScopeCompanionWeights(instanceId, keyframe);
        float tick = this.scopeCompanionTick(modifier, keyframe);

        ModifierTimelineAnimatableSink sink = null;

        if (modifier != null && maps != null)
        {
            sink = new ModifierTimelineAnimatableSink(
                modifier,
                maps,
                this.host.getKeyframeContext(),
                () -> tick,
                this.keyframeEditor.view,
                this.host::onModified
            );
        }

        ModifierTimelineAnimatableSink scopeSink = sink;
        UITrackpad[] pads = new UITrackpad[2];

        pads[0] = new UITrackpad((v) ->
        {
            if (scopeSink == null || pads[1] == null || v == null)
            {
                return;
            }

            this.writeScopeCompanionWeights(
                scopeSink, instanceId, keyframe, v.floatValue(), (float) pads[1].getValue()
            );
        });
        pads[1] = new UITrackpad((v) ->
        {
            if (scopeSink == null || pads[0] == null || v == null)
            {
                return;
            }

            this.writeScopeCompanionWeights(
                scopeSink, instanceId, keyframe, (float) pads[0].getValue(), v.floatValue()
            );
        });

        pads[0].limit(0D, 1D).setValue(weights[0]);
        pads[1].limit(0D, 1D).setValue(weights[1]);
        this.wireScopeCompanionTrackpad(pads[0], scopeSink);
        this.wireScopeCompanionTrackpad(pads[1], scopeSink);

        UIButton scopeButton = new UIButton(this.scopeCompanionButtonLabel(weights[0], weights[1]), (b) ->
        {
            this.cycleScopeCompanion(instanceId, keyframe);

            if (keyframe != null)
            {
                this.keyframeEditor.showEditPanel(this.createModifierKeyframeSidePanel(keyframe));
            }
            else if (sheet != null)
            {
                this.keyframeEditor.showEditPanel(this.createScopeCompanionSidePanel(null, sheet));
            }
        });

        UIElement chrome = new UIElement();
        UIElement scopeRow = UI.labelRow(this.paramLabelForSheet(sheet), scopeButton);
        UIElement formRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_FORM, pads[0]);
        UIElement limbRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_LIMB, pads[1]);

        chrome.column(UIConstants.SECTION_GAP).vertical().stretch();
        chrome.add(scopeRow, formRow, limbRow);

        if (keyframe == null)
        {
            return this.asScrollableSidePanel(chrome);
        }

        UIKeyframeFactory factory = UIKeyframeFactory.createPanel(keyframe, this.keyframeEditor.view);

        if (factory == null)
        {
            return this.asScrollableSidePanel(chrome);
        }

        if (factory instanceof UINumericKeyframeFactory numeric)
        {
            numeric.hidePrimaryValueField();
        }

        if (factory.scroll.getChildren().isEmpty())
        {
            factory.scroll.add(chrome);
        }
        else
        {
            factory.scroll.addBefore(factory.scroll.getChildren().get(0), chrome);
        }

        return factory;
    }

    private float scopeCompanionTick(Modifier modifier, Keyframe keyframe)
    {
        if (keyframe != null)
        {
            return keyframe.getTick();
        }

        return modifier == null ? 0F : (float) this.resolveAnimatableTick(modifier);
    }

    private float[] readScopeCompanionWeights(String instanceId, Keyframe keyframe)
    {
        Modifier modifier = this.trackModel.findModifier(instanceId);
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        if (modifier == null || maps == null)
        {
            return new float[] {1F, 0F};
        }

        float tick = this.scopeCompanionTick(modifier, keyframe);

        return new float[] {
            ModifierScopeWeights.resolveForm(
                this.host.getKeyframeContext(), maps, instanceId, tick, modifier.targetFilter
            ),
            ModifierScopeWeights.resolveLimb(
                this.host.getKeyframeContext(), maps, instanceId, tick, modifier.targetFilter
            )
        };
    }

    private IKey scopeCompanionButtonLabel(float wForm, float wLimb)
    {
        return wLimb > wForm
            ? UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_LIMB
            : UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_FORM;
    }

    private void wireScopeCompanionTrackpad(UITrackpad trackpad, ModifierTimelineAnimatableSink sink)
    {
        if (trackpad == null || sink == null)
        {
            return;
        }

        trackpad.getEvents().register(UITrackpadDragStartEvent.class, (e) -> sink.beginEdit());
        trackpad.getEvents().register(UITrackpadDragEndEvent.class, (e) -> sink.endEdit());
    }

    /**
     * Writes both scope weights in one undo batch when already editing; otherwise
     * opens a short batch so Form/Limb stay keyed together at the tick.
     */
    private void writeScopeCompanionWeights(
        ModifierTimelineAnimatableSink sink,
        String instanceId,
        Keyframe keyframe,
        float form,
        float limb
    )
    {
        if (sink == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        float clampedForm = form < 0F ? 0F : (form > 1F ? 1F : form);
        float clampedLimb = limb < 0F ? 0F : (limb > 1F ? 1F : limb);
        boolean batching = sink.isEditing();

        this.stickyAnimatableInstanceId = instanceId;
        this.stickyAnimatableTick = this.scopeCompanionTick(
            this.trackModel.findModifier(instanceId), keyframe
        );

        if (!batching)
        {
            sink.beginEdit();
        }

        try
        {
            sink.writeFloat("scope/" + ModifierKeyframePaths.SCOPE_FORM, clampedForm);
            sink.writeFloat("scope/" + ModifierKeyframePaths.SCOPE_LIMB, clampedLimb);
        }
        finally
        {
            if (!batching)
            {
                sink.endEdit();
            }
        }
    }

    private void cycleScopeCompanion(String instanceId, Keyframe keyframe)
    {
        float[] weights = this.readScopeCompanionWeights(instanceId, keyframe);
        boolean preferLimb = weights[1] >= weights[0];
        Modifier modifier = this.trackModel.findModifier(instanceId);
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        if (modifier == null || maps == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        float tick = this.scopeCompanionTick(modifier, keyframe);

        this.stickyAnimatableInstanceId = instanceId;
        this.stickyAnimatableTick = tick;

        ModifierTimelineAnimatableSink sink = new ModifierTimelineAnimatableSink(
            modifier,
            maps,
            this.host.getKeyframeContext(),
            () -> tick,
            this.keyframeEditor.view,
            this.host::onModified
        );

        this.writeScopeCompanionWeights(
            sink,
            instanceId,
            keyframe,
            preferLimb ? 1F : 0F,
            preferLimb ? 0F : 1F
        );
    }

    private boolean isExpandedPackageSheet(UIKeyframeSheet sheet)
    {
        if (sheet == null)
        {
            return false;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        return maps != null
            && maps.isExpandedBankActive(instanceId)
            && ModifierKeyframeColumnSync.isPackageParam(paramId);
    }

    private boolean isExpandedDopeChildSheet(UIKeyframeSheet sheet)
    {
        if (sheet == null)
        {
            return false;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);

        if (instanceId.isEmpty() || paramId.isEmpty()
            || ModifierKeyframeColumnSync.isPackageParam(paramId)
            || ModifierKeyframePaths.isMaskPath(sheet.id)
            || ModifierKeyframePaths.isScopePath(sheet.id)
            || ModifierKeyframePaths.isTargetPath(sheet.id))
        {
            return false;
        }

        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        if (maps == null || !maps.isExpandedBankActive(instanceId))
        {
            return false;
        }

        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (modifier == null)
        {
            return false;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());
        List<String> dope = type == null ? List.of() : type.getDopeTrackParams();

        return dope != null && dope.contains(paramId);
    }

    /**
     * Expanded companion mask / limb-target rows: factory-only numeric weights.
     */
    private boolean isExpandedCompanionWeightSheet(UIKeyframeSheet sheet)
    {
        if (sheet == null || sheet.id == null)
        {
            return false;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);

        if (instanceId.isEmpty())
        {
            return false;
        }

        if (!ModifierKeyframePaths.isMaskPath(sheet.id)
            && !ModifierKeyframePaths.isTargetPath(sheet.id))
        {
            return false;
        }

        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        return maps != null && maps.isExpandedBankActive(instanceId);
    }

    /**
     * Unified Scope companion (backed by {@code scope/form}; limb is the pair).
     */
    private boolean isExpandedScopeCompanionSheet(UIKeyframeSheet sheet)
    {
        if (sheet == null || sheet.id == null || !ModifierKeyframePaths.isScopePath(sheet.id))
        {
            return false;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);

        if (instanceId.isEmpty())
        {
            return false;
        }

        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        return maps != null && maps.isExpandedBankActive(instanceId);
    }

    private IKey paramLabelForSheet(UIKeyframeSheet sheet)
    {
        if (sheet == null)
        {
            return IKey.EMPTY;
        }

        if (sheet.title != null)
        {
            return sheet.title;
        }

        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);

        return IKey.constant(paramId.isEmpty() ? "?" : paramId);
    }

    /**
     * Inspector-only side panel (no {@link UIKeyframeFactory}): same scroll
     * chrome as the factory so tall type panels do not overflow.
     */
    private UIElement asScrollableSidePanel(UIElement content)
    {
        if (content == null)
        {
            return null;
        }

        UIElement root = new UIElement();
        UIScrollView scroll = UI.scrollView(UIConstants.MARGIN, Math.max(UIConstants.SCROLL_PADDING, 4));

        scroll.scroll.cancelScrolling();
        scroll.full(root);
        scroll.add(content);
        root.add(scroll);

        return root;
    }

    /**
     * Label-strip click on a modifier track (no keyframe required): mount the
     * type inspector on the shared edit target.
     */
    private void openModifierInspectorFromHeader(UIKeyframeElement element)
    {
        String instanceId = null;

        if (element instanceof ModifierTrackGroup group)
        {
            instanceId = group.instanceId;
        }
        else if (element instanceof UIKeyframeSheet sheet)
        {
            if (this.isExpandedScopeCompanionSheet(sheet))
            {
                this.keyframeEditor.showEditPanel(this.createScopeCompanionSidePanel(null, sheet));

                return;
            }

            instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        }

        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        boolean commonOnly = instanceId != null
            && maps != null
            && maps.isExpandedBankActive(instanceId);
        UIElement panel = this.asScrollableSidePanel(
            this.createModifierInspectorForInstance(instanceId, commonOnly)
        );

        if (panel != null)
        {
            this.keyframeEditor.showEditPanel(panel);
        }
    }

    /**
     * Same chrome as the form editor, but animatable params write keys via
     * {@link ModifierAnimatableSink} (form defaults stay intact).
     */
    private UIElement createModifierInspector(Keyframe keyframe)
    {
        UIKeyframeSheet sheet = this.keyframeEditor.getSheet(keyframe);

        if (sheet == null)
        {
            return null;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);

        return this.createModifierInspectorForInstance(instanceId, false);
    }

    private UIElement createModifierInspectorForInstance(String instanceId)
    {
        return this.createModifierInspectorForInstance(instanceId, false);
    }

    private UIElement createModifierInspectorForInstance(String instanceId, boolean commonChromeOnly)
    {
        Form form = this.host.getForm();
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        if (form == null || maps == null || instanceId == null || instanceId.isEmpty())
        {
            return null;
        }

        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (modifier == null)
        {
            return null;
        }

        IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(modifier.getType());

        if (descriptor == null)
        {
            return null;
        }

        UIModifierPanel panel = descriptor.createEditorPanel(modifier);

        if (panel == null)
        {
            return null;
        }

        panel.setAnimatableSink(new ModifierTimelineAnimatableSink(
            modifier,
            maps,
            this.host.getKeyframeContext(),
            () -> this.resolveAnimatableTick(modifier),
            this.keyframeEditor.view,
            this.host::onModified
        ));
        panel.setCommonChromeOnly(commonChromeOnly);
        panel.setForm(form);
        panel.fill(modifier);
        this.boundTimelineInspector = panel;
        this.lastInspectorSyncTick = this.resolveAnimatableTick(modifier);
        this.lastInspectorSyncToken = this.inspectorSyncToken(modifier);

        return panel;
    }

    /**
     * Alt+click / clipboard paste of a visible dope key does not include hidden
     * companion channels — sample scope/mask/targets at the source onto dest,
     * then enforce the parent↔dope column invariant at the destination.
     */
    private void onModifierDopeKeyPasted(UIKeyframeSheet sheet, float sourceTick, float destTick)
    {
        if (this.isExpandedScopeCompanionSheet(sheet))
        {
            String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
            ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

            if (maps != null && !instanceId.isEmpty())
            {
                ModifierScopePairSync.pasteSibling(maps, instanceId, sourceTick, destTick);
                this.host.onModified();
            }

            return;
        }

        if (!this.isModifierDopeSheet(sheet))
        {
            return;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (maps == null || modifier == null)
        {
            return;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        ModifierColumnInvariant.afterPaste(
            this.host.getKeyframeContext(),
            maps,
            instanceId,
            type,
            modifier.targetFilter,
            modifier.componentMask,
            modifier,
            paramId,
            sourceTick,
            destTick
        );
        this.host.onModified();
    }

    /**
     * After scale / spread / round / stack (and future bulk tick ops): repair
     * package ↔ dope columns for every modifier sheet currently on the graph.
     */
    private void onModifierBulkTickMutation()
    {
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        if (maps == null || this.trackModel == null || this.keyframeEditor == null)
        {
            return;
        }

        Set<String> repaired = new HashSet<>();

        for (UIKeyframeSheet sheet : this.keyframeEditor.view.getGraph().getSheets())
        {
            if (sheet == null || sheet.id == null)
            {
                continue;
            }

            String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);

            if (instanceId.isEmpty() || !repaired.add(instanceId))
            {
                continue;
            }

            Modifier modifier = this.trackModel.findModifier(instanceId);

            if (modifier == null)
            {
                continue;
            }

            IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

            ModifierColumnInvariant.repairInstance(maps, modifier, type);
        }

        this.host.onModified();
    }

    /**
     * Before {@code setTickBy}: column anchor relocates sibling dope +
     * inspector companions. Expanded dope children keep C1 (no companion move).
     * Compact visible track (first dope param) is a column anchor.
     */
    private void onModifierDopeKeyMoved(UIKeyframeSheet sheet, float sourceTick, float destTick)
    {
        if (this.isExpandedScopeCompanionSheet(sheet))
        {
            String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
            ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

            if (maps != null && !instanceId.isEmpty())
            {
                ModifierScopePairSync.moveSibling(maps, instanceId, sourceTick, destTick - sourceTick);
                this.stickyAnimatableInstanceId = instanceId;
                this.stickyAnimatableTick = destTick;
            }

            return;
        }

        if (!this.isModifierDopeSheet(sheet))
        {
            return;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (maps == null || instanceId.isEmpty() || modifier == null)
        {
            return;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());
        float diff = destTick - sourceTick;

        if (ModifierKeyframeColumnSync.isPackageParam(paramId))
        {
            ModifierKeyframeColumnSync.moveChildrenWithParent(
                maps, instanceId, type, sourceTick, diff
            );
            ModifierKeyframeCompanionMove.moveBy(maps, instanceId, sourceTick, diff);
        }
        else if (ModifierKeyframeColumnSync.isCompactVisibleParam(maps, instanceId, type, paramId))
        {
            ModifierKeyframeColumnSync.moveOtherDopeParams(
                maps, instanceId, type, paramId, sourceTick, diff
            );
            ModifierKeyframeCompanionMove.moveBy(maps, instanceId, sourceTick, diff);
        }

        this.stickyAnimatableInstanceId = instanceId;
        this.stickyAnimatableTick = destTick;
    }

    /**
     * After {@code setTickBy}: bind parent / orphan cleanup every frame.
     * S1 coalesce only when {@code dirty} (discrete nudge) — live drag defers
     * merge to {@link #finalizeModifierColumnMerges} so overlapping another key
     * on the same track does not delete it mid-gesture.
     */
    private void onModifierDopeKeyMovedCommitted(
        UIKeyframeSheet sheet,
        float sourceTick,
        float destTick,
        boolean dirty
    )
    {
        if (this.isExpandedScopeCompanionSheet(sheet))
        {
            String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
            ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

            if (maps != null && !instanceId.isEmpty() && dirty)
            {
                ModifierScopePairSync.coalesceAt(maps, instanceId, destTick);
            }

            if (!instanceId.isEmpty())
            {
                this.stickyAnimatableInstanceId = instanceId;
                this.stickyAnimatableTick = destTick;
            }

            this.host.onModified();

            return;
        }

        if (!this.isModifierDopeSheet(sheet))
        {
            return;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (maps == null || instanceId.isEmpty() || modifier == null)
        {
            return;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());
        boolean columnAnchor = ModifierKeyframeColumnSync.isColumnAnchorParam(
            maps, instanceId, type, paramId
        );

        if (!columnAnchor)
        {
            ModifierKeyframeColumnSync.ensureParentAt(maps, instanceId, modifier, destTick);
            ModifierKeyframeColumnSync.removeOrphanParent(maps, instanceId, type, sourceTick);
        }
        else if (ModifierKeyframeColumnSync.isCompactVisibleParam(maps, instanceId, type, paramId))
        {
            /* Compact amount move: keep enabled parent bound to the new tick. */
            ModifierKeyframeColumnSync.ensureParentAt(maps, instanceId, modifier, destTick);
            ModifierKeyframeColumnSync.removeOrphanParent(maps, instanceId, type, sourceTick);
        }

        if (dirty)
        {
            Keyframe keep = null;

            for (Keyframe keyframe : sheet.selection.getSelected())
            {
                if (keyframe != null && Math.abs(keyframe.getTick() - destTick) <= 1.0E-4F)
                {
                    keep = keyframe;
                    break;
                }
            }

            this.coalesceModifierSelectionAt(
                sheet, maps, instanceId, type, paramId, destTick, keep
            );
            sheet.rebindSelection(keep == null ? List.of() : List.of(keep));
        }

        this.stickyAnimatableInstanceId = instanceId;
        this.stickyAnimatableTick = destTick;
        this.host.onModified();
    }

    /**
     * Before undo submit: S1/C1 coalesce for selected modifier keys at their
     * current ticks (end of dope drag / tick trackpad).
     */
    private void finalizeModifierColumnMerges()
    {
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        if (maps == null || this.keyframeEditor == null || this.keyframeEditor.view.getGraph() == null)
        {
            return;
        }

        for (UIKeyframeSheet sheet : this.keyframeEditor.view.getGraph().getSheets())
        {
            if (!sheet.selection.hasAny())
            {
                continue;
            }

            if (this.isExpandedScopeCompanionSheet(sheet))
            {
                String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);

                if (!instanceId.isEmpty())
                {
                    List<Keyframe> kept = new ArrayList<>();

                    for (Keyframe keyframe : sheet.selection.getSelected())
                    {
                        if (keyframe == null)
                        {
                            continue;
                        }

                        ModifierScopePairSync.coalesceAt(
                            maps, instanceId, keyframe.getTick(), keyframe
                        );
                        kept.add(keyframe);
                    }

                    sheet.rebindSelection(kept);
                }

                continue;
            }

            if (!this.isModifierDopeSheet(sheet))
            {
                continue;
            }

            String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
            String paramId = ModifierKeyframePaths.extractParamId(sheet.id);
            Modifier modifier = this.trackModel.findModifier(instanceId);

            if (modifier == null)
            {
                continue;
            }

            IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

            List<Keyframe> selected = new ArrayList<>(sheet.selection.getSelected());
            List<Keyframe> kept = new ArrayList<>();

            for (Keyframe keyframe : selected)
            {
                if (keyframe == null)
                {
                    continue;
                }

                Keyframe keep = this.coalesceModifierSelectionAt(
                    sheet, maps, instanceId, type, paramId, keyframe.getTick(), keyframe
                );

                if (keep != null)
                {
                    kept.add(keep);
                }
            }

            sheet.rebindSelection(kept);
        }
    }

    private Keyframe coalesceModifierSelectionAt(
        UIKeyframeSheet sheet,
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        String paramId,
        float destTick,
        Keyframe keep
    )
    {
        if (ModifierKeyframeColumnSync.isColumnAnchorParam(maps, instanceId, type, paramId))
        {
            Keyframe packageKeep = ModifierKeyframeColumnSync.isPackageParam(paramId) ? keep : null;

            ModifierKeyframeColumnSync.coalesceColumnAt(
                maps, instanceId, type, destTick, packageKeep
            );

            if (ModifierKeyframeColumnSync.isCompactVisibleParam(maps, instanceId, type, paramId))
            {
                ModifierKeyframeColumnSync.coalesceKeep(sheet.channel, destTick, keep);
            }

            /* Companions at dest: incoming already moved; drop duplicates. */
            String prefix = ModifierKeyframePaths.bankPrefix(instanceId, maps.getActiveBank(instanceId));

            maps.forEachPath(path ->
            {
                if (path == null || !path.startsWith(prefix))
                {
                    return;
                }

                if (ModifierKeyframePaths.isScopePath(path)
                    || ModifierKeyframePaths.isMaskPath(path)
                    || ModifierKeyframePaths.isTargetPath(path))
                {
                    ModifierKeyframeColumnSync.coalesceKeep(maps.get(path), destTick, null);
                }
            });
        }
        else
        {
            ModifierKeyframeColumnSync.coalesceKeep(sheet.channel, destTick, keep);
        }

        return keep;
    }

    /**
     * Delete of a visible dope key: column anchor wipes sibling dope +
     * companions; expanded child may drop orphan parent / companions.
     */
    private void onModifierDopeKeyRemoved(UIKeyframeSheet sheet, float sourceTick, float destTick)
    {
        if (this.isExpandedScopeCompanionSheet(sheet))
        {
            String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
            ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

            if (maps != null && !instanceId.isEmpty())
            {
                ModifierScopePairSync.removeSibling(maps, instanceId, sourceTick);
                this.host.onModified();
            }

            return;
        }

        if (!this.isModifierDopeSheet(sheet))
        {
            return;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (maps == null || instanceId.isEmpty() || modifier == null)
        {
            return;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        if (ModifierKeyframeColumnSync.isPackageParam(paramId))
        {
            ModifierKeyframeColumnSync.removeChildrenWithParent(
                maps, instanceId, type, sourceTick
            );
            ModifierKeyframeCompanionRemove.removeAt(maps, instanceId, sourceTick);
        }
        else if (ModifierKeyframeColumnSync.isCompactVisibleParam(maps, instanceId, type, paramId))
        {
            ModifierKeyframeColumnSync.removeOtherDopeParams(
                maps, instanceId, type, paramId, sourceTick
            );
            ModifierKeyframeCompanionRemove.removeAt(maps, instanceId, sourceTick);
            ModifierKeyframeColumnSync.removeOrphanParent(
                maps, instanceId, type, sourceTick
            );
        }
        else
        {
            ModifierKeyframeColumnSync.removeOrphanParent(
                maps, instanceId, type, sourceTick
            );
            ModifierKeyframeCompanionRemove.removeAtIfNoDopeLeft(
                maps, instanceId, type, sourceTick
            );
        }

        this.host.onModified();
    }

    /**
     * Ctrl+click (and other dope inserts): keep parent/child column complete,
     * then pin exclusive scope when scope is already keyed.
     */
    private void onModifierDopeKeyInserted(UIKeyframeSheet sheet, float sourceTick, float destTick)
    {
        if (this.isExpandedScopeCompanionSheet(sheet))
        {
            float tick = destTick;
            String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
            ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
            Modifier modifier = this.trackModel.findModifier(instanceId);

            if (maps != null && modifier != null)
            {
                this.stickyAnimatableInstanceId = instanceId;
                this.stickyAnimatableTick = tick;

                IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());
                String scopeId = ModifierKeyframePaths.extractScopeId(sheet.id);
                float written = 1F;

                if (sheet.channel != null)
                {
                    for (Object raw : sheet.channel.getKeyframes())
                    {
                        if (!(raw instanceof Keyframe keyframe))
                        {
                            continue;
                        }

                        if (Math.abs(keyframe.getTick() - tick) > 1.0E-4F)
                        {
                            continue;
                        }

                        Object value = keyframe.getValue();

                        if (value instanceof Number number)
                        {
                            written = number.floatValue();
                        }

                        break;
                    }
                }

                ModifierScopeChannelSeeder.ensureComplementaryKeyAtTick(
                    maps, instanceId, type, tick, scopeId, written
                );
                this.host.onModified();
            }

            return;
        }

        if (!this.isModifierDopeSheet(sheet))
        {
            return;
        }

        float tick = destTick;
        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (maps == null || modifier == null)
        {
            return;
        }

        this.stickyAnimatableInstanceId = instanceId;
        this.stickyAnimatableTick = tick;

        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        ModifierColumnInvariant.afterParamWrite(maps, modifier, type, paramId, tick);
        ModifierScopeChannelSeeder.pinExclusiveScopeAtTick(
            maps,
            instanceId,
            modifier.targetFilter,
            type,
            this.host.getKeyframeContext(),
            tick
        );
        this.host.onModified();
    }

    private boolean isModifierDopeSheet(UIKeyframeSheet sheet)
    {
        if (sheet == null || sheet.id == null)
        {
            return false;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);

        if (instanceId.isEmpty() || paramId.isEmpty())
        {
            return false;
        }

        return !ModifierKeyframePaths.isMaskPath(sheet.id)
            && !ModifierKeyframePaths.isScopePath(sheet.id)
            && !ModifierKeyframePaths.isTargetPath(sheet.id);
    }

    /**
     * Tick for sink/inspector: factory keyframe → dope selection → sticky →
     * playhead. Dope selection / sticky matter while {@code pickKeyframe}
     * remounts the panel and {@code editor} is still null.
     */
    private double resolveAnimatableTick(Modifier modifier)
    {
        if (modifier == null)
        {
            return this.keyframeEditor.view.getTick();
        }

        String wantId = modifier.instanceId.get();

        if (this.keyframeEditor.editor != null)
        {
            double tick = this.tickIfModifierKeyframe(this.keyframeEditor.editor.getKeyframe(), wantId);

            if (!Double.isNaN(tick))
            {
                return tick;
            }
        }

        if (this.keyframeEditor.view.getGraph() != null)
        {
            double tick = this.tickIfModifierKeyframe(this.keyframeEditor.view.getGraph().getSelected(), wantId);

            if (!Double.isNaN(tick))
            {
                return tick;
            }
        }

        if (wantId.equals(this.stickyAnimatableInstanceId) && !Double.isNaN(this.stickyAnimatableTick))
        {
            return this.stickyAnimatableTick;
        }

        return this.keyframeEditor.view.getTick();
    }

    private double tickIfModifierKeyframe(Keyframe keyframe, String wantInstanceId)
    {
        if (keyframe == null || wantInstanceId == null || wantInstanceId.isEmpty())
        {
            return Double.NaN;
        }

        UIKeyframeSheet sheet = this.keyframeEditor.getSheet(keyframe);

        if (sheet == null)
        {
            return Double.NaN;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);

        if (!wantInstanceId.equals(instanceId))
        {
            return Double.NaN;
        }

        this.stickyAnimatableInstanceId = instanceId;
        this.stickyAnimatableTick = keyframe.getTick();

        return this.stickyAnimatableTick;
    }

    private void fillContextMenu(ContextMenuManager menu)
    {
        Form form = this.host.getForm();

        if (form == null)
        {
            return;
        }

        UIContext context = this.getContext();

        if (context != null && !this.trackModel.isEmpty())
        {
            UIKeyframeSheet sheet = this.keyframeEditor.view.getDopeSheet().getSheet(context.mouseY);

            if (sheet != null)
            {
                String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
                Modifier modifier = this.trackModel.findModifier(instanceId);
                ModifierTrackOwnership ownership = this.trackModel.ownershipOf(instanceId);
                ModifierStack owningStack = this.trackModel.getStack(ownership);

                if (modifier != null && owningStack != null)
                {
                    int visual = this.trackModel.visualIndexOf(instanceId);
                    int total = this.trackModel.entryCount();

                    if (visual > 0)
                    {
                        menu.action(Icons.MOVE_UP, UIKeys.FORMS_EDITOR_CONTEXT_MOVE_UP, () ->
                        {
                            if (this.trackModel.moveVisual(visual, visual - 1))
                            {
                                this.afterStackChange();
                            }
                        });
                    }

                    if (visual >= 0 && visual < total - 1)
                    {
                        menu.action(Icons.MOVE_DOWN, UIKeys.FORMS_EDITOR_CONTEXT_MOVE_DOWN, () ->
                        {
                            if (this.trackModel.moveVisual(visual, visual + 1))
                            {
                                this.afterStackChange();
                            }
                        });
                    }

                    ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

                    if (maps != null)
                    {
                        menu.action(Icons.CLOSE, UIKeys.FORMS_EDITORS_MODIFIERS_CLEAR_KEYS, () ->
                        {
                            maps.removeChannelsForInstance(modifier.instanceId.get());
                            this.afterStackChange();
                        });
                    }

                    if (ownership == ModifierTrackOwnership.CONTEXT
                        && this.isDemoteContext(this.host.getKeyframeContext()))
                    {
                        menu.action(Icons.MORPH, UIKeys.FORMS_EDITORS_MODIFIERS_ADD_TO_FORM_BASE, () ->
                            this.demoteToFormBase(modifier, owningStack, maps)
                        ).tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ADD_TO_FORM_BASE_TOOLTIP);
                    }

                    menu.action(Icons.REMOVE, UIKeys.FORMS_EDITORS_MODIFIERS_REMOVE, Colors.RED, () ->
                        this.removeModifier(context, form, modifier, ownership, maps)
                    );
                }
            }
        }

        menu.action(Icons.ADD, UIKeys.FORMS_EDITORS_MODIFIERS_ADD, () -> this.openPicker(form));
    }

    private void demoteToFormBase(Modifier modifier, ModifierStack contextStack, ModifierKeyframeMaps maps)
    {
        Form form = this.host.getForm();

        if (form == null || modifier == null || contextStack == null)
        {
            return;
        }

        float tick = this.keyframeEditor.view.getTick();

        ModifierOwnershipTransfer.demoteContextToForm(
            form,
            contextStack,
            modifier,
            maps,
            this.host.getKeyframeContext(),
            tick
        );
        this.afterStackChange();
    }

    /** Film replay and animation-state context stacks can bake → form (4k-c). */
    private boolean isDemoteContext(ModifierKeyframeContext context)
    {
        return context == ModifierKeyframeContext.FILM_REPLAY
            || context == ModifierKeyframeContext.ANIMATION_STATE;
    }

    private void removeModifier(
        UIContext context,
        Form form,
        Modifier modifier,
        ModifierTrackOwnership ownership,
        ModifierKeyframeMaps maps
    )
    {
        if (ownership == ModifierTrackOwnership.CONTEXT)
        {
            /* Clear keys + remove — no KEEP_KEYS gate (4j UX). */
            if (maps != null)
            {
                maps.removeChannelsForInstance(modifier.instanceId.get());
            }

            ModifierStack contextStack = this.trackModel.getContextStack();

            if (contextStack != null)
            {
                contextStack.removeModifier(modifier);
            }

            if (BBSSettings.editorLayoutSettings != null)
            {
                BBSSettings.editorLayoutSettings.setModifierTrackExpanded(modifier.instanceId.get(), false);
            }

            this.afterStackChange();

            return;
        }

        /* Form-owned: promote to keyed contexts when keys exist; else hard-remove. */
        boolean hadKeys = ModifierKeyframeUiCleanup.hasKeysForModifier(context, form, modifier);

        if (!ModifierOwnershipUi.removeOrPromoteFromForm(context, form, modifier))
        {
            return;
        }

        if (hadKeys && context != null)
        {
            context.notifyInfo(UIKeys.FORMS_EDITORS_MODIFIERS_PROMOTED_TO_CONTEXT);
        }

        if (BBSSettings.editorLayoutSettings != null)
        {
            BBSSettings.editorLayoutSettings.setModifierTrackExpanded(modifier.instanceId.get(), false);
        }

        this.afterStackChange();
    }

    private List<Integer> measureTopLevelHeights()
    {
        List<Integer> heights = new ArrayList<>();
        UIKeyframeDopeSheet dope = this.keyframeEditor.view.getDopeSheet();

        if (dope == null)
        {
            return heights;
        }

        for (UIKeyframeElement element : dope.getElements())
        {
            heights.add(dope.measureElementHeight(element));
        }

        return heights;
    }

    private void openPicker(Form form)
    {
        UIContext context = this.getContext();

        if (context == null || form == null)
        {
            return;
        }

        context.replaceContextMenu(new UIModifierPickerMenu(
            FormCapabilitiesBuilder.from(form),
            this::addModifierType,
            null
        ));
    }

    private void addModifierType(Link type)
    {
        Form form = this.host.getForm();
        ModifierStack contextStack = this.host.getContextModifierStack();

        if (form == null || contextStack == null || type == null)
        {
            return;
        }

        this.trackModel.bind(form.modifiers, contextStack);

        Modifier modifier = ModifierRegistry.INSTANCE.create(type);

        this.trackModel.ensureUniqueInstanceId(modifier);
        contextStack.addModifier(modifier);
        this.afterStackChange();
    }

    private void afterStackChange()
    {
        this.forceResync();
        this.host.onModified();
    }

    public void setPropertiesVisible(boolean visible)
    {
        this.keyframeEditor.setPropertiesVisible(visible);
    }

    @Override
    public void setVisible(boolean visible)
    {
        super.setVisible(visible);

        if (!visible)
        {
            /* External edit target is not under this parent tree — hide explicitly. */
            this.keyframeEditor.setVisible(false);
        }
        else
        {
            this.updateEmptyHint();
        }
    }

    private void updateEmptyHint()
    {
        boolean empty = this.trackModel.isEmpty();

        this.emptyHint.setVisible(empty);
        this.keyframeEditor.setVisible(!empty);
        this.tracks.setVisible(false);
    }
}
