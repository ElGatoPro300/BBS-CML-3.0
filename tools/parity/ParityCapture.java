import mchorse.bbs_mod.api.AddonContext;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.client.editor.FilmEditorApi;
import mchorse.bbs_mod.api.client.editor.ViewportCaptureApi;
import mchorse.bbs_mod.mcp.server.ClientThreadCall;
import mchorse.bbs_mod.mcp.server.FrameWaiter;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Opens the films that {@code bbs-tools parity images} asks for, saves a picture of each tick and closes the game. */
public class ParityCapture implements BBSAddonMod
{
    private static final long WORLD_TIMEOUT_MS = 240_000L;
    private static final long OPEN_MS = 6_000L;
    private static final long WARM_MS = 1_200L;
    private static final int SETTLE_FRAMES = 20;
    private static final int NOON = 6000;
    /** What is not the same in both is random, and not of the version */
    static final int PASSES = 2;

    private final FrameWaiter frames = new FrameWaiter();

    /** It is not in the same place in every version. */
    private static Screen currentScreen()
    {
        Minecraft client = Minecraft.getInstance();

        try
        {
            return (Screen) Minecraft.class.getField("screen").get(client);
        }
        catch (ReflectiveOperationException exception)
        {
            /* Since 26.2 */
        }

        try
        {
            return client.gui == null ? null : (Screen) client.gui.getClass().getMethod("screen").invoke(client.gui);
        }
        catch (ReflectiveOperationException exception)
        {
            throw new IllegalStateException(exception);
        }
    }

    @Override
    public void initialize(AddonContext context)
    {
        this.frames.register();

        Thread thread = new Thread(this::run, "BBS parity capture");

        thread.setDaemon(true);
        thread.start();
    }

    private void run()
    {
        Path output = null;

        try
        {
            Path job = FabricLoader.getInstance().getGameDir().resolve("parity.json");
            JsonObject options = JsonParser.parseString(Files.readString(job, StandardCharsets.UTF_8)).getAsJsonObject();

            output = Path.of(options.get("output").getAsString());
            this.waitForWorld();

            if (options.get("stage").getAsBoolean())
            {
                List<String> scenes = new ArrayList<>();

                options.getAsJsonArray("scenes").forEach((scene) -> scenes.add(scene.getAsString()));
                new ParityStage(this, this.frames, output, options.get("size").getAsInt(), scenes).run();
            }

            for (JsonElement film : options.getAsJsonArray("films"))
            {
                this.capture(film.getAsString(), options.getAsJsonArray("ticks"), options.get("size").getAsInt(), output);
            }
        }
        catch (Throwable error)
        {
            this.report(output, error);
        }

        Minecraft.getInstance().execute(Minecraft.getInstance()::stop);
    }

    private void waitForWorld() throws InterruptedException
    {
        long end = System.currentTimeMillis() + WORLD_TIMEOUT_MS;

        while (Minecraft.getInstance() == null || Minecraft.getInstance().level == null || Minecraft.getInstance().player == null)
        {
            if (System.currentTimeMillis() > end)
            {
                throw new IllegalStateException("The world did not open. The screen of the game: " + currentScreen());
            }

            Thread.sleep(200L);

            if (Minecraft.getInstance() != null && currentScreen() instanceof ConfirmScreen screen)
            {
                /* Any other question is not for the tool to answer, and nobody else will: what it says is what has to be read */
                if (!screen.getTitle().equals(Component.translatable("upgradeWorld.done")))
                {
                    throw new IllegalStateException("The game asks something before it opens the world: " + screen.getNarrationMessage().getString());
                }

                ClientThreadCall.run(this::joinUpgraded);
            }

            if (Minecraft.getInstance() != null && currentScreen() instanceof BackupConfirmScreen)
            {
                ClientThreadCall.run(this::acceptUpgrade);
            }
        }

        Thread.sleep(OPEN_MS);
    }

    /** A newer game asks before it changes an older world, and this one is only a copy. */
    private void acceptUpgrade()
    {
        Button last = null;

        if (!(currentScreen() instanceof BackupConfirmScreen screen))
        {
            return;
        }

        for (GuiEventListener child : screen.children())
        {
            if (child instanceof Button button && !button.getMessage().equals(CommonComponents.GUI_CANCEL))
            {
                last = button;
            }
        }

        try
        {
            /* How it is pressed is not the same in every version */
            Field press = Button.class.getDeclaredField("onPress");

            press.setAccessible(true);
            ((Button.OnPress) press.get(last)).onPress(last);
        }
        catch (ReflectiveOperationException exception)
        {
            throw new IllegalStateException(exception);
        }
    }

    /** When the change of the world takes long, the game asks again before it enters it. */
    private void joinUpgraded()
    {
        if (!(currentScreen() instanceof ConfirmScreen screen))
        {
            return;
        }

        try
        {
            Field callback = ConfirmScreen.class.getDeclaredField("callback");

            callback.setAccessible(true);
            ((BooleanConsumer) callback.get(screen)).accept(true);
        }
        catch (ReflectiveOperationException exception)
        {
            throw new IllegalStateException(exception);
        }
    }

    private void capture(String film, JsonArray ticks, int size, Path output) throws InterruptedException, IOException
    {
        ClientThreadCall.await(() -> FilmEditorApi.openFilm(film));
        Thread.sleep(OPEN_MS);

        /* Once to load the chunks, the models and the textures of every place */
        for (JsonElement tick : ticks)
        {
            this.show(tick.getAsInt(), NOON);
            Thread.sleep(WARM_MS);
        }

        for (int pass = 0; pass < PASSES; pass++)
        {
            for (JsonElement tick : ticks)
            {
                this.show(tick.getAsInt(), NOON);

                byte[] png = ClientThreadCall.await(() -> ViewportCaptureApi.capture(size));
                Path file = output.resolve(film).resolve(tick.getAsInt() + "-" + pass + ".png");

                Files.createDirectories(file.getParent());
                Files.write(file, png);
            }
        }
    }

    void show(int tick, int time) throws InterruptedException
    {
        this.command("time set " + time);
        this.command("weather clear");
        this.clearMobs();
        ClientThreadCall.run(() -> FilmEditorApi.setTick(tick));
        this.frames.await(SETTLE_FRAMES);
    }

    /** So that the world is the same in every version, whatever goes on in it. */
    private void command(String command)
    {
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();

        if (server != null)
        {
            server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command));
        }
    }

    /** The world is a copy, and its animals walk as they want. */
    private void clearMobs()
    {
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();

        if (server == null)
        {
            return;
        }

        server.execute(() ->
        {
            List<Entity> mobs = new ArrayList<>();

            for (ServerLevel level : server.getAllLevels())
            {
                for (Entity entity : level.getAllEntities())
                {
                    if (entity instanceof Mob)
                    {
                        mobs.add(entity);
                    }
                }
            }

            mobs.forEach(Entity::discard);
        });
    }

    private void report(Path output, Throwable error)
    {
        StringWriter text = new StringWriter();

        error.printStackTrace(new PrintWriter(text));
        System.err.println(text);

        if (output == null)
        {
            return;
        }

        try
        {
            Files.createDirectories(output);
            Files.writeString(output.resolve("error.txt"), text.toString(), StandardCharsets.UTF_8);
        }
        catch (IOException exception)
        {
            exception.printStackTrace();
        }
    }
}
