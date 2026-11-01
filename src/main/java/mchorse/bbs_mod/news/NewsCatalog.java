package mchorse.bbs_mod.news;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Validates the existing CML-NEWS format without depending on the client. */
public final class NewsCatalog
{
    public static List<NewsArticle> parse(String json)
    {
        JsonArray array = JsonParser.parseString(json).getAsJsonArray();
        Map<String, NewsArticle> entries = new LinkedHashMap<>();

        if (array.size() > 500)
        {
            throw new IllegalArgumentException("News feed exceeds entry limit");
        }

        for (JsonElement element : array)
        {
            try
            {
                JsonObject object = element.getAsJsonObject();
                String id = text(object, "id");
                String title = text(object, "title");

                if (id.isBlank() || title.isBlank())
                {
                    continue;
                }

                entries.put(id, new NewsArticle(id, LocalDate.parse(text(object, "date")), title,
                    text(object, "summary"), text(object, "body"), strings(object, "tags"),
                    strings(object, "images"), object.has("featured") && object.get("featured").getAsBoolean()));
            }
            catch (RuntimeException exception)
            {
                /* An invalid publication must not hide the rest of the feed. */
            }
        }

        if (!array.isEmpty() && entries.isEmpty())
        {
            throw new IllegalArgumentException("News feed contains no valid publications");
        }

        return ordered(entries);
    }

    public static List<NewsArticle> merge(List<NewsArticle> base, List<NewsArticle> localized)
    {
        Map<String, NewsArticle> entries = new LinkedHashMap<>();

        for (NewsArticle article : base)
        {
            entries.put(article.id(), article);
        }

        for (NewsArticle article : localized)
        {
            entries.put(article.id(), article);
        }

        return ordered(entries);
    }

    private static List<NewsArticle> ordered(Map<String, NewsArticle> entries)
    {
        return entries.values().stream().sorted(Comparator.comparing(NewsArticle::featured).reversed()
            .thenComparing(NewsArticle::date, Comparator.reverseOrder()).thenComparing(NewsArticle::id)).toList();
    }

    private static String text(JsonObject object, String key)
    {
        JsonElement value = object.get(key);

        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }

    private static List<String> strings(JsonObject object, String key)
    {
        List<String> values = new ArrayList<>();

        if (object.has(key) && object.get(key).isJsonArray())
        {
            for (JsonElement element : object.getAsJsonArray(key))
            {
                if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString())
                {
                    String value = element.getAsString();

                    if (!value.isBlank() && !values.contains(value) && values.size() < 16)
                    {
                        values.add(value);
                    }
                }
            }
        }

        return values;
    }

    private NewsCatalog()
    {}
}
