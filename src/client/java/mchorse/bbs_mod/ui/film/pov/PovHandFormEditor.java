package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import net.minecraft.world.InteractionHand;

import java.util.function.Consumer;

/** Adds a first-person scene to the existing palette/editor shell without another layout or undo stack. */
public final class PovHandFormEditor
{
    public static void configure(UIFormPalette palette, Consumer<InteractionHand> editItem)
    {
        configure(palette);
        for (InteractionHand hand : InteractionHand.values())
        {
            UIIcon item = new UIIcon(hand == InteractionHand.MAIN_HAND ? Icons.SWORD : Icons.BLOCK, button -> leave(palette, () -> editItem.accept(hand)));
            item.tooltip(hand == InteractionHand.MAIN_HAND ? UIKeys.ACTIONS_ITEM_MAIN_HAND : UIKeys.HOTBAR.get("offhand"));
            palette.editor.icons.add(item);
        }
        palette.editor.updateStatesEditorLayout();
    }

    public static UIIcon configure(UIFormPalette palette)
    {
        PovHandPreviewScene scene = new PovHandPreviewScene();
        palette.editor.renderer.setPreviewScene(scene);
        UIIcon mode = new UIIcon(Icons.VISIBLE, button ->
        {
            boolean enabled = !palette.editor.renderer.hasPreviewScene();
            palette.editor.renderer.setPreviewScene(enabled ? scene : null);
            button.active(enabled);
        });
        mode.active(true);
        mode.tooltip(UIKeys.FILM_REPLAY_ORBIT_FIRST_PERSON);
        palette.editor.icons.add(mode);
        palette.editor.updateStatesEditorLayout();
        return mode;
    }

    private static void leave(UIFormPalette palette, Runnable next)
    {
        if (palette.editor.modelSettings.askClose(() -> leave(palette, next)))
        {
            return;
        }

        if (palette.editor.isEditing())
        {
            palette.toggleEditor();
        }

        palette.removeFromParent();
        next.run();
    }

    private PovHandFormEditor()
    {}
}
