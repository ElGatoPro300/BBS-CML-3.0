package mchorse.bbs_mod.cubic.animation.controller;

/** Where the pose of a controller is going to be seen: Bedrock plays other layers in each place. */
public enum ControllerView
{
    WORLD, UI, FIRST_PERSON;

    public static ControllerView of(boolean ui)
    {
        return ui ? UI : WORLD;
    }
}
