package mchorse.bbs_mod.ui.text;

import mchorse.bbs_mod.text.style.TextSpan;
import mchorse.bbs_mod.text.style.TextSpans;
import mchorse.bbs_mod.text.style.TextStyle;
import mchorse.bbs_mod.text.style.TextStyleField;
import mchorse.bbs_mod.text.style.TextStyleFields;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextarea;
import mchorse.bbs_mod.ui.framework.elements.input.text.utils.TextLine;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIFontOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;

/** Gives a look to the letters that are selected in the text area of a text. */
public final class UITextSpans extends UISection
{
    private final UITextarea<TextLine> text;
    private final Access access;
    private final UITextStyle style;
    private final UIButton font;
    private final UIElement hint = UI.label(UIKeys.TEXT_STYLE.get("selection_hint"));
    private final UIElement controls;
    private int from = -1;
    private int to = -1;

    /** The text that is edited and what stores the looks of its letters. */
    public interface Access
    {
        String getText();

        String getFont();

        TextStyle getStyle();

        TextSpans getSpans();

        void setSpans(TextSpans spans);

        void setText(String text);
    }

    public UITextSpans(UITextarea<TextLine> text, Access access)
    {
        super(UIKeys.TEXT_STYLE.get("group.selection"));

        this.text = text;
        this.access = access;
        this.style = new UITextStyle(TextStyleFields.LETTER, new UITextStyle.Access()
        {
            @Override
            public <T> T read(TextStyleField<T> field)
            {
                return UITextSpans.this.read(field);
            }

            @Override
            public <T> void write(TextStyleField<T> field, T value)
            {
                UITextSpans.this.write(UITextSpans.this.access.getSpans().with(UITextSpans.this.from, UITextSpans.this.to, field, value));
            }
        });
        this.font = new UIButton(UIKeys.FONT_DEFAULT, (b) ->
        {
            int from = this.from;
            int to = this.to;

            UIFontOverlayPanel.open(this.getContext(), this.getFont(), (selected) -> this.write(this.access.getSpans().withFont(from, to, selected)));
        });

        UIButton clear = new UIButton(UIKeys.TEXT_STYLE.get("selection_clear"), (b) -> this.write(this.access.getSpans().without(this.from, this.to)));

        this.controls = UI.column(5, 0);
        this.controls.add(this.font);
        this.style.takeControls().forEach((control) -> this.controls.add(control));
        this.controls.add(clear);
        this.addFields(this.hint);
    }

    /** Stores a text that was written, with the looks still on their letters. */
    public static void writeText(Access access, String text)
    {
        TextSpans before = access.getSpans();
        TextSpans after = before.edit(access.getText(), text);

        access.setText(text);

        if (!after.equals(before))
        {
            access.setSpans(after);
        }
    }

    private void write(TextSpans spans)
    {
        this.access.setSpans(spans);
        this.fill();
    }

    private String getFont()
    {
        TextSpan span = this.access.getSpans().at(this.from);

        return span == null || span.font() == null ? this.access.getFont() : span.font();
    }

    private <T> T read(TextStyleField<T> field)
    {
        TextSpan span = this.access.getSpans().at(this.from);

        return span != null && span.style().has(field) ? span.style().get(field) : this.access.getStyle().get(field);
    }

    public void fill()
    {
        if (this.from >= 0)
        {
            this.font.label = UIFontOverlayPanel.labelFor(this.getFont());
            this.style.fill();
        }
    }

    private void select()
    {
        int from = this.text.isSelected() ? this.text.getIndex(this.text.getMin()) : -1;
        int to = this.text.isSelected() ? this.text.getIndex(this.text.getMax()) : -1;

        if (from == to)
        {
            from = to = -1;
        }

        if (from == this.from && to == this.to)
        {
            return;
        }

        if (from >= 0 != this.from >= 0)
        {
            this.fields.removeAll();
            this.addFields(from >= 0 ? this.controls : this.hint);

            if (this.getParentContainer() != null)
            {
                this.getParentContainer().resize();
            }
        }

        this.from = from;
        this.to = to;

        /* What was just written is stored some ticks later, and the letters are counted in it */
        if (from >= 0 && !this.text.getText().equals(this.access.getText()))
        {
            writeText(this.access, this.text.getText());
        }

        this.fill();
    }

    @Override
    public void render(UIContext context)
    {
        this.select();

        super.render(context);
    }
}
