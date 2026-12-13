package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.models.editor.ModelAttachment;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.ArrayList;
import java.util.List;

/** Same bone/transform controls for every armor and held-item attachment. */
final class UIModelAttachmentEditor extends UIElement
{
    UIModelAttachmentEditor(IModelSettingsHost panel, IKey title, ModelAttachment attachment, Runnable remove)
    {
        UIButton bone = new UIButton(() -> attachment.group.get().isEmpty() ? UIKeys.GENERAL_NONE.get() : attachment.group.get(), b ->
        {
            List<String> groups = panel.preview().model() == null ? List.of() : new ArrayList<>(panel.preview().model().model.getAllGroupKeys());
            UIListOverlayPanel picker = new UIListOverlayPanel(UIKeys.POSE_CONTEXT_NAME, null);
            picker.callback(values ->
            {
                String group = values.get(0);
                panel.change(() -> attachment.group.set(group));
                b.label = IKey.raw(group);
                picker.close();
            });
            picker.addValues(groups);
            picker.list.list.sort();
            picker.setValue(attachment.group.get());
            UIOverlay.addOverlay(panel.getContext(), picker);
        });
        UIIcon clear = new UIIcon(Icons.REMOVE, b ->
        {
            panel.change(remove);
            panel.refill();
        });
        clear.tooltip(UIKeys.GENERAL_REMOVE);
        UIPropTransform transform = new UIPropTransform();
        transform.callbacks(panel::beginChange, panel::endChange);
        transform.setTransform(attachment.transform.get());
        UISection section = new UISection(title, UI.row(bone, clear), transform);
        this.column(5).vertical().stretch();
        this.add(section);
    }

}
