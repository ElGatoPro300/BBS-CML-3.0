package mchorse.bbs_mod.film.converter.domain.forms;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

/** Maps legacy video planes, independently of the unrelated screen video clip. */
public final class VideoFormMigrator
{
    public static boolean isVideo(MapType form)
    {
        String id = form.getString("id");
        return id.equals("video") || id.equals("bbs:video");
    }

    public static void migrate(MapType form, MigrationContext context)
    {
        if (!isVideo(form)) return;
        move(form, "video", "texture", context);
        move(form, "speed", "playback_speed", context);
        if (form.has("paused"))
        {
            if (form.has("playing")) context.issue("channel_collision", "playing");
            else form.putBool("playing", !form.getBool("paused"));
            form.remove("paused");
        }
        if (!form.has("linear")) form.putBool("linear", true);
        if (form.has("time") || form.has("offset"))
        {
            if (form.has("video_offset")) context.issue("channel_collision", "video_offset");
            else form.putFloat("video_offset", Math.max(0, form.getInt("time")) + (float) form.getInt("offset"));
            form.remove("time");
            form.remove("offset");
        }
        if (form.has("resolution"))
        {
            context.issue("archived_field", "resolution");
            form.remove("resolution");
        }
    }

    private static void move(MapType form, String source, String target, MigrationContext context)
    {
        if (!form.has(source)) return;
        if (form.has(target)) context.issue("channel_collision", target);
        else form.put(target, form.get(source).copy());
        form.remove(source);
    }

    private VideoFormMigrator()
    {}
}
