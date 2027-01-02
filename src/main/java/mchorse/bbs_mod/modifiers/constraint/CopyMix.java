package mchorse.bbs_mod.modifiers.constraint;

/** What is done with what something already had when it copies from another. */
public enum CopyMix
{
    REPLACE("replace"),
    /** Both together, each axis on its own. */
    ADD("add"),
    /** The copied turn goes first, as if the target carried it. */
    BEFORE("before"),
    /** The copied turn goes last, as if the target hung from it. */
    AFTER("after"),
    MULTIPLY("multiply");

    public final String id;

    CopyMix(String id)
    {
        this.id = id;
    }
}
