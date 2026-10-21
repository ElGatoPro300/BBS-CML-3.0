import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextarea;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.input.text.utils.TextLine;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Development-only regression for model refreshes during text and numeric editing. */
public final class TextInputRefreshCheck implements BBSAddonMod
{
    private boolean tested;

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static void backspace(UIBaseMenu menu)
    {
        menu.handleKey(InputCodes.KEY_BACKSPACE, 0, InputCodes.PRESS, 0);
        menu.handleKey(InputCodes.KEY_BACKSPACE, 0, InputCodes.RELEASE, 0);
    }

    private static void check(GuiGraphicsExtractor draw)
    {
        UIBaseMenu menu = new UIBaseMenu() {};
        menu.context.setup(new UIRenderingContext(draw));
        menu.resize(800, 600);
        UITextbox text = new UITextbox();
        text.callback = text::setText;
        menu.main.add(text.w(200));
        text.setText("ab");
        menu.context.focus(text);
        text.textbox.moveCursorToEnd();
        menu.handleTextInput('c');
        menu.handleTextInput('d');
        require(text.getText().equals("abcd"), "Echoed typing moved the cursor");
        backspace(menu);
        backspace(menu);
        require(text.getText().equals("ab"), "Echoed backspace moved the cursor");
        text.textbox.moveCursorTo(1);
        text.textbox.setSelection(2);
        text.setText("ab");
        require(text.textbox.getSelectedText().equals("b"), "Identical refresh cleared selection");
        menu.handleTextInput('X');
        menu.handleTextInput('Y');
        require(text.getText().equals("aXY"), "Selection replacement lost the cursor");
        text.setText("z");
        menu.handleTextInput('!');
        require(text.getText().equals("z!"), "Shorter external update did not clamp the cursor");
        menu.context.unfocus();
        text.setText("new");
        text.textbox.insert("_");
        require(text.getText().equals("_new"), "Unfocused replacement changed reset behavior");

        UITrackpad number = new UITrackpad();
        number.callback = number::setValue;
        menu.main.add(number.w(200));
        menu.context.focus(number);
        number.selectAll(menu.context);
        menu.handleTextInput('1');
        menu.handleTextInput('2');
        require(number.getText().equals("12") && number.getValue() == 12D, "Numeric echo interrupted typing");
        backspace(menu);
        backspace(menu);
        require(number.getText().isEmpty(), "Empty numeric draft was reformatted");
        menu.handleTextInput('-');
        number.setValue(0D);
        require(number.getText().equals("-"), "Incomplete sign was erased by refresh");
        number.selectAll(menu.context);
        menu.handleTextInput('1');
        menu.handleTextInput('.');
        number.setValue(1D);
        require(number.getText().equals("1."), "Trailing decimal was erased by refresh");
        menu.handleTextInput('5');
        require(number.getText().equals("1.5") && number.getValue() == 1.5D, "Decimal continuation failed");
        number.textbox.setText("0.1");
        number.textbox.moveCursorToEnd();
        menu.handleTextInput('0');
        number.setValue((double) 0.1F);
        require(number.getText().equals("0.10"), "Float round trip reformatted a numeric draft");
        number.setValue(42D);
        require(number.getText().equals("42"), "External numeric change was ignored");
        number.textbox.setText("42.");
        menu.context.unfocus();
        require(number.getText().equals("42"), "Unfocus failed to restore the numeric value");

        UITextarea<TextLine> multiline = new UITextarea<>(null);
        multiline.setText("first\nsecond");
        multiline.cursor.set(1, 3);
        multiline.selection.set(0, 2);
        multiline.setText("first\nsecond");
        require(multiline.cursor.line == 1 && multiline.cursor.offset == 3
            && multiline.selection.line == 0 && multiline.selection.offset == 2, "Multiline echo reset editing state");
        System.out.println("PASS: text refresh typing, deletion, selection, numeric drafts, float echo, external updates and multiline cursor");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterExtract(screen).register((current, draw, x, y, delta) ->
            {
                if (!this.tested && client.gui.overlay() == null)
                {
                    this.tested = true;

                    try
                    {
                        check(draw);
                    }
                    catch (Throwable error)
                    {
                        System.err.println("FAIL: text input refresh regression");
                        error.printStackTrace();
                    }
                    finally
                    {
                        client.stop();
                    }
                }
            }));
    }
}
