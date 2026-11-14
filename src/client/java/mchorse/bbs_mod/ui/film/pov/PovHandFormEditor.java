package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** Adds a first-person scene to the existing palette/editor shell without another layout or undo stack. */
public final class PovHandFormEditor
{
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

    private PovHandFormEditor()
    {}
}
