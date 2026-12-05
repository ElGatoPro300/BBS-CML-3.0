package mchorse.bbs_mod.settings.values.ui;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.film.toolbar.TimelineToolbarDock;

import java.util.LinkedHashMap;
import java.util.Map;

/** Persists the edge where the toolbar of each timeline is docked, by panel id. */
public class ValueTimelineToolbarDocks extends BaseValue
{
    public static final String CAMERA = "cameraTimeline";
    public static final String ACTION = "actionTimeline";
    /** Shared with the keyframe editors embedded in clip timelines. */
    public static final String REPLAY = "replayTimeline";
    public static final String MODIFIERS = "modifiersTimeline";
    public static final String VARIABLES = "variablesTimeline";
    public static final String ANIMATION_STATE = "animationStateTimeline";

    private final Map<String, TimelineToolbarDock> docks = new LinkedHashMap<>();

    public ValueTimelineToolbarDocks(String id)
    {
        super(id);
    }

    public TimelineToolbarDock getDock(String panelId)
    {
        return this.docks.getOrDefault(panelId, TimelineToolbarDock.BOTTOM);
    }

    public void setDock(String panelId, TimelineToolbarDock dock)
    {
        if (panelId == null || panelId.isEmpty() || dock == null || dock == this.getDock(panelId))
        {
            return;
        }

        BaseValue.edit(this, (v) -> this.docks.put(panelId, dock));
    }

    /** Takes the docks of a layout preset. */
    public void apply(BaseType data)
    {
        BaseValue.edit(this, (v) -> this.fromData(data));
    }

    /** Back to every toolbar at the bottom. */
    public void reset()
    {
        BaseValue.edit(this, (v) -> this.docks.clear());
    }

    @Override
    public BaseType toData()
    {
        MapType map = new MapType();

        for (Map.Entry<String, TimelineToolbarDock> entry : this.docks.entrySet())
        {
            map.putString(entry.getKey(), entry.getValue().toId());
        }

        return map;
    }

    @Override
    public void fromData(BaseType data)
    {
        this.docks.clear();

        if (data == null || !data.isMap())
        {
            return;
        }

        for (String key : data.asMap().keys())
        {
            BaseType value = data.asMap().get(key);

            if (value.isString())
            {
                this.docks.put(key, TimelineToolbarDock.fromId(value.asString()));
            }
        }
    }
}
