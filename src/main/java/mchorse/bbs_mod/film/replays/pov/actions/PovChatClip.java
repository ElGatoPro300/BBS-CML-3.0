package mchorse.bbs_mod.film.replays.pov.actions;

import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

public final class PovChatClip extends PovVisualClip
{
    public final KeyframeChannel<PovChatHistory> history = this.channel("history", KeyframeFactories.POV_CHAT_HISTORY);
    public final KeyframeChannel<String> input = this.channel("input", KeyframeFactories.STRING);
    public final KeyframeChannel<PovText> formattedInput = this.channel("formatted_input", KeyframeFactories.POV_TEXT);
    public final KeyframeChannel<PovChatSuggestions> suggestions = this.channel("suggestions", KeyframeFactories.POV_CHAT_SUGGESTIONS);
    public final KeyframeChannel<Boolean> focused = this.channel("focused", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Integer> cursor = this.channel("cursor", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> selection = this.channel("selection", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> scroll = this.channel("scroll", KeyframeFactories.INTEGER);

    public PovChatClip()
    {
        super(320, 180);
        this.layout.uniform.anchorX.set(0D);
        this.layout.uniform.windowX.set(0D);
        this.layout.uniform.y.set(-4D);
        this.duration.set(200);
    }

    @Override
    protected Clip create()
    {
        return new PovChatClip();
    }
}
