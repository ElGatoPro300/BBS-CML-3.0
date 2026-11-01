package mchorse.bbs_mod.news;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Publication policy and imported content. Untargeted legacy announcements stay inactive. */
public record PriorityAnnouncement(String id, int revision, int targetMajor, Instant expiresAt,
    LocalDate date, String title, String body, String image, String actionLabel, String actionUrl)
{
    public static PriorityAnnouncement parse(String json)
    {
        JsonObject object = JsonParser.parseString(json).getAsJsonObject();

        if (object.has("enabled") && !object.get("enabled").getAsBoolean())
        {
            return null;
        }

        String id = text(object, "id");
        String title = text(object, "title");

        if (id.isBlank() || title.isBlank())
        {
            throw new IllegalArgumentException("Priority announcement requires an id and title");
        }

        String expiry = text(object, "expiresAt");
        String date = text(object, "date");
        String action = text(object, "actionUrl");

        if (object.has("showActionButton") && !object.get("showActionButton").getAsBoolean()
            || object.has("hideActionButton") && object.get("hideActionButton").getAsBoolean())
        {
            action = "";
        }

        if (!action.isBlank())
        {
            URI uri = URI.create(action);

            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null)
            {
                action = "";
            }
        }

        int revision = object.has("revision") ? object.get("revision").getAsInt() : 1;
        int target = object.has("targetMajor") ? object.get("targetMajor").getAsInt() : -1;

        return new PriorityAnnouncement(id, Math.max(1, revision), target,
            expiry.isBlank() ? null : Instant.parse(expiry), date.isBlank() ? null : LocalDate.parse(date),
            title, text(object, "body"), text(object, "image"), text(object, "actionLabel"), action);
    }

    private static String text(JsonObject object, String key)
    {
        return !object.has(key) || object.get(key).isJsonNull() ? "" : object.get(key).getAsString();
    }

    public boolean eligible(int major, Instant now)
    {
        return this.targetMajor >= 0 && this.targetMajor == major
            && (this.expiresAt == null || now.isBefore(this.expiresAt));
    }

    /** Translation files change presentation only, never identity or eligibility. */
    public PriorityAnnouncement localize(PriorityAnnouncement translated)
    {
        if (translated == null || !this.id.equals(translated.id) || this.revision != translated.revision)
        {
            return this;
        }

        return new PriorityAnnouncement(this.id, this.revision, this.targetMajor, this.expiresAt, this.date,
            translated.title, translated.body, translated.image.isBlank() ? this.image : translated.image,
            translated.actionLabel.isBlank() ? this.actionLabel : translated.actionLabel, this.actionUrl);
    }

    public String key()
    {
        return "priority:" + this.id + ":" + this.revision;
    }

    public NewsArticle article()
    {
        return new NewsArticle(this.key(), this.date, this.title, "", this.body, List.of(),
            this.image.isBlank() ? List.of() : List.of(this.image), true);
    }
}
