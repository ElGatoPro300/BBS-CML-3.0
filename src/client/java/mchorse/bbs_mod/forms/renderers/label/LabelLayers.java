package mchorse.bbs_mod.forms.renderers.label;

import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.text.style.TextLayer;
import mchorse.bbs_mod.text.style.TextStyle;
import mchorse.bbs_mod.text.style.TextStyleFields;

import java.util.List;

/**
 * The strokes and the shadows of a label with a style. Its own outline and its own shadow are the first ones.
 *
 * @param copied whether the outline is made of copies of the text as it always was, so it is not in the layers
 */
public record LabelLayers(List<TextLayer> layers, boolean copied)
{
    public static LabelLayers of(LabelForm form)
    {
        TextStyle style = form.style.sample();
        TextStyleFields.Stroke stroke = TextStyleFields.STROKES.get(0);
        TextStyleFields.Shadow shadow = TextStyleFields.SHADOWS.get(0);
        boolean outlined = form.outlineWidth.get() > 0F && form.outlineColor.get().a > 0F;
        boolean copied = !style.get(TextStyleFields.STROKE_ROUND);

        style.set(stroke.width(), form.outlineWidth.get());
        style.set(stroke.color(), form.outlineColor.get());
        style.set(shadow.color(), form.shadowColor.get());
        style.set(shadow.x(), form.shadowX.get());
        style.set(shadow.y(), form.shadowY.get());

        List<TextLayer> layers = TextLayer.of(style);

        /* The first stroke is the one in front of all */
        return new LabelLayers(copied && outlined ? layers.subList(0, layers.size() - 1) : layers, copied);
    }
}
