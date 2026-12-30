package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.api.replays.TrackPresentation;
import mchorse.bbs_mod.api.replays.TrackPresentationRegistry;
import mchorse.bbs_mod.camera.clips.hud.HudProperty;
import mchorse.bbs_mod.camera.clips.misc.SubtitleContent;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.text.style.TextStyleFields;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.text.TextStyleTracks;

import java.util.List;

/** Central subtitle labels and semantic track groups. */
public final class SubtitleTracks
{
    private SubtitleTracks()
    {}

    public static IKey label(String id)
    {
        return switch (id)
        {
            case "image_right" -> UIKeys.CAMERA_PANELS_SUBTITLE_IMAGE_RIGHT;
            case "image_scale" -> UIKeys.CAMERA_PANELS_SUBTITLE_IMAGE_SIZE;
            default -> TextStyleFields.has(id) ? UIKeys.TEXT_STYLE.get(id) : UIKeys.SUBTITLE.get(id);
        };
    }

    public static String category(String id)
    {
        return id.startsWith("image_") ? "image" : id.equals("background") || id.equals("padding") ? "background"
            : id.equals("shadow") || id.equals("opaque") ? "shadow" : "text";
    }

    public static void register(TrackPresentationRegistry registry)
    {
        int order = HotbarTracks.registerLayout(registry, "subtitle");
        SubtitleContent content = new SubtitleContent("content");

        for (HudProperty<?> property : content.properties())
        {
            if (TextStyleFields.has(property.getId()))
            {
                continue;
            }

            String id = property.getId();
            String group = category(id);
            String key = id.equals("image_right") ? "image.right" : id.equals("image_scale") ? "image.size" : id;
            int color = group.equals("image") ? 0xFFAA55 : group.equals("background") ? 0x55CCAA
                : group.equals("shadow") ? 0xAA88DD : id.equals("color") ? 0xFF88BB : 0xDDDDFF;
            registry.register(new TrackPresentation("subtitle/content/" + id, "bbs.ui.camera.panels.subtitle." + key,
                color, "bbs:subtitle_" + group, "bbs.ui.camera.panels.subtitle." + group, "", order++));
        }

        TextStyleTracks.register(registry, List.copyOf(content.style.keySet()), "subtitle/content/", "subtitle", order);
    }
}
