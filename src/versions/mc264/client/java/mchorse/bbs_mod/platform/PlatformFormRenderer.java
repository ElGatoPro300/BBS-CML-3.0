package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.GpuProgram;

/** What the renderers of the forms give to the addons with the classes of the game. */
public abstract class PlatformFormRenderer
{
    protected abstract void setupTarget(FormRenderingContext context, GpuProgram program);

    /** Whether a form is drawn with what the interface needs, where nothing waits to be drawn later: the items of the inventory are drawn at once into a picture of theirs. */
    protected static boolean isInterface(FormRenderingContext context)
    {
        return context.ui || context.type == FormRenderType.ITEM_INVENTORY && !context.framebufferContent;
    }
}
