package mchorse.bbs_mod.ui.dashboard.textures;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.textures.TextureHistory;
import mchorse.bbs_mod.textures.TextureProject;
import mchorse.bbs_mod.ui.textures.TextureFiles;
import mchorse.bbs_mod.utils.IOUtils;
import mchorse.bbs_mod.utils.PNGEncoder;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

/** PNG, native Value document, and Minecraft animation metadata are published together. */
public final class TextureProjectIO
{
    public static final String EXTENSION = ".bbs-texture.dat";

    private TextureProjectIO()
    {}

    public static TextureProject open(Link link, Pixels pixels, String layerName, boolean ignoreNative) throws IOException
    {
        TextureProject project = new TextureProject();
        int[] image = new int[pixels.width * pixels.height];

        for (int i = 0; i < image.length; i++)
        {
            image[i] = pixels.getColor(i % pixels.width, i / pixels.width).getARGBColor();
        }

        project.initialize(pixels.width, pixels.height, image, layerName);
        File png = TextureFiles.file(link);
        File sidecar = png == null ? null : new File(png.getPath() + EXTENSION);

        if (!ignoreNative && sidecar != null && sidecar.isFile())
        {
            TextureProject stored = new TextureProject();
            TextureHistory.restore(stored, Files.readAllBytes(sidecar.toPath()));

            if (!stored.pngHash.get().equals(hash(Files.readAllBytes(png.toPath()))))
            {
                throw new IOException("Texture PNG changed outside its layered project");
            }

            return stored;
        }

        MapType metadata = metadata(link);

        if (metadata.has("animation"))
        {
            MapType animation = metadata.getMap("animation");
            int size = Math.min(pixels.width, pixels.height);
            project.frameWidth.set(animation.getInt("width", size));
            project.frameHeight.set(animation.getInt("height", size));
            project.frameTime.set(Math.max(1, animation.getInt("frametime", 1)));
            int count = pixels.width / project.frameWidth.get() * (pixels.height / project.frameHeight.get());
            ListType frames = animation.getList("frames");
            int length = frames.size() == 0 ? count : frames.size();
            if (length < 1 || length > 4096)
            {
                throw new IOException("Too many texture animation frames");
            }
            int[] order = new int[length];
            int[] times = new int[order.length];

            for (int i = 0; i < order.length; i++)
            {
                BaseType frame = frames.size() == 0 ? null : frames.get(i);
                order[i] = frame == null ? i : frame.isMap() ? frame.asMap().getInt("index") : frame.asNumeric().intValue();
                times[i] = frame != null && frame.isMap() ? Math.max(1, frame.asMap().getInt("time", project.frameTime.get())) : project.frameTime.get();

                if (order[i] < 0 || order[i] >= count)
                {
                    throw new IOException("Invalid texture animation frame");
                }
            }

            project.frameOrder.set(order);
            project.frameTimes.set(times);
            project.animated.set(order.length > 0);
        }

        if (!project.valid())
        {
            throw new IOException("Invalid texture animation metadata");
        }
        return project;
    }

    public static void save(TextureEditSession session, Link origin, Link target) throws IOException
    {
        File png = BBSMod.getAssetsPath(target.path);
        byte[] image = new PNGEncoder().encode(session.pixels());
        String previousHash = session.project.pngHash.get();
        session.project.pngHash.set(hash(image));

        try
        {
            Map<File, byte[]> files = new LinkedHashMap<>();
            files.put(png, image);
            files.put(new File(png.getPath() + EXTENSION), TextureHistory.snapshot(session.project));
            MapType data = metadata(origin);

            if (session.project.animated.get())
            {
                MapType animation = data.getMap("animation");
                animation.putInt("width", session.project.frameWidth.get());
                animation.putInt("height", session.project.frameHeight.get());
                animation.putInt("frametime", session.project.frameTime.get());
                ListType frames = new ListType();

                for (int i = 0; i < session.project.frameOrder.get().length; i++)
                {
                    MapType frame = new MapType();
                    frame.putInt("index", session.project.frameOrder.get()[i]);
                    frame.putInt("time", session.project.frameTimes.get()[i]);
                    frames.add(frame);
                }

                animation.put("frames", frames);
                data.put("animation", animation);
            }
            else
            {
                data.remove("animation");
            }

            if (!data.keys().isEmpty() || new File(png.getPath() + ".mcmeta").exists())
            {
                files.put(new File(png.getPath() + ".mcmeta"), DataToString.toString(data, true).getBytes(StandardCharsets.UTF_8));
            }

            TextureFiles.writeBundle(files);
        }
        catch (IOException | RuntimeException e)
        {
            session.project.pngHash.set(previousHash);
            throw e;
        }
    }

    private static MapType metadata(Link link) throws IOException
    {
        try (InputStream stream = BBSMod.getProvider().getAsset(new Link(link.source, link.path + ".mcmeta")))
        {
            MapType map = DataToString.mapFromString(IOUtils.readText(stream));
            if (map == null)
            {
                throw new IOException("Invalid texture metadata");
            }
            return map;
        }
        catch (FileNotFoundException e)
        {
            return new MapType();
        }
    }

    private static String hash(byte[] bytes)
    {
        try
        {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new IllegalStateException(e);
        }
    }
}
