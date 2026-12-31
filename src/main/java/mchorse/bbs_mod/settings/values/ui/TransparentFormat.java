package mchorse.bbs_mod.settings.values.ui;

/** The files that can keep a video with no background, with what the encoder needs for each one. */
public enum TransparentFormat
{
    /** ProRes 4444, for editing: the largest one. */
    MOV("%NAME%.mov", ",format=yuva444p10le", "-c:v prores_ks -profile:v 4444 -alpha_bits 16 -vendor apl0", "-c:a pcm_s16le"),
    /** VP9, for the web and for programs that show a video over something. */
    WEBM("%NAME%.webm", ",format=yuva420p", "-c:v libvpx-vp9 -crf %CRF_VP9% -b:v 0 -deadline good -cpu-used 4 -row-mt 1 -auto-alt-ref 0", "-c:a libopus -b:a %AUDIO_BITRATE%"),
    /** An image for each frame in a folder, with the sound beside them. */
    PNG("%NAME%/%NAME%_%05d.png", "", "-c:v png", "-c:a pcm_s16le");

    /** What goes before the frames are mixed: their color has to be multiplied by their alpha, and stay with it. */
    public static final String MIX_BEGIN = ",format=gbrap";
    /** Divides the color of the mixed frames by their alpha. The filter that does only that is undone by the newest versions of FFmpeg. */
    public static final String MIX_END = ",split=3[mixed][alpha][opacity];[alpha]alphaextract,format=gbrp[divisor];[mixed]format=gbrp[color];"
        + "[color][divisor]blend=all_mode=divide[straight];[opacity]alphaextract[mask];[straight][mask]alphamerge";

    private static final String INPUT = "-f rawvideo -pix_fmt bgra -s %WIDTH%x%HEIGHT% -r %FPS% -i -";
    private static final String COLOR = ",scale=out_color_matrix=bt709:out_range=tv:flags=bicubic+accurate_rnd+full_chroma_int";
    private static final String COLOR_TAGS = " -colorspace bt709 -color_primaries bt709 -color_trc bt709 -color_range tv";
    /** The scale of VP9 is longer than the one of H.264. */
    private static final int VP9_CRF = 8;

    private final String file;
    private final String pixels;
    private final String codec;
    private final String audioCodec;

    private TransparentFormat(String file, String pixels, String codec, String audioCodec)
    {
        this.file = file;
        this.pixels = pixels;
        this.codec = codec;
        this.audioCodec = audioCodec;
    }

    /** @param audio whether the sound of the film is in %AUDIO_TRACK% */
    public String getArguments(boolean audio, VideoQuality quality)
    {
        String codec = this.codec.replace("%CRF_VP9%", String.valueOf(quality.crf + VP9_CRF));

        if (this == PNG)
        {
            String images = " -vf %FILTERS%,format=rgba " + codec + " " + this.file;

            return audio ? INPUT + " -i %AUDIO_TRACK% -map 1:a " + this.audioCodec + " %NAME%/%NAME%.wav -map 0:v" + images : INPUT + images;
        }

        String video = " -vf %FILTERS%" + COLOR + this.pixels + " " + codec + COLOR_TAGS;

        return INPUT + (audio ? " -i %AUDIO_TRACK%" : "") + video + (audio ? " " + this.audioCodec + " -shortest " : " ") + this.file;
    }
}
