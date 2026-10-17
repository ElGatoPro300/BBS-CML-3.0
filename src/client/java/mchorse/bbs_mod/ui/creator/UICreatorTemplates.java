package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/**
 * UICreatorTemplates — Factory for pre-configured, reusable UI component patterns.
 */
public class UICreatorTemplates
{
    public static UICreatorContainer createConfirmDialog()
    {
        UICreatorContainer dialog = new UICreatorContainer();
        dialog.setTitle(UIKeys.UI_CREATOR_CONFIRMATION);
        dialog.wh(220, 105);
        dialog.backgroundColor = 0xE618181C;
        dialog.borderColor = 0x55FFFFFF;

        UILabel title = UI.label(UIKeys.UI_CREATOR_CONFIRMATION);
        title.relative(dialog).xy(10, 8).wh(200, 14);

        UIText desc = new UIText();
        desc.text(UIKeys.UI_CREATOR_ARE_YOU_SURE_YOU_WANT_TO_PROCEED);
        desc.relative(dialog).xy(10, 26).wh(200, 36);

        UIButton cancelBtn = new UIButton(UIKeys.GENERAL_CANCEL, null);
        cancelBtn.relative(dialog).xy(45, 72).wh(60, 20);

        UIButton okBtn = new UIButton(UIKeys.GENERAL_OK, null);
        okBtn.relative(dialog).xy(115, 72).wh(60, 20);

        dialog.add(title, desc, cancelBtn, okBtn);

        return dialog;
    }

    public static UICreatorContainer createSettingsRow()
    {
        UICreatorContainer row = new UICreatorContainer();
        row.setTitle(UIKeys.UI_CREATOR_SETTINGS_VIEW);
        row.wh(240, 28);
        row.backgroundColor = 0x1AFFFFFF;
        row.borderColor = 0x33FFFFFF;

        UILabel label = UI.label(UIKeys.UI_CREATOR_ENABLE_ADVANCED_MODE);
        label.relative(row).xy(8, 7).wh(140, 14);

        UIToggle toggle = new UIToggle(UIKeys.UI_CREATOR_OPTION, true, null);
        toggle.relative(row).xy(150, 4).wh(80, 20);

        row.add(label, toggle);

        return row;
    }

    public static UICreatorContainer createHeaderBar()
    {
        UICreatorContainer header = new UICreatorContainer();
        header.setTitle(UIKeys.UI_CREATOR_NAVBAR);
        header.wh(300, 26);
        header.backgroundColor = 0xCC111114;
        header.borderColor = 0x44FFFFFF;

        UILabel title = UI.label(UIKeys.UI_CREATOR_BBS_STUDIO);
        title.relative(header).xy(8, 6).wh(200, 14);

        UIIcon closeBtn = new UIIcon(Icons.CLOSE, null);
        closeBtn.relative(header).xy(header.area.w > 0 ? header.area.w - 24 : 276, 3).wh(20, 20);

        header.add(title, closeBtn);

        return header;
    }

    public static UICreatorContainer createCardView()
    {
        UICreatorContainer card = new UICreatorContainer();
        card.setTitle(UIKeys.UI_CREATOR_MAIN_VIEWPORT);
        card.wh(180, 140);
        card.backgroundColor = 0x22FFFFFF;
        card.borderColor = 0x44FFFFFF;

        UILabel title = UI.label(UIKeys.UI_CREATOR_NEW_ITEM);
        title.relative(card).xy(10, 8).wh(160, 14);

        UICreatorImage img = new UICreatorImage(Link.assets("textures/icons.png"));
        img.relative(card).xy(10, 26).wh(160, 72);

        UIButton actionBtn = new UIButton(UIKeys.UI_CREATOR_CLICK_ME, null);
        actionBtn.relative(card).xy(10, 108).wh(160, 20);

        card.add(title, img, actionBtn);

        return card;
    }

    public static UICreatorContainer createSearchBox()
    {
        UICreatorContainer box = new UICreatorContainer();
        box.setTitle(UIKeys.GENERAL_SEARCH);
        box.wh(160, 24);
        box.backgroundColor = 0x1AFFFFFF;
        box.borderColor = 0x33FFFFFF;

        UIIcon searchIcon = new UIIcon(Icons.SEARCH, null);
        searchIcon.relative(box).xy(2, 2).wh(20, 20);

        UITextbox input = new UITextbox(null);
        input.setText(UIKeys.GENERAL_SEARCH.get());
        input.relative(box).xy(24, 2).wh(132, 20);

        box.add(searchIcon, input);

        return box;
    }
}
