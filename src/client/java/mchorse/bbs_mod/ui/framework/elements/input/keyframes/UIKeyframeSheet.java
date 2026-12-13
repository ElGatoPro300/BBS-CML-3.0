package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.api.client.events.KeyframeSheetEvents;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.forms.ModelMaterialTracks;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.interps.Interpolation;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.List;

public class UIKeyframeSheet extends UIKeyframeElement
{
    /* Meta data */
    public final String id;
    private Icon icon;

    public final KeyframeChannel channel;
    public final KeyframeSelection selection;
    public final BaseValueBasic property;
    public final boolean isBoneTrack;
    /** Where the track hangs in a tree of bones (the tracks of a Pose Overlay), or {@code null} when it is in no tree */
    public TreeGuides.Meta boneMeta;
    /** The value a keyframe inserted by hand takes, whatever its neighbours hold, or {@code null} for the usual one */
    public Object insertValue;

    public UIKeyframeSheet(int color, boolean separator, KeyframeChannel channel, BaseValueBasic property)
    {
        this(channel.getId(), title(channel, property), color, separator, channel, property, false);
    }

    private static IKey title(KeyframeChannel channel, BaseValueBasic property)
    {
        IKey material = property == null ? null : ModelMaterialTracks.title(property);
        return material != null ? material : IKey.constant(property != null ? FormUtils.getForm(property).getTrackName(channel.getId()) : channel.getId());
    }

    public UIKeyframeSheet(String id, IKey title, int color, boolean separator, KeyframeChannel channel, BaseValueBasic property)
    {
        this(id, title, color, separator, channel, property, false);
    }

    public UIKeyframeSheet(String id, IKey title, int color, boolean separator, KeyframeChannel channel, BaseValueBasic property, boolean isBoneTrack)
    {
        super(title, color);

        this.id = id;
        this.separator = separator;

        this.channel = channel;
        this.selection = new KeyframeSelection(channel);
        this.property = property;
        this.isBoneTrack = isBoneTrack;

        KeyframeSheetEvents.CREATED.invoker().onSheetCreated(this);
    }

    public UIKeyframeSheet icon(Icon icon)
    {
        this.icon = icon;

        return this;
    }

    public Icon getIcon()
    {
        return this.icon;
    }

    public List<Integer> sort()
    {
        List<Keyframe> selected = new ArrayList<>(this.selection.getSelected());
        List<Integer> lastSelection = new ArrayList<>(this.selection.getIndices());

        this.channel.sort();
        this.selection.clear();

        /* Re-bind by identity (not equals) so same-tick merges stay selected. */
        for (Keyframe keyframe : selected)
        {
            this.selection.add(keyframe);
        }

        return lastSelection;
    }

    /**
     * After mid-channel removes (e.g. same-tick coalesce), refresh selection
     * indices for the given keyframe identities still present in the channel.
     */
    public void rebindSelection(List<Keyframe> keep)
    {
        this.selection.clear();

        if (keep == null)
        {
            return;
        }

        for (Keyframe keyframe : keep)
        {
            if (keyframe != null)
            {
                this.selection.add(keyframe);
            }
        }
    }

    public void setTickBy(float diff, boolean dirty)
    {
        for (Keyframe keyframe : this.selection.getSelected())
        {
            keyframe.setTick(keyframe.getTick() + diff, dirty);
        }
    }

    public void setDuration(float duration)
    {
        for (Keyframe keyframe : this.selection.getSelected())
        {
            keyframe.setDuration(duration);
        }
    }

    public void setValue(Object value, Object selectedValue, boolean dirty)
    {
        Number valueNumber = value instanceof Number ? (Number) value : 0D;

        for (Keyframe keyframe : this.selection.getSelected())
        {
            if (selectedValue instanceof Double)
            {
                keyframe.setValue((double) keyframe.getValue() + valueNumber.doubleValue() - (double) selectedValue, dirty);
            }
            else if (selectedValue instanceof Float)
            {
                keyframe.setValue((float) keyframe.getValue() + valueNumber.floatValue() - (float) selectedValue, dirty);
            }
            else if (selectedValue instanceof Integer)
            {
                keyframe.setValue((int) keyframe.getValue() + valueNumber.intValue() - (int) selectedValue, dirty);
            }
            else if (selectedValue instanceof Long)
            {
                keyframe.setValue((long) keyframe.getValue() + valueNumber.longValue() - (long) selectedValue, dirty);
            }
            else
            {
                keyframe.setValue(this.channel.getFactory().copy(value), dirty);
            }
        }
    }

    public void setInterpolation(Interpolation interpolation)
    {
        this.channel.preNotify();

        for (Keyframe keyframe : this.selection.getSelected())
        {
            keyframe.curves.removeAll();
            keyframe.getInterpolation().fromData(interpolation.toData());
        }

        this.channel.postNotify();
    }

    public void remove(Keyframe keyframe)
    {
        this.remove(keyframe, true);
    }

    /**
     * @param notify when false, channel mutate without Value notify (batch
     *               inside {@code cacheKeyframes}/{@code submitKeyframes}).
     */
    public void remove(Keyframe keyframe, boolean notify)
    {
        int index = this.channel.getKeyframes().indexOf(keyframe);

        if (index >= 0)
        {
            this.selection.remove(index);
            this.channel.remove(index, notify);
        }
    }
}
