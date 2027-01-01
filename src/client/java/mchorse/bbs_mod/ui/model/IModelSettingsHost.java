package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.models.editor.ModelSettings;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

/** What the sections of the model settings, their dock and the geometry editor need from the editor that holds them: the dashboard panel or the one inside the form editor. */
public interface IModelSettingsHost
{
    /** The editor itself. */
    UIElement container();

    /** The settings of the open model, or {@code null}. */
    ModelSettings settings();

    UIModelSettingsPreview preview();

    UIContext getContext();

    void beginChange();

    void endChange();

    void change(Runnable change);

    void pickTexture();

    void refill();

    /** Whether the armor and the items are seen on the model. */
    void showEquipmentPreview(boolean equipment);

    void geometryEdited();
}
