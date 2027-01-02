package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.toolbar.modes.TimelineInteraction;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;

import java.util.function.Supplier;

/**
 * The mode of the modifiers timeline that asks which modifiers go into a preset: a click on a row marks or unmarks it (the checkboxes
 * are drawn by the label strip), Enter saves what is marked and Escape or a right click drops the mode.
 */
final class ModifierPresetMarkInteraction implements TimelineInteraction
{
    private final ModifierPresetMarks marks;
    private final Supplier<UIKeyframeDopeSheet> dopeSheet;
    private final Runnable save;

    ModifierPresetMarkInteraction(ModifierPresetMarks marks, Supplier<UIKeyframeDopeSheet> dopeSheet, Runnable save)
    {
        this.marks = marks;
        this.dopeSheet = dopeSheet;
        this.save = save;
    }

    @Override
    public IKey getHint()
    {
        return UIKeys.FORMS_EDITORS_MODIFIERS_PRESET_MARK_HINT.format(String.valueOf(this.marks.count()));
    }

    @Override
    public void renderPreview(UIContext context)
    {}

    /** Marks or unmarks the row under the cursor; the mode goes on until Enter or Escape. */
    @Override
    public boolean confirm(UIContext context)
    {
        UIKeyframeDopeSheet sheet = this.dopeSheet.get();
        UIKeyframeElement element = sheet == null ? null : ModifierFolderArranger.elementAt(sheet, context.mouseY);

        if (element != null)
        {
            this.marks.toggle(element);
        }

        return false;
    }

    @Override
    public boolean keyPressed(UIContext context)
    {
        if (!context.isPressed(InputCodes.KEY_ENTER) && !context.isPressed(InputCodes.KEY_KP_ENTER))
        {
            return false;
        }

        if (this.marks.count() == 0)
        {
            context.notifyError(UIKeys.FORMS_EDITORS_MODIFIERS_PRESET_NONE_MARKED);

            return true;
        }

        this.save.run();

        return true;
    }
}
