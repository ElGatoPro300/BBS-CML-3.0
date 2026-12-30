package mchorse.bbs_mod.text.style;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

/** The looks of some letters of a text. They have no track: they are on the letters, whatever the moment is. */
public class ValueTextSpans extends BaseValueBasic<TextSpans>
{
    public ValueTextSpans(String id)
    {
        super(id, TextSpans.EMPTY);

        this.invisible();
    }

    @Override
    public BaseType toData()
    {
        return this.value.toData();
    }

    @Override
    public void fromData(BaseType data)
    {
        this.value = TextSpans.fromData(data);
    }
}
