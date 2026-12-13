package mchorse.bbs_mod.news;

/**
 * External download/page suggestion for a remote addon entry.
 */
public record AddonDownloadLink(AddonPlatform platform, String label, String url)
{
    public AddonDownloadLink
    {
        platform = platform == null ? AddonPlatform.WEBSITE : platform;
        label = label == null ? "" : label.trim();
        url = url == null ? "" : url.trim();
    }

    public String displayLabel()
    {
        return this.label.isEmpty() ? this.platform.displayName() : this.label;
    }
}
