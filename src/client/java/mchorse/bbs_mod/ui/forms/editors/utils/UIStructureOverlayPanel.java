package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.forms.structure.StructureManager;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;

import java.util.List;
import java.util.function.Consumer;

/**
 * UIStructureOverlayPanel
 *
 * Modal overlay panel listing all available structure template IDs for selection.
 */
public class UIStructureOverlayPanel extends UIListOverlayPanel
{
    public UIStructureOverlayPanel(IKey title, Consumer<String> callback)
    {
        super(title, callback);

        List<String> ids = StructureManager.getStructureIds();

        this.addValues(ids);
    }
}
