import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.client.editor.FilmEditorApi;
import mchorse.bbs_mod.api.client.editor.ViewportCaptureApi;
import mchorse.bbs_mod.api.film.FilmEdits;
import mchorse.bbs_mod.camera.clips.misc.CurveClip;
import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.mcp.server.ClientThreadCall;
import mchorse.bbs_mod.mcp.server.FrameWaiter;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.ui.TransparentFormat;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.views.MatteCapture;
import mchorse.bbs_mod.ui.film.views.MatteWorld;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A film of its own, which goes through the modifiers that draw, the curves of the sky and the captures with no
 * background: one scene for each, so that the picture that changes says what is wrong.
 */
public class ParityStage
{
    private static final String FILM = "parity_stage";
    private static final int TICK = 10;
    private static final int DURATION = 20;
    private static final long SETTLE_MS = 500L;
    private static final int SETTLE_FRAMES = 15;
    private static final long CAPTURE_TIMEOUT_MS = 20_000L;
    private static final long VIDEO_TIMEOUT_MS = 60_000L;
    private static final double GROUND = -60D;

    private static final String[] FORMS = {
        "{id:\"bbs:model\",model:\"player/steve\"}",
        "{id:\"bbs:mob\",mobId:\"minecraft:zombie\"}",
        "{id:\"bbs:item\",item_stack:{id:\"minecraft:diamond_sword\",count:1,Count:1b},transform:{t:[0f,1f,0f],s:[1.5f,1.5f,1.5f],r:[0f,0f,0f]}}",
        "{id:\"bbs:block\",block_state:{Name:\"minecraft:oak_stairs\"}}",
        "{id:\"bbs:block\",block_state:{Name:\"minecraft:light_blue_stained_glass\"}}",
        "{id:\"bbs:billboard\",texture:\"assets:textures/error.png\",transform:{t:[0f,0.8f,0f],s:[1f,1f,1f],r:[0f,0f,0f]}}",
        "{id:\"bbs:extruded\",texture:\"assets:textures/error.png\",transform:{t:[0f,0.8f,0f],s:[1f,1f,1f],r:[0f,0.6f,0f]}}",
        "{id:\"bbs:label\",text:\"BBS\",transform:{t:[0f,1f,0f],s:[1.5f,1.5f,1.5f],r:[0f,0f,0f]}}",
        "{id:\"bbs:fluid\",mode:2,radius:0.6f,transform:{t:[0f,0.8f,0f],s:[1f,1f,1f],r:[0f,0f,0f]}}"
    };

    /** A name, the modifier and its values. With an M the forms move. */
    private static final String[][] MODIFIERS = {
        {"none", "", ""},
        {"outline_solid", "outline", "{color_r:1f,color_g:0.2f,color_b:0f,thickness:4f}"},
        {"outline_half", "outline", "{color_r:1f,color_g:0.2f,color_b:0f,color_a:0.4f,thickness:6f}"},
        {"outline_gradient", "outline", "{color_mode:\"gradient\",thickness:4f}"},
        {"outline_rainbow", "outline", "{rainbow:1b,thickness:4f}"},
        {"outline_cubes", "outline", "{color_r:0f,color_g:0.4f,color_b:1f,thickness:3f,per_cube:1f}"},
        {"geometry_solid", "outline_geometry", "{color_r:1f,color_g:0.2f,color_b:0f,width:1f}"},
        {"geometry_half", "outline_geometry", "{color_r:1f,color_g:0.2f,color_b:0f,color_a:0.4f,width:1.5f}"},
        {"geometry_faces", "outline_geometry", "{color_mode:\"faces\",width:1f,face_front_g:0f,face_left_r:0f,face_right_b:0f,face_top_g:0.5f}"},
        {"geometry_rainbow", "outline_geometry", "{color_mode:\"rainbow\",rainbow_gradient:1b,width:1f}"},
        {"geometry_gradient", "outline_geometry", "{color_mode:\"gradient\",width:1f}"},
        {"geometry_cubes", "outline_geometry", "{color_r:0f,color_g:0.4f,color_b:1f,width:0.5f,per_cube:1f}"},
        {"geometry_glow", "outline_geometry", "{color_r:0.2f,color_g:1f,color_b:0.2f,width:0.5f,glow:1f,glow_radius:8f}"},
        {"geometry_lit", "outline_geometry", "{color_r:1f,color_g:0.8f,color_b:0.2f,width:1f,luminous:0b}"},
        {"geometry_texture", "outline_geometry", "{texture_mode:\"texture\",width:1f}"},
        {"geometry_screen", "outline_geometry", "{color_r:0.5f,color_g:0f,color_b:0.5f,texture_mode:\"screen\",width:1f}"},
        {"tint", "color_tint", "{color_r:1f,color_g:0.3f,color_b:0.3f}"},
        {"alpha", "color_alpha", "{alpha:0.4f}"},
        {"glow", "color_glow", "{color_r:0.2f,color_g:0.6f,color_b:1f,intensity:1f,radius:8f}"},
        {"glow_halo", "color_glow", "{color_r:1f,color_g:0.6f,color_b:0.2f,intensity:1f,radius:8f,halo_only:1b}"},
        {"grade", "color_grade", "{brightness:0.1f,contrast:1.4f,hue:120f,saturation:1.5f}"},
        {"paint", "color_paint", "{color_r:0.2f,color_g:1f,color_b:0.2f,intensity:0.6f}"},
        {"glint", "enchant_glint", "{deterministic:1b,intensity:1f}"},
        {"bevel", "bevel", "{size:3f}"},
        {"trail M", "trail", "{}"},
        {"smear M", "smear_frames", "{amount:2f,copies:3}"},
        {"motion_lines M", "motion_lines", "{}"},
        {"leash", "leash", "{}"},
        {"wind", "wind", "{}"}
    };

    private static final String[] MOVING = {"smear", "motion_lines"};

    private static final String[] TRANSPARENT = {"none", "outline_solid", "outline_half", "geometry_solid", "geometry_half", "geometry_glow", "alpha", "glow", "glow_halo", "trail M"};

    /** A name, the time of the world, where the camera looks, and the curves with their values. */
    private static final String[][] SKIES = {
        {"day", "1000", "90", "-20"},
        {"night", "14000", "90", "-25"},
        {"sky_color", "1000", "90", "-20", "sky_color", "0xffff4020"},
        {"stars_color", "18000", "90", "-25", "stars_color", "0xffff2020"},
        {"sun_off", "1000", "90", "-20", "sun", "0"},
        {"sun_size", "1000", "90", "-20", "sun_size", "3"},
        {"sun_color", "1000", "90", "-20", "sun_color", "0xff20ff20"},
        {"sun_angle", "1000", "90", "-20", "sun_angle", "45", "sun_size", "2"},
        {"moon_off", "14000", "90", "-25", "moon", "0"},
        {"moon_size", "14000", "90", "-25", "moon_size", "3"},
        {"moon_color", "14000", "90", "-25", "moon_color", "0xffff4040"},
        {"moon_angle", "14000", "90", "-25", "moon_angle", "45"},
        {"moon_phase", "14000", "90", "-25", "moon_phase", "4"},
        {"picture_flat", "1000", "90", "-20", "sky_picture", "assets:textures/error.png", "sky_picture_shape", "1"},
        {"picture_sphere", "1000", "90", "-20", "sky_picture", "assets:textures/error.png", "sky_picture_shape", "2", "sky_picture_rotation", "30"},
        {"picture_box", "1000", "90", "-20", "sky_picture", "assets:textures/error.png", "sky_picture_shape", "3"},
        {"picture_unfolded", "1000", "90", "-20", "sky_picture", "assets:textures/error.png", "sky_picture_shape", "4"},
        {"clouds_height", "6000", "0", "-15", "clouds_height", "-30", "clouds_offset", "0"},
        {"clouds_color", "6000", "0", "-15", "clouds_height", "-30", "clouds_offset", "0", "clouds_color", "0xffff4040"},
        {"clouds_offset", "6000", "0", "-15", "clouds_height", "-30", "clouds_offset", "100"},
        {"clouds_off", "6000", "0", "-15", "clouds_height", "-30", "clouds", "0"},
        {"fog_color", "6000", "0", "0", "fog_color", "0xffff4040", "fog_distance", "40", "fog_size", "30"},
        {"fog_distance", "6000", "0", "0", "fog_distance", "30", "fog_size", "20"},
        {"sun_rotation", "1000", "90", "-20", "sun_rotation", "60"},
        {"brightness", "18000", "0", "0", "brightness", "1"},
        {"brightness_low", "18000", "0", "0", "brightness", "0"},
        {"chroma", "6000", "0", "0", "chroma_sky_enabled", "1", "chroma_sky_color", "0xff00ff00", "chroma_sky_terrain", "0"},
        {"chroma_terrain", "6000", "0", "0", "chroma_sky_enabled", "1", "chroma_sky_color", "0xff0000ff", "chroma_sky_terrain", "1"}
    };

    private final FrameWaiter frames;
    private final Path output;
    private final int size;
    private final ParityCapture world;
    private final List<String> only;
    private final List<String> failures = new ArrayList<>();

    public ParityStage(ParityCapture world, FrameWaiter frames, Path output, int size, List<String> only)
    {
        this.only = only;
        this.world = world;
        this.frames = frames;
        this.output = output;
        this.size = size;
    }

    public void run() throws Exception
    {
        ClientThreadCall.await(() -> FilmEditorApi.createFilm(FILM));
        Thread.sleep(2000L);

        for (String[] scene : MODIFIERS)
        {
            this.scene("modifier_" + clean(scene[0]), (name) ->
            {
                this.edit((film) -> this.fill(film, scene));
                this.capture(name, 6000);
            });
        }

        for (String[] scene : SKIES)
        {
            this.scene("sky_" + scene[0], (name) ->
            {
                this.edit((film) -> this.fillSky(film, scene));
                this.capture(name, Integer.parseInt(scene[1]));
            });
        }

        for (String id : TRANSPARENT)
        {
            this.scene("transparent_" + clean(id), (name) ->
            {
                this.edit((film) -> this.fill(film, find(id)));
                this.captureTransparent(name);
            });
        }

        for (boolean transparent : new boolean[] {true, false})
        {
            this.scene(transparent ? "video_transparent" : "video_plain", (name) ->
            {
                this.edit((film) -> this.fill(film, find("outline_half")));
                this.world.show(0, 6000);
                this.record(name, transparent);
            });
        }

        /* These follow the speed, and there is none while the film does not play */
        for (String id : MOVING)
        {
            this.scene("video_" + id, (name) ->
            {
                this.edit((film) -> this.fill(film, find(id + " M")));
                this.world.show(0, 6000);
                this.record(name, true);
            });
        }

        /* The editor does not leave a film with changes */
        ClientThreadCall.run(FilmEditorApi::save);
        Thread.sleep(1000L);

        if (!this.failures.isEmpty())
        {
            throw new IllegalStateException(String.join("; ", this.failures));
        }
    }

    private interface Scene
    {
        void take(String name) throws Exception;
    }

    /** One that fails is told at the end, after the others. */
    private void scene(String name, Scene scene) throws InterruptedException
    {
        if (!this.only.isEmpty() && !this.only.contains(name))
        {
            return;
        }

        try
        {
            scene.take(name);
        }
        catch (InterruptedException exception)
        {
            throw exception;
        }
        catch (Exception exception)
        {
            exception.printStackTrace();
            this.failures.add(name + ": " + exception.getMessage());
        }
    }

    private static String clean(String name)
    {
        return name.replace(" M", "");
    }

    private static String[] find(String name)
    {
        for (String[] scene : MODIFIERS)
        {
            if (scene[0].equals(name))
            {
                return scene;
            }
        }

        throw new IllegalArgumentException(name);
    }

    private interface Edit
    {
        void edit(Film film);
    }

    private void edit(Edit edit) throws InterruptedException
    {
        /* The editor still has things to do after an export, and takes no changes until then */
        this.until(() -> !panel().recorder.isExporting() && (panel().getUndoHandler() == null || !panel().getUndoHandler().isTaking()), VIDEO_TIMEOUT_MS, "The last export");
        ClientThreadCall.run(() -> FilmEditorApi.edit((film) ->
        {
            film.camera.fromData(new Clips("camera", film.camera.getFactory()).toData());

            for (Replay replay : new ArrayList<>(film.replays.getList()))
            {
                film.replays.remove(replay);
            }

            edit.edit(film);
        }));
    }

    private void camera(Film film, float x, float y, float z, float yaw, float pitch)
    {
        IdleClip clip = (IdleClip) FilmEdits.addClip(film.camera, "bbs:idle", 0, DURATION, 0, null);

        clip.position.set(new Position(x, y, z, yaw, pitch));
    }

    private void fill(Film film, String[] scene)
    {
        boolean moves = scene[0].endsWith(" M");
        double first = 3D - (FORMS.length - 1) * 0.8D;

        this.camera(film, 3F, -58.9F, -31.2F, 0F, 2F);

        for (int i = 0; i < FORMS.length; i++)
        {
            Form form = FormUtils.fromData(DataToString.mapFromString(FORMS[i]));

            if (!scene[1].isEmpty())
            {
                Modifier modifier = ModifierRegistry.INSTANCE.create(Link.bbs(scene[1]));
                MapType values = DataToString.mapFromString(scene[2]);

                if (modifier == null || ModifierRegistry.INSTANCE.get(Link.bbs(scene[1])) == null)
                {
                    throw new IllegalStateException("There is no modifier " + scene[1]);
                }

                for (Map.Entry<String, BaseType> entry : values)
                {
                    if (modifier.get(entry.getKey()) == null)
                    {
                        throw new IllegalStateException(scene[1] + " has no " + entry.getKey());
                    }
                }

                modifier.fromData(values);
                form.modifiers.addModifier(modifier);
            }

            Replay replay = film.replays.addReplay();
            double x = first + i * 1.6D;

            replay.form.set(form);
            replay.keyframes.x.insert(0F, x);
            replay.keyframes.y.insert(0F, GROUND);
            replay.keyframes.z.insert(0F, -37D);

            if (moves)
            {
                /* Fast enough for what only shows from some speed on */
                replay.keyframes.y.insert(0F, GROUND - 5D);
                replay.keyframes.y.insert(DURATION, GROUND + 7D);
            }
        }
    }

    private void fillSky(Film film, String[] scene)
    {
        this.camera(film, 3F, -58F, -27F, Float.parseFloat(scene[2]), Float.parseFloat(scene[3]));

        CurveClip clip = (CurveClip) FilmEdits.addClip(film.camera, "bbs:curve", 0, DURATION, 1, null);

        for (int i = 4; i < scene.length; i += 2)
        {
            this.curve(clip, scene[i], scene[i + 1]);
        }

        Replay replay = film.replays.addReplay();

        replay.form.set(FormUtils.fromData(DataToString.mapFromString(FORMS[0])));
        replay.keyframes.x.insert(0F, 3D);
        replay.keyframes.y.insert(0F, GROUND);
        replay.keyframes.z.insert(0F, -32D);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void curve(CurveClip clip, String id, String value)
    {
        IKeyframeFactory factory = CurveClip.getFactory(id);
        KeyframeChannel channel = clip.channels.addChannel(id, factory);
        Object object;

        if (factory == KeyframeFactories.COLOR)
        {
            object = Color.rgba(Integer.parseUnsignedInt(value.substring(2), 16));
        }
        else if (factory == KeyframeFactories.BOOLEAN)
        {
            object = value.equals("1");
        }
        else if (factory == KeyframeFactories.LINK)
        {
            object = Link.create(value);
        }
        else
        {
            object = Double.parseDouble(value);
        }

        channel.insert(0F, object);
    }

    private void capture(String name, int time) throws InterruptedException, IOException
    {
        this.world.show(TICK, time);
        Thread.sleep(SETTLE_MS);

        for (int pass = 0; pass < ParityCapture.PASSES; pass++)
        {
            this.frames.await(SETTLE_FRAMES);
            this.write(name, pass, ClientThreadCall.await(() -> ViewportCaptureApi.capture(this.size)));
        }
    }

    private Path file(String name, int pass) throws IOException
    {
        Path file = this.output.resolve("stage").resolve(name + "-" + pass + ".png");

        Files.createDirectories(file.getParent());

        return file;
    }

    private void write(String name, int pass, byte[] png) throws IOException
    {
        Files.write(this.file(name, pass), png);
    }

    private static UIFilmPanel panel()
    {
        return ((UIDashboard) UIScreen.getCurrentMenu()).getPanel(UIFilmPanel.class);
    }

    /* With no background: as the button of the editor does it, which opens a window at the end */

    private void setVideo(boolean transparent)
    {
        BBSSettings.videoSettings.width.set(960);
        BBSSettings.videoSettings.height.set(540);
        BBSSettings.videoSettings.frameRate.set(20);
        BBSSettings.videoSettings.motionBlur.set(0);
        BBSSettings.videoSettings.audio.set(false);
        BBSSettings.videoSettings.gameAudio.set(false);
        BBSSettings.videoSettings.openFolderAfterExport.set(false);
        BBSSettings.videoSettings.playSoundAfterExport.set(false);
        BBSSettings.videoSettings.transparent.set(transparent);
        BBSSettings.videoSettings.transparentFormat.set(TransparentFormat.PNG.ordinal());
    }

    private void captureTransparent(String name) throws Exception
    {
        this.world.show(TICK, 6000);
        Thread.sleep(SETTLE_MS);

        for (int pass = 0; pass < ParityCapture.PASSES; pass++)
        {
            File file = this.file(name, pass).toFile();
            AtomicReference<String> state = new AtomicReference<>("");

            ClientThreadCall.run(() ->
            {
                this.setVideo(true);
                BBSModClient.getVideoRecorder().getMatte().open(MatteWorld.of(BBSSettings.videoSettings), false);
                this.nextFrame(file, state);
            });

            this.until(() -> !state.get().isEmpty() && (!state.get().equals("saved") || file.length() > 0L), CAPTURE_TIMEOUT_MS, name);
            /* The picture is written in another thread */
            Thread.sleep(400L);

            if (!state.get().equals("saved"))
            {
                throw new IllegalStateException(name + ": " + state.get());
            }
        }
    }

    private void nextFrame(File file, AtomicReference<String> state)
    {
        UIFilmPanel.applyExportSizeToBBS();
        BBSRendering.scheduleAfterNextExportFrame(() ->
        {
            MatteCapture matte = BBSModClient.getVideoRecorder().getMatte();

            if (matte.hasFailed())
            {
                state.set("the capture failed");
            }
            else if (!matte.isReady() || !this.hasSize(matte.getTexture()))
            {
                this.nextFrame(file, state);

                return;
            }
            else
            {
                BBSModClient.getScreenshotRecorder().takeScreenshot(file, matte.getTexture().id, BBSRendering.getVideoWidth(), BBSRendering.getVideoHeight());
                state.set("saved");
            }

            matte.close();
            panel().restorePreviewSize();
        });
    }

    private boolean hasSize(Texture texture)
    {
        return texture != null && texture.width == BBSRendering.getVideoWidth() && texture.height == BBSRendering.getVideoHeight();
    }

    private void record(String name, boolean transparent) throws Exception
    {
        Path folder = this.output.resolve(name);

        Files.createDirectories(folder);
        ClientThreadCall.run(() ->
        {
            this.setVideo(transparent);
            BBSSettings.videoSettings.path.set(folder.toString());
            UIFilmPanel.applyExportSizeToBBS();
            BBSRendering.scheduleAfterNextExportFrame(() -> panel().recorder.startRecording(DURATION, BBSRendering.getTexture().id, BBSRendering.getVideoWidth(), BBSRendering.getVideoHeight()));
        });
        Thread.sleep(2000L);
        this.until(() -> !panel().recorder.isExporting() && !BBSModClient.getVideoRecorder().isFinalizing(), VIDEO_TIMEOUT_MS, name);
        ClientThreadCall.run(() -> panel().restorePreviewSize());
    }

    private interface Check
    {
        boolean check();
    }

    private void until(Check check, long timeout, String name) throws InterruptedException
    {
        long end = System.currentTimeMillis() + timeout;

        while (!check.check())
        {
            if (System.currentTimeMillis() > end)
            {
                throw new IllegalStateException(name + " did not end");
            }

            Thread.sleep(50L);
        }
    }
}
