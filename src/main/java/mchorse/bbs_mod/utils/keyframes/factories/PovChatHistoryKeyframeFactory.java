package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatHistory;
import mchorse.bbs_mod.utils.interps.IInterp;

import java.util.ArrayList;
import java.util.List;

public final class PovChatHistoryKeyframeFactory implements IKeyframeFactory<PovChatHistory>
{
    @Override
    public PovChatHistory fromData(BaseType data)
    {
        List<PovChatHistory.Line> lines = new ArrayList<>();
        if (data.isList())
        {
            for (BaseType entry : data.asList())
            {
                if (entry.isMap())
                {
                    MapType line = entry.asMap();
                    lines.add(new PovChatHistory.Line(line.getString("rich_text"), line.getString("text"), line.getFloat("created"),
                        line.has("indicator_color") ? line.getInt("indicator_color") : -1));
                }
            }
        }
        return new PovChatHistory(lines);
    }

    @Override
    public BaseType toData(PovChatHistory value)
    {
        ListType list = new ListType();
        for (PovChatHistory.Line line : value.lines())
        {
            MapType entry = new MapType();
            entry.putString("rich_text", line.richText());
            entry.putString("text", line.text());
            entry.putFloat("created", line.created());
            entry.putInt("indicator_color", line.indicatorColor());
            list.add(entry);
        }
        return list;
    }

    @Override
    public PovChatHistory createEmpty()
    {
        return new PovChatHistory(List.of());
    }

    @Override
    public PovChatHistory copy(PovChatHistory value)
    {
        return value;
    }

    @Override
    public PovChatHistory interpolate(PovChatHistory previous, PovChatHistory a, PovChatHistory b,
        PovChatHistory next, IInterp interpolation, float factor)
    {
        return a;
    }
}
