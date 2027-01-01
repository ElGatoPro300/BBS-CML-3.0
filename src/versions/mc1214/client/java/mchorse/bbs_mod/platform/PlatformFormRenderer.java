package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.GpuProgram;

import net.minecraft.client.renderer.CompiledShaderProgram;

/** What the renderers of the forms give to the addons with the classes of the game. */
public abstract class PlatformFormRenderer
{
    protected abstract void setupTarget(FormRenderingContext context, GpuProgram program);

    protected void setupTarget(FormRenderingContext context, CompiledShaderProgram program)
    {
        this.setupTarget(context, Programs.of(program));
    }
}
