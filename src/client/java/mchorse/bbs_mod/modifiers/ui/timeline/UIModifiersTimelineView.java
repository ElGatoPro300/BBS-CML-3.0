package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderEditor;
import mchorse.bbs_mod.modifiers.interaction.InstancePickState;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierLinks;
import mchorse.bbs_mod.modifiers.keyframes.ModifierPerTargetTracks;
import mchorse.bbs_mod.modifiers.keyframes.ModifierReplayCompanionWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.presets.ModifierFoldRoles;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.ui.ModifierFamilyUi;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickVisuals;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierLimbTreeFiller;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierStackEditor;
import mchorse.bbs_mod.modifiers.ui.stack.UIModifierList;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Shared Modifiers timeline: form stack mirrored + context stack owned here (4i).
 */
public class UIModifiersTimelineView extends UIElement
{
    private static final int VISIBLE_ROWS = 8;
    private static final int EMPTY_HINT_MAX_LINES = 4;
    /** Extra px between wrapped empty-hint lines (avoids accent clash). */
    private static final int EMPTY_HINT_LINE_GAP = 4;
    private static final int EMPTY_HINT_ICON_GAP = 8;

    public final UIModifierList tracks;
    public final ModifierTrackListModel trackModel;
    public final UIKeyframeEditor keyframeEditor;
    /** The mode in which the tracks of modifiers are clicked to choose instances (the targets of a Color Mask). */
    public final InstancePickState instancePick = new InstancePickState();
    final ModifierStackEditor stackEditor = new ModifierStackEditor()
    {
        @Override
        public void write(Runnable change)
        {
            UIModifiersTimelineView.this.host.editForm(change);
        }

        /** There may be no key to pick, so its tracks are opened. */
        @Override
        public void show(Modifier modifier)
        {
            if (BBSSettings.editorLayoutSettings != null)
            {
                BBSSettings.editorLayoutSettings.setModifierTrackFolded(ModifiersConstants.modifierTrackFoldKey(modifier.instanceId.get()), false);
            }

            UIModifiersTimelineView.this.host.showFamilyOf(modifier);
            UIModifiersTimelineView.this.afterStackChange();
        }
    };

    private final ModifierTimelineHost host;
    private final ModifierTrackHeaderChrome headerChrome;
    private final ModifierPresetMarks presetMarks;

    private Form lastForm;
    private ModifierKeyframeMaps lastMaps;
    private ModifierStack lastContextStack;
    private ModifierFamily lastFamily;
    private String lastFingerprint = "";
    /** Rebuild sheets without clearing {@link #lastFingerprint}. */
    private boolean forceSheetRebuild;
    /** Whether the view was set up. It is once, with the first tracks there are: a host without any does not count. */
    private boolean viewOpened;
    private double stickyAnimatableTick = Double.NaN;
    private String stickyAnimatableInstanceId = "";
    private boolean skipStickyReselect;

    private final ModifierFolderActions folderActions;
    private final ModifierTimelineContextActions contextActions;
    private final ModifierTimelineDopeSync dopeSync;
    private final ModifierTimelineFoldSelection foldSelection;
    private final ModifierTimelineInspectorSync inspectorSync;
    private final ModifierTimelineSidePanels sidePanels;

    public UIModifiersTimelineView(ModifierTimelineHost host)
    {
        this.host = host;
        this.trackModel = new ModifierTrackListModel();
        this.headerChrome = new ModifierTrackHeaderChrome(
            () -> this.trackModel,
            this::afterStackChange
        );
        this.presetMarks = new ModifierPresetMarks(this.trackModel, this::keyframesView);
        this.headerChrome.setMarks(this.presetMarks);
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
        this.contextActions = new ModifierTimelineContextActions(this, host, this.trackModel, this.folderActions, this.presetMarks);
        this.dopeSync = new ModifierTimelineDopeSync(this, host, this.trackModel);
        this.foldSelection = new ModifierTimelineFoldSelection(this, host, this.trackModel);
        this.inspectorSync = new ModifierTimelineInspectorSync(this, host);
        this.sidePanels = new ModifierTimelineSidePanels(this, host, this.trackModel, this.inspectorSync);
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
            .editPanelProvider(this.sidePanels::createSidePanel);

        if (this.host.getPickListener() != null)
        {
            editor.pickListener(this.host.getPickListener());
        }

        editor.mountListener(this.inspectorSync::adoptInspectorPanel);

        this.keyframeEditor = editor;
        this.keyframeEditor.setUndoId(this.host.getUndoId());
        this.keyframeEditor.view.duration(this.host.getDuration());
        this.keyframeEditor.view.presetsLabel(UIKeys.FORMS_EDITORS_MODIFIERS_KEYFRAME_PRESETS);
        this.keyframeEditor.view.trackHeaderChrome(this.headerChrome);
        this.keyframeEditor.view.pasteTickListener(this.dopeSync::onKeyPasted);
        this.keyframeEditor.view.keyframeInsertedListener(this.dopeSync::onKeyInserted);
        this.keyframeEditor.view.keyframeMovedListener(this.dopeSync::onKeyMoved);
        this.keyframeEditor.view.keyframeMovedCommittedListener(this.dopeSync::onKeyMovedCommitted);
        this.keyframeEditor.view.keyframeRemovedListener(this.dopeSync::onKeyRemoved);
        this.keyframeEditor.view.afterBulkTickMutation(this.dopeSync::onBulkTickMutation);
        this.keyframeEditor.view.preSubmitKeyframes(this.dopeSync::finalizeColumnMerges);
        this.keyframeEditor.view.groupCollapseListener(this.foldSelection::onGroupCollapsed);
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

        this.context(this.contextActions::fillContextMenu);
        this.tracks.context(this.contextActions::fillContextMenu);
        this.keyframeEditor.view.context(this.contextActions::fillContextMenu);

        this.keyframeEditor.relative(this).x(0).y(0).w(1F).h(1F);
        this.tracks.setVisible(false);

        this.add(this.keyframeEditor, this.tracks);
        this.updateEmptyChrome();
    }

    /** The keyframe editor of the timeline, for who acts on it from outside. */
    public UIKeyframes getKeyframes()
    {
        return this.keyframeEditor.view;
    }

    /** What the timeline adds now: a modifier or a constraint. */
    public IKey getAddLabel()
    {
        return ModifierFamilyUi.add(this.host.getFamily());
    }

    public boolean canAddModifier()
    {
        return this.contextActions.canAdd();
    }

    public void openAddModifier()
    {
        this.contextActions.openAdd();
    }

    public boolean canAddFolder()
    {
        return this.canAddModifier() && this.contextActions.rootFolders() != null;
    }

    public void addFolder()
    {
        this.folderActions.askNewFolder(this.contextActions.rootFolders());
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

        ModifierFamily family = this.host.getFamily();

        this.trackModel.setFamily(family);
        this.trackModel.bind(form == null ? null : form.modifiers, contextStack);
        this.trackModel.bindRegions(ModifierRegionDiscovery.discover(form));

        String fingerprint = this.trackModel.orderFingerprint() + "\0" + this.expandFingerprint() + "\0" + this.folderFingerprint();
        boolean identityChanged = form != this.lastForm
            || maps != this.lastMaps
            || contextStack != this.lastContextStack
            || family != this.lastFamily;

        if (!identityChanged && !this.forceSheetRebuild && fingerprint.equals(this.lastFingerprint))
        {
            return;
        }

        this.forceSheetRebuild = false;

        /* Shared edit target keeps mounted panels across host swaps — drop stale ones. */
        if (identityChanged)
        {
            this.foldSelection.clearPreferredFold();
            this.dismissEditPanel();
        }

        ModifierTimelineFoldSelection.SelectionRestore restore = identityChanged
            ? null
            : this.foldSelection.captureForSheetRebuild(
                this.skipStickyReselect,
                this.inspectorSync.isBoundInspectorMounted(),
                this.stickyAnimatableInstanceId,
                this.stickyAnimatableTick
            );

        if (!identityChanged)
        {
            this.inspectorSync.captureMountedFocus();
        }

        this.lastForm = form;
        this.lastMaps = maps;
        this.lastContextStack = contextStack;
        this.lastFamily = family;
        this.lastFingerprint = fingerprint;
        this.tracks.setStack(this.trackModel.getFormStack());
        this.updateEmptyChrome();
        this.updateKeyframeSheets(maps);

        if (!identityChanged)
        {
            this.dismissEditPanelIfOrphaned();

            if (restore != null)
            {
                this.foldSelection.reselectAfterFingerprintRebuild(restore);
            }
        }

        if (!this.viewOpened && !this.trackModel.isEmpty())
        {
            this.viewOpened = true;
            this.keyframeEditor.view.openView();
        }
    }

    void dismissEditPanel()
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

    @Override
    public void render(UIContext context)
    {
        this.sync();
        this.inspectorSync.syncBoundTimelineInspector();
        this.inspectorSync.keepInspectorScroll();
        super.render(context);
        this.renderEmptyGraphState(context);

        if (this.instancePick.isActive())
        {
            ModifierTrackPickVisuals.renderHint(context, this.keyframeEditor.view.area, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_PICK_HINT);
        }
    }

    private void updateKeyframeSheets(ModifierKeyframeMaps maps)
    {
        this.keyframeEditor.view.removeAllSheets();

        if (maps == null || this.trackModel.isEmpty())
        {
            return;
        }

        List<UIKeyframeElement> elements = ModifierKeyframeSheetBuilder.buildElements(
            this.trackModel.getEntries(),
            this.trackModel.getRegions(),
            this.trackModel.regionSlot(),
            maps,
            this::ownershipIcon,
            this.host.getForm(),
            this.trackModel.getFamily()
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

    /** Folded modifier group → compact package UI (folded by default, unfolded for the modifiers of poses, textures and actions). */
    boolean isTrackGroupCollapsed(String instanceId)
    {
        if (instanceId == null || instanceId.isEmpty())
        {
            return true;
        }

        if (BBSSettings.editorLayoutSettings == null)
        {
            return true;
        }

        Modifier modifier = this.trackModel.findModifier(instanceId);
        IModifierType type = modifier == null ? null : ModifierRegistry.INSTANCE.get(modifier.getType());

        return BBSSettings.editorLayoutSettings.isModifierTrackFolded(
            ModifiersConstants.modifierTrackFoldKey(instanceId),
            modifier == null ? "" : ModifierFoldRoles.role(modifier.getType().toString(), ""),
            ModifierKeyframeSheetBuilder.foldedByDefault(type)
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
            this.contextActions.removeNestedModifier(this.getContext(), this.host.getForm(), modifier);
        }
        else
        {
            this.contextActions.removeModifier(this.getContext(), this.host.getForm(), modifier, ownership, this.host.getModifierKeyframes());
        }
    }

    /** One row up or down in its container (a folder or the root), as the context menu asks; the old reorder when there are no folders. */
    boolean stepModifier(Modifier modifier, int step, BooleanSupplier fallback)
    {
        ModifierFolderEditor editor = ModifierFolderEditors.of(this.host, this.trackModel, modifier.instanceId.get());

        return editor != null ? editor.moveStep(modifier, step) : fallback.getAsBoolean();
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

            /* scope/* sheets always mounted when companions on — fingerprint keys. */
            appendScopeWeightFingerprint(builder, maps, id);

            /* Limb companions + phase limbs for any chrome scope. */
            for (String limbPath : ModifierTargetWeights.collectCandidatePaths(
                entry.modifier().targetFilter.targets.get(), maps, id
            ))
            {
                builder.append('T').append(limbPath).append('\n');
            }

            IModifierType modifierType = ModifierRegistry.INSTANCE.get(entry.modifier().getType());

            entry.modifier().appendTrackShape(builder);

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
        String instanceId
    )
    {
        if (builder == null || maps == null || instanceId == null)
        {
            return;
        }

        appendNonEmptyScopeFlag(builder, maps, ModifierKeyframePaths.scopeFormPath(instanceId), 'F');
        appendNonEmptyScopeFlag(builder, maps, ModifierKeyframePaths.scopeLimbPath(instanceId), 'L');
        appendNonEmptyScopeFlag(builder, maps, ModifierKeyframePaths.scopeReplayPath(instanceId), 'R');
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

    void setStickyAnimatable(String instanceId, double tick)
    {
        this.stickyAnimatableInstanceId = instanceId;
        this.stickyAnimatableTick = tick;
    }

    double getStickyAnimatableTick(String instanceId)
    {
        return instanceId.equals(this.stickyAnimatableInstanceId) ? this.stickyAnimatableTick : Double.NaN;
    }

    double resolveAnimatableTick(Modifier modifier)
    {
        return this.dopeSync.resolveAnimatableTick(modifier);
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

    private List<Integer> measureTopLevelHeights()
    {
        UIKeyframeDopeSheet dope = this.keyframeEditor.view.getDopeSheet();

        return dope == null ? new ArrayList<>() : ModifierFolderArranger.modifierHeights(dope.getElements(), dope);
    }

    void afterStackChange()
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
     * dope grid underneath), icon of the family, up to {@link #EMPTY_HINT_MAX_LINES}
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
            : ModifierFamilyUi.emptyTimeline(this.host.getFamily());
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
            ModifierFamilyUi.icon(this.host.getFamily()),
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
}
