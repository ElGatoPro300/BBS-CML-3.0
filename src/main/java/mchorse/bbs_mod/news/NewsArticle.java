package mchorse.bbs_mod.news;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;

/** Detached publication data; remote editorial text is preserved as imported data. */
public record NewsArticle(String id, LocalDate date, String title, String summary,
    String body, List<String> tags, List<String> images, boolean featured)
{
    public NewsArticle
    {
        tags = List.copyOf(tags);
        images = List.copyOf(images);
    }

    public String dateLabel(String language)
    {
        if (this.date == null)
        {
            return "";
        }

        Locale locale = Locale.forLanguageTag(language.replace('_', '-'));

        return this.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale));
    }
}
