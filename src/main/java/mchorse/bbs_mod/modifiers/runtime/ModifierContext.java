package mchorse.bbs_mod.modifiers.runtime;

import java.util.Arrays;

/**
 * Working state of one stack pass, reused by every modifier in it. Holds only
 * numeric buffers and time; applying the result to a pose or renderer is the
 * caller's (adapter's) job. Component index layout is defined by the call site.
 */
public class ModifierContext
{
    private final RenderModifierState renderState = new RenderModifierState();

    private float[] baseValues = new float[0];
    private float[] deltaBuffer = new float[0];
    private float filmTick;
    private float localTime;
    private float envelope = 1F;

    public void reset(int componentCount, float filmTick, float localTime)
    {
        if (this.baseValues.length != componentCount)
        {
            this.baseValues = new float[componentCount];
            this.deltaBuffer = new float[componentCount];
        }
        else
        {
            Arrays.fill(this.baseValues, 0F);
            Arrays.fill(this.deltaBuffer, 0F);
        }

        this.filmTick = filmTick;
        this.localTime = localTime;
        this.envelope = 1F;
        this.renderState.reset();
    }

    public int getComponentCount()
    {
        return this.baseValues.length;
    }

    public float getFilmTick()
    {
        return this.filmTick;
    }

    public float getLocalTime()
    {
        return this.localTime;
    }

    /**
     * Envelope of the modifier currently being evaluated; already applied by
     * {@link #addDelta(int, float)}.
     */
    public float getEnvelope()
    {
        return this.envelope;
    }

    void setEnvelope(float envelope)
    {
        this.envelope = envelope;
    }

    public void setBaseValue(int component, float value)
    {
        this.baseValues[component] = value;
    }

    public float getBaseValue(int component)
    {
        return this.baseValues[component];
    }

    public void addDelta(int component, float value)
    {
        this.deltaBuffer[component] += value * this.envelope;
    }

    public float getDelta(int component)
    {
        return this.deltaBuffer[component];
    }

    public float getFinalValue(int component)
    {
        return this.baseValues[component] + this.deltaBuffer[component];
    }

    public RenderModifierState getRenderState()
    {
        return this.renderState;
    }
}
