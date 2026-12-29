package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorParticles;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorValue;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ParticleForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import org.joml.Vector3d;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

/** Makes the particle effects of the spawners of a project, one for each kind of particle they have. */
public final class MineimatorSpawners
{
    static final String TYPE = "particles";
    private static final String EFFECTS = "particles/";
    private static final double PLACE = 0.02D;
    private static final double UNITS = 16D;
    private static final int MAX_FRAMES = 256;
    private static final int DEFAULT_SIZE = 8;

    private final MineimatorProject project;
    private final MineimatorAssets assets;
    private final Vector3d origin;

    /** @param origin where the center of the project is in the world, in blocks */
    MineimatorSpawners(MineimatorProject project, MineimatorAssets assets, Vector3d origin)
    {
        this.project = project;
        this.assets = assets;
        this.origin = origin;
    }

    /**
     * The effects of a spawner that is in no project.
     *
     * @return their names, inside of the folder of the effects
     */
    public static List<String> createEffects(MineimatorAssets assets, JsonObject template)
    {
        JsonObject spawner = MineimatorProjectReader.object(template, TYPE);
        MineimatorSpawners spawners = new MineimatorSpawners(null, assets, new Vector3d());
        List<String> effects = new ArrayList<>();

        for (JsonElement element : MineimatorProjectReader.array(spawner, MineimatorParticles.KINDS))
        {
            JsonObject kind = element.getAsJsonObject();
            String effect = MineimatorParticles.isPicture(kind) ? spawners.createEffect(null, spawner, kind) : null;

            if (effect != null)
            {
                effects.add(effect);
            }
        }

        return effects;
    }

    static boolean isSpawner(MineimatorNode node)
    {
        return node.timeline.is(TYPE);
    }

    /** @return {@code null} when none of its particles is a picture */
    MineimatorProp create(MineimatorNode node, JsonObject spawner)
    {
        ParticleForm first = null;
        List<MineimatorTrack<?>> tracks = new ArrayList<>();

        for (JsonElement element : MineimatorProjectReader.array(spawner, MineimatorParticles.KINDS))
        {
            JsonObject kind = element.getAsJsonObject();
            String effect = MineimatorParticles.isPicture(kind) ? this.createEffect(node, spawner, kind) : null;

            if (effect == null)
            {
                continue;
            }

            ParticleForm form = new ParticleForm();

            form.effect.set(effect);
            form.name.set(MineimatorProjectReader.string(kind, "name", ""));

            if (first == null)
            {
                first = form;
            }
            else
            {
                BodyPart part = new BodyPart("");

                part.setForm(form);
                first.parts.addBodyPart(part);
            }

            this.addTracks(tracks, node, spawner, kind, form);
        }

        return first == null ? null : new MineimatorProp(first, new Vector3d(), tracks);
    }

    private void addTracks(List<MineimatorTrack<?>> tracks, MineimatorNode node, JsonObject spawner, JsonObject kind, ParticleForm form)
    {
        if (MineimatorParticles.isBurst(spawner))
        {
            tracks.add(new MineimatorPulse(node, this.project, form.user1, () -> node.is(MineimatorValue.SPAWN) && !node.is(MineimatorValue.FREEZE)));
        }
        else
        {
            tracks.add(MineimatorRecorded.ofStep(node, form.user1, () -> node.is(MineimatorValue.SPAWN) ? 1D : 0D));
        }

        tracks.add(new MineimatorPulse(node, this.project, form.user2, () -> node.is(MineimatorValue.CLEAR)));
        tracks.add(new MineimatorRecorded<>(form.paused, MineimatorRecording.ofChoice(node), () -> new double[] {node.is(MineimatorValue.FREEZE) ? 1D : 0D}, (value) -> value[0] > 0D));

        ValueFloat[] axes = {form.user3, form.user4, form.user5};
        boolean orbit = MineimatorParticles.isOrbit(kind);

        for (int i = 0; i < axes.length; i++)
        {
            int axis = i;

            tracks.add(MineimatorRecorded.ofNumber(node, axes[i], PLACE, () -> this.getAttractor(node, orbit, axis)));
        }

        tracks.add(MineimatorRecorded.ofNumber(node, form.user6, PLACE, () -> node.getAttractor() == null ? 0D : node.get(MineimatorValue.FORCE)));
    }

    private double getAttractor(MineimatorNode node, boolean orbit, int axis)
    {
        Vector3d place = node.getAttractor();
        /* The height goes in the middle */
        int from = axis == 0 ? 0 : 3 - axis;

        if (place == null)
        {
            return 0D;
        }

        return orbit ? place.get(from) / UNITS + this.origin.get(axis) : (place.get(from) - node.getMatrix().getTranslation(new Vector3d()).get(from)) / UNITS;
    }

    private String createEffect(MineimatorNode node, JsonObject spawner, JsonObject kind)
    {
        try
        {
            MineimatorFiles files = this.assets.getFiles();
            MineimatorParticles.Strip strip = this.createStrip(kind);
            String name = files.createName(EFFECTS, MineimatorProjectReader.string(kind, "name", "particle"));

            files.write(EFFECTS + name + ".json", MineimatorParticles.create(spawner, kind, strip, node));

            return name;
        }
        catch (IOException exception)
        {
            return null;
        }
    }

    private MineimatorParticles.Strip createStrip(JsonObject kind) throws IOException
    {
        boolean sprite = MineimatorProjectReader.string(kind, "temp_type", "").equals("template");
        BufferedImage sheet = sprite ? null : this.assets.getPicture(MineimatorProjectReader.string(kind, "sprite_tex", ""));

        if (sheet == null)
        {
            /* The sheet that the program brings has the same frames as this one */
            List<BufferedImage> frames = this.getSprite(sprite ? MineimatorProjectReader.string(kind, "sprite_template", "generic") : "generic");

            return this.write(frames, frames.get(0).getWidth(), frames.get(0).getHeight(), 0);
        }

        int width = Math.max(1, Math.min(sheet.getWidth(), (int) MineimatorProjectReader.number(kind, "sprite_frame_width", DEFAULT_SIZE)));
        int height = Math.max(1, Math.min(sheet.getHeight(), (int) MineimatorProjectReader.number(kind, "sprite_frame_height", DEFAULT_SIZE)));
        int start = (int) MineimatorProjectReader.number(kind, "sprite_frame_start", 0D);
        int end = (int) MineimatorProjectReader.number(kind, "sprite_frame_end", 0D);
        int columns = Math.max(1, sheet.getWidth() / width);
        int first = Math.max(0, Math.min(start, end));
        List<BufferedImage> frames = new ArrayList<>();

        for (int i = first; i <= Math.max(start, end) && frames.size() < MAX_FRAMES; i++)
        {
            int x = i % columns * width;
            int y = i / columns * height;

            frames.add(y + height <= sheet.getHeight() ? sheet.getSubimage(x, y, width, height) : null);
        }

        return this.write(frames, width, height, first);
    }

    private MineimatorParticles.Strip write(List<BufferedImage> frames, int width, int height, int first) throws IOException
    {
        BufferedImage image = new BufferedImage(width * Math.max(1, frames.size()), height, BufferedImage.TYPE_INT_ARGB);

        for (int i = 0; i < frames.size(); i++)
        {
            if (frames.get(i) != null)
            {
                image.createGraphics().drawImage(frames.get(i), i * width, 0, width, height, null);
            }
        }

        String path = MineimatorAssets.TEXTURES + this.assets.getFiles().createName(MineimatorAssets.TEXTURES, "particle") + ".png";

        ImageIO.write(image, "png", this.assets.getFiles().create(path).toFile());

        return new MineimatorParticles.Strip("assets:" + path, width, height, first, Math.max(1, frames.size()));
    }

    /** The textures of a particle when only the game can say them. */
    private List<String> getGameSprite(String name)
    {
        String path = "particle/" + name;
        List<String> textures = new ArrayList<>();

        for (int i = 0; i < MAX_FRAMES && this.readSprite(path + "_" + i) != null; i++)
        {
            textures.add(path + "_" + i);
        }

        return textures.isEmpty() ? List.of(path) : textures;
    }

    private BufferedImage readSprite(String texture)
    {
        return this.assets.getMaps().read(new Link("minecraft", "textures/" + texture + ".png"));
    }

    /** The frames of a particle of the game. */
    private List<BufferedImage> getSprite(String name) throws IOException
    {
        List<BufferedImage> frames = new ArrayList<>();
        MineimatorInstallation installation = this.assets.getInstallation();

        for (String texture : installation == null ? this.getGameSprite(name) : installation.getParticle(name))
        {
            BufferedImage image = this.readSprite(texture);

            if (image != null)
            {
                frames.add(image);
            }
        }

        if (frames.isEmpty())
        {
            /* Without the files of Mine-imator, a white square */
            BufferedImage white = new BufferedImage(DEFAULT_SIZE, DEFAULT_SIZE, BufferedImage.TYPE_INT_ARGB);

            white.createGraphics().fillRect(0, 0, DEFAULT_SIZE, DEFAULT_SIZE);
            frames.add(white);
        }

        return frames;
    }
}
