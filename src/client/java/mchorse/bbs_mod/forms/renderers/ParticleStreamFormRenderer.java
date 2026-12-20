package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.forms.forms.ParticleStreamForm;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

/** Draws a Particle stream: nothing in the world and a symbol in the lists; the film that plays it makes the particles. */
public class ParticleStreamFormRenderer extends FormRenderer<ParticleStreamForm>
{
    public ParticleStreamFormRenderer(ParticleStreamForm form)
    {
        super(form);
    }

    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        int size = Math.max(0, Math.min(x2 - x1, y2 - y1) - 8);

        context.batcher.icon(Icons.PARTICLE, Colors.WHITE, (x1 + x2 - size) / 2F, (y1 + y2 - size) / 2F, size, size);
    }
}
