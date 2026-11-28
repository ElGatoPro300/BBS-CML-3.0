package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.forms.structure.StructureManager;
import mchorse.bbs_mod.forms.structure.StructureRenderData;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;

import net.minecraft.util.math.Vec3i;

import java.util.List;
import java.util.function.Consumer;

/**
 * UIStructureOverlayPanel
 *
 * Modal overlay panel listing all available structure templates (.nbt, .schem, .litematic)
 * with live dimensions and block count metadata for the selected entry.
 */
public class UIStructureOverlayPanel extends UIListOverlayPanel
{
    private final UILabel info;

    public UIStructureOverlayPanel(IKey title, Consumer<String> callback)
    {
        super(title, null);

        this.info = UI.label(IKey.EMPTY);
        this.info.relative(this.content).x(6).y(1F, -18).w(1F, -12).h(14);
        this.list.relative(this.content).xy(6, 6).w(1F, -12).h(1F, -26);
        this.content.add(this.info);

        this.callback((list) ->
        {
            if (list.isEmpty())
            {
                return;
            }

            String id = list.get(0);

            this.updateInfo(id);

            if (callback != null)
            {
                callback.accept(id);
            }
        });

        List<String> ids = StructureManager.getStructureIds();

        this.addValues(ids);
    }

    @Override
    public UIListOverlayPanel setValue(String value)
    {
        super.setValue(value);
        this.updateInfo(value);

        return this;
    }

    private void updateInfo(String id)
    {
        StructureRenderData data = StructureManager.get(id);

        if (data == null)
        {
            this.info.label = IKey.EMPTY;

            return;
        }

        Vec3i size = data.size;

        this.info.label = UIKeys.FORMS_EDITORS_STRUCTURE_INFO.format(
            size.getX(), size.getY(), size.getZ(), data.getBlockCount()
        );
    }
}
