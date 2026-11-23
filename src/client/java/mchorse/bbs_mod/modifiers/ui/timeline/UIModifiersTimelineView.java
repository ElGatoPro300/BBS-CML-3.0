package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.ActionsOverlay;
import mchorse.bbs_mod.film.variables.FilmVariablesLookup;
import mchorse.bbs_mod.film.variables.VariableReferences;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ModifierBodyPartDemotion;
import mchorse.bbs_mod.modifiers.ModifierBodyPartPromotion;
import mchorse.bbs_mod.modifiers.ModifierOwnershipTransfer;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.adapter.FormCapabilitiesBuilder;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderEditor;
import mchorse.bbs_mod.modifiers.formula.FormulaModifier;
import mchorse.bbs_mod.modifiers.interaction.InstancePickState;
import mchorse.bbs_mod.modifiers.keyframes.ModifierColumnInvariant;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeColumnSync;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeCompanionMove;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeCompanionRemove;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.keyframes.ModifierLinks;
import mchorse.bbs_mod.modifiers.keyframes.ModifierPerTargetTracks;
import mchorse.bbs_mod.modifiers.keyframes.ModifierReplayCompanionWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeChannelSeeder;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierNames;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsModifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsTrack;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierBindingChrome;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.types.variables.DeclaredVariable;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.modifiers.ui.ModifierKeyframeUiCleanup;
import mchorse.bbs_mod.modifiers.ui.ModifierLabels;
import mchorse.bbs_mod.modifiers.ui.ModifierOwnershipUi;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickVisuals;
import mchorse.bbs_mod.modifiers.ui.limb.UIBodyPartPickerOverlayPanel;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierLimbTreeFiller;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierInspectorFrame;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierReplayBindingRow;
import mchorse.bbs_mod.modifiers.ui.picker.UIModifierPickerMenu;
import mchorse.bbs_mod.modifiers.ui.stack.UIModifierList;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIBooleanKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIFormulaKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UINumericKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.pose.UIActionsOverlayEditor;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Shared Modifiers timeline: form stack mirrored + context stack owned here (4i).
 */
public class UIModifiersTimelineView extends UIElement
{
    private static final int VISIBLE_ROWS = 8;
    private static final float BANK_TOGGLE_TICK_EPSILON = 1.0E-4F;
    private static final int EMPTY_HINT_MAX_LINES = 4;
    /** Extra px between wrapped empty-hint lines (avoids accent clash). */
    private static final int EMPTY_HINT_LINE_GAP = 4;
    private static final int EMPTY_HINT_ICON_GAP = 8;

    public final UIModifierList tracks;
    public final ModifierTrackListModel trackModel;
    public final UIKeyframeEditor keyframeEditor;
    /** The mode in which the tracks of modifiers are clicked to choose instances (the targets of a Color Mask). */
    public final InstancePickState instancePick = new InstancePickState();

    private final ModifierTimelineHost host;
    private final ModifierTrackHeaderChrome headerChrome;

    private Form lastForm;
    private ModifierKeyframeMaps lastMaps;
    private ModifierStack lastContextStack;
    private String lastFingerprint = "";
    /** Parents ({@code instanceId@tick}) seeded under a child while it is being dragged. */
    private final Set<String> dragSeededParents = new HashSet<>();
    /** Rebuild sheets without clearing {@link #lastFingerprint} (avoids {@code resetView} zoom). */
    private boolean forceSheetRebuild;
    private UIModifierPanel boundTimelineInspector;
    /** Scroll of the inspector as of the last frame and the modifier it belongs to (see {@link #keepInspectorScroll}). */
    private double inspectorScroll;
    private double inspectorListScroll;
    private boolean inspectorShowHidden;
    private String inspectorScrollOwner = "";
    private String inspectorScrollKind = "";
    private UIElement inspectorScrollPanel;
    private int inspectorScrollFrames;
    /** The bone row that had the focus in the inspector that a rebuild of the sheets is about to replace. */
    private String inspectorFocus = "";
    private double lastInspectorSyncTick = Double.NaN;
    private String lastInspectorSyncToken = "";
    /**
     * Last tick from a selected keyframe of the active modifier. Survives
     * {@code pickKeyframe} remount when {@code editor} is briefly null (avoids
     * Form keys flashing the limb tree from the playhead tick).
     */
    private double stickyAnimatableTick = Double.NaN;
    private String stickyAnimatableInstanceId = "";
    private boolean skipStickyReselect;
    /**
     * Session-only: sheet+tick preferred across modifier-group fold. Child sheets
     * are not interactive while collapsed, so collapse falls back to the package
     * row; expand re-applies this snapshot (not persisted to film data).
     */
    private SelectionRestore preferredFoldSelection;

    private final ModifierFolderActions folderActions;

    public UIModifiersTimelineView(ModifierTimelineHost host)
    {
        this.host = host;
        this.trackModel = new ModifierTrackListModel();
        this.headerChrome = new ModifierTrackHeaderChrome(
            () -> this.trackModel,
            this::afterStackChange
        );
        this.headerChrome.setWriteGuard((write) -> this.host.editForm(write));
        this.headerChrome.setFolderEditors((header) -> header.prefix.isEmpty()
            ? ModifierFolderEditors.root(this.host, this.trackModel)
            : ModifierFolderEditors.region(this.trackModel, header.prefix));
        this.headerChrome.setFolderDrag(new ModifierFolderDrag(host, () -> this.trackModel, this::keyframesView));
        this.folderActions = new ModifierFolderActions(
            this::getContext,
            (write) -> this.host.editForm(write),
            this::afterStackChange,
            this::removeFolderMember
        );
        this.headerChrome.setOnToggleCommitted(() ->
        {
            this.resyncKeepingSelection();
            this.host.onModified();
        });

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

        editor.mountListener(this::adoptInspectorPanel);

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
        this.keyframeEditor.view.defaultLink = ModifierLinks.NONE;
        this.keyframeEditor.view.trackPickHandler((sheet) -> this.instancePick.pick(ModifierKeyframePaths.extractInstanceId(sheet.id)));
        this.keyframeEditor.view.trackPickHighlight((sheet) -> this.instancePick.highlights(ModifierKeyframePaths.extractInstanceId(sheet.id)));
        this.keyframeEditor.view.trackPickActive(this.instancePick::isActive);
        this.keyframeEditor.view.trackPickCancel(this.instancePick::cancel);
        this.keyframeEditor.view.cacheSheetExpander(new ModifierColumnCacheExpander(
            this.host::getModifierKeyframes,
            () -> this.trackModel
        ));
        this.headerChrome.setTopLevelHeights(this::measureTopLevelHeights);
        this.headerChrome.setRegionLayout(this::measureRegionLayout);
        this.keyframeEditor.view.backgroundRenderer(context ->
            this.host.renderBackground(context, this.keyframeEditor.view)
        );

        this.context(this::fillContextMenu);
        this.tracks.context(this::fillContextMenu);
        this.keyframeEditor.view.context(this::fillContextMenu);

        this.keyframeEditor.relative(this).x(0).y(0).w(1F).h(1F);
        this.tracks.setVisible(false);

        this.add(this.keyframeEditor, this.tracks);
        this.updateEmptyChrome();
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
        this.trackModel.bindRegions(ModifierRegionDiscovery.discover(form));

        String fingerprint = this.trackModel.orderFingerprint() + "\0" + this.expandFingerprint() + "\0" + this.folderFingerprint();
        boolean identityChanged = form != this.lastForm
            || maps != this.lastMaps
            || contextStack != this.lastContextStack;

        if (!identityChanged && !this.forceSheetRebuild && fingerprint.equals(this.lastFingerprint))
        {
            return;
        }

        this.forceSheetRebuild = false;

        /* Shared edit target keeps mounted panels across host swaps — drop stale ones. */
        if (identityChanged)
        {
            this.preferredFoldSelection = null;
            this.dismissEditPanel();
        }

        /*
         * Same-identity rebuild (Apply / companion leaves / reorder) wipes sheet
         * selection. Capture before removeAllSheets so undo UI snapshots keep a
         * selected key — otherwise a later Ctrl+Z can pickKeyframe(null).
         */
        SelectionRestore restore = identityChanged ? null : this.captureSelectionForSheetRebuild();

        if (!identityChanged)
        {
            this.inspectorFocus = this.mountedInspectorFocus();
        }
        /* First mount only — do not use an emptied fingerprint (fold used to). */
        boolean resetView = this.lastForm == null || this.lastFingerprint.isEmpty();

        this.lastForm = form;
        this.lastMaps = maps;
        this.lastContextStack = contextStack;
        this.lastFingerprint = fingerprint;
        this.tracks.setStack(this.trackModel.getFormStack());
        this.updateEmptyChrome();
        this.updateKeyframeSheets(maps);

        if (!identityChanged)
        {
            this.dismissEditPanelIfOrphaned();

            if (restore != null)
            {
                this.reselectAfterFingerprintRebuild(restore.instanceId, restore.sheetId, restore.tick);
            }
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

    /**
     * Rebuilds the sheets after a toggle of a track header (the eye of a pose track, the eye or the lock of a modifier). The
     * toggle selects nothing: the keyframe the panel remembers from before is not picked again when none is selected now.
     */
    private void resyncKeepingSelection()
    {
        this.skipStickyReselect = true;

        try
        {
            this.forceResync();
        }
        finally
        {
            this.skipStickyReselect = false;
        }
    }

    public void forceResync()
    {
        this.forceSheetRebuild = true;
        this.sync();
    }

    /**
     * Snapshot selection (or sticky panel tick) before {@link #updateKeyframeSheets}
     * discards sheet objects.
     */
    private SelectionRestore captureSelectionForSheetRebuild()
    {
        Keyframe selected = null;

        if (this.keyframeEditor.view.getGraph() != null)
        {
            selected = this.keyframeEditor.view.getGraph().getSelected();
        }

        if (selected == null && this.keyframeEditor.editor != null)
        {
            selected = this.keyframeEditor.editor.getKeyframe();
        }

        if (selected != null)
        {
            UIKeyframeSheet sheet = this.keyframeEditor.getSheet(selected);
            String instanceId = sheet == null
                ? ""
                : ModifierKeyframePaths.extractInstanceId(sheet.id);

            if (!instanceId.isEmpty())
            {
                return new SelectionRestore(
                    instanceId,
                    sheet.id == null ? "" : sheet.id,
                    selected.getTick()
                );
            }
        }

        /* Package-parent inspector has editor == null; sticky survives wipe. */
        boolean panelOpen = !this.skipStickyReselect
            && this.boundTimelineInspector != null
            && this.boundTimelineInspector.hasParent();

        if (panelOpen
            && this.stickyAnimatableInstanceId != null
            && !this.stickyAnimatableInstanceId.isEmpty()
            && !Double.isNaN(this.stickyAnimatableTick))
        {
            return new SelectionRestore(
                this.stickyAnimatableInstanceId,
                "",
                (float) this.stickyAnimatableTick
            );
        }

        return null;
    }

    /**
     * Prefer the same sheet id + tick when the track still exists (e.g. amount
     * while Apply toggles). Fall back to column anchor when the sheet vanished
     * (companion weight removed).
     */
    private void reselectAfterFingerprintRebuild(String instanceId, String sheetId, float tick)
    {
        if (instanceId == null || instanceId.isEmpty()
            || this.keyframeEditor.view.getGraph() == null)
        {
            return;
        }

        if (sheetId != null && !sheetId.isEmpty())
        {
            UIKeyframeSheet sheet = this.keyframeEditor.view.getDopeSheet().getSheet(sheetId);

            if (sheet != null && sheet.channel != null)
            {
                Keyframe keyframe = this.findKeyframeAtTick(sheet.channel, tick);

                if (keyframe != null)
                {
                    this.keyframeEditor.view.getGraph().clearSelection();
                    sheet.selection.add(keyframe);
                    this.keyframeEditor.view.pickKeyframe(keyframe);

                    return;
                }
            }
        }

        this.reselectColumnAnchor(instanceId, tick);
    }

    /**
     * After sheet rebuild, select the package ({@code enabled}) or compact
     * visible dope key at {@code tick} and remount the matching side panel.
     */
    private void reselectColumnAnchor(String instanceId, float tick)
    {
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (maps == null || modifier == null || this.keyframeEditor.view.getGraph() == null)
        {
            return;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());
        UIKeyframeSheet sheet = this.findColumnAnchorSheet(instanceId, type, maps);

        if (sheet == null || sheet.channel == null)
        {
            return;
        }

        Keyframe keyframe = this.findKeyframeAtTick(sheet.channel, tick);

        if (keyframe == null)
        {
            return;
        }

        this.keyframeEditor.view.getGraph().clearSelection();
        sheet.selection.add(keyframe);
        this.keyframeEditor.view.pickKeyframe(keyframe);
    }

    private UIKeyframeSheet findColumnAnchorSheet(
        String instanceId,
        IModifierType type,
        ModifierKeyframeMaps maps
    )
    {
        if (this.keyframeEditor.view.getGraph() == null)
        {
            return null;
        }

        for (UIKeyframeSheet sheet : this.keyframeEditor.view.getGraph().getSheets())
        {
            if (sheet == null || sheet.id == null)
            {
                continue;
            }

            String sheetInstance = ModifierKeyframePaths.extractInstanceId(sheet.id);
            String paramId = ModifierKeyframePaths.extractParamId(sheet.id);

            if (!instanceId.equals(sheetInstance))
            {
                continue;
            }

            if (ModifierKeyframeColumnSync.isColumnAnchorParam(paramId))
            {
                return sheet;
            }
        }

        return null;
    }

    private Keyframe findKeyframeAtTick(KeyframeChannel<?> channel, float tick)
    {
        if (channel == null || channel.isEmpty())
        {
            return null;
        }

        for (Keyframe keyframe : channel.getKeyframes())
        {
            if (keyframe != null && Math.abs(keyframe.getTick() - tick) <= BANK_TOGGLE_TICK_EPSILON)
            {
                return keyframe;
            }
        }

        return null;
    }

    @Override
    public void render(UIContext context)
    {
        this.sync();
        this.syncBoundTimelineInspector();
        this.keepInspectorScroll();
        super.render(context);
        this.renderEmptyGraphState(context);

        if (this.instancePick.isActive())
        {
            ModifierTrackPickVisuals.renderHint(context, this.keyframeEditor.view.area, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_PICK_HINT);
        }
    }

    /**
     * A change in the inspector (a bone checked, for one) can rebuild the sheets and mount a new side panel for the same
     * modifier, which starts at the top. The scroll of the panel is read every frame, and a new panel of the same modifier
     * gets it back for a few frames, while its content is measured and the scroll would be clamped.
     */
    private void keepInspectorScroll()
    {
        UIElement panel = this.keyframeEditor.getEditPanel();
        UIScrollView view = panel == null ? null : this.firstScrollView(panel);

        if (panel == null || view == null)
        {
            return;
        }

        /* Normally done when the panel is mounted; this catches a panel that was mounted some other way */
        if (panel != this.inspectorScrollPanel)
        {
            this.adoptInspectorPanel(panel);
        }

        UIModifierPanel inspector = this.inspectorOf(panel);

        if (this.inspectorScrollFrames > 0)
        {
            view.scroll.setScroll(this.inspectorScroll);
            this.inspectorScrollFrames -= 1;

            if (inspector != null)
            {
                inspector.restoreBoneListScroll(this.inspectorListScroll);
            }

            /* The new panel has no focused bone: the one that was clicked gets it back, so its weight shows and stays */
            if (inspector != null && !this.inspectorFocus.isEmpty())
            {
                inspector.restoreFocusedLimb(this.inspectorFocus);
            }

            return;
        }

        this.inspectorScroll = view.scroll.getScroll();
        this.inspectorListScroll = inspector == null ? 0D : inspector.getBoneListScroll();
        this.inspectorShowHidden = inspector != null && inspector.getShowHiddenBones();
        this.inspectorScrollOwner = this.ownerOf(inspector);
        this.inspectorScrollKind = this.kindOf(inspector);
    }

    /**
     * A new side panel was mounted (it can happen in the middle of a frame, after the scroll was kept for that frame, so
     * this is called by the editor itself): it gets the scroll of the one it replaces when both show the same inspector (a
     * modifier of the same type), before it is drawn once at the top.
     */
    private void adoptInspectorPanel(UIElement panel)
    {
        UIScrollView view = panel == null ? null : this.firstScrollView(panel);

        if (panel == null || view == null || panel == this.inspectorScrollPanel)
        {
            return;
        }

        UIModifierPanel inspector = this.inspectorOf(panel);
        String owner = this.ownerOf(inspector);
        String kind = this.kindOf(inspector);

        this.inspectorScrollPanel = panel;
        this.inspectorScrollFrames = !kind.isEmpty() && kind.equals(this.inspectorScrollKind) ? 6 : 0;

        /* The eye that shows the hidden bones is a state of the panel: the new one lists the same bones as the one it replaces */
        if (this.inspectorScrollFrames > 0 && inspector != null)
        {
            inspector.restoreShowHiddenBones(this.inspectorShowHidden);
        }

        this.settleSections(panel);

        if (this.inspectorScrollFrames <= 0 || !owner.equals(this.inspectorScrollOwner))
        {
            this.inspectorFocus = "";
        }

        if (this.inspectorScrollFrames <= 0)
        {
            return;
        }

        /* Measure the new content now, so the scroll is not clamped against an empty panel; and set it again right before the
         * scroll view draws, after the rest of the frame has laid it out. */
        panel.resize();
        view.scroll.setScroll(this.inspectorScroll);

        if (inspector != null)
        {
            inspector.restoreBoneListScroll(this.inspectorListScroll);
        }

        Consumer<UIContext> previous = view.preRenderCallback;

        view.preRender((context) ->
        {
            if (this.inspectorScrollFrames > 0 && this.inspectorScrollPanel == panel)
            {
                view.scroll.setScroll(this.inspectorScroll);
            }

            if (previous != null)
            {
                previous.accept(context);
            }
        });

        if (inspector != null && !this.inspectorFocus.isEmpty())
        {
            inspector.restoreFocusedLimb(this.inspectorFocus);
        }
    }

    /**
     * Brings a panel that was just mounted to the state it will have a frame later, before it is drawn: the sync of the timeline refills its
     * fields on the first frame (the list of effects of a mask, for one) and that changes the height of its sections, so the first frame was
     * drawn short and the next one pushed everything below down a few pixels. Then it is laid out twice with the heights of its sections
     * settled in between, since a section takes the height of its content from the frame before.
     */
    private void settleSections(UIElement panel)
    {
        UIModifierPanel inspector = this.inspectorOf(panel);

        if (inspector != null)
        {
            inspector.resyncTimelineChrome();
        }

        panel.resize();

        /* A text that wraps takes its lines when it is first drawn: take them now, before the heights of the sections are settled */
        for (UIText text : panel.getChildren(UIText.class, new ArrayList<>(), true))
        {
            text.measure();
        }

        panel.resize();

        for (UISection section : panel.getChildren(UISection.class, new ArrayList<>(), true))
        {
            section.syncHeight();
        }

        panel.resize();
    }

    private UIModifierPanel inspectorOf(UIElement panel)
    {
        return panel == null ? null : panel.getChildren(UIModifierPanel.class, new ArrayList<>(), true).stream().findFirst().orElse(null);
    }

    private String ownerOf(UIModifierPanel inspector)
    {
        return inspector == null || inspector.getModifier() == null ? "" : inspector.getModifier().instanceId.get();
    }

    /** Two modifiers of one type have the same inspector, so the scroll goes from one to the other. */
    private String kindOf(UIModifierPanel inspector)
    {
        return inspector == null || inspector.getModifier() == null ? "" : String.valueOf(inspector.getModifier().getType());
    }

    private String mountedInspectorFocus()
    {
        UIElement panel = this.keyframeEditor.getEditPanel();

        if (panel == null)
        {
            return "";
        }

        for (UIModifierPanel inspector : panel.getChildren(UIModifierPanel.class, new ArrayList<>(), true))
        {
            return inspector.getFocusedLimb();
        }

        return "";
    }

    private UIScrollView firstScrollView(UIElement root)
    {
        List<UIScrollView> views = root.getChildren(UIScrollView.class, new ArrayList<>(), true);

        return views.isEmpty() ? null : views.get(0);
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
        /* Companion setting gates compact limb-weight chrome — must resync live. */
        token.append(BBSSettings.modifiersShowCompanionTracks != null
            && BBSSettings.modifiersShowCompanionTracks.get() ? '1' : '0');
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

        /* Replay binding Values + phase/weight channels — undo must bust the token. */
        this.appendReplayBindingSyncToken(token, modifier);

        return token.toString();
    }

    private void appendReplayBindingSyncToken(StringBuilder token, Modifier modifier)
    {
        if (token == null || !ModifierBindingChrome.shown(modifier))
        {
            return;
        }

        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        float tick = (float) this.resolveAnimatableTick(modifier);
        String instanceId = modifier.instanceId.get();
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.EXPANDED
            : maps.getActiveBank(instanceId);
        ModifierKeyframeContext context = this.host.getKeyframeContext();

        for (ModifierReplayBinding binding : modifier.replayBindings.getAllTyped())
        {
            if (binding == null)
            {
                continue;
            }

            String bindingId = binding.bindingId.get();

            token.append('|').append(bindingId == null ? "" : bindingId);
            token.append('C').append(binding.channels.get());
            token.append('B').append(binding.bones.get());

            if (maps == null || bindingId == null || bindingId.isEmpty())
            {
                continue;
            }

            token.append('P').append(Float.floatToIntBits(
                ModifierKeyframeResolver.resolveFloat(
                    context,
                    maps,
                    ModifierKeyframePaths.phaseBindingPath(instanceId, bank, bindingId),
                    tick,
                    0F
                )
            ));

            for (String bone : binding.bones.get())
            {
                if (bone == null || bone.isEmpty())
                {
                    continue;
                }

                token.append('p').append(bone).append('=').append(Float.floatToIntBits(
                    ModifierKeyframeResolver.resolveFloat(
                        context,
                        maps,
                        ModifierKeyframePaths.phaseBindingBonePath(instanceId, bank, bindingId, bone),
                        tick,
                        0F
                    )
                ));
            }

            for (String channelId : binding.channels.get())
            {
                if (channelId == null || channelId.isEmpty())
                {
                    continue;
                }

                token.append('W').append(channelId).append('=').append(Float.floatToIntBits(
                    ModifierKeyframeResolver.resolveFloat(
                        context,
                        maps,
                        ModifierKeyframePaths.replayChannelPath(instanceId, bank, bindingId, channelId),
                        tick,
                        1F
                    )
                ));
            }
        }
    }

    private void updateKeyframeSheets(ModifierKeyframeMaps maps)
    {
        this.keyframeEditor.view.removeAllSheets();

        if (maps == null || this.trackModel.isEmpty())
        {
            return;
        }

        for (ModifierTrackListModel.Entry entry : this.trackModel.getAllEntries())
        {
            maps.ensureExpandedBank(entry.modifier().instanceId.get());
        }

        List<UIKeyframeElement> elements = ModifierKeyframeSheetBuilder.buildElements(
            this.trackModel.getEntries(),
            this.trackModel.getRegions(),
            this.trackModel.regionSlot(),
            maps,
            this::ownershipIcon,
            this.host.getForm()
        );
        ModifierFolderEditor folders = ModifierFolderEditors.root(this.host, this.trackModel);

        if (folders != null)
        {
            elements = ModifierFolderArranger.arrange(
                elements,
                folders,
                this.trackModel.regionSlot(),
                (prefix) -> ModifierFolderEditors.region(this.trackModel, prefix),
                BBSSettings.editorLayoutSettings
            );
        }

        for (UIKeyframeElement element : elements)
        {
            this.keyframeEditor.view.addElement(element);
        }

        this.keyframeEditor.view.getDopeSheet().configureBoneTrees();
        this.keyframeEditor.view.getDopeSheet().configurePoseEye(
            this::hasHiddenBones,
            (sheet) -> ModifierPoseTrackSheets.showsHidden(sheet.id),
            (sheet) ->
            {
                ModifierPoseTrackSheets.toggleHidden(sheet.id);
                this.resyncKeepingSelection();
            }
        );
    }

    /** Whether the form of the track of a pose base has bones its model hides, which the eye lists. */
    private boolean hasHiddenBones(UIKeyframeSheet sheet)
    {
        Form form = sheet.property == null ? null : FormUtils.getForm(sheet.property);
        ModelInstance model = ModifierLimbTreeFiller.modelOf(form);

        return model != null && !model.getEffectiveDisabledBones().isEmpty();
    }

    /** Folded modifier group → compact package UI (default true). */
    private boolean isTrackGroupCollapsed(String instanceId)
    {
        if (instanceId == null || instanceId.isEmpty())
        {
            return true;
        }

        if (BBSSettings.editorLayoutSettings == null)
        {
            return true;
        }

        return BBSSettings.editorLayoutSettings.isModifierTrackFolded(
            ModifiersConstants.modifierTrackFoldKey(instanceId), true
        );
    }

    private boolean isRegionFolded(ModifierTrackRegion region)
    {
        return BBSSettings.editorLayoutSettings != null
            && BBSSettings.editorLayoutSettings.isModifierTrackFolded(
                ModifiersConstants.modifierRegionFoldKey(region.prefix()), false
            );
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
            boolean expanding = !group.collapsed;

            /* Explicit dope selection only — sticky/panel must not invent keys. */
            SelectionRestore beforeFold = this.captureExplicitKeyframeSelection(modifierGroup);

            if (!expanding)
            {
                this.preferredFoldSelection = beforeFold;
            }

            BBSSettings.editorLayoutSettings.setModifierTrackFolded(
                ModifiersConstants.modifierTrackFoldKey(modifierGroup.instanceId),
                group.collapsed
            );
            /* Package sheet swaps amount ↔ enabled; rebuild sheets. */
            this.forceResync();

            /*
             * Sync may have re-picked via sticky/column fallback — wipe that, then
             * restore only what was actually selected before the fold click.
             */
            this.clearDopeSelection();

            SelectionRestore toRestore = this.resolveFoldSelectionToRestore(expanding, beforeFold);

            if (toRestore != null)
            {
                this.reselectAfterFold(toRestore, modifierGroup.instanceId, !expanding);
            }

            return;
        }

        if (group instanceof ModifierCompanionTrackGroup companion)
        {
            BBSSettings.editorLayoutSettings.setModifierTrackFolded(
                companion.foldKey(),
                group.collapsed
            );
        }
        else if (group instanceof ModifierRegionGroup region)
        {
            BBSSettings.editorLayoutSettings.setModifierTrackFolded(region.foldKey(), group.collapsed);
        }
        else if (group instanceof ModifierFolderHeader folder)
        {
            BBSSettings.editorLayoutSettings.setModifierTrackFolded(folder.foldKey(), group.collapsed);
        }
    }

    private UIKeyframes keyframesView()
    {
        return this.keyframeEditor.view;
    }

    /** What decides a rebuild of the rows for the folders: where each modifier is and how each folder looks (also after an undo). */
    private String folderFingerprint()
    {
        ModifierFolderEditor root = ModifierFolderEditors.root(this.host, this.trackModel);

        return root == null ? "" : ModifierFolderArranger.fingerprint(root, ModifierFolderEditors.regions(this.trackModel));
    }

    /** Removes a modifier of a folder the way the timeline removes one (its keys, its ownership; a nested one is promoted when keyed). */
    private void removeFolderMember(Modifier modifier)
    {
        String instanceId = modifier.instanceId.get();
        ModifierTrackOwnership ownership = this.trackModel.ownershipOf(instanceId);

        if (ownership == ModifierTrackOwnership.NESTED)
        {
            this.removeNestedModifier(this.getContext(), this.host.getForm(), modifier);
        }
        else
        {
            this.removeModifier(this.getContext(), this.host.getForm(), modifier, ownership, this.host.getModifierKeyframes());
        }
    }

    /** One row up or down in its container (a folder or the root), as the context menu asks; the old reorder when there are no folders. */
    private boolean stepModifier(Modifier modifier, int step, BooleanSupplier fallback)
    {
        ModifierFolderEditor editor = ModifierFolderEditors.of(this.host, this.trackModel, modifier.instanceId.get());

        return editor != null ? editor.moveStep(modifier, step) : fallback.getAsBoolean();
    }

    /**
     * Blender-like fold selection memory (session only — not film data / undo):
     * <ul>
     *   <li>Collapse: restore only a true package-row pick; child picks stay in
     *       {@link #preferredFoldSelection} and do not paint the header.</li>
     *   <li>Expand: remembered dope children are kept; a live package-row pick
     *       while collapsed updates only the parent part (does not wipe children).</li>
     * </ul>
     */
    private SelectionRestore resolveFoldSelectionToRestore(boolean expanding, SelectionRestore beforeFold)
    {
        if (!expanding)
        {
            return beforeFold;
        }

        SelectionRestore preferred = this.preferredFoldSelection;

        this.preferredFoldSelection = null;

        if (preferred == null)
        {
            return beforeFold;
        }

        if (beforeFold == null)
        {
            return preferred;
        }

        /* Parent+children were selected: merge live package with remembered children. */
        return this.mergeFoldSelections(preferred, beforeFold);
    }

    /**
     * Keep non-package sheets from {@code preferred}; take package-row sheets from
     * {@code liveCollapsed} when present so parent ticks follow the collapsed pick.
     */
    private SelectionRestore mergeFoldSelections(SelectionRestore preferred, SelectionRestore liveCollapsed)
    {
        if (preferred == null)
        {
            return liveCollapsed;
        }

        if (liveCollapsed == null)
        {
            return preferred;
        }

        List<SheetSelection> sheets = new ArrayList<>();
        boolean packageRow = false;

        for (SheetSelection entry : preferred.sheets)
        {
            if (entry != null && !entry.packageSheet)
            {
                sheets.add(entry);
            }
        }

        SelectionRestore packageSource = liveCollapsed.packageRow ? liveCollapsed : preferred;

        for (SheetSelection entry : packageSource.sheets)
        {
            if (entry != null && entry.packageSheet)
            {
                sheets.add(entry);
                packageRow = true;
            }
        }

        if (sheets.isEmpty())
        {
            return liveCollapsed;
        }

        return new SelectionRestore(preferred.instanceId, sheets, packageRow);
    }

    /**
     * All explicitly selected keys for this modifier group (multi-sheet /
     * multi-tick). No sticky inspector fallback.
     */
    private SelectionRestore captureExplicitKeyframeSelection(ModifierTrackGroup group)
    {
        if (group == null || group.instanceId == null || group.instanceId.isEmpty()
            || this.keyframeEditor.view.getGraph() == null)
        {
            return null;
        }

        String packageSheetId = group.packageSheet == null || group.packageSheet.id == null
            ? ""
            : group.packageSheet.id;
        List<SheetSelection> sheets = new ArrayList<>();
        boolean packageRow = false;

        for (UIKeyframeSheet sheet : this.keyframeEditor.view.getGraph().getSheets())
        {
            if (sheet == null || sheet.id == null || sheet.channel == null
                || !sheet.selection.hasAny())
            {
                continue;
            }

            if (!group.instanceId.equals(ModifierKeyframePaths.extractInstanceId(sheet.id)))
            {
                continue;
            }

            List<Float> ticks = new ArrayList<>();

            for (Keyframe keyframe : sheet.selection.getSelected())
            {
                if (keyframe != null)
                {
                    ticks.add(keyframe.getTick());
                }
            }

            if (ticks.isEmpty())
            {
                continue;
            }

            /*
             * Package header row (collapsed amount-as-package or expanded enabled)
             * is one logical parent selection — remap via column anchor on fold.
             * Amount selected as a child while unfolded is a different sheet id
             * than the package header, so it stays amount.
             */
            boolean isPackageRow = !packageSheetId.isEmpty() && sheet.id.equals(packageSheetId);

            if (isPackageRow)
            {
                packageRow = true;
            }

            sheets.add(new SheetSelection(sheet.id, ticks, isPackageRow));
        }

        if (sheets.isEmpty())
        {
            return null;
        }

        return new SelectionRestore(group.instanceId, sheets, packageRow);
    }

    private void clearDopeSelection()
    {
        if (this.keyframeEditor.view.getGraph() != null)
        {
            this.keyframeEditor.view.getGraph().clearSelection();
        }
        else
        {
            this.dismissEditPanel();
        }
    }

    /**
     * Fold restore: re-add every captured key that is still interactive.
     * Package-row selections are shared across fold states via the current
     * column-anchor sheet ({@code amount} collapsed ↔ {@code enabled} unfolded).
     * Never invent keys.
     *
     * @param collapsing when true, a dope-child selection that would land on the
     *                   collapsed package header (first dope / amount) is skipped
     *                   so the parent row does not look selected; memory stays in
     *                   {@link #preferredFoldSelection} for expand.
     */
    private void reselectAfterFold(SelectionRestore restore, String instanceId, boolean collapsing)
    {
        if (restore == null || restore.sheets == null || restore.sheets.isEmpty()
            || this.keyframeEditor.view.getGraph() == null)
        {
            return;
        }

        this.keyframeEditor.view.getGraph().clearSelection();

        Keyframe pick = null;
        boolean restoredAny = false;
        UIKeyframeSheet packageSheet = this.findPackageSheetForInstance(instanceId);

        for (SheetSelection entry : restore.sheets)
        {
            UIKeyframeSheet sheet = this.resolveFoldRestoreSheet(entry, instanceId);

            if (sheet == null || sheet.channel == null)
            {
                continue;
            }

            /*
             * First dope child (amount) becomes the package sheet when folded —
             * same path as speed/phase staying hidden: do not paint selection on
             * the parent row.
             */
            if (collapsing && !entry.packageSheet && sheet == packageSheet)
            {
                continue;
            }

            for (float tick : entry.ticks)
            {
                Keyframe keyframe = this.findKeyframeAtTick(sheet.channel, tick);

                if (keyframe == null)
                {
                    continue;
                }

                sheet.selection.add(keyframe);
                restoredAny = true;

                if (pick == null)
                {
                    pick = keyframe;
                }
            }
        }

        if (restoredAny && pick != null)
        {
            this.keyframeEditor.view.pickKeyframe(pick);
        }
    }

    private UIKeyframeSheet resolveFoldRestoreSheet(SheetSelection entry, String instanceId)
    {
        if (entry == null)
        {
            return null;
        }

        /* Parent row is one logical selection: always the live column anchor. */
        if (entry.packageSheet)
        {
            return this.findColumnAnchorSheetForInstance(instanceId);
        }

        if (entry.sheetId == null || entry.sheetId.isEmpty())
        {
            return null;
        }

        return this.keyframeEditor.view.getDopeSheet().getSheet(entry.sheetId);
    }

    private UIKeyframeSheet findPackageSheetForInstance(String instanceId)
    {
        if (instanceId == null || instanceId.isEmpty()
            || this.keyframeEditor.view.getDopeSheet() == null)
        {
            return null;
        }

        return this.findPackageSheet(this.keyframeEditor.view.getDopeSheet().getElements(), instanceId);
    }

    private UIKeyframeSheet findPackageSheet(List<UIKeyframeElement> elements, String instanceId)
    {
        for (UIKeyframeElement element : elements)
        {
            if (element instanceof ModifierTrackGroup group
                && instanceId.equals(group.instanceId))
            {
                return group.packageSheet;
            }

            if (element instanceof UIKeyframeGroup container && !(element instanceof ModifierTrackGroup))
            {
                UIKeyframeSheet nested = this.findPackageSheet(container.children, instanceId);

                if (nested != null)
                {
                    return nested;
                }
            }
        }

        return null;
    }

    private UIKeyframeSheet findColumnAnchorSheetForInstance(String instanceId)
    {
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (maps == null || modifier == null)
        {
            return null;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        return this.findColumnAnchorSheet(instanceId, type, maps);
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

        for (ModifierTrackRegion region : this.trackModel.getRegions())
        {
            builder.append('R').append(region.prefix()).append(this.isRegionFolded(region) ? 'C' : 'E').append('\n');
        }

        for (ModifierTrackListModel.Entry entry : this.trackModel.getAllEntries())
        {
            String id = entry.modifier().instanceId.get();

            if (maps == null)
            {
                continue;
            }

            builder.append(id).append('\n');
            builder.append(this.isTrackGroupCollapsed(id) ? 'C' : 'E').append('\n');
            builder.append('S').append(entry.modifier().targetFilter.getScope().id).append('\n');

            /* An undo can swap the channel objects the sheets point to: rebuild so the keys show up at once */
            builder.append('K').append(maps.channelIdentityDigest(id)).append('\n');

            ModifierKeyframeBank bank = maps.getActiveBank(id);

            /* scope/* sheets always mounted when companions on — fingerprint keys. */
            appendScopeWeightFingerprint(builder, maps, id, bank);

            /* Limb companions + phase limbs for any chrome scope. */
            for (String limbPath : ModifierTargetWeights.collectCandidatePaths(
                entry.modifier().targetFilter.targets.get(), maps, id, bank
            ))
            {
                builder.append('T').append(limbPath).append('\n');
            }

            IModifierType modifierType = ModifierRegistry.INSTANCE.get(entry.modifier().getType());

            if (entry.modifier() instanceof VariablesModifier variablesModifier)
            {
                for (DeclaredVariable variable : variablesModifier.variables.getAllTyped())
                {
                    builder.append('V').append(variable.uid.get()).append(':').append(variable.name.get()).append('\n');
                }
            }

            for (String param : modifierType == null ? List.<String>of() : modifierType.getPerTargetParams())
            {
                for (String limbPath : ModifierPerTargetTracks.collectVisibleLimbPaths(
                    maps, id, param, entry.modifier().targetFilter.targets.get()
                ))
                {
                    builder.append('P').append(param).append('/').append(limbPath).append('\n');
                }

                /* Sorted set — detects add/remove of per-target bindings. */
                for (String bindingId : ModifierPerTargetTracks.collectVisibleBindingIds(entry.modifier(), maps, param))
                {
                    builder.append('B').append(param).append('/').append(bindingId).append('\n');
                }
            }

            /* List order — ↑↓ in the inspector must rebuild Bindings companions. */
            for (ModifierReplayBinding binding : entry.modifier().replayBindings.getAllTyped())
            {
                String bindingId = binding.bindingId.get();

                if (bindingId != null && !bindingId.isEmpty())
                {
                    builder.append('O').append(bindingId).append('\n');
                }
            }

            /* Channel / bone / mask leaves (toggle on → track appears live). */
            if (BBSSettings.modifiersShowCompanionTracks != null
                && BBSSettings.modifiersShowCompanionTracks.get())
            {
                for (ModifierReplayCompanionWeights.Leaf leaf
                    : ModifierReplayCompanionWeights.collectVisible(entry.modifier(), maps))
                {
                    builder.append('R').append(leaf.path).append('\n');
                }
            }
        }

        return builder.toString();
    }

    private static void appendScopeWeightFingerprint(
        StringBuilder builder,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank
    )
    {
        if (builder == null || maps == null || instanceId == null || bank == null)
        {
            return;
        }

        appendNonEmptyScopeFlag(builder, maps, ModifierKeyframePaths.scopeFormPath(instanceId, bank), 'F');
        appendNonEmptyScopeFlag(builder, maps, ModifierKeyframePaths.scopeLimbPath(instanceId, bank), 'L');
        appendNonEmptyScopeFlag(builder, maps, ModifierKeyframePaths.scopeReplayPath(instanceId, bank), 'R');
    }

    private static void appendNonEmptyScopeFlag(
        StringBuilder builder,
        ModifierKeyframeMaps maps,
        String path,
        char flag
    )
    {
        KeyframeChannel<?> channel = maps.get(path);

        if (channel != null && !channel.isEmpty())
        {
            builder.append('W').append(flag).append('\n');
        }
    }

    /**
     * Side panel when a keyframe is picked.
     * <ul>
     *   <li>Expanded package parent: common chrome only (enabled is in chrome).</li>
     *   <li>Expanded dope child: factory only (value field + param label).</li>
     *   <li>Expanded companion weight (scope/mask/targets/replay bindings):
     *       factory only, clamped 0…1 (same chrome as other scopes).</li>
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
            UIElement common = this.createModifierInspectorForInstance(instanceId, true);
            UIKeyframeFactory header = UIKeyframeFactory.createPanel(keyframe, this.keyframeEditor.view);

            /* The package key keeps the common header (tick, duration, interpolation...) of every key */
            if (header == null)
            {
                return this.asScrollableSidePanel(common);
            }

            if (header instanceof UINumericKeyframeFactory numeric)
            {
                numeric.hidePrimaryValueField();
            }
            else if (header instanceof UIBooleanKeyframeFactory bool)
            {
                bool.hidePrimaryValueField();
            }

            if (common != null)
            {
                this.addInspectorToFactory(header, common);
            }

            return header;
        }

        UIKeyframeFactory factory = UIKeyframeFactory.createPanel(keyframe, this.keyframeEditor.view);

        if (factory instanceof UIFormulaKeyframeFactory formulaFactory && sheet != null)
        {
            this.judgeFormula(formulaFactory, ModifierKeyframePaths.extractInstanceId(sheet.id), keyframe.getTick());
        }

        boolean expandedChild = this.isExpandedDopeChildSheet(sheet);
        boolean companionWeight = this.isExpandedCompanionWeightSheet(sheet);
        boolean phaseExtra = this.isExpandedPhaseExtraSheet(sheet);
        boolean poseTrack = sheet != null && ModifierKeyframePaths.isPoseTrackPath(sheet.id);
        boolean factoryOnly = expandedChild || companionWeight || phaseExtra || poseTrack;

        if (factory == null)
        {
            return this.asScrollableSidePanel(
                factoryOnly ? null : this.createModifierInspector(keyframe)
            );
        }

        if (factoryOnly)
        {
            this.applyCompanionFactoryChrome(factory, sheet, companionWeight);

            return factory;
        }

        if (factory instanceof UINumericKeyframeFactory numeric)
        {
            numeric.hidePrimaryValueField();
        }
        else if (factory instanceof UIBooleanKeyframeFactory bool)
        {
            bool.hidePrimaryValueField();
        }

        UIElement inspector = this.createModifierInspector(keyframe);

        if (inspector != null)
        {
            this.addInspectorToFactory(factory, inspector);
        }

        /* Folded, the child rows are not on screen: the package key shows what a child holds, as it shows the parameters of the other types */
        if (sheet != null && ModifierKeyframeColumnSync.isPackageParam(ModifierKeyframePaths.extractParamId(sheet.id)))
        {
            this.appendActionsChild(factory, inspector, ModifierKeyframePaths.extractInstanceId(sheet.id), keyframe);
        }

        return factory;
    }

    /**
     * Tells the formula field of a key how to judge a text: against the variables the other modifiers of the timeline publish and, on
     * a film, the variables of the timeline at the tick of the key.
     */
    private void judgeFormula(UIFormulaKeyframeFactory factory, String instanceId, float tick)
    {
        if (!(this.trackModel.findModifier(instanceId) instanceof FormulaModifier formula))
        {
            return;
        }

        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        ModifierKeyframeContext context = this.host.getKeyframeContext();
        boolean variables = maps != null
            && (context == ModifierKeyframeContext.FILM_REPLAY || context == ModifierKeyframeContext.FILM_CLIP || context == ModifierKeyframeContext.ANIMATION_STATE);

        factory.formula.judge(
            (text) ->
            {
                List<Modifier> all = new ArrayList<>();

                for (ModifierTrackListModel.Entry entry : this.trackModel.getAllEntries())
                {
                    all.add(entry.modifier());
                }

                return formula.validate(text, all);
            },
            (text) ->
            {
                if (!variables)
                {
                    return List.of();
                }

                FilmVariablesLookup lookup = maps.variablesAt(tick);

                return VariableReferences.unknown(text, lookup::has);
            }
        );
        factory.formula.showFormula(factory.formula.getText());
    }

    /**
     * The package key of a folded Action Overlay shows the editor of its child key (the one at the same tick) under the inspector, as
     * the folded package key of the other modifiers shows their parameters. Unfolded, the child has its own row and its own key panel,
     * so the package key shows the common chrome only. It edits the key of the track itself, so it undoes like the child key.
     */
    @SuppressWarnings("unchecked")
    private void appendActionsChild(UIKeyframeFactory header, UIElement inspector, String instanceId, Keyframe<?> parent)
    {
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        if (maps == null || !(this.trackModel.findModifier(instanceId) instanceof OverlayActionsModifier))
        {
            return;
        }

        KeyframeChannel<ActionsOverlay> channel = OverlayActionsTrack.channelOf(maps, instanceId, maps.getActiveBank(instanceId));

        if (channel == null)
        {
            return;
        }

        for (Keyframe<ActionsOverlay> child : channel.getKeyframes())
        {
            if (Math.abs(child.getTick() - parent.getTick()) <= 1.0E-4F)
            {
                UIActionsOverlayEditor editor = new UIActionsOverlayEditor(child::preNotify, child::postNotify);

                editor.setOverlay(child.getValue(), this.host.getForm() instanceof ModelForm model ? model : null);
                editor.marginTop(UIConstants.SECTION_GAP);

                /* Inside the inspector when there is one, so the "?" of its header replaces it with the catalog as it does the panel */
                if (inspector instanceof UIModifierInspectorFrame frame)
                {
                    frame.addCompanion(editor);
                }
                else
                {
                    header.scroll.add(editor);
                }

                return;
            }
        }
    }

    /**
     * Adds the inspector under the header of a key. With the title setting on, the title row goes above that header instead
     * (the real start of the panel), not between the header and the inspector.
     */
    private void addInspectorToFactory(UIKeyframeFactory factory, UIElement inspector)
    {
        boolean top = BBSSettings.modifiersInspectorTitleOnTop != null && BBSSettings.modifiersInspectorTitleOnTop.get();

        if (top && inspector instanceof UIModifierInspectorFrame frame)
        {
            UIElement row = frame.detachTitleRow();

            factory.scroll.prepend(row.marginBottom(UIConstants.SECTION_GAP));
            factory.scroll.add(inspector);

            return;
        }

        factory.scroll.add(inspector.marginTop(UIConstants.SECTION_GAP));
    }

    private void applyCompanionFactoryChrome(
        UIKeyframeFactory factory,
        UIKeyframeSheet sheet,
        boolean clampWeight
    )
    {
        IKey paramLabel = this.paramLabelForSheet(sheet);

        if (factory instanceof UINumericKeyframeFactory numeric)
        {
            if (clampWeight)
            {
                numeric.limitPrimaryValue(0D, 1D);
            }

            numeric.showPrimaryValueWithLabel(paramLabel);
        }
        else if (factory instanceof UIBooleanKeyframeFactory boolFactory)
        {
            boolFactory.showPrimaryValueWithLabel(paramLabel);
        }
    }

    /**
     * Retained for a possible future weight-track inspector that mounts one
     * binding {@link UIModifierReplayBindingRow} (no ↑↓ / delete). Not used by
     * {@link #createModifierKeyframeSidePanel} — binding weight keys use
     * factory-only chrome like other companion weights.
     */
    @SuppressWarnings("unused")
    private UIElement createSingleReplayBindingInspector(UIKeyframeSheet sheet)
    {
        if (sheet == null || sheet.id == null)
        {
            return null;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        String bindingId = ModifierKeyframePaths.extractReplayBindingId(sheet.id);
        String weightParam = ModifierKeyframePaths.extractParamId(sheet.id);
        Form form = this.host.getForm();
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        if (form == null || maps == null || instanceId.isEmpty() || bindingId.isEmpty())
        {
            return null;
        }

        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (modifier == null)
        {
            return null;
        }

        ModifierReplayBinding binding = modifier.replayBindings.findByBindingId(bindingId);

        if (binding == null)
        {
            return null;
        }

        ModifierTimelineAnimatableSink sink = new ModifierTimelineAnimatableSink(
            modifier,
            maps,
            this.host.getKeyframeContext(),
            () -> this.resolveAnimatableTick(modifier),
            this.keyframeEditor.view,
            this.host::onModified
        );
        UIModifierReplayBindingRow row = new UIModifierReplayBindingRow(
            binding,
            form,
            instanceId,
            sink,
            this.host::onModified,
            null,
            null,
            null
        );

        row.setStructuralActionsVisible(false);
        row.setFocusedCompanionWeight(weightParam);

        return row;
    }

    private boolean isExpandedPackageSheet(UIKeyframeSheet sheet)
    {
        if (sheet == null)
        {
            return false;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);

        return !this.isTrackGroupCollapsed(instanceId)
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
            || this.isTrackGroupCollapsed(instanceId)
            || ModifierKeyframeColumnSync.isPackageParam(paramId)
            || ModifierKeyframePaths.isMaskPath(sheet.id)
            || ModifierKeyframePaths.isScopePath(sheet.id)
            || ModifierKeyframePaths.isTargetPath(sheet.id)
            || ModifierKeyframePaths.isReplayPath(sheet.id)
            || ModifierKeyframePaths.isFloatCompanionPath(sheet.id))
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
     * Unfolded companion weight rows (scope / mask / targets / replay bindings):
     * factory-only numeric weights clamped 0…1 — never the full modifier inspector.
     */
    private boolean isExpandedCompanionWeightSheet(UIKeyframeSheet sheet)
    {
        if (sheet == null || sheet.id == null)
        {
            return false;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);

        if (instanceId.isEmpty() || this.isTrackGroupCollapsed(instanceId))
        {
            return false;
        }

        return ModifierKeyframePaths.isMaskPath(sheet.id)
            || ModifierKeyframePaths.isScopePath(sheet.id)
            || ModifierKeyframePaths.isTargetPath(sheet.id)
            || ModifierKeyframePaths.isReplayPath(sheet.id);
    }

    /** Shake Phase extras ({@code phase/limb/…}, later bindings): unbounded factory-only. */
    private boolean isExpandedPhaseExtraSheet(UIKeyframeSheet sheet)
    {
        if (sheet == null || sheet.id == null || !ModifierKeyframePaths.isFloatCompanionPath(sheet.id))
        {
            return false;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);

        return !instanceId.isEmpty() && !this.isTrackGroupCollapsed(instanceId);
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

    private UIElement createModifierInspectorForInstance(String instanceId, boolean commonChromeOnly)
    {
        Form form = this.host.getForm();
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        boolean clipWorkspace = this.host.isClipModifiersWorkspace();

        if (maps == null || instanceId == null || instanceId.isEmpty())
        {
            return null;
        }

        if (!clipWorkspace && form == null)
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
        panel.setTrackPickInteraction(
            this.host.getTrackPickInteraction(),
            this.host::onModified,
            this.host.getBindingPickLauncher()
        );
        panel.setInstancePick(this.instancePick);
        panel.setCameraClips(this.host::getCameraClips);
        panel.setHostModifiers(() ->
        {
            List<Modifier> all = new ArrayList<>();

            for (ModifierTrackListModel.Entry entry : this.trackModel.getAllEntries())
            {
                all.add(entry.modifier());
            }

            return all;
        });
        panel.setCommonChromeOnly(commonChromeOnly);
        panel.setNestedOwner(form, LimbTarget.chainPath(this.trackModel.regionPrefixOf(instanceId)));
        panel.setForm(this.trackModel.ownerFormOf(instanceId, form));
        panel.fill(modifier);
        this.boundTimelineInspector = panel;
        this.lastInspectorSyncTick = this.resolveAnimatableTick(modifier);
        this.lastInspectorSyncToken = this.inspectorSyncToken(modifier);

        return new UIModifierInspectorFrame(panel, ModifierRegistry.INSTANCE.get(modifier.getType()));
    }

    /**
     * Alt+click / clipboard paste of a visible dope key does not include hidden
     * companion channels — sample scope/mask/targets at the source onto dest,
     * then enforce the parent↔dope column invariant at the destination.
     */
    private void onModifierDopeKeyPasted(UIKeyframeSheet sheet, float sourceTick, float destTick)
    {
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

        /*
         * Multi-select parent+children: setTickBy already moves selected sheets.
         * Column sync must skip those or children jump by 2×diff (undo would
         * snapshot the wrong ticks). Gather excludes only for column anchors.
         */
        if (ModifierKeyframeColumnSync.isPackageParam(paramId))
        {
            Set<String> selectedDopeParams = this.selectedDopeParamIdsAt(instanceId, sourceTick);
            Set<String> selectedChannelPaths = this.selectedModifierChannelPathsAt(
                instanceId, sourceTick
            );

            ModifierKeyframeColumnSync.moveDopeParamsExcept(
                maps, instanceId, type, sourceTick, diff, selectedDopeParams
            );
            ModifierKeyframeCompanionMove.moveByExcept(
                maps, instanceId, sourceTick, diff, selectedChannelPaths
            );
        }

        this.stickyAnimatableInstanceId = instanceId;
        this.stickyAnimatableTick = destTick;
    }

    /** Dope param ids with a selected key at {@code tick} for this instance. */
    private Set<String> selectedDopeParamIdsAt(String instanceId, float tick)
    {
        Set<String> out = new HashSet<>();

        if (instanceId == null || instanceId.isEmpty()
            || this.keyframeEditor.view.getGraph() == null)
        {
            return out;
        }

        for (UIKeyframeSheet sheet : this.keyframeEditor.view.getGraph().getSheets())
        {
            if (sheet == null || sheet.id == null || !sheet.selection.hasAny())
            {
                continue;
            }

            if (!instanceId.equals(ModifierKeyframePaths.extractInstanceId(sheet.id)))
            {
                continue;
            }

            if (!this.isModifierDopeSheet(sheet))
            {
                continue;
            }

            String paramId = ModifierKeyframePaths.extractParamId(sheet.id);

            if (paramId.isEmpty() || ModifierKeyframeColumnSync.isPackageParam(paramId))
            {
                continue;
            }

            for (Keyframe keyframe : sheet.selection.getSelected())
            {
                if (keyframe != null && Math.abs(keyframe.getTick() - tick) <= 1.0E-4F)
                {
                    out.add(paramId);
                    break;
                }
            }
        }

        return out;
    }

    /** Full channel paths with a selected key at {@code tick} (dope + companions). */
    private Set<String> selectedModifierChannelPathsAt(String instanceId, float tick)
    {
        Set<String> out = new HashSet<>();

        if (instanceId == null || instanceId.isEmpty()
            || this.keyframeEditor.view.getGraph() == null)
        {
            return out;
        }

        for (UIKeyframeSheet sheet : this.keyframeEditor.view.getGraph().getSheets())
        {
            if (sheet == null || sheet.id == null || sheet.channel == null
                || !sheet.selection.hasAny())
            {
                continue;
            }

            if (!instanceId.equals(ModifierKeyframePaths.extractInstanceId(sheet.id)))
            {
                continue;
            }

            for (Keyframe keyframe : sheet.selection.getSelected())
            {
                if (keyframe != null && Math.abs(keyframe.getTick() - tick) <= 1.0E-4F)
                {
                    out.add(sheet.id);
                    break;
                }
            }
        }

        return out;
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

        if (!ModifierKeyframeColumnSync.isColumnAnchorParam(paramId))
        {
            /* A parent seeded for the previous frame of this drag goes away once its child left. */
            String previous = instanceId + "@" + sourceTick;

            if (this.dragSeededParents.remove(previous))
            {
                ModifierKeyframeColumnSync.removeChildlessParentAt(maps, instanceId, type, sourceTick);
            }

            if (ModifierKeyframeColumnSync.ensureParentAt(maps, instanceId, modifier, destTick))
            {
                this.dragSeededParents.add(instanceId + "@" + destTick);
            }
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
        this.dragSeededParents.clear();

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
        if (ModifierKeyframeColumnSync.isColumnAnchorParam(paramId))
        {
            Keyframe packageKeep = ModifierKeyframeColumnSync.isPackageParam(paramId) ? keep : null;

            ModifierKeyframeColumnSync.coalesceColumnAt(
                maps, instanceId, type, destTick, packageKeep
            );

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

        this.host.onModified();
    }

    /**
     * Ctrl+click (and other dope inserts): keep parent/child column complete,
     * then pin exclusive scope when scope is already keyed. Replay companion
     * weight inserts seed {@code 1} when the channel was empty (matches
     * runtime empty-channel fallback). Companion / phase-extra inserts also
     * bind a package parent at the tick (same rule as dope children).
     */
    private void onModifierDopeKeyInserted(UIKeyframeSheet sheet, float sourceTick, float destTick)
    {
        if (sheet == null || sheet.id == null)
        {
            return;
        }

        float tick = destTick;
        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        /* The key is kept, but the expression drives the parameter and ignores it: say so (D-V21) */
        if (maps != null && maps.hasExpression(sheet.id))
        {
            this.getContext().notifyInfo(UIKeys.FILM_VARIABLES_KEY_IGNORED);
        }
        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (ModifierKeyframePaths.isReplayPath(sheet.id))
        {
            ModifierReplayCompanionWeights.applyInsertDefaultIfNeeded(sheet.channel, destTick);
            this.ensureParentForCompanionInsert(maps, modifier, instanceId, tick);
            this.host.onModified();

            return;
        }

        if (ModifierKeyframePaths.isMaskPath(sheet.id)
            || ModifierKeyframePaths.isScopePath(sheet.id)
            || ModifierKeyframePaths.isTargetPath(sheet.id)
            || ModifierKeyframePaths.isFloatCompanionPath(sheet.id))
        {
            this.ensureParentForCompanionInsert(maps, modifier, instanceId, tick);
            this.host.onModified();

            return;
        }

        if (ModifierKeyframePaths.isPoseTrackPath(sheet.id))
        {
            /* A pose track stands on its own: no parent key at that tick, no column to keep in step */
            this.host.onModified();

            return;
        }

        if (!this.isModifierDopeSheet(sheet))
        {
            return;
        }

        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);

        if (maps == null || modifier == null)
        {
            return;
        }

        this.stickyAnimatableInstanceId = instanceId;
        this.stickyAnimatableTick = tick;

        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        ModifierColumnInvariant.afterParamWrite(
            maps,
            modifier,
            type,
            paramId,
            tick,
            this.host.getKeyframeContext()
        );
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

    private void ensureParentForCompanionInsert(
        ModifierKeyframeMaps maps,
        Modifier modifier,
        String instanceId,
        float tick
    )
    {
        if (maps == null || modifier == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        this.stickyAnimatableInstanceId = instanceId;
        this.stickyAnimatableTick = tick;
        ModifierKeyframeColumnSync.ensureParentAt(maps, instanceId, modifier, tick);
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
            && !ModifierKeyframePaths.isTargetPath(sheet.id)
            && !ModifierKeyframePaths.isReplayPath(sheet.id)
            && !ModifierKeyframePaths.isPoseTrackPath(sheet.id)
            && !ModifierKeyframePaths.isFloatCompanionPath(sheet.id);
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
        boolean clipWorkspace = this.host.isClipModifiersWorkspace();

        if (!clipWorkspace && form == null)
        {
            return;
        }

        if (clipWorkspace && this.host.getContextModifierStack() == null)
        {
            return;
        }

        UIContext context = this.getContext();
        ModifierFolderEditor rootFolders = ModifierFolderEditors.root(this.host, this.trackModel);

        if (context != null && rootFolders != null
            && ModifierFolderArranger.elementAt(this.keyframeEditor.view.getDopeSheet(), context.mouseY) instanceof ModifierFolderHeader folderRow)
        {
            ModifierFolderEditor owner = folderRow.prefix.isEmpty() ? rootFolders : ModifierFolderEditors.region(this.trackModel, folderRow.prefix);

            if (owner != null)
            {
                this.folderActions.fillFolder(menu, owner, folderRow);
            }
        }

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

                    menu.action(Icons.EDIT, UIKeys.FORMS_EDITORS_MODIFIERS_RENAME, () -> this.renameModifier(modifier));

                    if (visual > 0)
                    {
                        menu.action(Icons.MOVE_UP, UIKeys.FORMS_EDITOR_CONTEXT_MOVE_UP, () ->
                        {
                            this.host.editForm(() ->
                            {
                                if (this.stepModifier(modifier, -1, () -> this.trackModel.moveVisual(visual, visual - 1)))
                                {
                                    this.afterStackChange();
                                }
                            });
                        });
                    }

                    if (visual >= 0 && visual < total - 1)
                    {
                        menu.action(Icons.MOVE_DOWN, UIKeys.FORMS_EDITOR_CONTEXT_MOVE_DOWN, () ->
                        {
                            this.host.editForm(() ->
                            {
                                if (this.stepModifier(modifier, 1, () -> this.trackModel.moveVisual(visual, visual + 1)))
                                {
                                    this.afterStackChange();
                                }
                            });
                        });
                    }

                    ModifierFolderEditor modifierFolders = ModifierFolderEditors.of(this.host, this.trackModel, instanceId);

                    if (modifierFolders != null)
                    {
                        this.folderActions.fillModifier(menu, modifierFolders, modifier);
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

                    /* A type the stack of a form does not take (an Overlay) has no way into it: no move, no bake */
                    boolean formTakes = form == null || form.modifiers.accepts(modifier);

                    if (ownership == ModifierTrackOwnership.CONTEXT
                        && form != null
                        && formTakes
                        && this.isDemoteContext(this.host.getKeyframeContext()))
                    {
                        menu.action(this.host.getFormOwnershipIcon(), UIKeys.FORMS_EDITORS_MODIFIERS_MOVE_TO_FORM, () ->
                            this.host.editForm(() -> this.moveToForm(form, modifier, owningStack))
                        ).tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_MOVE_TO_FORM_TOOLTIP);
                    }
                    else if (ownership == ModifierTrackOwnership.FORM && form != null && !clipWorkspace)
                    {
                        menu.action(this.host.getContextOwnershipIcon(), UIKeys.FORMS_EDITORS_MODIFIERS_MOVE_TO_FILM, () ->
                            this.host.editForm(() -> this.moveToFilm(context, form, modifier, maps))
                        ).tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_MOVE_TO_FILM_TOOLTIP);
                    }

                    if (ownership == ModifierTrackOwnership.CONTEXT
                        && formTakes
                        && this.isDemoteContext(this.host.getKeyframeContext()))
                    {
                        menu.action(Icons.MORPH, UIKeys.FORMS_EDITORS_MODIFIERS_ADD_TO_FORM_BASE, () ->
                            this.host.editForm(() -> this.demoteToFormBase(modifier, owningStack, maps))
                        ).tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ADD_TO_FORM_BASE_TOOLTIP);
                    }

                    menu.action(Icons.REMOVE, UIKeys.FORMS_EDITORS_MODIFIERS_REMOVE, Colors.RED, () ->
                        this.host.editForm(() -> this.removeModifier(context, form, modifier, ownership, maps))
                    );
                }
                else if (modifier != null && ownership == ModifierTrackOwnership.NESTED)
                {
                    /* Nested body-part tracks: reorder inside the region, remove (promotes when keyed). */
                    String regionPrefix = this.trackModel.regionPrefixOf(instanceId);
                    int local = this.trackModel.indexInRegion(regionPrefix, instanceId);
                    int regionSize = this.trackModel.regionSize(regionPrefix);

                    menu.action(Icons.EDIT, UIKeys.FORMS_EDITORS_MODIFIERS_RENAME, () -> this.renameModifier(modifier));

                    if (local > 0)
                    {
                        menu.action(Icons.MOVE_UP, UIKeys.FORMS_EDITOR_CONTEXT_MOVE_UP, () ->
                        {
                            this.host.editForm(() ->
                            {
                                if (this.stepModifier(modifier, -1, () -> this.trackModel.moveInRegion(regionPrefix, local, local - 1)))
                                {
                                    this.afterStackChange();
                                }
                            });
                        });
                    }

                    if (local >= 0 && local < regionSize - 1)
                    {
                        menu.action(Icons.MOVE_DOWN, UIKeys.FORMS_EDITOR_CONTEXT_MOVE_DOWN, () ->
                        {
                            this.host.editForm(() ->
                            {
                                if (this.stepModifier(modifier, 1, () -> this.trackModel.moveInRegion(regionPrefix, local, local + 1)))
                                {
                                    this.afterStackChange();
                                }
                            });
                        });
                    }

                    ModifierFolderEditor nestedFolders = ModifierFolderEditors.of(this.host, this.trackModel, instanceId);

                    if (nestedFolders != null)
                    {
                        this.folderActions.fillModifier(menu, nestedFolders, modifier);
                    }

                    ModifierKeyframeMaps nestedMaps = this.host.getModifierKeyframes();

                    if (nestedMaps != null)
                    {
                        menu.action(Icons.CLOSE, UIKeys.FORMS_EDITORS_MODIFIERS_CLEAR_KEYS, () ->
                        {
                            nestedMaps.removeChannelsForInstance(modifier.instanceId.get());
                            this.afterStackChange();
                        });
                    }

                    if (!this.host.isClipModifiersWorkspace() && ModifierBodyPartPromotion.canRetarget(modifier))
                    {
                        menu.action(this.host.getContextOwnershipIcon(), UIKeys.FORMS_EDITORS_MODIFIERS_MOVE_TO_FILM, () ->
                            this.host.editForm(() -> this.moveNestedToFilm(context, form, modifier, nestedMaps))
                        ).tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_MOVE_NESTED_TO_FILM_TOOLTIP);
                    }

                    menu.action(Icons.REMOVE, UIKeys.FORMS_EDITORS_MODIFIERS_REMOVE, Colors.RED, () ->
                        this.host.editForm(() -> this.removeNestedModifier(context, form, modifier))
                    );
                }
            }
        }

        menu.action(Icons.ADD, UIKeys.FORMS_EDITORS_MODIFIERS_ADD, () -> this.openPicker(form));

        if (rootFolders != null)
        {
            this.folderActions.fillAdd(menu, rootFolders);
        }

        if (!clipWorkspace && this.hasBodyPartForms(form))
        {
            menu.action(Icons.ADD, UIKeys.FORMS_EDITORS_MODIFIERS_ADD_TO_BODY_PART, () -> this.openBodyPartPicker(form));
        }
    }

    private boolean hasBodyPartForms(Form form)
    {
        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                return true;
            }
        }

        return false;
    }

    /** Pick a nested body-part form, then the modifier type to store in it. */
    private void openBodyPartPicker(Form root)
    {
        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        UIOverlay.addOverlay(context, new UIBodyPartPickerOverlayPanel(root, (node) ->
        {
            UIContext current = this.getContext();

            if (current != null)
            {
                current.replaceContextMenu(new UIModifierPickerMenu(
                    FormCapabilitiesBuilder.from(node.form()),
                    this.host.getStackKind(),
                    this.host.getTypeFilter(),
                    (type) -> this.addBodyPartModifierType(node.prefix(), type),
                    null
                ));
            }
        }), 260, 0.6F);
    }

    /** Film / state modifier aimed at a body part (Limb scope, {@code self} target). */
    private void addBodyPartModifierType(String prefix, Link type)
    {
        Form root = this.host.getForm();
        ModifierStack contextStack = this.host.getContextModifierStack();

        if (root == null || contextStack == null || type == null)
        {
            return;
        }

        this.trackModel.bind(root.modifiers, contextStack);
        this.trackModel.bindRegions(ModifierRegionDiscovery.discover(root));

        Modifier modifier = ModifierRegistry.INSTANCE.create(type);

        if (modifier == null)
        {
            return;
        }

        this.trackModel.ensureUniqueInstanceId(modifier);
        ModifierBodyPartPromotion.aimAtBodyPart(modifier, prefix);
        contextStack.addModifier(modifier);
        this.afterStackChange();
    }

    private void moveToForm(Form form, Modifier modifier, ModifierStack contextStack)
    {
        /* A locked modifier keeps its owner. */
        if (modifier.locked.get())
        {
            return;
        }

        /* A track aimed at one body part goes to that part's form; any other to the base form. */
        if (!ModifierBodyPartDemotion.demote(form, contextStack, modifier, this.host.getModifierKeyframes()))
        {
            ModifierOwnershipTransfer.moveContextToForm(form, contextStack, modifier);
        }

        this.notifyOwnerMove(UIKeys.FORMS_EDITORS_MODIFIERS_MOVED_TO_FORM);
        this.afterStackChange();
    }

    private void moveToFilm(UIContext context, Form form, Modifier modifier, ModifierKeyframeMaps maps)
    {
        ModifierStack contextStack = this.host.getContextModifierStack();

        if (contextStack == null)
        {
            return;
        }

        ModifierOwnershipTransfer.PromoteTarget current = new ModifierOwnershipTransfer.PromoteTarget(contextStack, maps);

        if (ModifierOwnershipUi.moveFormToContexts(context, form, modifier, current))
        {
            this.notifyOwnerMove(UIKeys.FORMS_EDITORS_MODIFIERS_MOVED_TO_FILM);
            this.afterStackChange();
        }
    }

    private void moveNestedToFilm(UIContext context, Form root, Modifier modifier, ModifierKeyframeMaps maps)
    {
        ModifierStack contextStack = this.host.getContextModifierStack();

        if (contextStack == null)
        {
            return;
        }

        String instanceId = modifier.instanceId.get();
        Form owner = this.trackModel.ownerFormOf(instanceId, root);
        String prefix = this.trackModel.regionPrefixOf(instanceId);
        ModifierBodyPartPromotion.Result result = ModifierOwnershipUi.moveNestedToContexts(
            context, root, owner, prefix, modifier, new ModifierOwnershipTransfer.PromoteTarget(contextStack, maps)
        );

        if (result == ModifierBodyPartPromotion.Result.NONE)
        {
            return;
        }

        this.notifyOwnerMove(result == ModifierBodyPartPromotion.Result.PROMOTED_SCOPE_KEYS_DROPPED
            ? UIKeys.FORMS_EDITORS_MODIFIERS_PROMOTED_SCOPE_KEYS_DROPPED
            : UIKeys.FORMS_EDITORS_MODIFIERS_MOVED_TO_FILM);
        this.afterStackChange();
    }

    private void notifyOwnerMove(IKey message)
    {
        UIContext context = this.getContext();

        if (context != null)
        {
            context.notifyInfo(message);
        }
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

    private boolean canOpenAddPicker(Form form)
    {
        if (this.host.isClipModifiersWorkspace())
        {
            return this.host.getContextModifierStack() != null;
        }

        return form != null && this.host.getContextModifierStack() != null;
    }

    /** Asks for the name of a modifier in the language that is on: an empty one takes it away, and the modifier shows the name of its type again. */
    private void renameModifier(Modifier modifier)
    {
        String language = ModifierLabels.language();
        String typeName = ModifierLabels.typeName(modifier);
        UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(
            UIKeys.FORMS_EDITORS_MODIFIERS_RENAME_TITLE,
            UIKeys.FORMS_EDITORS_MODIFIERS_RENAME_MESSAGE,
            (text) ->
            {
                boolean[] changed = {false};

                /* The name of the type is what an empty one gives: writing it back is the same as leaving it empty, and nothing is stored for it */
                String name = text.trim().equals(typeName) ? "" : text;

                this.host.editForm(() -> changed[0] = ModifierNames.set(modifier, language, name));

                if (changed[0])
                {
                    this.afterStackChange();
                }
            }
        );

        /* It starts with the name the modifier is shown with, so a small change does not mean writing it all again */
        String shown = ModifierNames.get(modifier, language);

        prompt.text.setText(shown.isEmpty() ? typeName : shown);
        UIOverlay.addOverlay(this.getContext(), prompt);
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

    /**
     * Label-strip geometry of one expanded nested region, or {@code null} when
     * it is folded or missing.
     */
    private ModifierTrackHeaderChrome.RegionLayout measureRegionLayout(String prefix)
    {
        UIKeyframeDopeSheet dope = this.keyframeEditor.view.getDopeSheet();

        if (dope == null)
        {
            return null;
        }

        int offset = 0;

        for (UIKeyframeElement element : dope.getElements())
        {
            if (element instanceof ModifierRegionGroup region && region.prefix.equals(prefix))
            {
                if (region.collapsed)
                {
                    return null;
                }

                List<Integer> heights = ModifierFolderArranger.modifierHeights(region.children, dope);
                int children = 0;

                for (UIKeyframeElement child : region.children)
                {
                    children += dope.measureElementHeight(child);
                }

                /* Header row = whole group minus its children. */
                return new ModifierTrackHeaderChrome.RegionLayout(
                    offset + dope.measureElementHeight(region) - children, heights
                );
            }

            offset += dope.measureElementHeight(element);
        }

        return null;
    }

    /** Nested body-part track: promote (retargeted) when it still has keys, else delete. */
    private void removeNestedModifier(UIContext context, Form root, Modifier modifier)
    {
        String instanceId = modifier.instanceId.get();
        Form owner = this.trackModel.ownerFormOf(instanceId, root);
        String prefix = this.trackModel.regionPrefixOf(instanceId);
        boolean hadKeys = ModifierKeyframeUiCleanup.hasKeysForModifier(context, root, modifier);
        ModifierBodyPartPromotion.Result result = ModifierOwnershipUi.removeOrPromoteNested(
            context, root, owner, prefix, modifier
        );

        if (hadKeys && context != null)
        {
            if (result == ModifierBodyPartPromotion.Result.PROMOTED)
            {
                context.notifyInfo(UIKeys.FORMS_EDITORS_MODIFIERS_PROMOTED_TO_CONTEXT);
            }
            else if (result == ModifierBodyPartPromotion.Result.PROMOTED_SCOPE_KEYS_DROPPED)
            {
                context.notifyInfo(UIKeys.FORMS_EDITORS_MODIFIERS_PROMOTED_SCOPE_KEYS_DROPPED);
            }
            else
            {
                context.notifyInfo(UIKeys.FORMS_EDITORS_MODIFIERS_REMOVED_KEYS_CLEARED);
            }
        }

        if (BBSSettings.editorLayoutSettings != null)
        {
            BBSSettings.editorLayoutSettings.setModifierTrackExpanded(instanceId, false);
        }

        this.afterStackChange();
    }

    private List<Integer> measureTopLevelHeights()
    {
        UIKeyframeDopeSheet dope = this.keyframeEditor.view.getDopeSheet();

        return dope == null ? new ArrayList<>() : ModifierFolderArranger.modifierHeights(dope.getElements(), dope);
    }

    private void openPicker(Form form)
    {
        UIContext context = this.getContext();

        if (context == null || !this.canOpenAddPicker(form))
        {
            return;
        }

        boolean clipWorkspace = this.host.isClipModifiersWorkspace();
        FormCapabilities capabilities = clipWorkspace || form == null
            ? FormCapabilities.EMPTY
            : FormCapabilitiesBuilder.from(form);

        context.replaceContextMenu(new UIModifierPickerMenu(
            capabilities,
            this.host.getStackKind(),
            this.host.getTypeFilter(),
            this::addModifierType,
            null
        ));
    }

    private void addModifierType(Link type)
    {
        Form form = this.host.getForm();
        ModifierStack contextStack = this.host.getContextModifierStack();
        boolean clipWorkspace = this.host.isClipModifiersWorkspace();

        if (contextStack == null || type == null)
        {
            return;
        }

        if (!clipWorkspace && form == null)
        {
            return;
        }

        this.trackModel.bind(form == null ? null : form.modifiers, contextStack);

        Modifier modifier = ModifierRegistry.INSTANCE.create(type);

        if (modifier == null)
        {
            return;
        }

        this.trackModel.ensureUniqueInstanceId(modifier);

        if (clipWorkspace)
        {
            modifier.targetFilter.scope.set(ModifierScope.CLIP.id);
            ModifierCompanionFoldPolicy.applyForScope(modifier.instanceId.get(), ModifierScope.CLIP);
        }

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
            this.updateEmptyChrome();
        }
    }

    /**
     * Keep the keyframe editor (left track-name column) always mounted while
     * this view is visible. Empty dope state is drawn in {@link #renderEmptyGraphState}.
     */
    private void updateEmptyChrome()
    {
        this.keyframeEditor.setVisible(this.isVisible());
        this.tracks.setVisible(false);
    }

    /**
     * Inspector-style empty chrome in the graph area only: solid surface (no
     * dope grid underneath), wrench icon, up to {@link #EMPTY_HINT_MAX_LINES}
     * centered lines. Label column stays mounted for future categories.
     */
    private void renderEmptyGraphState(UIContext context)
    {
        if (!this.isVisible() || !this.trackModel.isEmpty() || !this.keyframeEditor.isVisible())
        {
            return;
        }

        Area graph = this.keyframeEditor.view.graphArea;

        if (graph == null || graph.w < 40 || graph.h < 40)
        {
            return;
        }

        /* Cover timeline chrome/grid — same surface language as Inspector empty. */
        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, graph);
        }
        else
        {
            graph.render(context.batcher, BBSSettings.surfaceLight());
        }

        FontRenderer font = context.batcher.getFont();
        int maxWidth = Math.max(40, graph.w - 24);
        IKey emptyHint = this.host.isClipModifiersWorkspace()
            ? UIKeys.FILM_WORKSPACE_MODIFIERS_EMPTY_CLIP
            : UIKeys.FILM_WORKSPACE_MODIFIERS_EMPTY;
        List<String> lines = wrapEmptyHintLines(
            font,
            emptyHint.get(),
            maxWidth
        );

        if (lines.isEmpty())
        {
            return;
        }

        int lineStep = font.getHeight() + EMPTY_HINT_LINE_GAP;
        int textBlockH = lines.size() * lineStep - EMPTY_HINT_LINE_GAP;
        int iconHalf = 8;
        int totalH = iconHalf * 2 + EMPTY_HINT_ICON_GAP + textBlockH;
        int cx = graph.mx();
        int top = graph.my() - totalH / 2;

        context.batcher.icon(
            Icons.WRENCH,
            Colors.setA(Colors.WHITE, 0.18F),
            cx,
            top + iconHalf,
            0.5F,
            0.5F
        );

        int ty = top + iconHalf * 2 + EMPTY_HINT_ICON_GAP;

        for (String line : lines)
        {
            int tw = font.getWidth(line);

            context.batcher.textShadow(
                line,
                cx - tw / 2,
                ty,
                Colors.setA(Colors.WHITE, 0.35F)
            );
            ty += lineStep;
        }
    }

    private static List<String> wrapEmptyHintLines(FontRenderer font, String text, int maxWidth)
    {
        if (font == null || text == null || text.isEmpty())
        {
            return List.of();
        }

        List<String> wrapped = font.wrap(text, maxWidth);

        if (wrapped == null || wrapped.isEmpty())
        {
            return List.of();
        }

        if (wrapped.size() <= EMPTY_HINT_MAX_LINES)
        {
            return wrapped;
        }

        List<String> lines = new ArrayList<>(wrapped.subList(0, EMPTY_HINT_MAX_LINES - 1));
        String rest = String.join(" ", wrapped.subList(EMPTY_HINT_MAX_LINES - 1, wrapped.size()));

        lines.add(font.limitToWidth(rest, maxWidth));

        return lines;
    }

    /**
     * Captured before {@link #updateKeyframeSheets} so a same-identity fingerprint
     * rebuild can re-pick after sheets are recreated.
     */
    private static final class SelectionRestore
    {
        private final String instanceId;
        private final String sheetId;
        private final float tick;
        private final List<SheetSelection> sheets;
        private final boolean packageRow;

        private SelectionRestore(String instanceId, String sheetId, float tick)
        {
            this(instanceId, sheetId, tick, false);
        }

        private SelectionRestore(String instanceId, String sheetId, float tick, boolean packageRow)
        {
            this.instanceId = instanceId;
            this.sheetId = sheetId == null ? "" : sheetId;
            this.tick = tick;
            this.packageRow = packageRow;
            this.sheets = this.sheetId.isEmpty()
                ? List.of()
                : List.of(new SheetSelection(this.sheetId, List.of(tick), packageRow));
        }

        private SelectionRestore(String instanceId, List<SheetSelection> sheets, boolean packageRow)
        {
            this.instanceId = instanceId;
            this.sheets = sheets == null ? List.of() : List.copyOf(sheets);
            this.packageRow = packageRow;

            SheetSelection first = this.sheets.isEmpty() ? null : this.sheets.get(0);

            this.sheetId = first == null ? "" : first.sheetId;
            this.tick = first == null || first.ticks.isEmpty() ? 0F : first.ticks.get(0);
        }
    }

    private static final class SheetSelection
    {
        private final String sheetId;
        private final List<Float> ticks;
        private final boolean packageSheet;

        private SheetSelection(String sheetId, List<Float> ticks, boolean packageSheet)
        {
            this.sheetId = sheetId == null ? "" : sheetId;
            this.ticks = ticks == null ? List.of() : List.copyOf(ticks);
            this.packageSheet = packageSheet;
        }
    }
}
