package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.models.mineimator.MineimatorAxes;

import org.joml.Vector3d;

/** What the shake and the wave of an object add to its place, its turn and its bend. */
final class MineimatorModifiers
{
    private static final double HALF_TURN = 180D;

    final Vector3d position = new Vector3d();
    final Vector3d rotation = new Vector3d();
    final Vector3d bend = new Vector3d();

    private final MineimatorNode node;
    private final double seconds;

    MineimatorModifiers(MineimatorNode node, double seconds)
    {
        this.node = node;
        this.seconds = seconds;

        if (!node.isModified())
        {
            return;
        }

        /* The offset of the shake of the place goes with the speed of the one of the turn, as in Mine-imator */
        this.shake(this.position, MineimatorValue.MODIFIER_SHAKE_POSITION_SPEED_X, MineimatorValue.MODIFIER_SHAKE_ROTATION_SPEED_X, 0D, new Vector3d(1D));
        this.shake(this.rotation, MineimatorValue.MODIFIER_SHAKE_ROTATION_SPEED_X, MineimatorValue.MODIFIER_SHAKE_ROTATION_SPEED_X, 1000D, new Vector3d(HALF_TURN));
        this.wave(this.position, MineimatorValue.MODIFIER_WAVE_POSITION_AMPLITUDE_X, new Vector3d(1D));
        this.wave(this.rotation, MineimatorValue.MODIFIER_WAVE_ROTATION_AMPLITUDE_X, new Vector3d(HALF_TURN));

        if (node.bends())
        {
            Vector3d range = new Vector3d();

            for (int i = 0; i < 3; i++)
            {
                int component = MineimatorAxes.toModel(i);

                range.setComponent(i, (node.part.bend().max.get(component) - node.part.bend().min.get(component)) * 0.5D);
            }

            this.shake(this.bend, MineimatorValue.MODIFIER_SHAKE_BEND_SPEED_X, MineimatorValue.MODIFIER_SHAKE_BEND_SPEED_X, 1000D, new Vector3d(range.x));
            this.wave(this.bend, MineimatorValue.MODIFIER_WAVE_BEND_AMPLITUDE_X, range);
        }
    }

    /** How a path point shakes: ten times less than any other object, and without an offset. */
    static Vector3d shakePoint(MineimatorNode node, double seconds)
    {
        Vector3d speed = node.vector(MineimatorValue.MODIFIER_SHAKE_POSITION_SPEED_X);
        Vector3d intensity = node.vector(MineimatorValue.MODIFIER_SHAKE_POSITION_INTENSITY_X);
        Vector3d result = new Vector3d();

        for (int i = 0; node.isModified() && i < 3; i++)
        {
            result.setComponent(i, MineimatorNoise.at(seconds * speed.get(i), 1000D * i, 0D) * intensity.get(i) / 10D);
        }

        return result;
    }

    /** @param first the speed; the intensity and the offset go after it */
    private void shake(Vector3d result, MineimatorValue first, MineimatorValue offsetSpeed, double z, Vector3d amount)
    {
        Vector3d speed = this.node.vector(first);
        Vector3d intensity = this.node.vector(first.axis(3));
        Vector3d offset = this.node.vector(first.axis(6)).mul(2D * Math.PI).mul(this.node.vector(offsetSpeed));

        if (speed.lengthSquared() == 0D)
        {
            return;
        }

        for (int i = 0; i < 3; i++)
        {
            if (intensity.get(i) != 0D)
            {
                double noise = MineimatorNoise.at(this.seconds * speed.get(i) + offset.get(i), 1000D * i, z);

                result.setComponent(i, result.get(i) + noise * intensity.get(i) * amount.get(i));
            }
        }
    }

    /** @param first the amplitude; the frequency and the offset go after it */
    private void wave(Vector3d result, MineimatorValue first, Vector3d amount)
    {
        Vector3d amplitude = this.node.vector(first);
        Vector3d frequency = this.node.vector(first.axis(3));
        Vector3d offset = this.node.vector(first.axis(6));

        /* An axis without a frequency stays where its offset says as soon as another one has it */
        if (frequency.lengthSquared() == 0D)
        {
            return;
        }

        for (int i = 0; i < 3; i++)
        {
            double phase = 2D * Math.PI * (this.seconds * frequency.get(i) + offset.get(i));

            result.setComponent(i, result.get(i) + Math.sin(phase) * amplitude.get(i) * amount.get(i));
        }
    }
}
