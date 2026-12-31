package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.text.style.TextStyleField;
import mchorse.bbs_mod.text.style.TextStyleFields;
import mchorse.bbs_mod.text.style.TextStyleLink;
import mchorse.bbs_mod.text.style.TextStyleValues;
import mchorse.bbs_mod.utils.colors.Color;

public class LabelForm extends Form
{
    public final ValueString text = new ValueString("text", "Hello, World!");
    public final ValueString font = new ValueString("font", "");
    public final ValueBoolean billboard = new ValueBoolean("billboard", false);
    public final ValueBoolean nametag = new ValueBoolean("nametag", false);
    public final ValueColor color = new ValueColor("color", Color.white());

    public final ValueInt max = new ValueInt("max", -1);
    public final ValueFloat anchorX = new ValueFloat("anchorX", 0.5F);
    public final ValueFloat anchorY = new ValueFloat("anchorY", 0.5F);
    public final ValueBoolean anchorLines = new ValueBoolean("anchorLines", false);

    /* Shadow properties */
    public final ValueFloat shadowX = new ValueFloat("shadowX", 1F);
    public final ValueFloat shadowY = new ValueFloat("shadowY", 1F);
    public final ValueColor shadowColor = new ValueColor("shadowColor", new Color(0, 0, 0, 0));

    /* Outline: how wide it is, in pixels of the font, or 0 for none */
    public final ValueFloat outlineWidth = new ValueFloat("outlineWidth", 0F, 0F, 8F);
    public final ValueColor outlineColor = new ValueColor("outlineColor", new Color(0F, 0F, 0F, 1F));

    /* Depth: how thick the letters are, in pixels of the font, or 0 for flat ones */
    public final ValueFloat thickness = new ValueFloat("thickness", 0F, 0F, 64F);
    public final ValueColor sideColor = new ValueColor("sideColor", new Color(0.6F, 0.6F, 0.6F, 1F));

    /* Background */
    public final ValueColor background = new ValueColor("background", new Color(0, 0, 0, 0));
    public final ValueFloat offset = new ValueFloat("offset", 3F);

    public final TextStyleValues style = new TextStyleValues(TextStyleFields.LABEL);

    /** The saved style it has, if any. */
    public final TextStyleLink link = new TextStyleLink("text_style", new TextStyleLink.Slot<>(this.font::getOriginalValue, this.font::setDirect));

    public LabelForm()
    {
        super();

        this.add(this.text);
        this.add(this.font);
        this.add(this.billboard);
        this.add(this.nametag);
        this.add(this.color);
        this.add(this.max);
        this.add(this.anchorX);
        this.add(this.anchorY);
        this.add(this.anchorLines);
        this.add(this.shadowX);
        this.add(this.shadowY);
        this.add(this.shadowColor);
        this.add(this.outlineWidth);
        this.add(this.outlineColor);
        this.add(this.thickness);
        this.add(this.sideColor);
        this.add(this.background);
        this.add(this.offset);

        this.add(this.style.spans);
        this.add(this.link.name);

        for (BaseKeyframeFactoryValue<?> value : this.style.getValues())
        {
            this.add(value);
        }

        for (TextStyleField<?> field : this.style.getFields())
        {
            if (TextStyleFields.SAVED.contains(field))
            {
                this.link(field, this.style.get(field));
            }
        }

        this.link(TextStyleFields.TEXT_COLOR, this.color);
        this.link(TextStyleFields.BOX_COLOR, this.background);
        this.link(TextStyleFields.BOX_PADDING, this.offset);
        this.link(TextStyleFields.STROKES.get(0).width(), this.outlineWidth);
        this.link(TextStyleFields.STROKES.get(0).color(), this.outlineColor);
        this.link(TextStyleFields.SHADOWS.get(0).color(), this.shadowColor);
        this.link(TextStyleFields.SHADOWS.get(0).x(), this.shadowX);
        this.link(TextStyleFields.SHADOWS.get(0).y(), this.shadowY);
    }

    @SuppressWarnings("unchecked")
    private <T> void link(TextStyleField<T> field, BaseKeyframeFactoryValue<?> value)
    {
        BaseKeyframeFactoryValue<T> typed = (BaseKeyframeFactoryValue<T>) value;

        this.link.add(field, typed::getOriginalValue, typed::setDirect);
    }

    @Override
    public String getDefaultDisplayName()
    {
        return this.text.get();
    }
}
