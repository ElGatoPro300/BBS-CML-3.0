package mchorse.bbs_mod.settings.values.ui;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

import java.util.List;

public class ValueVideoSettings extends ValueGroup
{
    public static final String DEFAULT_FFMPEG_ARGUMENTS = "-f rawvideo -pix_fmt bgr24 -s %WIDTH%x%HEIGHT% -r %FPS% -i - -vf %FILTERS%,scale=out_color_matrix=bt709:out_range=tv:flags=bicubic+accurate_rnd+full_chroma_int,format=yuv420p -c:v libx264 -preset veryfast -crf %CRF% -pix_fmt yuv420p -colorspace bt709 -color_primaries bt709 -color_trc bt709 -color_range tv %NAME%.mp4";
    public static final String DEFAULT_AUDIO_FFMPEG_ARGUMENTS = "-f rawvideo -pix_fmt bgr24 -s %WIDTH%x%HEIGHT% -r %FPS% -i - -i %AUDIO_TRACK% -vf %FILTERS%,scale=out_color_matrix=bt709:out_range=tv:flags=bicubic+accurate_rnd+full_chroma_int,format=yuv420p -c:v libx264 -preset veryfast -crf %CRF% -pix_fmt yuv420p -colorspace bt709 -color_primaries bt709 -color_trc bt709 -color_range tv -c:a aac -b:a %AUDIO_BITRATE% -shortest %NAME%.mp4";

    /** Players read HD videos as BT.709; without this the encoder uses BT.601 and the colors shift. */
    private static final String COLOR_FILTER = ",scale=out_color_matrix=bt709:out_range=tv:flags=bicubic+accurate_rnd+full_chroma_int,format=yuv420p";
    private static final String COLOR_TAGS = " -colorspace bt709 -color_primaries bt709 -color_trc bt709 -color_range tv";
    private static final String ENCODING = "-preset veryfast -crf 18";
    /** What the defaults had before: it made the files twice as big. */
    private static final String OLD_ENCODING = "-preset ultrafast -tune zerolatency -qp 18";

    public final ValueString arguments = new ValueString("arguments", DEFAULT_FFMPEG_ARGUMENTS);
    public final ValueString argumentsAudio = new ValueString("arguments_audio", DEFAULT_AUDIO_FFMPEG_ARGUMENTS);
    public final ValueBoolean gameAudio = new ValueBoolean("game_audio", false);
    public final ValueBoolean audio = new ValueBoolean("audio", false);
    public final ValueInt quality = new ValueInt("quality", VideoQuality.BALANCED.ordinal(), 0, VideoQuality.values().length - 1);
    public final ValueInt width = new ValueInt("width", 1280, 2, 8096);
    public final ValueInt height = new ValueInt("height", 720, 2, 8096);
    /** The width is the one of the video, which is always twice as wide as it is high. */
    public final ValueBoolean panorama = new ValueBoolean("panorama", false);
    /** No background. It is not used with a 360° video. */
    public final ValueBoolean transparent = new ValueBoolean("transparent", false);
    public final ValueInt transparentFormat = new ValueInt("transparent_format", TransparentFormat.MOV.ordinal(), 0, TransparentFormat.values().length - 1);
    /** Only the sky is left out. */
    public final ValueBoolean transparentTerrain = new ValueBoolean("transparent_terrain", false);
    /** What else stays of the world in a transparent video. What is of the film always does. */
    public final ValueBoolean transparentEntities = new ValueBoolean("transparent_entities", false);
    public final ValueBoolean transparentPlayers = new ValueBoolean("transparent_players", false);
    public final ValueBoolean transparentParticles = new ValueBoolean("transparent_particles", false);
    public final ValueBoolean transparentModelBlocks = new ValueBoolean("transparent_model_blocks", false);
    public final ValueInt frameRate = new ValueInt("frameRate", 60, 10, 1000);
    public final ValueInt motionBlur = new ValueInt("motionBlur", 0, 0, 6);
    public final ValueInt heldFrames = new ValueInt("heldFrames", 1, 1, 1000);
    public final ValueFloat delay = new ValueFloat("delay", 0.5F, 0F, 30F);
    public final ValueString path = new ValueString("exportPath", "");
    public final ValueBoolean openFolderAfterExport = new ValueBoolean("openFolderAfterExport", false);
    public final ValueBoolean playSoundAfterExport = new ValueBoolean("playSoundAfterExport", true);

    public ValueVideoSettings(String id)
    {
        super(id);

        this.add(this.arguments);
        this.add(this.argumentsAudio);
        this.add(this.audio);
        this.add(this.gameAudio);
        this.add(this.quality);
        this.add(this.width);
        this.add(this.height);
        this.add(this.panorama);
        this.add(this.transparent);
        this.add(this.transparentFormat);
        this.add(this.transparentTerrain);
        this.add(this.transparentEntities);
        this.add(this.transparentPlayers);
        this.add(this.transparentParticles);
        this.add(this.transparentModelBlocks);
        this.add(this.frameRate);
        this.add(this.motionBlur);
        this.add(this.heldFrames);
        this.add(this.delay);
        this.add(this.path);
        this.add(this.openFolderAfterExport);
        this.add(this.playSoundAfterExport);
    }

    public VideoQuality getQuality()
    {
        return VideoQuality.values()[this.quality.get()];
    }

    /** @return {@code null} for a video with its background */
    public TransparentFormat getTransparentFormat()
    {
        return this.transparent.get() && !this.panorama.get() ? TransparentFormat.values()[this.transparentFormat.get()] : null;
    }

    @Override
    public void fromData(BaseType data)
    {
        super.fromData(data);

        this.updateOldDefault(this.arguments, DEFAULT_FFMPEG_ARGUMENTS);
        this.updateOldDefault(this.argumentsAudio, DEFAULT_AUDIO_FFMPEG_ARGUMENTS);
    }

    /** The settings file keeps the defaults too, so the old ones are replaced; arguments that the user changed stay. */
    private void updateOldDefault(ValueString value, String defaultValue)
    {
        String withoutQuality = defaultValue.replace("%CRF%", "18").replace("%AUDIO_BITRATE%", "128k");
        String withoutColor = withoutQuality.replace(COLOR_FILTER, "").replace(COLOR_TAGS, "");

        if (List.of(withoutQuality, withoutColor, withoutColor.replace(ENCODING, OLD_ENCODING)).contains(value.get()))
        {
            value.setDirect(defaultValue);
        }
    }
}
