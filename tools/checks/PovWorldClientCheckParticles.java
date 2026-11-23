import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.CameraWorkCameraController;
import mchorse.bbs_mod.client.hud.PovViewParticleRenderer;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.pov.PovClientParticles;
import mchorse.bbs_mod.film.pov.PovParticlePlayback;
import mchorse.bbs_mod.film.pov.PovParticleRuntime;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.actions.PovParticleClip;
import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.forms.particles.VanillaParticleEmitter;
import mchorse.bbs_mod.forms.particles.VanillaParticleScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import org.joml.Matrix3f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import org.lwjgl.opengl.GL11;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;

/** Real spawn hook, seeded native simulation and native world/camera particle passes. */
public final class PovWorldClientCheckParticles
{
    private PovParticleClip world;
    private PovParticleClip view;
    private int stage = -1;
    private int started;
    private boolean iris;

    private static Field field(Class<?> type, String name) throws Exception
    {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    public static String state(List<Particle> particles) throws Exception
    {
        StringBuilder result = new StringBuilder();
        for (Particle particle : particles)
        {
            result.append(particle.getClass().getName());
            for (String name : List.of("x", "y", "z", "prevPosX", "prevPosY", "prevPosZ", "velocityX", "velocityY", "velocityZ", "age", "maxAge", "red", "green", "blue", "alpha", "angle"))
            {
                result.append('/').append(field(Particle.class, name).get(particle));
            }
        }
        return result.toString();
    }

    private static PovParticleClip clip(String settings, String space)
    {
        PovParticleClip clip = new PovParticleClip();
        clip.space.set(space);
        clip.duration.set(1000);
        clip.settings.insert(0F, settings);
        clip.seed.set(123);
        clip.count.insert(0F, 8);
        clip.frequency.insert(0F, 3);
        clip.lifetime.insert(0F, 60);
        clip.spread.insert(0F, new Vector3f(0.3F, 0.3F, 0.1F));
        clip.collision.set(false);
        return clip;
    }

    public void prepare(Replay target) throws Exception
    {
        this.capture();
        this.simulation();
        PovWorldClientCheckItemParticles.verify();
        PovWorldClientCheckMovingParticles.verify(false);
        this.world = clip("{\"particle\":\"minecraft:dust\",\"args\":\"{\\\"color\\\":[1.0,0.2,0.1],\\\"scale\\\":1.0}\"}", "world");
        this.view = clip("{\"particle\":\"minecraft:crit\",\"args\":\"\"}", "view");
        this.world.enabled.set(false);
        this.view.enabled.set(false);
        this.world.layer.set(target.pov.actions.findFreeLayer(this.world));
        target.pov.actions.addClip(this.world);
        this.view.layer.set(target.pov.actions.findFreeLayer(this.view));
        target.pov.actions.addClip(this.view);
    }

    @SuppressWarnings("unchecked")
    private void capture() throws Exception
    {
        MinecraftClient client = MinecraftClient.getInstance();
        Films films = BBSModClient.getFilms();
        Field recorderField = field(Films.class, "recorder");
        Object saved = recorderField.get(films);
        Queue<Particle> queue = (Queue<Particle>) field(ParticleManager.class, "newParticles").get(client.particleManager);
        List<Particle> pending = new ArrayList<>(queue);
        Film film = new Film();
        Replay replay = film.replays.addReplay();
        replay.pov.enabled.set(true);
        replay.pov.recordChat.set(false);
        replay.pov.recordMenus.set(false);
        replay.pov.recordToasts.set(false);
        replay.pov.recordGuis.set(false);
        replay.pov.recordScreenEffects.set(false);
        Recorder recorder = new Recorder(film, null, 0, 0);
        recorder.countdown = 0;
        try
        {
            recorderField.set(films, recorder);
            recorder.pov.capture(0);
            Vec3d position = client.player.getPos().add(0D, 1D, 0D);
            DustParticleEffect effect = new DustParticleEffect(new Vector3f(1F, 0F, 0F), 1F);
            client.particleManager.addParticle(effect, position.x - 0.1D, position.y, position.z, 0D, 0.1D, 0D);
            client.particleManager.addParticle(effect, position.x + 0.1D, position.y, position.z, 0D, 0.1D, 0D);
            client.particleManager.addParticle(effect, position.x + 20D, position.y, position.z, 0D, 0.1D, 0D);
            try (VanillaParticleScope scope = VanillaParticleScope.isolated())
            {
                Particle blocked = client.particleManager.addParticle(ParticleTypes.POOF, position.x, position.y, position.z, 0D, 0D, 0D);
                PovWorldClientCheck.require(blocked == null, "Isolated reconstruction emitted a real world particle");
            }
            recorder.pov.capture(1);
            recorder.pov.capture(100);
            recorder.pov.merge(replay);
            List<PovParticleClip> clips = replay.pov.actions.getClips(PovParticleClip.class);
            PovWorldClientCheck.require(clips.size() == 1 && clips.getFirst().count.interpolate(0F) == 2 && clips.getFirst().burst.get()
                && clips.getFirst().recorded.get(), "Actual spawn hook lost nearby emission grouping or captured far/generated particles");
            PovWorldClientCheck.require(clips.getFirst().spread.interpolate(0F).length() > 0.09F
                && PovClientParticles.resolve(clips.getFirst().settings.interpolate(0F)).particle.equals(Identifier.ofVanilla("dust")),
                "Recorded particle native settings/spatial extent did not survive capture");
            replay.pov.recordParticles.set(false);
            client.particleManager.addParticle(effect, position.x, position.y, position.z, 0D, 0D, 0D);
            recorder.pov.capture(101);
            recorder.pov.merge(replay);
            PovWorldClientCheck.require(replay.pov.actions.getClips(PovParticleClip.class).size() == 1, "Disabled particle capture added another burst");
        }
        finally
        {
            recorderField.set(films, saved);
            queue.clear();
            queue.addAll(pending);
            recorder.shutdown();
        }
        PovWorldClientCheck.require(!VanillaParticleScope.active(), "Particle capture/simulation scope leaked after recording");
        System.out.println("PASS: actual native particle spawn capture, nearby batching, selective recording and generated-particle exclusion");
    }

    @SuppressWarnings("unchecked")
    private void simulation() throws Exception
    {
        MinecraftClient client = MinecraftClient.getInstance();
        Queue<Particle> queue = (Queue<Particle>) field(ParticleManager.class, "newParticles").get(client.particleManager);
        List<Particle> pending = new ArrayList<>(queue);
        try
        {
            Replay replay = new Replay("seeded-particles");
            for (String type : List.of("dust", "block", "item", "crit", "flame", "cloud", "poof", "portal"))
            {
                String arguments = type.equals("dust") ? "{\"color\":[1.0,0.2,0.1],\"scale\":1.0}" : type.equals("block") ? "minecraft:stone" : type.equals("item") ? "minecraft:apple" : "";
                ParticleSettings settings = new ParticleSettings();
                settings.particle = Identifier.ofVanilla(type);
                settings.arguments = arguments;
                PovParticleClip clip = clip(PovClientParticles.capture(settings), "world");
                clip.burst.set(true);
                clip.lifetime.removeAll();
                PovParticleRuntime runtime = new PovParticleRuntime();
                List<Particle> first = runtime.sample(clip, replay, null, 3F);
                PovWorldClientCheck.require(!first.isEmpty(), "Native isolated particle factory produced no particles: " + type);
                String expected = state(first);
                runtime.sample(clip, replay, null, 7F);
                String reverse = state(runtime.sample(clip, replay, null, 3F));
                PovWorldClientCheck.require(expected.equals(reverse), "Seeded reverse seek changed native particle state: " + type);
                PovWorldClientCheck.require(reverse.equals(state(runtime.sample(clip, replay, null, 3F))), "Frozen native particle state advanced: " + type);
                runtime.clear();
            }
            PovParticleClip continuous = clip(PovParticleClip.DEFAULT_SETTINGS, "world");
            continuous.lifetime.insert(0F, 150);
            continuous.count.insert(0F, 2);
            PovParticleRuntime advancing = new PovParticleRuntime();
            for (int tick = 0; tick <= 220; tick++)
            {
                advancing.sample(continuous, replay, null, tick);
            }
            String expected = state(advancing.sample(continuous, replay, null, 220F));
            PovParticleRuntime seeking = new PovParticleRuntime();
            PovWorldClientCheck.require(expected.equals(state(seeking.sample(continuous, replay, null, 220F))),
                "Long-lived continuous particles changed between sequential playback and a distant seek");
            advancing.clear();
            seeking.clear();
            PovWorldClientCheck.require(queue.size() == pending.size(), "Isolated particles joined the world's pending queue");
            VanillaParticleForm form = new VanillaParticleForm();
            form.count.set(1);
            VanillaParticleEmitter emitter = new VanillaParticleEmitter(form);
            emitter.synchronize(new Vector3d(client.player.getX(), client.player.getY(), client.player.getZ()), new Matrix3f(), 0F, 0F);
            PovWorldClientCheck.require(queue.size() == pending.size() + 1 && !VanillaParticleScope.active(),
                "Ordinary native particle forms lost their world-emission path");
            emitter.clear();
        }
        finally
        {
            queue.clear();
            queue.addAll(pending);
        }
        System.out.println("PASS: seeded native block/item/dust/crit/flame/cloud/poof/portal simulation, frozen/reverse seeks and ordinary particle forms");
    }

    public void steps(int tick, PovWorldClientCheck.Capture capture) throws Exception
    {
        if (tick == 82 || tick == 172)
        {
            if (tick == 172) PovWorldClientCheckMovingParticles.verify(true);
            MinecraftClient client = MinecraftClient.getInstance();
            Vec3d position = client.gameRenderer.getCamera().getPos();
            Vector3f forward = client.gameRenderer.getCamera().getHorizontalPlane();
            Transform transform = new Transform();
            transform.translate.set((float) position.x + forward.x * 2F, (float) position.y + forward.y * 2F, (float) position.z + forward.z * 2F);
            this.world.transform.insert(0F, transform);
            this.world.enabled.set(true);
            this.started = tick;
            this.iris = tick == 172;
            this.stage = 0;
        }
        if (this.stage == 0 && this.ready(false))
        {
            this.verifyPass(false);
            capture.save("particles-world" + (this.iris ? "-iris" : "-vanilla"));
            this.world.enabled.set(false);
            this.view.enabled.set(true);
            this.stage = 1;
        }
        if (this.stage == 1 && this.ready(true))
        {
            this.verifyPass(true);
            capture.save("particles-view" + (this.iris ? "-iris" : "-vanilla"));
            this.view.enabled.set(false);
            this.stage = -1;
            System.out.println("PASS: actual native world/view particle film composition; shaders=" + this.iris);
        }
        if (this.stage >= 0 && tick - this.started > 30)
        {
            throw new AssertionError("Native particle pass did not render before its frame deadline; stage=" + this.stage);
        }
    }

    private boolean ready(boolean view) throws Exception
    {
        PovPlaybackFrame frame = PovPlaybackFrame.current(0F);
        if (frame == null)
        {
            return false;
        }
        Object playback;
        Class<?> type;
        if (view)
        {
            CameraWorkCameraController camera = (CameraWorkCameraController) BBSModClient.getCameraController().getCurrent();
            playback = camera.getContext().runtimeData.get("pov_view_particles", PovViewParticleRenderer::new);
            type = PovViewParticleRenderer.class;
        }
        else
        {
            Object controller = BBSModClient.getFilms().getControllers().stream().filter(owner -> owner.film == frame.film()).findFirst().orElseThrow();
            playback = field(BaseFilmController.class, "povParticles").get(controller);
            type = PovParticlePlayback.class;
        }
        return ((Map<?, ?>) field(type, "runtimes").get(playback)).containsKey(view ? this.view : this.world);
    }

    private void verifyPass(boolean view) throws Exception
    {
        MinecraftClient client = MinecraftClient.getInstance();
        PovPlaybackFrame frame = PovPlaybackFrame.current(0F);
        PovWorldClientCheck.require(frame != null && !VanillaParticleScope.active(), "Native particle drawing leaked its simulation scope");
        Map<?, ?> particles = (Map<?, ?>) field(ParticleManager.class, "particles").get(client.particleManager);
        for (Object queue : particles.values())
        {
            for (Particle particle : (Queue<Particle>) queue)
            {
                PovWorldClientCheck.require(((ManagedVanillaParticle) particle).bbs$getEmitter() == null,
                    "POV particles remained in the live native particle collection after drawing");
            }
        }
        if (view)
        {
            PovWorldClientCheck.require(BBSModClient.getFramebuffers().framebuffers.containsKey(Link.bbs("pov_view_particles")),
                "Camera-space particles did not render their foreground surface");
            Texture texture = BBSModClient.getFramebuffers().framebuffers.get(Link.bbs("pov_view_particles")).getMainTexture();
            int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            try (NativeImage image = new NativeImage(texture.width, texture.height, false))
            {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.id);
                image.loadFromTextureImage(0, false);
                image.mirrorVertically();
                image.writeTo(Path.of(System.getenv("BBS_POV_CHECK_RESULT")).getParent().resolve("particles-view-surface-" + this.iris + ".png"));
                int visible = 0;
                for (int y = 0; y < image.getHeight(); y += 2)
                {
                    for (int x = 0; x < image.getWidth(); x += 2)
                    {
                        if ((image.getColor(x, y) >>> 24) > 0) visible++;
                    }
                }
                PovWorldClientCheck.require(visible > 20, "Camera-space particle surface is empty");
            }
            finally
            {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
            }
        }
        else
        {
            Object controller = BBSModClient.getFilms().getControllers().stream().filter(owner -> owner.film == frame.film()).findFirst().orElseThrow();
            Object playback = field(BaseFilmController.class, "povParticles").get(controller);
            Map<?, ?> runtimes = (Map<?, ?>) field(PovParticlePlayback.class, "runtimes").get(playback);
            PovWorldClientCheck.require(runtimes.containsKey(this.world), "Actual world particle pass did not evaluate the native replay clip");
        }
    }
}
