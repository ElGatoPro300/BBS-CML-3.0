package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.function.Function;

public final class UINewTextureOverlayPanel extends UIOverlayPanel
{
    public record Request(String name, int width, int height)
    {}

    public UINewTextureOverlayPanel(Function<Request, Boolean> create)
    {
        super(UIKeys.TEXTURES_BROWSER_NEW_TEXTURE);
        this.resizable(320, 160);
        UITextbox name = new UITextbox(null).filename();
        name.placeholder(UIKeys.TEXTURES_BROWSER_ENTER_TEXTURE_NAME);
        UITrackpad width = new UITrackpad();
        UITrackpad height = new UITrackpad();
        width.integer().limit(1, 4096, true).setValue(64);
        height.integer().limit(1, 4096, true).setValue(64);
        UIElement presets = new UIElement();
        presets.row(4).height(20);

        for (int size : new int[] {16, 32, 64, 128, 256})
        {
            UIButton preset = new UIButton(IKey.raw(size + "x" + size), (button) ->
            {
                width.setValue(size);
                height.setValue(size);
            });
            presets.add(preset);
        }

        UIButton apply = new UIButton(UIKeys.GENERAL_ADD, (button) ->
        {
            String filename = name.getText().trim();

            if (!filename.isEmpty() && create.apply(new Request(filename, (int) width.getValue(), (int) height.getValue())))
            {
                this.close();
            }
        });
        UIScrollView fields = UI.scrollView(6, 10, name.h(20), presets,
            UI.labelRow(UIKeys.SNOWSTORM_APPEARANCE_WIDTH, width),
            UI.labelRow(UIKeys.SNOWSTORM_APPEARANCE_HEIGHT, height), apply.h(20));
        fields.full(this.content);
        this.content.add(fields);
    }
}
