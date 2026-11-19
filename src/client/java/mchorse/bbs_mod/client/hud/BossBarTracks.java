package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.api.replays.TrackPresentation;
import mchorse.bbs_mod.api.replays.TrackPresentationRegistry;
import mchorse.bbs_mod.camera.clips.hud.BossBarContent;
import mchorse.bbs_mod.camera.clips.hud.HudProperty;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;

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

    public static IKey optionLabel(String property, int index)
    {
        index = Math.max(0, Math.min(property.equals("palette") ? 6 : 4, index));
        if (property.equals("palette")) return UIKeys.BOSS_BAR.get("palette_" + index);
        return index == 0 ? UIKeys.BOSS_BAR.get("solid")
            : UIKeys.BOSS_BAR.get("segments").format(switch (index) { case 1 -> 6; case 2 -> 10; case 3 -> 12; default -> 20; });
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
