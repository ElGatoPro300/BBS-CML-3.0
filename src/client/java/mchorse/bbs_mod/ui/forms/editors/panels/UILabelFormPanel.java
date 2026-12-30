package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.text.style.TextSpans;
import mchorse.bbs_mod.text.style.TextStyle;
import mchorse.bbs_mod.text.style.TextStyleField;
import mchorse.bbs_mod.text.style.TextStyleFields;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextarea;
import mchorse.bbs_mod.ui.framework.elements.input.text.utils.TextLine;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIFontOverlayPanel;
import mchorse.bbs_mod.ui.text.UITextSpans;
import mchorse.bbs_mod.ui.text.UITextStyle;
import mchorse.bbs_mod.ui.text.UITextStyleLink;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;

public class UILabelFormPanel extends UIFormPanel<LabelForm>
{
    public UITextarea<TextLine> text;
    public UITextStyle style;
    public UITextSpans spans;
    public UITextStyleLink link;
    public UIButton font;
    public UIToggle billboard;
    public UIToggle nametag;
    public UIColor color;
    public UITrackpad max;
    public UITrackpad anchorX;
    public UITrackpad anchorY;
    public UIToggle anchorLines;

    public UITrackpad shadowX;
    public UITrackpad shadowY;
    public UIColor shadowColor;

    public UITrackpad outlineWidth;
    public UIColor outlineColor;

    public UITrackpad thickness;
    public UIColor sideColor;

    public UIColor background;
    public UITrackpad offset;

    public UISection labelSection;
    public UISection anchorSection;
    public UISection shadowSection;
    public UISection outlineSection;
    public UISection depthSection;
    public UISection backgroundSection;

    public UILabelFormPanel(UIForm editor)
    {
        super(editor);

        UITextSpans.Access access = new UITextSpans.Access()
        {
            @Override
            public String getText()
            {
                return UILabelFormPanel.this.form.text.get();
            }

            @Override
            public String getFont()
            {
                return UILabelFormPanel.this.form.font.get();
            }

            @Override
            public TextStyle getStyle()
            {
                return UILabelFormPanel.this.form.style.sample();
            }

            @Override
            public TextSpans getSpans()
            {
                return UILabelFormPanel.this.form.style.spans.get();
            }

            @Override
            public void setSpans(TextSpans spans)
            {
                UILabelFormPanel.this.form.style.spans.set(spans);
            }

            @Override
            public void setText(String text)
            {
                UILabelFormPanel.this.form.text.set(text);
            }
        };

        this.text = new UITextarea<TextLine>((t) -> UITextSpans.writeText(access, t)).background();
        this.spans = new UITextSpans(this.text, access);
        this.text.wrap().h(80);
        this.font = new UIButton(UIKeys.FONT_DEFAULT, (b) ->
        {
            UIFontOverlayPanel.open(this.getContext(), this.form.font.get(), (selected) ->
            {
                this.form.font.set(selected);
                this.font.label = UIFontOverlayPanel.labelFor(selected);
            });
        });
        this.billboard = new UIToggle(UIKeys.FORMS_EDITORS_BILLBOARD_TITLE, (b) -> this.form.billboard.set(b.getValue()));
        this.nametag = new UIToggle(UIKeys.FORMS_EDITORS_LABEL_NAMETAG, (b) -> this.form.nametag.set(b.getValue()));
        this.nametag.tooltip(UIKeys.FORMS_EDITORS_LABEL_NAMETAG_TOOLTIP);
        this.color = new UIColor((c) -> this.form.color.set(Color.rgba(c))).withAlpha();
        this.max = new UITrackpad((value) -> this.form.max.set(value.intValue()));
        this.max.limit(-1, Integer.MAX_VALUE, true).increment(10);
        this.anchorX = new UITrackpad((value) -> this.form.anchorX.set(value.floatValue()));
        this.anchorX.values(0.01F);
        this.anchorY = new UITrackpad((value) -> this.form.anchorY.set(value.floatValue()));
        this.anchorY.values(0.01F);
        this.anchorLines = new UIToggle(UIKeys.FORMS_EDITORS_LABEL_ANCHOR_LINES, (value) -> this.form.anchorLines.set(value.getValue()));

        this.shadowX = new UITrackpad((value) -> this.form.shadowX.set(value.floatValue()));
        this.shadowX.limit(-100, 100).values(0.1F, 0.01F, 0.5F).increment(0.1F);
        this.shadowY = new UITrackpad((value) -> this.form.shadowY.set(value.floatValue()));
        this.shadowY.limit(-100, 100).values(0.1F, 0.01F, 0.5F).increment(0.1F);
        this.shadowColor = new UIColor((value) -> this.form.shadowColor.set(Color.rgba(value))).withAlpha();

        this.outlineWidth = new UITrackpad((value) -> this.form.outlineWidth.set(value.floatValue()));
        this.outlineWidth.limit(0, 8).values(0.1F, 0.01F, 0.5F).increment(0.1F);
        this.outlineWidth.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_THICKNESS);
        this.outlineColor = new UIColor((value) -> this.form.outlineColor.set(Color.rgba(value))).withAlpha();

        this.thickness = new UITrackpad((value) -> this.form.thickness.set(value.floatValue()));
        this.thickness.limit(0, 64).values(0.1F, 0.01F, 0.5F).increment(0.5F);
        this.thickness.tooltip(UIKeys.FORMS_EDITORS_LABEL_THICKNESS_TOOLTIP);
        this.sideColor = new UIColor((value) -> this.form.sideColor.set(Color.rgba(value))).withAlpha();
        this.sideColor.tooltip(UIKeys.FORMS_EDITORS_LABEL_SIDE_COLOR);

        this.background = new UIColor((value) -> this.form.background.set(Color.rgba(value))).withAlpha();
        this.offset = new UITrackpad((value) -> this.form.offset.set(value.floatValue()));

        UIElement labelContent = UI.column(5, 0,
            UI.label(UIKeys.FORMS_EDITORS_LABEL_LABEL), this.text,
            UI.label(UIKeys.FORMS_EDITORS_LABEL_FONT), this.font,
            this.billboard, this.nametag, this.color, this.max);
        this.labelSection = new UISection(UIKeys.FORMS_EDITORS_LABEL_TITLE, labelContent);

        UIElement anchorContent = UI.column(5, 0, UI.row(this.anchorX, this.anchorY), this.anchorLines);
        this.anchorSection = new UISection(UIKeys.FORMS_EDITORS_LABEL_ANCHOR, anchorContent);

        UIElement shadowContent = UI.column(5, 0, UI.row(this.shadowX, this.shadowY), this.shadowColor);
        this.shadowSection = new UISection(UIKeys.FORMS_EDITORS_LABEL_SHADOW_OFFSET, shadowContent);

        UIElement outlineContent = UI.column(5, 0, this.outlineWidth, this.outlineColor);
        this.outlineSection = new UISection(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_SECTION, outlineContent);

        this.depthSection = new UISection(UIKeys.FORMS_EDITORS_LABEL_THICKNESS, UI.column(5, 0, this.thickness, this.sideColor));

        UIElement backgroundContent = UI.column(5, 0, this.background, this.offset);
        this.backgroundSection = new UISection(UIKeys.FORMS_EDITORS_LABEL_BACKGROUND, backgroundContent);

        this.style = new UITextStyle(TextStyleFields.LABEL, new UITextStyle.Access()
        {
            @Override
            public <T> T read(TextStyleField<T> field)
            {
                return UILabelFormPanel.this.form.style.get(field).get();
            }

            @Override
            public <T> void write(TextStyleField<T> field, T value)
            {
                UILabelFormPanel.this.form.style.get(field).set(value);
            }
        });

        this.link = new UITextStyleLink(() -> this.form.link, (name) -> BaseValue.edit(this.form, (form) -> form.link.pick(name, BBSMod.getTextStyles())), () -> this.startEdit(this.form));
        this.options.add(this.labelSection, this.link.marginTop(4), this.spans.marginTop(4));

        for (UISection section : this.style.getSections())
        {
            this.options.add(section.marginTop(4));
        }

        this.options.add(
            this.anchorSection.marginTop(4),
            this.shadowSection.marginTop(4),
            this.outlineSection.marginTop(4),
            this.depthSection.marginTop(4),
            this.backgroundSection.marginTop(4)
        );
    }

    @Override
    public void startEdit(LabelForm form)
    {
        super.startEdit(form);

        this.text.setText(form.text.get());
        this.font.label = UIFontOverlayPanel.labelFor(form.font.get());
        this.billboard.setValue(form.billboard.get());
        this.nametag.setValue(form.nametag.get());
        this.color.setColor(form.color.get().getARGBColor());
        this.max.setValue(form.max.get());
        this.anchorX.setValue(form.anchorX.get());
        this.anchorY.setValue(form.anchorY.get());
        this.anchorLines.setValue(form.anchorLines.get());

        this.shadowX.setValue(form.shadowX.get());
        this.shadowY.setValue(form.shadowY.get());
        this.shadowColor.setColor(form.shadowColor.get().getARGBColor());

        this.outlineWidth.setValue(form.outlineWidth.get());
        this.outlineColor.setColor(form.outlineColor.get().getARGBColor());

        this.thickness.setValue(form.thickness.get());
        this.sideColor.setColor(form.sideColor.get().getARGBColor());

        this.background.setColor(form.background.get().getARGBColor());
        this.offset.setValue(form.offset.get());
        this.style.fill();
        this.spans.fill();
    }

    @Override
    public void finishEdit()
    {
        super.finishEdit();

        this.color.picker.removeFromParent();
        this.shadowColor.picker.removeFromParent();
        this.outlineColor.picker.removeFromParent();
        this.sideColor.picker.removeFromParent();
        this.background.picker.removeFromParent();
    }
}
