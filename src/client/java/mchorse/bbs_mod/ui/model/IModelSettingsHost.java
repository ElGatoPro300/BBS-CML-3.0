package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.ui.framework.UIContext;

/** What the sections of the model settings need from the editor that holds them: the dashboard panel or the one inside the form editor. */
public interface IModelSettingsHost
{
    UIModelSettingsPreview preview();

    UIContext getContext();

    void beginChange();

    void endChange();

    void change(Runnable change);

    void pickTexture();

    void refill();
}
