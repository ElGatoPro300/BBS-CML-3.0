package mchorse.bbs_mod.forms.forms.particlegroup;

import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/**
 * One emitter of a Particle group: the particle, when it starts, how it gives particles off (once, or every few ticks), the area they
 * come from (a shape around an offset, in blocks from the form) and how they move. Every value is a track of the form, with the path
 * {@code emitters/<id>/<value>}.
 */
public final class ParticleEmitterEntry extends ValueGroup
{
    public static final int MAX_COUNT = 512;
    public static final int MAX_FREQUENCY = 200;
    public static final float MAX_SIZE = 64F;

    /** The particle as the stored id (a text track) and its arguments, as the Particle effects modifier keeps them. */
    public final ValueString particle = new ValueString("particle", "minecraft:flame");
    public final ValueString arguments = new ValueString("arguments", "");
    /** The tick the emitter starts at, in the time of the replay. */
    public final ValueInt start = new ValueInt("start", 0, 0, Integer.MAX_VALUE);
    public final ValueBoolean enabled = new ValueBoolean("enabled", true);
    /** One emission at the start tick, instead of one every {@link #frequency} ticks from it. */
    public final ValueBoolean burst = new ValueBoolean("burst", false);
    public final ValueInt count = new ValueInt("count", 5, 0, MAX_COUNT);
    public final ValueInt frequency = new ValueInt("frequency", 4, 1, MAX_FREQUENCY);
    public final ValueFloat chance = new ValueFloat("chance", 1F, 0F, 1F);
    public final ValueInt shape = new ValueInt("shape", VanillaParticleForm.SHAPE_BOX, VanillaParticleForm.SHAPE_POINT, VanillaParticleForm.SHAPE_CONE);
    public final ValueFloat radius = new ValueFloat("radius", 0.5F, 0F, MAX_SIZE);
    public final ValueFloat areaX = new ValueFloat("area_x", 0.5F, 0F, MAX_SIZE);
    public final ValueFloat areaY = new ValueFloat("area_y", 0.5F, 0F, MAX_SIZE);
    public final ValueFloat areaZ = new ValueFloat("area_z", 0.5F, 0F, MAX_SIZE);
    public final ValueFloat offsetX = new ValueFloat("offset_x", 0F);
    public final ValueFloat offsetY = new ValueFloat("offset_y", 0F);
    public final ValueFloat offsetZ = new ValueFloat("offset_z", 0F);
    public final ValueFloat velocityX = new ValueFloat("velocity_x", 0F);
    public final ValueFloat velocityY = new ValueFloat("velocity_y", 0F);
    public final ValueFloat velocityZ = new ValueFloat("velocity_z", 0F);
    public final ValueFloat scatter = new ValueFloat("scatter", 0F, 0F, 4F);
    public final ValueInt seed = new ValueInt("seed", 0, 0, 1000000);

    /** Only the values that are not the default ones are written: a value that is not there is the default when the emitter is read. */
    @Override
    protected boolean canPersist(BaseValue value)
    {
        return !(value instanceof BaseValueBasic<?> basic) || !basic.isDefault();
    }

    public ParticleEmitterEntry(String id)
    {
        super(id);

        this.add(this.particle);
        this.add(this.arguments);
        this.add(this.start);
        this.add(this.enabled);
        this.add(this.burst);
        this.add(this.count);
        this.add(this.frequency);
        this.add(this.chance);
        this.add(this.shape);
        this.add(this.radius);
        this.add(this.areaX);
        this.add(this.areaY);
        this.add(this.areaZ);
        this.add(this.offsetX);
        this.add(this.offsetY);
        this.add(this.offsetZ);
        this.add(this.velocityX);
        this.add(this.velocityY);
        this.add(this.velocityZ);
        this.add(this.scatter);
        this.add(this.seed);
    }
}
