package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.IUIKeyframeGraph;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.curves.TransformKeys;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Serializes, parses, and pastes keyframe selections for {@link UIKeyframes}.
 */
final class KeyframesClipboard
{
    private final UIKeyframes keyframes;

    KeyframesClipboard(UIKeyframes keyframes)
    {
        this.keyframes = keyframes;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    static Map<String, UIKeyframes.PastedKeyframes> parseKeyframes(MapType data)
    {
        if (data == null)
        {
            return Collections.emptyMap();
        }

        Map<String, UIKeyframes.PastedKeyframes> temp = new HashMap<>();

        for (String key : data.keys())
        {
            MapType map = data.getMap(key);
            ListType list = map.getList("keyframes");
            IKeyframeFactory serializer = KeyframeFactories.FACTORIES.get(map.getString("type"));

            for (int i = 0, c = list.size(); i < c; i++)
            {
                UIKeyframes.PastedKeyframes pastedKeyframes = temp.computeIfAbsent(key, k -> new UIKeyframes.PastedKeyframes(serializer));
                Keyframe keyframe = new Keyframe("", serializer);

                keyframe.fromData(list.getMap(i));
                pastedKeyframes.keyframes.add(keyframe);
            }
        }

        return temp;
    }

    /**
     * Where pasting would put each keyframe. A single track goes to the track at the pointer, if it holds the same kind
     * of value; several go back to the tracks they came from, keeping their distances to the first of them all.
     */
    @SuppressWarnings("rawtypes")
    static List<Pair<UIKeyframeSheet, Float>> getPlacement(IUIKeyframeGraph graph, Map<String, UIKeyframes.PastedKeyframes> copy, float tick, int mouseY)
    {
        List<Pair<UIKeyframeSheet, Float>> placement = new ArrayList<>();
        float first = Float.MAX_VALUE;

        for (UIKeyframes.PastedKeyframes track : copy.values())
        {
            for (Keyframe keyframe : track.keyframes)
            {
                first = Math.min(first, keyframe.getTick());
            }
        }

        for (Map.Entry<String, UIKeyframes.PastedKeyframes> entry : copy.entrySet())
        {
            List<UIKeyframeSheet> targets = new ArrayList<>();

            if (copy.size() == 1)
            {
                UIKeyframeSheet hovered = graph.getSheet(mouseY);

                if (hovered != null)
                {
                    targets.add(hovered);
                }
            }
            else
            {
                for (UIKeyframeSheet sheet : graph.getSheets())
                {
                    if (sheet.id.equals(entry.getKey()))
                    {
                        targets.add(sheet);
                    }
                }
            }

            for (UIKeyframeSheet sheet : targets)
            {
                if (!KeyframeFactories.holdsSame(sheet.channel.getFactory(), entry.getValue().factory))
                {
                    continue;
                }

                for (Keyframe keyframe : entry.getValue().keyframes)
                {
                    placement.add(new Pair<>(sheet, tick + (keyframe.getTick() - first)));
                }
            }
        }

        return placement;
    }

    @SuppressWarnings("rawtypes")
    MapType serializeKeyframes()
    {
        MapType serialized = new MapType();

        for (UIKeyframeSheet property : this.keyframes.getGraph().getSheets())
        {
            List<Keyframe> selected = property.selection.getSelected();

            if (selected.isEmpty())
            {
                continue;
            }

            MapType data = new MapType();
            ListType list = new ListType();

            data.putString("type", CollectionUtils.getKey(KeyframeFactories.FACTORIES, property.channel.getFactory()));
            data.put("keyframes", list);

            for (Keyframe keyframe : selected)
            {
                list.add(this.keyframes.getGraph().toCopy(keyframe).toData());
            }

            if (!list.isEmpty())
            {
                serialized.put(property.id, data);
            }
        }

        return serialized;
    }

    void pasteKeyframes(Map<String, UIKeyframes.PastedKeyframes> keyframes, float offset, int mouseY, UIKeyframes.PasteTickListener pasteTickListener)
    {
        List<UIKeyframeSheet> sheets = this.keyframes.getGraph().getSheets();
        List<UIKeyframeSheet> destSheets = new ArrayList<>();

        if (keyframes.size() == 1)
        {
            UIKeyframeSheet current = this.keyframes.getGraph().getSheet(mouseY);

            if (current == null && !sheets.isEmpty())
            {
                current = sheets.get(0);
            }

            if (current != null)
            {
                destSheets.add(current);
            }
        }
        else
        {
            for (Map.Entry<String, UIKeyframes.PastedKeyframes> entry : keyframes.entrySet())
            {
                for (UIKeyframeSheet property : sheets)
                {
                    if (property.id.equals(entry.getKey()))
                    {
                        destSheets.add(property);
                    }
                }
            }
        }

        boolean pasted = false;

        this.keyframes.cacheKeyframes();

        for (UIKeyframeSheet dest : destSheets)
        {
            this.keyframes.ensureCachedSheet(dest);
        }

        this.keyframes.getGraph().clearSelection();

        if (keyframes.size() == 1)
        {
            if (!destSheets.isEmpty())
            {
                pasted = this.pasteKeyframesTo(
                    destSheets.get(0),
                    keyframes.get(keyframes.keySet().iterator().next()),
                    offset,
                    pasteTickListener
                );
            }
        }
        else
        {
            float min = Float.MAX_VALUE;

            for (Map.Entry<String, UIKeyframes.PastedKeyframes> entry : keyframes.entrySet())
            {
                if (entry.getValue().keyframes.isEmpty())
                {
                    continue;
                }

                entry.getValue().keyframes.sort((a, b) -> Float.compare(a.getTick(), b.getTick()));

                min = Math.min(min, entry.getValue().keyframes.get(0).getTick());
            }

            for (Map.Entry<String, UIKeyframes.PastedKeyframes> entry : keyframes.entrySet())
            {
                if (entry.getValue().keyframes.isEmpty())
                {
                    continue;
                }

                float entryMin = entry.getValue().keyframes.get(0).getTick();

                for (UIKeyframeSheet property : sheets)
                {
                    if (!property.id.equals(entry.getKey()))
                    {
                        continue;
                    }

                    float d = min == Float.MAX_VALUE ? 0F : entryMin - min;

                    pasted |= this.pasteKeyframesTo(property, entry.getValue(), offset + d, pasteTickListener);
                }
            }
        }

        this.keyframes.getGraph().pickSelected();
        this.keyframes.submitKeyframes();

        /* What was copied or the preset has no track that takes it: the paste would otherwise do nothing and say nothing */
        if (!pasted && this.keyframes.getContext() != null)
        {
            this.keyframes.getContext().notifyError(UIKeys.KEYFRAMES_PASTE_NO_TARGET);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private boolean pasteKeyframesTo(
        UIKeyframeSheet sheet,
        UIKeyframes.PastedKeyframes pastedKeyframes,
        float offset,
        UIKeyframes.PasteTickListener pasteTickListener
    )
    {
        if (!KeyframeFactories.holdsSame(sheet.channel.getFactory(), pastedKeyframes.factory) || pastedKeyframes.keyframes.isEmpty())
        {
            return false;
        }

        float firstX = pastedKeyframes.keyframes.get(0).getTick();
        List<Keyframe> toSelect = new ArrayList<>();

        for (Keyframe keyframe : pastedKeyframes.keyframes)
        {
            float sourceTick = keyframe.getTick();
            float destTick = sourceTick - firstX + offset;

            keyframe.setTick(destTick);
            toSelect.add(TransformKeys.insertCopy(sheet.channel, keyframe, destTick));

            if (pasteTickListener != null)
            {
                pasteTickListener.onPasted(sheet, sourceTick, destTick);
            }
        }

        for (Keyframe select : toSelect)
        {
            sheet.selection.add(sheet.channel.getKeyframes().indexOf(select));
        }

        return true;
    }
}
