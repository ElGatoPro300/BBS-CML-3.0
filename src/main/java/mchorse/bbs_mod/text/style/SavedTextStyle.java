package mchorse.bbs_mod.text.style;

import mchorse.bbs_mod.data.types.MapType;

/** The look of a text under a name of the library: its font and the properties of {@link TextStyleFields#SAVED}. It is never changed, only replaced. */
public record SavedTextStyle(String font, TextStyle style)
{
    public static SavedTextStyle fromData(MapType data)
    {
        return new SavedTextStyle(data.getString("font"), TextStyle.fromData(data.getMap("style"), TextStyleFields.SAVED));
    }

    public MapType toData()
    {
        MapType data = new MapType();

        data.putString("font", this.font);
        data.put("style", this.style.toData());

        return data;
    }

    public boolean looksAs(SavedTextStyle other)
    {
        return this.font.equals(other.font) && this.style.toData().equals(other.style.toData());
    }
}
