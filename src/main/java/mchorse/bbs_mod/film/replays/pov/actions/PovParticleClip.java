package mchorse.bbs_mod.film.replays.pov.actions;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

/** Native emissions use source-local film time; runtime particles belong to client/controller adapters. */
public final class PovParticleClip extends PovVisualClip
{
    public static final String DEFAULT_SETTINGS = "{\"particle\":\"minecraft:poof\",\"args\":\"\"}";
    public final ValueString space = new ValueString("space", "actor");
    public final ValueBoolean burst = new ValueBoolean("burst", false);
    public final ValueBoolean collision = new ValueBoolean("collision", true);
    public final ValueBoolean itemUse = new ValueBoolean("item_use", false);
    public final ValueInt seed = new ValueInt("seed", 0);
    public final KeyframeChannel<String> settings = this.channel("settings", KeyframeFactories.PARTICLE_SNAPSHOT);
    public final KeyframeChannel<Transform> transform = this.channel("transform", KeyframeFactories.TRANSFORM);
    public final KeyframeChannel<Vector3f> velocity = this.channel("velocity", KeyframeFactories.VECTOR3F);
    public final KeyframeChannel<Vector3f> spread = this.channel("spread", KeyframeFactories.VECTOR3F);
    public final KeyframeChannel<Integer> count = this.channel("count", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> frequency = this.channel("frequency", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Float> size = this.channel("size", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Integer> lifetime = this.channel("lifetime", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Color> tint = this.channel("tint", KeyframeFactories.COLOR);

    public static boolean hasRecorded(Replay replay, float tick, String particle)
    {
        for (PovParticleClip clip : replay.pov.actions.getClips(PovParticleClip.class))
        {
            if (!clip.recorded.get() || clip.space.get().equals("view") || tick < clip.tick.get() || tick >= clip.tick.get() + clip.duration.get())
            {
                continue;
            }
            try
            {
                String settings = clip.settings.interpolate(clip.sourceTick(tick), DEFAULT_SETTINGS);
                if (particle.equals(DataToString.mapFromString(settings).getString("particle")))
                {
                    return true;
                }
            }
            catch (RuntimeException ignored)
            {}
        }
        return false;
    }

    public PovParticleClip()
    {
        super(320, 180);
        this.add(this.space);
        this.add(this.burst);
        this.add(this.collision);
        this.add(this.itemUse);
        this.add(this.seed);
        this.duration.set(40);
        this.layout.uniform.width.set(100D);
        this.layout.uniform.height.set(100D);
        this.layout.uniform.anchorX.set(0D);
        this.layout.uniform.anchorY.set(0D);
        this.layout.uniform.windowX.set(0D);
        this.layout.uniform.windowY.set(0D);
        this.layout.uniform.y.set(0D);
    }

    @Override
    protected Clip create()
    {
        return new PovParticleClip();
    }
}
