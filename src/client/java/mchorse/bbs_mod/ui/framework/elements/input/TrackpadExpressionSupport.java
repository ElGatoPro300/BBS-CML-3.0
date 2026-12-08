package mchorse.bbs_mod.ui.framework.elements.input;

import mchorse.bbs_mod.modifiers.math.FieldExpressionLiterals;
import mchorse.bbs_mod.ui.framework.elements.input.text.highlighting.ISyntaxHighlighter;
import mchorse.bbs_mod.ui.framework.elements.input.text.highlighting.SyntaxLine;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Opt-in field expression binding and literal rewriting for {@link UITrackpad}.
 */
final class TrackpadExpressionSupport
{
    private final UITrackpad trackpad;

    private Supplier<String> getter;
    private Consumer<String> setter;
    private BooleanSupplier issue = () -> false;
    private BooleanSupplier bypass = () -> false;
    private String focusedText = "";
    /* Colours of the expression shown in place; null draws it in one colour */
    private SyntaxLine highlighted;

    TrackpadExpressionSupport(UITrackpad trackpad)
    {
        this.trackpad = trackpad;
    }

    void configure(Supplier<String> getter, Consumer<String> setter)
    {
        this.getter = getter;
        this.setter = setter;
    }

    void setBypass(BooleanSupplier bypass)
    {
        this.bypass = bypass;
    }

    void setHighlighter(ISyntaxHighlighter highlighter)
    {
        this.highlighted = highlighter == null ? null : new SyntaxLine(highlighter);
    }

    SyntaxLine getHighlighted()
    {
        return this.highlighted;
    }

    void setIssue(BooleanSupplier issue)
    {
        this.issue = issue;
    }

    boolean isEnabled()
    {
        return this.getter != null && this.getter.get() != null;
    }

    boolean isActive()
    {
        if (this.getter == null)
        {
            return false;
        }

        String text = this.getter.get();

        return text != null && !text.isEmpty();
    }

    boolean isBypassed()
    {
        return this.bypass.getAsBoolean();
    }

    boolean hasIssue()
    {
        return this.issue.getAsBoolean();
    }

    String getText()
    {
        return this.getter == null ? "" : this.getter.get();
    }

    void captureFocusedText(String text)
    {
        this.focusedText = text;
    }

    boolean wasEdited(String currentText)
    {
        return !this.isEnabled() || !currentText.equals(this.focusedText);
    }

    void syncValue()
    {
        this.trackpad.setExpressionValue(FieldExpressionLiterals.offset(this.getter.get()));

        if (!this.trackpad.isFocused())
        {
            this.trackpad.updateTextField();
        }
    }

    void rewriteLiteral(double value)
    {
        String text = this.getter.get();
        String draft = this.trackpad.textbox.getText().trim();

        if (this.trackpad.isFocused() && FieldExpressionLiterals.hasName(draft))
        {
            text = draft;
        }

        this.trackpad.setExpressionValue(value);
        this.setter.accept(FieldExpressionLiterals.set(text, this.trackpad.getValue()));
        this.trackpad.updateTextField();
    }

    boolean commit()
    {
        String text = this.trackpad.textbox.getText().trim();
        boolean active = this.isActive();

        if (text.isEmpty())
        {
            if (!active)
            {
                this.trackpad.setValueInternal(0D);
            }

            return true;
        }

        if (FieldExpressionLiterals.isPlainNumber(text))
        {
            this.setter.accept("");
            this.trackpad.setValueInternal(Double.parseDouble(text));

            return true;
        }

        if (FieldExpressionLiterals.hasName(text))
        {
            this.setter.accept(text);

            return true;
        }

        if (active)
        {
            this.setter.accept("");
        }

        return false;
    }
}
