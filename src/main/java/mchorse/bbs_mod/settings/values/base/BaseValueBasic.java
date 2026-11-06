package mchorse.bbs_mod.settings.values.base;

import mchorse.bbs_mod.settings.values.IValueListener;

import java.util.Objects;

public abstract class BaseValueBasic <T> extends BaseValue
{
    protected T value;
    protected T runtimeValue;
    protected T defaultValue;

    public BaseValueBasic(String id, T value)
    {
        super(id);

        this.value = value;
        this.defaultValue = this.copyValue(value);
    }

    @Override
    public void reset()
    {
        this.set(this.copyValue(this.defaultValue));
    }

    @Override
    public boolean isDefault()
    {
        return Objects.equals(this.value, this.defaultValue);
    }

    protected T copyValue(T value)
    {
        return value;
    }

    public T get()
    {
        if (this.runtimeValue != null)
        {
            return this.runtimeValue;
        }

        return this.value;
    }

    public T getOriginalValue()
    {
        return this.value;
    }

    public T getRuntimeValue()
    {
        return this.runtimeValue;
    }

    public void set(T value)
    {
        this.set(value, IValueListener.FLAG_DEFAULT);
    }

    public void set(T value, int flag)
    {
        this.preNotify(flag);
        this.value = value;
        this.postNotify(flag);
    }

    /**
     * Changes the value without notifying anyone, so no undo step is recorded. Whoever calls it
     * owns telling listeners afterwards (see {@code preNotify} / {@code postNotify}).
     */
    public void setDirect(T value)
    {
        this.value = value;
    }

    public void setRuntimeValue(T value)
    {
        this.runtimeValue = value;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (super.equals(obj))
        {
            return true;
        }

        if (obj instanceof BaseValueBasic)
        {
            BaseValueBasic baseValue = (BaseValueBasic) obj;

            return Objects.equals(this.value, baseValue.value);
        }

        return false;
    }
}
