package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.variables.FilmVariablesLookup;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ModifierBodyPartDemotion;
import mchorse.bbs_mod.modifiers.ModifierBodyPartPromotion;
import mchorse.bbs_mod.modifiers.ModifierOwnershipTransfer;
import mchorse.bbs_mod.modifiers.adapter.FormCapabilitiesBuilder;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderEditor;
import mchorse.bbs_mod.modifiers.folders.ModifierFolders;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierNames;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.presets.ModifierPreset;
import mchorse.bbs_mod.modifiers.presets.ModifierPresetGaps;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.smear.SmearModifier;
import mchorse.bbs_mod.modifiers.types.smear.SmearCopiesMenu;
import mchorse.bbs_mod.modifiers.ui.ModifierKeyframeUiCleanup;
import mchorse.bbs_mod.modifiers.ui.ModifierLabels;
import mchorse.bbs_mod.modifiers.ui.ModifierOwnershipUi;
import mchorse.bbs_mod.modifiers.ui.limb.UIBodyPartPickerOverlayPanel;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierLimbTreeFiller;
import mchorse.bbs_mod.modifiers.ui.picker.UIModifierPickerMenu;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.presets.UICopyPasteController;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.presets.PresetManager;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Right-click context menu and stack/ownership/rename/add/remove actions
 * for {@link UIModifiersTimelineView}.
 */
final class ModifierTimelineContextActions
{
    /** Below the default order of the context actions, so these are listed first. */
    private static final int ADD_ORDER = -2;

    private final UIModifiersTimelineView view;
    private final ModifierTimelineHost host;
    private final ModifierTrackListModel trackModel;
    private final ModifierFolderActions folderActions;
    private final ModifierPresetMarks marks;
    private final UICopyPasteController presets;
    /* What the presets overlay saves while it was opened after marking; nothing when it was opened to add a preset */
    private MapType pendingPreset;

    ModifierTimelineContextActions(
        UIModifiersTimelineView view,
        ModifierTimelineHost host,
        ModifierTrackListModel trackModel,
        ModifierFolderActions folderActions,
        ModifierPresetMarks marks
    )
    {
        this.marks = marks;
        this.view = view;
        this.host = host;
        this.trackModel = trackModel;
        this.folderActions = folderActions;
        this.presets = new UICopyPasteController(PresetManager.MODIFIERS, "_CopyModifiers")
            .canCopy(() -> this.pendingPreset != null)
            .supplier(() -> this.pendingPreset)
            .consumer((data, mouseX, mouseY) -> this.addPreset(data));
    }

    boolean canAdd()
    {
        return this.canOpenAddPicker(this.host.getForm());
    }

    void openAdd()
    {
        this.openPicker(this.host.getForm());
    }

    ModifierFolderEditor rootFolders()
    {
        return ModifierFolderEditors.root(this.host, this.trackModel);
    }

    void fillContextMenu(ContextMenuManager menu)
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

        UIContext context = this.view.getContext();
        ModifierFolderEditor rootFolders = ModifierFolderEditors.root(this.host, this.trackModel);

        /* The ways to add something go above everything, the entries of the keyframes included */
        menu.action(Icons.ADD, UIKeys.FORMS_EDITORS_MODIFIERS_ADD, () -> this.openPicker(form)).order(ADD_ORDER);

        menu.action(Icons.SAVED, UIKeys.FORMS_EDITORS_MODIFIERS_ADD_PRESET, this::openPresets).order(ADD_ORDER);

        if (!this.trackModel.isEmpty() && context != null)
        {
            UIKeyframeElement under = ModifierFolderArranger.elementAt(this.view.keyframeEditor.view.getDopeSheet(), context.mouseY);

            menu.action(Icons.DOWNLOAD, UIKeys.FORMS_EDITORS_MODIFIERS_SAVE_PRESET, () -> this.startMarking(under)).order(ADD_ORDER);
        }

        if (!clipWorkspace && hasBodyPartForms(form))
        {
            menu.action(Icons.ADD, UIKeys.FORMS_EDITORS_MODIFIERS_ADD_TO_BODY_PART, () -> this.openBodyPartPicker(form)).order(ADD_ORDER);
        }

        if (!clipWorkspace && this.canOpenAddPicker(form) && this.host.getTypeFilter().test(ModifierRegistry.INSTANCE.get(SmearModifier.ID)))
        {
            menu.action(Icons.ONION_SKIN, SmearCopiesMenu.createLabel(), () -> SmearCopiesMenu.create(
                this.view.getContext(), form, this.host.getContextModifierStack(), this.trackModel.getAllModifiers(), this.host.getModifierKeyframes(), this.view.stackEditor
            )).order(ADD_ORDER);
        }

        if (rootFolders != null)
        {
            this.folderActions.fillAdd(menu, rootFolders).order(ADD_ORDER);
        }

        if (context != null && rootFolders != null
            && ModifierFolderArranger.elementAt(this.view.keyframeEditor.view.getDopeSheet(), context.mouseY) instanceof ModifierFolderHeader folderRow)
        {
            ModifierFolderEditor owner = folderRow.prefix.isEmpty() ? rootFolders : ModifierFolderEditors.region(this.trackModel, folderRow.prefix);

            if (owner != null)
            {
                this.folderActions.fillFolder(menu, owner, folderRow);
            }
        }

        if (context != null && !this.trackModel.isEmpty())
        {
            UIKeyframeSheet sheet = this.view.keyframeEditor.view.getDopeSheet().getSheet(context.mouseY);

            if (sheet != null)
            {
                this.fillSheetActions(menu, context, form, clipWorkspace, sheet);
            }
        }
    }

    private void fillSheetActions(ContextMenuManager menu, UIContext context, Form form, boolean clipWorkspace, UIKeyframeSheet sheet)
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
                    this.host.editForm(() ->
                    {
                        if (this.view.stepModifier(modifier, -1, () -> this.trackModel.moveVisual(visual, visual - 1)))
                        {
                            this.view.afterStackChange();
                        }
                    }));
            }

            if (visual >= 0 && visual < total - 1)
            {
                menu.action(Icons.MOVE_DOWN, UIKeys.FORMS_EDITOR_CONTEXT_MOVE_DOWN, () ->
                    this.host.editForm(() ->
                    {
                        if (this.view.stepModifier(modifier, 1, () -> this.trackModel.moveVisual(visual, visual + 1)))
                        {
                            this.view.afterStackChange();
                        }
                    }));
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
                    this.view.afterStackChange();
                });
            }

            boolean formTakes = form == null || form.modifiers.accepts(modifier);

            if (ownership == ModifierTrackOwnership.CONTEXT
                && form != null
                && formTakes
                && isDemoteContext(this.host.getKeyframeContext()))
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
                && isDemoteContext(this.host.getKeyframeContext()))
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
            String regionPrefix = this.trackModel.regionPrefixOf(instanceId);
            int local = this.trackModel.indexInRegion(regionPrefix, instanceId);
            int regionSize = this.trackModel.regionSize(regionPrefix);

            menu.action(Icons.EDIT, UIKeys.FORMS_EDITORS_MODIFIERS_RENAME, () -> this.renameModifier(modifier));

            if (local > 0)
            {
                menu.action(Icons.MOVE_UP, UIKeys.FORMS_EDITOR_CONTEXT_MOVE_UP, () ->
                    this.host.editForm(() ->
                    {
                        if (this.view.stepModifier(modifier, -1, () -> this.trackModel.moveInRegion(regionPrefix, local, local - 1)))
                        {
                            this.view.afterStackChange();
                        }
                    }));
            }

            if (local >= 0 && local < regionSize - 1)
            {
                menu.action(Icons.MOVE_DOWN, UIKeys.FORMS_EDITOR_CONTEXT_MOVE_DOWN, () ->
                    this.host.editForm(() ->
                    {
                        if (this.view.stepModifier(modifier, 1, () -> this.trackModel.moveInRegion(regionPrefix, local, local + 1)))
                        {
                            this.view.afterStackChange();
                        }
                    }));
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
                    this.view.afterStackChange();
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

    private static boolean hasBodyPartForms(Form form)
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

    private void openBodyPartPicker(Form root)
    {
        UIContext context = this.view.getContext();

        if (context == null)
        {
            return;
        }

        UIOverlay.addOverlay(context, new UIBodyPartPickerOverlayPanel(root, (node) ->
        {
            UIContext current = this.view.getContext();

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
        this.view.afterStackChange();
    }

    private void moveToForm(Form form, Modifier modifier, ModifierStack contextStack)
    {
        if (modifier.locked.get())
        {
            return;
        }

        if (!ModifierBodyPartDemotion.demote(form, contextStack, modifier, this.host.getModifierKeyframes()))
        {
            ModifierOwnershipTransfer.moveContextToForm(form, contextStack, modifier);
        }

        this.notifyOwnerMove(UIKeys.FORMS_EDITORS_MODIFIERS_MOVED_TO_FORM);
        this.view.afterStackChange();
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
            this.view.afterStackChange();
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
        this.view.afterStackChange();
    }

    private void notifyOwnerMove(IKey message)
    {
        UIContext context = this.view.getContext();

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

        float tick = this.view.keyframeEditor.view.getTick();

        ModifierOwnershipTransfer.demoteContextToForm(
            form,
            contextStack,
            modifier,
            maps,
            this.host.getKeyframeContext(),
            tick
        );
        this.view.afterStackChange();
    }

    private static boolean isDemoteContext(ModifierKeyframeContext context)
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
                String name = text.trim().equals(typeName) ? "" : text;

                this.host.editForm(() -> changed[0] = ModifierNames.set(modifier, language, name));

                if (changed[0])
                {
                    this.view.afterStackChange();
                }
            }
        );
        String shown = ModifierNames.get(modifier, language);

        prompt.text.setText(shown.isEmpty() ? typeName : shown);
        UIOverlay.addOverlay(this.view.getContext(), prompt);
    }

    void removeModifier(
        UIContext context,
        Form form,
        Modifier modifier,
        ModifierTrackOwnership ownership,
        ModifierKeyframeMaps maps
    )
    {
        if (ownership == ModifierTrackOwnership.CONTEXT)
        {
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

            this.view.afterStackChange();

            return;
        }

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

        this.view.afterStackChange();
    }

    void removeNestedModifier(UIContext context, Form root, Modifier modifier)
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

        this.view.afterStackChange();
    }

    private void openPicker(Form form)
    {
        UIContext context = this.view.getContext();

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

    private void openPresets()
    {
        UIContext context = this.view.getContext();

        if (context != null && this.canAdd())
        {
            this.pendingPreset = null;
            this.presets.openPresets(context, context.mouseX, context.mouseY);
        }
    }

    /** Starts the mode that marks the modifiers of a preset; the row the menu was opened on is marked from the start. */
    private void startMarking(UIKeyframeElement under)
    {
        UIKeyframes keyframes = this.view.keyframeEditor.view;
        ModifierPresetMarkInteraction mode = new ModifierPresetMarkInteraction(this.marks, keyframes::getDopeSheet, this::savePreset);

        this.marks.begin(mode, under == null ? List.of() : this.marks.idsOf(under));
        keyframes.getInteractions().enter(mode);
    }

    /** Makes the preset out of what is marked and opens the presets to name it; the mode ends. */
    private void savePreset()
    {
        UIContext context = this.view.getContext();
        List<Modifier> chosen = this.marks.modifiers();
        Form form = this.host.getForm();

        this.view.keyframeEditor.view.getInteractions().cancel();

        if (context == null || chosen.isEmpty())
        {
            return;
        }

        /* The folders of both sides of the timeline: the film's first, then the form's */
        ModifierFolders folders = new ModifierFolders("folders");
        List<ModifierFolders.Folder> contextSide = this.host.getContextFolders() == null ? List.of() : this.host.getContextFolders().get();

        folders.set(ModifierFolders.merge(contextSide, form == null ? List.of() : form.modifierFolders.get()));

        this.pendingPreset = ModifierPreset.capture(
            this.host.getStackKind(), chosen, folders, this.host.getModifierKeyframes(), BBSSettings.editorLayoutSettings
        );
        this.presets.openPresets(context, context.mouseX, context.mouseY);
    }

    /** Puts the modifiers of a preset at the end of the stack of the host, as one step, and says what did not fit. */
    private void addPreset(MapType data)
    {
        UIContext context = this.view.getContext();
        Form form = this.host.getForm();
        ModifierStack contextStack = this.host.getContextModifierStack();
        boolean clipWorkspace = this.host.isClipModifiersWorkspace();

        if (context == null || contextStack == null || !clipWorkspace && form == null)
        {
            return;
        }

        if (!ModifierPreset.isPreset(data))
        {
            context.notifyError(UIKeys.FORMS_EDITORS_MODIFIERS_PRESET_INVALID);

            return;
        }

        this.trackModel.bind(form == null ? null : form.modifiers, contextStack);

        ModifierPreset.Result[] result = new ModifierPreset.Result[1];
        boolean fromClip = ModifierPreset.kindOf(data).equals(ModifierStackKind.CLIP.name().toLowerCase());

        this.host.editForm(() ->
        {
            result[0] = ModifierPreset.apply(
                data, contextStack, -1, this.host.getContextFolders(), this.host.getModifierKeyframes(),
                BBSSettings.editorLayoutSettings, this.host.getTypeFilter()
            );

            /* In the Clip workspace a modifier acts on the clip, as the ones added from the menu do; one that was a clip one already has its folds */
            if (clipWorkspace && !fromClip)
            {
                for (Modifier modifier : result[0].added())
                {
                    modifier.targetFilter.scope.set(ModifierScope.CLIP.id);
                    ModifierCompanionFoldPolicy.applyForScope(modifier.instanceId.get(), ModifierScope.CLIP);
                }
            }
        });

        this.view.afterStackChange();
        this.reportPreset(context, result[0]);
        this.reportGaps(context, result[0], form);
    }

    /** Says what the modifiers that went in point at that is not here (they keep it, and their panels mark it): limbs, variables, properties. */
    private void reportGaps(UIContext context, ModifierPreset.Result result, Form form)
    {
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        FilmVariablesLookup lookup = maps == null ? null : maps.variablesAt(this.view.keyframeEditor.view.getTick());
        ModifierPresetGaps gaps = ModifierPresetGaps.of(
            result.added(), maps, form == null ? null : ModifierLimbTreeFiller.resolveTree(form), lookup == null ? null : lookup::has, form
        );

        this.reportGap(context, UIKeys.FORMS_EDITORS_MODIFIERS_PRESET_GAP_LIMBS, gaps.limbs());
        this.reportGap(context, UIKeys.FORMS_EDITORS_MODIFIERS_PRESET_GAP_VARIABLES, gaps.variables());
        this.reportGap(context, UIKeys.FORMS_EDITORS_MODIFIERS_PRESET_GAP_PROPERTIES, gaps.properties());
    }

    private void reportGap(UIContext context, IKey message, List<String> names)
    {
        if (names.isEmpty())
        {
            return;
        }

        String shown = String.join(", ", names.subList(0, Math.min(5, names.size()))) + (names.size() > 5 ? ", ..." : "");

        context.notify(message.format(shown), Colors.ORANGE);
    }

    private void reportPreset(UIContext context, ModifierPreset.Result result)
    {
        if (result == null)
        {
            return;
        }

        if (!result.added().isEmpty())
        {
            context.notifyInfo(UIKeys.FORMS_EDITORS_MODIFIERS_PRESET_ADDED.format(String.valueOf(result.added().size())));
        }

        if (!result.skipped().isEmpty())
        {
            Set<String> types = new LinkedHashSet<>();

            for (ModifierPreset.Skipped skipped : result.skipped())
            {
                types.add(skipped.type());
            }

            context.notify(UIKeys.FORMS_EDITORS_MODIFIERS_PRESET_SKIPPED.format(String.valueOf(result.skipped().size()), String.join(", ", types)), Colors.ORANGE);
        }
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
        this.view.afterStackChange();
    }
}
