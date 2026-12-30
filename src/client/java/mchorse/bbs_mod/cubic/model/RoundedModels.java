package mchorse.bbs_mod.cubic.model;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.round.ModelRounder;
import mchorse.bbs_mod.modifiers.bevel.BevelPlan;

import net.minecraft.util.Util;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * The models whose cubes have rounded edges: a copy of the model for each size that is drawn, which the forms with that size share (a size that is animated goes by steps, see {@code BevelTable}). They are made apart from the drawing, and until one is ready
 * the form is drawn as it was. While a video is recorded they are waited for, so it is the same from its first frame.
 */
public final class RoundedModels
{
    /** How many ticks a copy stays when nothing asks for it. */
    private static final int KEEP = 200;

    private final Map<Key, Entry> entries = new HashMap<>();
    /** The last one that was ready of each model: what is shown while another size is made. */
    private final Map<String, Entry> last = new HashMap<>();
    private final Function<String, ModelInstance> reader;
    private final BooleanSupplier waits;
    private int ticks;

    private record Key(String id, BevelPlan plan)
    {}

    private static final class Entry
    {
        /** The model it was made from: when its files change that is another one. */
        private final ModelInstance base;
        private final CompletableFuture<ModelInstance> made;
        /** The copy, or the model itself when it has nothing to round. {@code null} while it is made. */
        private ModelInstance model;
        private int used;

        private Entry(ModelInstance base, CompletableFuture<ModelInstance> made)
        {
            this.base = base;
            this.made = made;
        }

        /** Between two frames, or waiting for it. */
        private void finish()
        {
            if (this.model == null)
            {
                ModelInstance made = this.made.join();

                this.model = made == null ? this.base : made;

                if (made != null)
                {
                    made.setup();
                }
            }
        }

        private void delete()
        {
            if (this.model == null)
            {
                /* It has nothing on the graphics card yet, and nobody has seen it */
                return;
            }

            if (this.model != this.base)
            {
                this.model.delete();
            }
        }
    }

    /**
     * @param reader another copy of a model as its files are now
     * @param waits  whether what is asked for has to be ready
     */
    public RoundedModels(Function<String, ModelInstance> reader, BooleanSupplier waits)
    {
        this.reader = reader;
        this.waits = waits;
    }

    private ModelInstance make(ModelInstance base, Key key)
    {
        try
        {
            ModelInstance copy = this.reader.apply(key.id);

            if (copy == null || !(copy.model instanceof Model model) || !ModelRounder.round(model, key.plan::of, key.plan.segments()))
            {
                return null;
            }

            /* The ones that were added to it after it was read */
            for (Animation animation : base.animations.getAll())
            {
                copy.animations.animations.putIfAbsent(animation.id, animation);
            }

            return copy;
        }
        catch (Exception exception)
        {
            System.err.println("The edges of the model \"" + key.id + "\" couldn't be rounded!");
            exception.printStackTrace();

            return null;
        }
    }

    /** @return the model with its edges rounded, or as it is when there is nothing to round or it is not ready */
    public synchronized ModelInstance get(ModelInstance base, BevelPlan plan)
    {
        if (!(base.model instanceof Model))
        {
            return base;
        }

        Key key = new Key(base.id, plan);
        Entry entry = this.entries.get(key);

        if (entry != null && entry.base != base)
        {
            this.remove(key, entry);
            entry = null;
        }

        if (entry == null)
        {
            /* While a size is dragged only one is made at a time */
            if (!this.waits.getAsBoolean() && this.entries.entrySet().stream().anyMatch((other) -> other.getKey().id.equals(base.id) && other.getValue().model == null))
            {
                return this.shown(base);
            }

            entry = new Entry(base, CompletableFuture.supplyAsync(() -> this.make(base, key), Util.getIoWorkerExecutor()));
            this.entries.put(key, entry);
        }

        entry.used = this.ticks;

        if (entry.model == null && this.waits.getAsBoolean())
        {
            entry.finish();
        }

        if (entry.model == null)
        {
            return this.shown(base);
        }

        this.last.put(base.id, entry);

        return entry.model;
    }

    /** Whether two models are the same one but for their edges, so what is animated on one goes on on the other. */
    public synchronized boolean areAlike(ModelInstance a, ModelInstance b)
    {
        return a != null && b != null && a.id.equals(b.id) && this.baseOf(a) == this.baseOf(b);
    }

    private ModelInstance baseOf(ModelInstance model)
    {
        for (Entry entry : this.entries.values())
        {
            if (entry.model == model)
            {
                return entry.base;
            }
        }

        return model;
    }

    private ModelInstance shown(ModelInstance base)
    {
        Entry entry = this.last.get(base.id);

        if (entry == null || entry.base != base)
        {
            return base;
        }

        entry.used = this.ticks;

        return entry.model;
    }

    private void remove(Key key, Entry entry)
    {
        this.entries.remove(key);
        this.last.values().remove(entry);
        entry.delete();
    }

    /** Between two frames: shows the ones that are ready, and lets go of the ones that nothing draws any more. */
    public synchronized void tick()
    {
        Iterator<Entry> iterator = this.entries.values().iterator();

        this.ticks += 1;

        while (iterator.hasNext())
        {
            Entry entry = iterator.next();

            if (entry.model == null && entry.made.isDone())
            {
                entry.finish();
            }

            if (entry.model != null && this.ticks - entry.used > KEEP)
            {
                iterator.remove();
                this.last.values().remove(entry);
                entry.delete();
            }
        }
    }

    public synchronized void clear()
    {
        this.entries.values().forEach(Entry::delete);
        this.entries.clear();
        this.last.clear();
    }
}
