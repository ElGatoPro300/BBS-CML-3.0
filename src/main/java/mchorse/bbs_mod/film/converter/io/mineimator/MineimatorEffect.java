package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** A modifier whose numbers follow something of an object of a project. */
final class MineimatorEffect
{
    private static final double TOLERANCE = 0.006D;

    final Modifier modifier;
    private final Supplier<double[]> source;
    private final double[] neutral;
    private final String[] params;
    private final List<MineimatorRecording> recordings = new ArrayList<>();
    private boolean used;

    /** @param neutral the numbers that do nothing, or {@code NaN} for the ones that do not matter */
    MineimatorEffect(MineimatorNode node, Modifier modifier, Supplier<double[]> source, double[] neutral, String... params)
    {
        this.modifier = modifier;
        this.source = source;
        this.neutral = neutral;
        this.params = params;

        for (String param : params)
        {
            this.recordings.add(MineimatorRecording.ofNumber(node, param.equals("hue") ? 1D : TOLERANCE));
        }
    }

    /** @param used whether it does something even when its numbers do not */
    MineimatorEffect use(boolean used)
    {
        this.used = used;

        return this;
    }

    boolean isUsed()
    {
        return this.used;
    }

    void record()
    {
        double[] values = this.source.get();

        for (int i = 0; i < values.length; i++)
        {
            /* Nothing is away from NaN */
            this.used |= Math.abs(values[i] - this.neutral[i]) > 0.0001D;
            this.recordings.get(i).add(values[i]);
        }
    }

    /** Whether one modifier can do what both do. */
    boolean isLike(MineimatorEffect effect)
    {
        if (this.used != effect.used)
        {
            return false;
        }

        if (!this.used)
        {
            return true;
        }

        for (int i = 0; i < this.recordings.size(); i++)
        {
            if (!this.recordings.get(i).isLike(effect.recordings.get(i)))
            {
                return false;
            }
        }

        return this.getStill().equals(effect.getStill());
    }

    /** What the modifier says that has no keyframes. */
    private String getStill()
    {
        MapType data = this.modifier.toData().asMap();

        data.remove(this.modifier.instanceId.getId());

        return data.toString();
    }

    @SuppressWarnings("unchecked")
    void write(Replay replay, MineimatorProject project)
    {
        for (int i = 0; i < this.params.length; i++)
        {
            List<MineimatorRecording.Key> keys = this.recordings.get(i).getKeys();

            ((ValueFloat) this.modifier.get(this.params[i])).set((float) keys.get(0).value()[0]);

            if (keys.size() > 1)
            {
                String path = ModifierKeyframePaths.path(this.modifier.instanceId.get(), this.params[i]);
                KeyframeChannel<Float> channel = (KeyframeChannel<Float>) replay.modifierKeyframes.getOrCreate(path, KeyframeFactories.FLOAT);

                MineimatorTracks.write(channel, project, keys, (value) -> (float) value[0]);
            }
        }
    }
}
