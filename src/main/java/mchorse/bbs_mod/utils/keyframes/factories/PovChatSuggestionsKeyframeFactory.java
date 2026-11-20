package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatSuggestions;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.utils.interps.IInterp;

import java.util.ArrayList;
import java.util.List;

public final class PovChatSuggestionsKeyframeFactory implements IKeyframeFactory<PovChatSuggestions>
{
    @Override
    public PovChatSuggestions fromData(BaseType data)
    {
        if (!data.isMap()) return this.createEmpty();
        MapType map = data.asMap();
        List<PovChatSuggestions.Entry> entries = new ArrayList<>();
        List<PovText> messages = new ArrayList<>();
        for (BaseType value : map.getList("entries"))
        {
            if (value.isMap())
            {
                MapType row = value.asMap();
                entries.add(new PovChatSuggestions.Entry(row.getString("text"), row.has("tooltip")
                    ? KeyframeFactories.POV_TEXT.fromData(row.get("tooltip")) : PovText.empty()));
            }
        }
        for (BaseType value : map.getList("messages")) messages.add(KeyframeFactories.POV_TEXT.fromData(value));
        return new PovChatSuggestions(entries, map.getInt("start"), map.getInt("selected"), map.getInt("offset"),
            map.has("hovered") ? map.getInt("hovered") : -1, map.getString("suffix"), messages);
    }

    @Override
    public BaseType toData(PovChatSuggestions value)
    {
        MapType map = new MapType();
        ListType entries = new ListType();
        ListType messages = new ListType();
        for (PovChatSuggestions.Entry entry : value.entries())
        {
            MapType row = new MapType();
            row.putString("text", entry.text());
            row.put("tooltip", KeyframeFactories.POV_TEXT.toData(entry.tooltip()));
            entries.add(row);
        }
        for (PovText message : value.messages()) messages.add(KeyframeFactories.POV_TEXT.toData(message));
        map.put("entries", entries);
        map.put("messages", messages);
        map.putInt("start", value.start());
        map.putInt("selected", value.selected());
        map.putInt("offset", value.offset());
        map.putInt("hovered", value.hovered());
        map.putString("suffix", value.suffix());
        return map;
    }

    @Override
    public PovChatSuggestions createEmpty()
    {
        return PovChatSuggestions.empty();
    }

    @Override
    public PovChatSuggestions copy(PovChatSuggestions value)
    {
        return value;
    }

    @Override
    public PovChatSuggestions interpolate(PovChatSuggestions previous, PovChatSuggestions a, PovChatSuggestions b,
        PovChatSuggestions next, IInterp interpolation, float factor)
    {
        return a;
    }
}
