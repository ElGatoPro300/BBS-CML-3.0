package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;

public class Replays extends ValueList<Replay>
{
    public Replays(String id)
    {
        super(id);
    }

    public Replay addReplay()
    {
        Replay replay = new Replay(String.valueOf(this.list.size()));

        this.preNotify();
        this.add(replay);
        this.postNotify();

        return replay;
    }

    public void remove(Replay replay)
    {
        int index = CollectionUtils.getIndex(this.list, replay);

        if (CollectionUtils.inRange(this.list, index))
        {
            BaseValue root = this.getParent() == null ? this : this.getParent();
            root.preNotify();
            this.list.remove(index);
            this.sync();
            ReplayReferences.remap(root, value -> value < index ? value : value == index ? -1 : value - 1);
            root.postNotify();
        }
    }

    public void move(int from, int to)
    {
        if (from == to || !CollectionUtils.inRange(this.list, from) || !CollectionUtils.inRange(this.list, to))
        {
            return;
        }
        BaseValue root = this.getParent() == null ? this : this.getParent();
        root.preNotify();
        Replay replay = this.list.remove(from);
        this.list.add(to, replay);
        this.sync();
        ReplayReferences.remap(root, value -> MathUtils.remapIndex(value, from, to));
        root.postNotify();
    }

    @Override
    protected Replay create(String id)
    {
        return new Replay(id);
    }
}
