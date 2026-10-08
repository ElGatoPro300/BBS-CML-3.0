package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.api.replays.TrackPresentation;
import mchorse.bbs_mod.api.replays.TrackPresentationRegistry;
import mchorse.bbs_mod.camera.clips.hud.HotbarContent;
import mchorse.bbs_mod.camera.clips.hud.HotbarLayout;
import mchorse.bbs_mod.camera.clips.hud.HotbarProperty;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/** HUD-specific labels and families use the same presentation registry as replay and addon tracks. */
public final class HotbarTracks
{
    private HotbarTracks()
    {}

    public static void register(TrackPresentationRegistry registry)
    {
        int order = registerLayout(registry, "hud");
        for (HotbarProperty<?> property : new HotbarContent("content").properties())
        {
            int color = switch (property.category)
            {
                case "items" -> 0xFFAA33;
                case "health" -> 0xEE5577;
                case "survival" -> property.getId().equals("armor") ? 0xCCCCCC : property.getId().equals("air") ? 0x55CCFF : 0xDDAA55;
                case "experience" -> 0x88EE44;
                case "mount" -> 0xBB88FF;
                default -> 0xFFFFFF;
            };
            register(registry, "hud", "content", property.getId(), property.category, color, order++);
        }
    }

    public static int registerLayout(TrackPresentationRegistry registry, String family)
    {
        int order = 0;
        for (KeyframeChannel<Double> channel : new HotbarLayout("layout").channels())
        {
            String id = channel.getId();
            String group = id.startsWith("rotation") ? "rotation" : id.equals("opacity") ? "visibility" : "layout";
            int color = id.startsWith("rotation") ? 0xCC88FF : id.equals("opacity") ? 0xFFFFFF
                : id.equals("x") ? 0xFF5555 : id.equals("y") ? 0x55DD88 : 0x55CCAA;
            register(registry, family, "layout", id, group, color, order++);
        }
        return order;
    }

    private static void register(TrackPresentationRegistry registry, String family, String path, String id, String group, int color, int order)
    {
        String groupKey = group.equals("rotation") ? "bbs.ui.keyframes.track_group.rotation" : "bbs.ui.hotbar." + group;
        registry.register(new TrackPresentation(family + "/" + path + "/" + id, "bbs.ui.hotbar." + id,
            color, "bbs:" + family + "_" + group, groupKey, "", order));
    }
}
