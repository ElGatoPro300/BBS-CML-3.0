package mchorse.bbs_mod.modifiers.instances;

/**
 * Implemented by a modifier that multiplies the evaluation (first one: Trail).
 * Modifiers before it run once and form the state that is copied; modifiers
 * after it run once per instance with that instance's {@link InstanceContext}.
 */
public interface IInstanceGenerator
{
    /** Instances produced, the original (instance 0) included; at least 1. */
    int getInstanceCount();

    /**
     * Fills the defaults of one instance: time offset, opacity and instance
     * variables. Instance 0 (the original) must be left at the defaults
     * (no offset, full opacity).
     */
    void configureInstance(InstanceContext.Builder instance);
}
