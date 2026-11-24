package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UITransformKeyframeGraph;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.presets.UICopyPasteController;
import mchorse.bbs_mod.ui.utils.presets.UIPresetContextMenu;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.function.Supplier;

/**
 * Context menu builder and keybind registration for {@link UIKeyframes}.
 */
final class KeyframesContextAndKeys
{
    private final UIKeyframes keyframes;
    private final KeyframesOperations operations;
    private final UICopyPasteController copyPasteController;

    KeyframesContextAndKeys(UIKeyframes keyframes, KeyframesOperations operations, UICopyPasteController copyPasteController)
    {
        this.keyframes = keyframes;
        this.operations = operations;
        this.copyPasteController = copyPasteController;
    }

    void register()
    {
        this.keyframes.context(this::populateContextMenu);

        IKey category = UIKeys.KEYFRAMES_KEYS_CATEGORY;
        Supplier<Boolean> canModify = () -> !this.operations.isScaling();

        this.keyframes.keys().register(Keys.KEYFRAMES_MAXIMIZE, this.keyframes::resetView).inside().category(category);
        this.keyframes.keys().register(Keys.KEYFRAMES_SELECT_ALL, () -> this.keyframes.getGraph().selectAll()).inside().category(category).active(canModify);
        this.keyframes.keys().register(Keys.KEYFRAMES_SELECT_TRACK, this.operations::selectAllOnTrackUnderCursor).inside().category(category).active(canModify);
        this.keyframes.keys().register(Keys.KEYFRAMES_SELECT_TRACK_LEFT, () -> this.operations.selectTrackSideUnderCursor(-1)).inside().category(category).active(canModify);
        this.keyframes.keys().register(Keys.KEYFRAMES_SELECT_TRACK_RIGHT, () -> this.operations.selectTrackSideUnderCursor(1)).inside().category(category).active(canModify);
        this.keyframes.keys().register(Keys.COPY, () ->
        {
            if (this.copyPasteController.copy())
            {
                UIUtils.playClick();
            }
        }).inside().category(category);
        this.keyframes.keys().register(Keys.CUT, () ->
        {
            if (this.copyPasteController.cut(() -> this.keyframes.getGraph().removeSelected()))
            {
                UIUtils.playClick();
            }
        }).inside().category(category).active(() -> canModify.get() && this.copyPasteController.canCopy());
        this.keyframes.keys().register(Keys.PASTE, () ->
        {
            UIContext context = this.keyframes.getContext();

            if (this.copyPasteController.paste(context.mouseX, context.mouseY))
            {
                UIUtils.playClick();
            }
        }).inside().category(category).active(canModify);
        this.keyframes.keys().register(Keys.PRESETS, () ->
        {
            UIContext context = this.keyframes.getContext();

            if (this.copyPasteController.canPreviewPresets())
            {
                this.copyPasteController.openPresets(context, context.mouseX, context.mouseY);
                UIUtils.playClick();
            }
        }).category(category).active(canModify);
        this.keyframes.keys().register(Keys.DELETE, () -> this.keyframes.getGraph().removeSelected()).inside().category(category).active(canModify);
        this.keyframes.keys().register(Keys.KEYFRAMES_SELECT_LEFT, () ->
        {
            UIContext context = this.keyframes.getContext();

            this.operations.selectAfter(context.mouseX, context.mouseY, -1);
        }).category(category).active(canModify);
        this.keyframes.keys().register(Keys.KEYFRAMES_SELECT_RIGHT, () ->
        {
            UIContext context = this.keyframes.getContext();

            this.operations.selectAfter(context.mouseX, context.mouseY, 1);
        }).category(category).active(canModify);
        this.keyframes.keys().register(Keys.KEYFRAMES_SELECT_SAME, this.operations::selectSame).category(category).active(canModify);
        this.keyframes.keys().register(Keys.KEYFRAMES_SCALE_TIME, this.operations::scaleTime).inside().category(category);
        this.keyframes.keys().register(Keys.KEYFRAMES_STACK_KEYFRAMES, () -> this.operations.stackKeyframes(false)).inside().category(category);
        this.keyframes.keys().register(Keys.KEYFRAMES_SELECT_PREV, () -> this.keyframes.selectNextKeyframe(-1)).category(category);
        this.keyframes.keys().register(Keys.KEYFRAMES_SELECT_NEXT, () -> this.keyframes.selectNextKeyframe(1)).category(category);
        this.keyframes.keys().register(Keys.KEYFRAMES_SPREAD, this.operations::spreadKeyframes).category(category);
        this.keyframes.keys().register(Keys.KEYFRAMES_ADJUST_VALUES, this.operations::adjustValues).category(category);
    }

    private void populateContextMenu(ContextMenuManager menu)
    {
        UIContext context = this.keyframes.getContext();
        int mouseX = context.mouseX;
        int mouseY = context.mouseY;
        boolean hasSelected = this.keyframes.getGraph().getSelected() != null;

        menu.custom(new UIPresetContextMenu(this.copyPasteController, mouseX, mouseY)
            .labels(UIKeys.KEYFRAMES_CONTEXT_COPY, UIKeys.KEYFRAMES_CONTEXT_PASTE));

        if (!this.keyframes.isSingle())
        {
            if (this.keyframes.isEditing())
            {
                menu.action(Icons.CLOSE, UIKeys.KEYFRAMES_CONTEXT_EXIT_TRACK, () -> this.keyframes.editSheet(null));
            }
            else
            {
                UIKeyframeSheet sheet = this.keyframes.getDopeSheet().getSheet(context.mouseY);

                if (sheet != null && (KeyframeFactories.isNumeric(sheet.channel.getFactory()) || UITransformKeyframeGraph.supports(sheet)))
                {
                    menu.action(Icons.EDIT, UIKeys.KEYFRAMES_CONTEXT_EDIT_TRACK.format(sheet.title.get()), () -> this.keyframes.editSheet(sheet));
                }
            }
        }

        menu.action(Icons.SEARCH, UIKeys.KEYFRAMES_CONTEXT_ADJUST_VALUES, this.operations::adjustValues);
        menu.action(Icons.ARROW_LEFT, UIKeys.KEYFRAMES_KEYS_SELECT_LEFT, () -> this.operations.selectAfter(mouseX, mouseY, -1));
        menu.action(Icons.ARROW_RIGHT, UIKeys.KEYFRAMES_KEYS_SELECT_RIGHT, () -> this.operations.selectAfter(mouseX, mouseY, 1));

        menu.action(Icons.MAXIMIZE, UIKeys.KEYFRAMES_CONTEXT_MAXIMIZE, this.keyframes::resetView);
        menu.action(Icons.FULLSCREEN, UIKeys.KEYFRAMES_CONTEXT_SELECT_ALL, () -> this.keyframes.getGraph().selectAll());

        if (hasSelected)
        {
            menu.action(Icons.CONVERT, UIKeys.KEYFRAMES_CONTEXT_SPREAD, this.operations::spreadKeyframes);
            menu.action(Icons.OUTLINE_SPHERE, UIKeys.KEYFRAMES_CONTEXT_ROUND, this.operations::roundKeyframes);
            menu.action(Icons.REMOVE, UIKeys.KEYFRAMES_CONTEXT_REMOVE, () -> this.keyframes.getGraph().removeSelected());
        }
    }
}
