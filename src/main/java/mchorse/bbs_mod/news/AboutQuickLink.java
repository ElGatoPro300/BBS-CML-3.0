package mchorse.bbs_mod.news;

/** Quick action link shown in the About header. */
public record AboutQuickLink(String id, String label, String url)
{
    public AboutQuickLink
    {
        id = id == null ? "" : id.trim();
        label = label == null ? "" : label.trim();
        url = url == null ? "" : url.trim();
    }

    public boolean hasUrl()
    {
        return !this.url.isEmpty() && !"...".equals(this.url);
    }
}
