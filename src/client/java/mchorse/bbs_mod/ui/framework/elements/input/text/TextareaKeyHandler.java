package mchorse.bbs_mod.ui.framework.elements.input.text;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.text.undo.TextEditUndo;
import mchorse.bbs_mod.ui.framework.elements.input.text.utils.TextLine;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.undo.UndoManager;

/**
 * Keyboard command dispatch (undo/redo, navigation, clipboard, enter/tab/backspace/delete)
 * for {@link UITextarea}.
 */
final class TextareaKeyHandler <T extends TextLine>
{
    private final UITextarea<T> area;

    TextareaKeyHandler(UITextarea<T> area)
    {
        this.area = area;
    }

    @SuppressWarnings("rawtypes")
    boolean handleKeys(UIContext context, TextEditUndo undo, boolean ctrl, boolean shift, UndoManager<UITextarea> undoManager)
    {
        /* Undo/redo */
        if (ctrl && context.isPressed(InputCodes.KEY_Z))
        {
            boolean result = undoManager.undo(this.area);

            if (result)
            {
                this.area.playSound("undo");
            }

            return result;
        }
        else if (ctrl && context.isPressed(InputCodes.KEY_Y))
        {
            boolean result = undoManager.redo(this.area);

            if (result)
            {
                this.area.playSound("redo");
            }

            return result;
        }
        /* Select all */
        else if (ctrl && context.isPressed(InputCodes.KEY_A))
        {
            this.area.selectAll();
        }
        /* Cursor and navigation */
        else if (context.isHeld(InputCodes.KEY_UP) || context.isHeld(InputCodes.KEY_DOWN) || context.isHeld(InputCodes.KEY_RIGHT) || context.isHeld(InputCodes.KEY_LEFT))
        {
            int x = context.isHeld(InputCodes.KEY_RIGHT) ? 1 : (context.isHeld(InputCodes.KEY_LEFT) ? -1 : 0);
            int y = context.isHeld(InputCodes.KEY_UP) ? -1 : (context.isHeld(InputCodes.KEY_DOWN) ? 1 : 0);

            if (x != 0 && ctrl)
            {
                if (!this.area.selectGroup(x, shift))
                {
                    this.area.checkSelection(shift);
                    this.area.moveCursor(x, 0);
                }
            }
            else
            {
                this.area.checkSelection(shift);
                this.area.moveCursor(x, y);
            }

            this.area.playSound("move");

            return true;
        }
        else if (context.isPressed(InputCodes.KEY_HOME))
        {
            this.area.checkSelection(shift);
            this.area.moveCursorToLineStart();

            this.area.playSound("jump_beginning");

            return true;
        }
        else if (context.isPressed(InputCodes.KEY_END))
        {
            this.area.checkSelection(shift);
            this.area.moveCursorToLineEnd();

            this.area.playSound("jump_end");

            return true;
        }
        /* Copy, cut and paste */
        else if (ctrl && (context.isPressed(InputCodes.KEY_C) || context.isPressed(InputCodes.KEY_X)) && this.area.isSelected())
        {
            Window.setClipboard(this.area.getSelectedText());

            if (context.isPressed(InputCodes.KEY_X))
            {
                this.area.deleteSelection();
                this.area.deselect();

                undo.ready().post("", this.area.cursor, this.area.selection);
                this.area.playSound("cut");
            }
            else
            {
                this.area.playSound("copy");
            }

            return context.isPressed(InputCodes.KEY_X);
        }
        else if (ctrl && context.isPressed(InputCodes.KEY_V))
        {
            String pasted = Window.getClipboard().replaceAll("\r", "");

            this.area.deleteSelection();
            this.area.deselect();
            this.area.writeString(pasted);

            undo.ready().post(pasted, this.area.cursor, this.area.selection);
            this.area.playSound("paste");

            return true;
        }
        /* Text input */
        else if (context.isPressed(InputCodes.KEY_TAB))
        {
            this.area.keyTab(shift, undo.ready());
            undo.post(undo.postText, this.area.cursor, this.area.selection);
            this.area.playSound(shift ? "untab" : "tab");

            return true;
        }
        else if (context.isHeld(InputCodes.KEY_ENTER))
        {
            this.area.keyNewLine(undo.ready());
            undo.post(undo.postText, this.area.cursor, this.area.selection);
            this.area.playSound("newline");

            return true;
        }
        else if (context.isHeld(InputCodes.KEY_BACKSPACE) || context.isHeld(InputCodes.KEY_DELETE))
        {
            boolean delete = context.isHeld(InputCodes.KEY_DELETE);

            if (this.area.isSelected())
            {
                this.area.deleteSelection();
                this.area.deselect();

                this.area.playSound("delete_selection");
            }
            else
            {
                if (delete)
                {
                    int measure = ctrl ? Math.max(this.area.measureGroup(1, this.area.cursor), 1) : 1;

                    for (int i = 0; i < measure; i++)
                    {
                        this.area.moveCursor(1, 0);
                        undo.text = undo.text + this.area.deleteCharacter();
                    }
                }
                else
                {
                    this.area.keyBackspace(undo, ctrl);
                }

                this.area.playSound("delete");
            }

            undo.ready().post("", this.area.cursor, this.area.selection);

            return true;
        }

        return false;
    }
}
