package mchorse.bbs_mod.audio;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;

import java.util.ArrayList;
import java.util.List;

/** Editable color annotations; the audio stream itself is never rewritten. */
public final class AudioDocument extends ValueGroup
{
    public final ColorCodes codes = new ColorCodes();

    public AudioDocument(String id)
    {
        super(id);
        this.add(this.codes);
    }

    public static final class ColorCodes extends BaseValue
    {
        private final List<ColorCode> codes = new ArrayList<>();

        public ColorCodes()
        {
            super("codes");
        }

        public List<ColorCode> get()
        {
            return this.codes;
        }

        @Override
        public ListType toData()
        {
            ListType result = new ListType();
            for (ColorCode code : this.codes)
            {
                result.add(code.toData());
            }
            return result;
        }

        @Override
        public void fromData(BaseType data)
        {
            this.codes.clear();
            if (data.isList())
            {
                for (BaseType entry : data.asList())
                {
                    if (entry.isList() && entry.asList().size() >= 3)
                    {
                        ColorCode code = new ColorCode();
                        code.fromData(entry.asList());
                        this.codes.add(code);
                    }
                }
            }
        }
    }
}
