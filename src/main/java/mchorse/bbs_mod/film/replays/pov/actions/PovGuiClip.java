package mchorse.bbs_mod.film.replays.pov.actions;

import mchorse.bbs_mod.film.replays.pov.PovTrackGroup;
import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Native editable slots/properties plus opaque vanilla metadata; all runtime screens stay in client adapters. */
public final class PovGuiClip extends PovScreenClip
{
    public static final class Slot extends PovTrackGroup
    {
        public final KeyframeChannel<String> item = this.channel("item", KeyframeFactories.ITEM_SNAPSHOT);

        public Slot(String id)
        {
            super(id);
        }
    }

    public static final class Property extends PovTrackGroup
    {
        public final KeyframeChannel<Integer> value = this.channel("value", KeyframeFactories.INTEGER);

        public Property(String id)
        {
            super(id);
        }
    }

    public final ValueList<Slot> slots = new ValueList<>("slots")
    {
        @Override
        protected Slot create(String id)
        {
            return new Slot(id);
        }
    };
    public final ValueList<Property> properties = new ValueList<>("properties")
    {
        @Override
        protected Property create(String id)
        {
            return new Property(id);
        }
    };
    public final KeyframeChannel<String> carried = this.channel("carried", KeyframeFactories.ITEM_SNAPSHOT);
    public final KeyframeChannel<Integer> level = this.channel("level", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Boolean> operator = this.channel("operator", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> creative = this.channel("creative", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<String> metadata = this.channel("metadata", KeyframeFactories.STRING);
    public final KeyframeChannel<String> effects = this.channel("effects", KeyframeFactories.STRING);
    public final KeyframeChannel<String> animation = this.channel("animation", KeyframeFactories.STRING);
    public final KeyframeChannel<Integer> mode = this.channel("mode", KeyframeFactories.INTEGER);
    public final PovGuiBooks book = new PovGuiBooks("book");

    public PovGuiClip()
    {
        super("minecraft:generic_9x3");
        this.add(this.slots);
        this.add(this.properties);
        this.add(this.book);
    }

    public Slot slot(int index)
    {
        while (this.slots.getList().size() <= index)
        {
            this.slots.add(new Slot(String.valueOf(this.slots.getList().size())));
        }
        return this.slots.getList().get(index);
    }

    public Property property(int index)
    {
        while (this.properties.getList().size() <= index)
        {
            this.properties.add(new Property(String.valueOf(this.properties.getList().size())));
        }
        return this.properties.getList().get(index);
    }

    @Override
    protected Clip create()
    {
        return new PovGuiClip();
    }
}
