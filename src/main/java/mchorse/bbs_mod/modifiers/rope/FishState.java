package mchorse.bbs_mod.modifiers.rope;

/** What the fish does at the bobber of a fishing line, which decides its particles. */
public enum FishState
{
    NONE, WAITING, APPROACHING, BITE;

    public static FishState at(float value)
    {
        FishState[] states = values();

        return states[Math.max(0, Math.min(states.length - 1, Math.round(value)))];
    }
}
