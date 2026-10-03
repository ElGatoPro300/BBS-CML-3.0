package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.chat.ChatActionClip;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;

public class UIChatActionClip extends UIActionClip<ChatActionClip>
{
    public UITextbox message;
    public UISection chatSection;

    public UIChatActionClip(ChatActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.message = new UITextbox(1000, (t) -> this.clip.message.set(t));
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.chatSection = new UISection(UIKeys.ACTIONS_CHAT_MESSAGE, this.message);
        this.panels.add(this.chatSection);
    }

    @Override
    public void fillData()
    {
        super.fillData();

        this.message.setText(this.clip.message.get());
    }
}
