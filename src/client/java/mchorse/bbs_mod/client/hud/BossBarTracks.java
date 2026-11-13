package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.api.replays.TrackPresentation;
import mchorse.bbs_mod.api.replays.TrackPresentationRegistry;
import mchorse.bbs_mod.camera.clips.hud.BossBarContent;
import mchorse.bbs_mod.camera.clips.hud.HudProperty;

/** Boss content and transform channels use the shared semantic track registry. */
public final class BossBarTracks
{
    private BossBarTracks()
    {}

    public static String labelKey(String id)
    {
        return id.equals("text_size") ? "bbs.ui.camera.panels.subtitle.size"
            : id.equals("shadow") ? "bbs.ui.camera.panels.subtitle.text_shadow" : "bbs.ui.boss_bar." + id;
    }

    public static void register(TrackPresentationRegistry registry)
    {
        int order = HotbarTracks.registerLayout(registry, "boss");
        for (HudProperty<?> property : new BossBarContent("content").properties())
        {
            String id = property.getId();
            boolean text = id.equals("text") || id.startsWith("text_") || id.equals("shadow");
            String label = labelKey(id);
            int color = id.equals("progress") ? 0xEE5577 : id.equals("tint") ? 0xFFAA33
                : id.equals("palette") ? 0xBB88FF : text ? 0xDDDDFF : 0x55CCAA;
            String group = text ? "text" : "bar";
            registry.register(new TrackPresentation("boss/content/" + id, label, color,
                "bbs:boss_" + group, "bbs.ui.boss_bar." + group, "", order++));
        }
    }
}
