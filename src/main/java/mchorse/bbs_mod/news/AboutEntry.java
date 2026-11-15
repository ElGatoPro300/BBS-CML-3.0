package mchorse.bbs_mod.news;

/** Single contributor or community banner entry for the About panel. */
public record AboutEntry(String name, String link, String banner, String role)
{
    public AboutEntry
    {
        name = name == null ? "" : name.trim();
        link = link == null ? "" : link.trim();
        banner = banner == null ? "" : banner.trim();
        role = role == null ? "" : role.trim();
    }

    public boolean hasLink()
    {
        return !this.link.isEmpty() && !"...".equals(this.link);
    }

    public boolean hasBanner()
    {
        return !this.banner.isEmpty();
    }

    public boolean hasRole()
    {
        return !this.role.isEmpty();
    }
}
