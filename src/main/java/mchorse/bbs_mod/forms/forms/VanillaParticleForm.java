package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.forms.values.ValueParticleSettings;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;

public class VanillaParticleForm extends Form
{
    public static final int SHAPE_POINT = 0;
    public static final int SHAPE_BOX = 1;
    public static final int SHAPE_SPHERE = 2;
    public static final int SHAPE_RING = 3;
    public static final int SHAPE_CONE = 4;

    public static final int VELOCITY_DEFAULT = 0;
    public static final int VELOCITY_RADIAL = 1;
    public static final int VELOCITY_VECTOR = 2;

    public final ValueParticleSettings settings = new ValueParticleSettings("settings", new ParticleSettings());
    public final ValueBoolean paused = new ValueBoolean("paused", false);
    public final ValueBoolean colored = new ValueBoolean("colored", false);
    public final ValueColor color = new ValueColor("color", Color.white());
    public final ValueBoolean local = new ValueBoolean("local", false);
    public final ValueFloat velocity = new ValueFloat("velocity", 0.1F);
    public final ValueInt count = new ValueInt("count", 5, 0, Integer.MAX_VALUE);
    public final ValueInt frequency = new ValueInt("frequency", 5, 1, Integer.MAX_VALUE);
    public final ValueFloat scatteringYaw = new ValueFloat("scattering_yaw", 0F);
    public final ValueFloat scatteringPitch = new ValueFloat("scattering_pitch", 0F);
    public final ValueFloat offsetX = new ValueFloat("offset_x", 0F);
    public final ValueFloat offsetY = new ValueFloat("offset_y", 0F);
    public final ValueFloat offsetZ = new ValueFloat("offset_z", 0F);

    public final ValueInt shape = new ValueInt("shape", SHAPE_POINT, SHAPE_POINT, SHAPE_CONE);
    public final ValueFloat shapeRadius = new ValueFloat("shape_radius", 1F, 0F, 64F);
    public final ValueBoolean shapeShell = new ValueBoolean("shape_shell", false);
    public final ValueBoolean burst = new ValueBoolean("burst", false);
    public final ValueInt velocityMode = new ValueInt("velocity_mode", VELOCITY_DEFAULT, VELOCITY_DEFAULT, VELOCITY_VECTOR);
    public final ValueFloat velX = new ValueFloat("vel_x", 0F);
    public final ValueFloat velY = new ValueFloat("vel_y", 0F);
    public final ValueFloat velZ = new ValueFloat("vel_z", 0F);

    public VanillaParticleForm()
    {
        super();

        this.local.invisible();
        this.shape.invisible();
        this.shapeShell.invisible();
        this.burst.invisible();
        this.velocityMode.invisible();

        this.add(this.settings);
        this.add(this.paused);
        this.add(this.colored);
        this.add(this.color);
        this.add(this.local);
        this.add(this.velocity);
        this.add(this.count);
        this.add(this.frequency);
        this.add(this.scatteringYaw);
        this.add(this.scatteringPitch);
        this.add(this.offsetX);
        this.add(this.offsetY);
        this.add(this.offsetZ);

        this.add(this.shape);
        this.add(this.shapeRadius);
        this.add(this.shapeShell);
        this.add(this.burst);
        this.add(this.velocityMode);
        this.add(this.velX);
        this.add(this.velY);
        this.add(this.velZ);
    }
}
