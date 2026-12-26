package mchorse.bbs_mod.api.client.render;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.renderers.StructureFormRenderer;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;

/** How big forms are drawn. */
public final class FormBoundsApi
{
    private FormBoundsApi()
    {}

    /** From the origin of the structure to its size, in blocks, or {@code null} while it is not loaded. Client thread only. */
    public static ColorBounds getStructure(StructureForm form)
    {
        return FormUtilsClient.getRenderer(form) instanceof StructureFormRenderer renderer ? renderer.getBounds() : null;
    }
}
