package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.chat.CommandActionClip;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextarea;
import mchorse.bbs_mod.ui.framework.elements.input.text.utils.TextLine;

public class UICommandActionClip extends UIActionClip<CommandActionClip>
{
    private static final int BASE_COMMAND_HEIGHT = 72;
    private static final int COMMAND_LINE_HEIGHT = 12;
    private static final int COMMAND_PADDING = 20;
    private static final int COMMAND_WIDTH = 140;

    public UITextarea<TextLine> command;
    public UISection commandSection;

    public UICommandActionClip(CommandActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();

        /* A command is one line: line breaks only come from the wrapping of the editor */
        this.command = new UITextarea<>((t) -> this.clip.command.set(t.replace("\n", "")))
        {
            @Override
            public void writeString(String string)
            {
                super.writeString(string.replace("\n", ""));
            }
        };
        this.command.w(COMMAND_WIDTH);
        this.command.h(BASE_COMMAND_HEIGHT);
        this.command.wrap();
        this.command.background();
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.commandSection = new UISection(UIKeys.ACTIONS_COMMAND_COMMAND, this.command);
        this.panels.add(this.commandSection);
    }

    @Override
    public void fillData()
    {
        super.fillData();

        this.command.setText(this.clip.command.get());
        this.updateCommandHeight();
    }

    @Override
    public void render(UIContext context)
    {
        this.updateCommandHeight();
        super.render(context);
    }

    /** The editor grows with the wrapped lines instead of scrolling. */
    private void updateCommandHeight()
    {
        int wrappedLines = 0;

        for (TextLine line : this.command.getLines())
        {
            wrappedLines += Math.max(1, line.getLines());
        }

        boolean empty = this.command.getText().isEmpty();
        int desired = empty
            ? BASE_COMMAND_HEIGHT
            : Math.max(BASE_COMMAND_HEIGHT, wrappedLines * COMMAND_LINE_HEIGHT + COMMAND_PADDING);

        if (this.command.area.h != desired)
        {
            this.command.h(desired);
            this.panels.resize();
        }
    }
}
