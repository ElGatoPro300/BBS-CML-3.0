package mchorse.bbs_mod.settings.values.ui;

/** How much of the picture and the sound an exported video keeps, against the size of its file. */
public enum VideoQuality
{
    LIGHT(23, 128), BALANCED(18, 192), HIGH(14, 256);

    /** Constant rate factor of the encoder: the lower, the better. */
    public final int crf;
    /** As the encoder takes it, like 192k. */
    public final String audioBitrate;

    private VideoQuality(int crf, int audioKbps)
    {
        this.crf = crf;
        this.audioBitrate = audioKbps + "k";
    }
}
