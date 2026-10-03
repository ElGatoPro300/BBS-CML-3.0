package mchorse.bbs_mod.ui.morphing.camera;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.UIModelRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.WorldPreviewSession;

import net.minecraft.client.option.Perspective;

/** Owns world capture and camera state only while the morph viewport is visible. */
public class MorphPreviewSession
{
    private final UIModelRenderer viewport;
    private final ImmersiveMorphingCameraController controller;

    private final WorldPreviewSession session = new WorldPreviewSession();

    public MorphPreviewSession(UIModelRenderer viewport)
    {
        this.viewport = viewport;
        this.controller = new ImmersiveMorphingCameraController(() -> this.viewport);
    }

    public void update(boolean visible, UIContext context)
    {
        if (!visible)
        {
            this.close();

            return;
        }

        this.session.update(visible, context, this.viewport.area, this.controller, Perspective.THIRD_PERSON_BACK);
    }

    public void close()
    {
        this.session.close();
        this.viewport.subMouseReleased(this.viewport.getContext());
    }
}
