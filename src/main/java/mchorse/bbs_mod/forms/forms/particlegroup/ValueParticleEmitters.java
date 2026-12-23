package mchorse.bbs_mod.forms.forms.particlegroup;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.forms.forms.utils.IDynamicTrackContainer;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueGroup;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The emitters of a Particle group, as many as the author made, in the order they were made. Each is a group of values that are tracks of
 * the form ({@link IDynamicTrackContainer}); an emitter that a track names and that is not there is not made.
 */
public final class ValueParticleEmitters extends ValueGroup implements IDynamicTrackContainer
{
    private static final String ID_PREFIX = "e";

    /** Which emitters list their tracks in the timeline; of the interface, not stored. */
    private final ParticleEmitterTrackView view = new ParticleEmitterTrackView();

    public ValueParticleEmitters(String id)
    {
        super(id);
    }

    public ParticleEmitterTrackView view()
    {
        return this.view;
    }

    /** @return the emitters in order */
    public List<ParticleEmitterEntry> entries()
    {
        List<ParticleEmitterEntry> entries = new ArrayList<>();

        for (BaseValue value : this.getAll())
        {
            if (value instanceof ParticleEmitterEntry entry)
            {
                entries.add(entry);
            }
        }

        return entries;
    }

    /** @return the emitter that lists all its tracks in the timeline: the picked one, or the first when none is picked; null without emitters */
    public ParticleEmitterEntry shown()
    {
        List<ParticleEmitterEntry> entries = this.entries();

        /* An emitter that was removed and is back (an undo) is shown again, not the one that took its place */
        for (ParticleEmitterEntry entry : entries)
        {
            if (!this.view.removed().isEmpty() && entry.getId().equals(this.view.removed()))
            {
                return entry;
            }
        }

        for (ParticleEmitterEntry entry : entries)
        {
            if (entry.getId().equals(this.view.picked()))
            {
                return entry;
            }
        }

        return entries.isEmpty() ? null : entries.get(0);
    }

    /** Makes an emitter with the values of a new one, and gives it the first id that is free. */
    public ParticleEmitterEntry addEntry()
    {
        ParticleEmitterEntry entry = new ParticleEmitterEntry(this.freeId());

        /* The group tells its listeners, or an editor cannot undo the emitter that is added */
        this.preNotify();
        this.add(entry);
        this.postNotify();

        return entry;
    }

    /** Makes an emitter with the values of another one. */
    public ParticleEmitterEntry duplicate(ParticleEmitterEntry source)
    {
        ParticleEmitterEntry entry = new ParticleEmitterEntry(this.freeId());

        entry.fromData(source.toData());
        this.preNotify();
        this.add(entry);
        this.postNotify();

        return entry;
    }

    public void removeEntry(ParticleEmitterEntry entry)
    {
        this.preNotify();
        this.remove(entry);
        this.postNotify();
    }

    private String freeId()
    {
        int number = 1;

        while (this.get(ID_PREFIX + number) != null)
        {
            number += 1;
        }

        return ID_PREFIX + number;
    }

    @Override
    public List<String> getTrackPaths()
    {
        List<String> paths = new ArrayList<>();

        for (ParticleEmitterEntry entry : this.entries())
        {
            for (BaseValue channel : entry.getAll())
            {
                if (channel.isVisible())
                {
                    paths.add(entry.getId() + "/" + channel.getId());
                }
            }
        }

        return paths;
    }

    @Override
    public boolean isPaged()
    {
        return true;
    }

    @Override
    public List<String> getTrackPaths(Predicate<String> hasKeys)
    {
        List<String> paths = new ArrayList<>();
        ParticleEmitterEntry shown = this.shown();
        String shownId = shown == null ? "" : shown.getId();

        for (ParticleEmitterEntry entry : this.entries())
        {
            for (BaseValue channel : entry.getAll())
            {
                String path = entry.getId() + "/" + channel.getId();

                if (channel.isVisible() && entry.getId().equals(shownId))
                {
                    paths.add(path);
                }
            }
        }

        return paths;
    }

    @Override
    public BaseValueBasic<?> findTrack(String entry, String channel)
    {
        return this.get(entry) instanceof ParticleEmitterEntry found && found.get(channel) instanceof BaseValueBasic<?> basic ? basic : null;
    }

    @Override
    public void fromData(BaseType data)
    {
        this.removeAll();

        if (!data.isMap())
        {
            return;
        }

        for (Map.Entry<String, BaseType> entry : data.asMap())
        {
            ParticleEmitterEntry emitter = new ParticleEmitterEntry(entry.getKey());

            this.add(emitter);
            emitter.fromData(entry.getValue());
        }
    }

    @Override
    public void copy(BaseValueGroup group)
    {
        if (group instanceof ValueParticleEmitters emitters)
        {
            this.fromData(emitters.toData());
        }
        else
        {
            super.copy(group);
        }
    }
}
