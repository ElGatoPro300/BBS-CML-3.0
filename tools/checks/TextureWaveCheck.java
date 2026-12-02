import mchorse.bbs_mod.BBSMod;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.Dilation;
import mchorse.bbs_mod.forms.renderers.mob.MobRestFaces;
import mchorse.bbs_mod.forms.renderers.mob.MobFaceRecorder;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.utils.pose.Transform;
import mchorse.bbs_mod.utils.keyframes.texture.PoseSnapshot;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.film.FilmModifierPlayback;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.graphics.texture.tween.ModelBindingGeometry;
import mchorse.bbs_mod.graphics.texture.tween.TextureTweenManager;
import mchorse.bbs_mod.modifiers.array.ArrayModifier;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.overlay.OverlayTextureTracks;
import mchorse.bbs_mod.modifiers.overlay.TransitionTextureModifier;
import mchorse.bbs_mod.modifiers.overlay.TransitionTextureMode;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.modifiers.trail.CopyAdapters;
import mchorse.bbs_mod.modifiers.trail.CopyEnvironment;
import mchorse.bbs_mod.modifiers.trail.CopyGenerator;
import mchorse.bbs_mod.modifiers.trail.CopyInstance;
import mchorse.bbs_mod.modifiers.trail.CopyNesting;
import mchorse.bbs_mod.modifiers.trail.CopyTiming;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.texture.SurfaceTarget;
import mchorse.bbs_mod.utils.keyframes.texture.TextureSurface;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBridge;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import org.joml.Vector3f;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileWriter;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

/**
 * Checks the shared wave of a dissipation in the client: it ends with its window, one origin crosses the owner form and its body
 * parts (hung from bones at rest), the materials of a scene model have maps of their own, and the copies of an Array show the
 * transition at their own time. It writes images and a small scene model into the assets, deletes them when done, and closes the
 * game.
 */
public class TextureWaveCheck implements BBSAddonMod
{
    private static final String FOLDER = "textures/_texture_wave_check";
    private static final String SCENE = "_texture_wave_check";
    private static final int SIDE = 64;
    private static final int RED = 0xFF0000FF;
    private static final int GREEN = 0x00FF00FF;

    private static int failures;

    private static Link red;
    private static Link green;
    private static Link blue;

    private boolean tested;

    /** An owner form and a film stack with a Transition that dissipates red into green, replacing, with hard edges. */
    private static final class Setup
    {
        private final Form form;
        private final ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        private final ModifierStack stack = new ModifierStack("context", ModifierStackKind.REPLAY);
        private final TransitionTextureModifier transition = new TransitionTextureModifier();

        private Setup(Form form)
        {
            this.form = form;
            this.stack.addModifier(this.transition);
            this.transition.mode.set((float) TransitionTextureMode.DISSIPATION.ordinal());
            this.transition.replace.set(true);
            this.transition.edgeHardness.set(1F);
        }

        @SuppressWarnings("unchecked")
        private void track(String id)
        {
            String instance = this.transition.instanceId.get();
            ModifierKeyframeBank bank = this.maps.getActiveBank(instance);
            KeyframeChannel<Link> channel = (KeyframeChannel<Link>) this.maps.getOrCreate(OverlayTextureTracks.pathOf(instance, bank, id), KeyframeFactories.LINK);

            channel.insert(0F, red);
            channel.insert(20F, green);
        }

        private void pass(float tick)
        {
            ModifierReplayOverlay.applyPropertyOverlays(this.form, ModifierKeyframeContext.FILM_REPLAY, this.maps, tick, this.stack);
        }

        private void origin(float x, float y, float z)
        {
            this.transition.originX.set(x);
            this.transition.originY.set(y);
            this.transition.originZ.set(z);
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
            {
                if (this.tested || client.getOverlay() != null)
                {
                    return;
                }

                this.tested = true;

                File folder = new File(BBSMod.getAssetsFolder(), FOLDER);
                File scene = new File(BBSMod.getAssetsFolder(), "models/" + SCENE);

                try
                {
                    run(folder, scene);
                }
                catch (Throwable error)
                {
                    System.out.println("FAIL TextureWaveCheck threw");
                    error.printStackTrace();
                }
                finally
                {
                    delete(folder);
                    delete(scene);
                    client.scheduleStop();
                }
            }));
    }

    private static void run(File folder, File scene) throws Exception
    {
        folder.mkdirs();
        scene.mkdirs();

        red = image(folder, "red", RED);
        green = image(folder, "green", GREEN);
        blue = image(folder, "blue", 0x0000FFFF);
        scene(new File(scene, "model.gltf"));

        TextureTweenManager.get().invalidateAll();

        /* The runtime value is not saved: the setting of the user stays as it is */
        BBSSettings.modifiersEnabled.setRuntimeValue(true);

        try
        {
            ModelInstance steve = BBSModClient.getModels().loadModel("player/steve");

            check(steve != null, "the model of the checks loads");
            checkWindow();
            checkShared();
            checkBones();
            checkMaterials();
            checkFlat();
            checkSnapshot();
            checkMobFaces();
            checkCopies();
        }
        finally
        {
            BBSSettings.modifiersEnabled.setRuntimeValue(null);
            TextureTweenManager.get().invalidateAll();
        }

        System.out.println(failures > 0 ? "FAIL TextureWaveCheck: " + failures + " failure(s)" : "PASS TextureWaveCheck ok");
    }

    private static void checkWindow()
    {
        Setup setup = new Setup(new BillboardForm());

        setup.track("self");
        setup.pass(10F);

        int halfway = count(texture(setup.form), RED);

        check(halfway > 0, "from a centred origin the wave is still going halfway through its window (" + halfway + ")");
        setup.pass(16F);
        check(count(texture(setup.form), RED) < halfway, "and goes on after it");
        check(TextureSurface.plane(0.5F, 0.5F).reach() < TextureSurface.plane(0F, 0F).reach(), "the plane of an image reaches its farthest corner");
    }

    /** Two models of the same shape, one standing well above the other, and the origin at the feet of the lower one. */
    private static void checkShared()
    {
        ModelForm owner = steve();
        ModelForm above = steve();
        BodyPart part = part(owner, above, 0F, 3F);
        String partId = "bp/" + part.getUid() + "/self";
        Setup setup = new Setup(owner);

        setup.track("self");
        setup.track(partId);
        setup.origin(0.5F, 0F, 0.5F);

        Map<String, TextureSurface> surfaces = TextureTweenBridge.surfaces(owner, List.of(new SurfaceTarget("self", "", "", red), new SurfaceTarget(partId, "bp/" + part.getUid() + "/", "", red)), 0.5F, 0F, 0.5F, null);
        TextureSurface low = surfaces.get("self");
        TextureSurface high = surfaces.get(partId);

        check(low != null && high != null && low.reach() == high.reach(), "the owner and the body part share one reach");
        check(low != null && high != null && high.toSpace().transformPosition(new Vector3f()).y > low.toSpace().transformPosition(new Vector3f()).y + 1F, "the body part stands above in the box of the owner");

        setup.pass(8F);

        int first = count(texture(owner), GREEN);
        int second = count(texture(above), GREEN);

        check(first > second, "the wave from the feet reaches the owner before the part above it (" + first + ", " + second + ")");

        setup.origin(0.5F, 3F, 0.5F);
        setup.pass(8F);
        check(count(texture(above), GREEN) > count(texture(owner), GREEN), "an origin above the box reaches the part first");

        setup.origin(0.5F, 0F, 0.5F);
        setup.pass(19F);
        check(count(texture(above), GREEN) > second, "the part is reached before the window ends");
    }

    private static void checkBones()
    {
        ModelForm owner = steve();
        ModelForm hat = steve();
        BodyPart part = part(owner, hat, 0F, 0F);
        String chain = "bp/" + part.getUid() + "/";

        part.bone.set("head");

        TextureSurface surface = TextureTweenBridge.surfaces(owner, List.of(new SurfaceTarget("a", "", "", red), new SurfaceTarget("b", chain, "", red)), 0F, 0F, 0F, null).get("b");
        ModelBindingGeometry.Bounds bounds = ModelBindingGeometry.extract(BBSModClient.getModels().getModel("player/steve")).bounds();
        /* Where the part stands, back in blocks of the owner */
        float height = surface == null ? 0F : bounds.denormalizeY(surface.toSpace().transformPosition(new Vector3f()).y);

        check(height > 1.2F && height < 1.8F, "a part on the head hangs from the neck of the model at rest (" + height + ")");
    }

    private static void checkMaterials()
    {
        ModelInstance model = BBSModClient.getModels().loadModel(SCENE);
        ModelBindingGeometry.ExtractedGeometry geometry = model == null ? null : ModelBindingGeometry.extract(model);

        check(geometry != null && geometry.triangles().size() == 4, "a scene model gives the faces of all of its parts");

        if (geometry == null)
        {
            return;
        }

        check(ModelBindingGeometry.facesOf(geometry, "low").size() == 2 && ModelBindingGeometry.facesOf(geometry, "high").size() == 2, "by material");
        check(ModelBindingGeometry.facesOf(geometry, "").size() == 4, "the texture of a model whose faces all have one covers all of them");
        check(geometry.bounds().minY() > -0.001F && geometry.bounds().maxY() > 3.9F, "each part placed by its node");

        ModelForm form = new ModelForm();

        form.model.set(SCENE);
        form.materials.ensure("low");
        form.materials.ensure("high");

        Setup setup = new Setup(form);
        String low = OverlayTextureTracks.materialId("self", "low");
        String high = OverlayTextureTracks.materialId("self", "high");

        setup.track(low);
        setup.track(high);
        setup.origin(0.5F, 0F, 0.5F);
        setup.pass(8F);

        int below = count(material(form, "low"), GREEN);
        int over = count(material(form, "high"), GREEN);

        check(below > over, "each material has a map of its own: the lower one is reached first (" + below + ", " + over + ")");
    }

    /** A billboard and an extruded image above a model join its wave: one reach, the model first, then their lower side. */
    private static void checkFlat()
    {
        for (boolean extruded : new boolean[] {false, true})
        {
            Form flat = extruded ? new ExtrudedForm() : new BillboardForm();
            ModelForm owner = steve();
            BodyPart part = part(owner, flat, 0F, 3F);
            String chain = "bp/" + part.getUid() + "/";
            String name = flat.getClass().getSimpleName();
            Setup setup = new Setup(owner);

            setup.track("self");
            setup.track(chain + "self");
            setup.origin(0.5F, 0F, 0.5F);

            Map<String, TextureSurface> surfaces = TextureTweenBridge.surfaces(owner, List.of(new SurfaceTarget("self", "", "", red), new SurfaceTarget(chain + "self", chain, "", red)), 0.5F, 0F, 0.5F, null);
            TextureSurface low = surfaces.get("self");
            TextureSurface high = surfaces.get(chain + "self");

            check(low != null && high != null && high.flat() != null && low.reach() == high.reach(), name + ": shares the reach of the model");

            setup.pass(8F);

            int early = count(texels(shown(flat)), GREEN);

            check(count(texture(owner), GREEN) > 0 && early == 0, name + ": the wave has not got to it while it crosses the model (" + early + ")");
            setup.pass(18F);

            int[] texels = texels(shown(flat));
            int lower = 0;

            for (int i = texels.length / 2; i < texels.length; i++)
            {
                lower += texels[i] == GREEN ? 1 : 0;
            }

            int all = count(texels, GREEN);

            check(lower > all - lower, name + ": and gets to its lower side first (" + lower + " of " + all + ")");
        }
    }

    /** A body part the film lifts: the rest layout leaves it at the feet, a snapshot places it where the film has it. */
    @SuppressWarnings("unchecked")
    private static void checkSnapshot()
    {
        Film film = new Film();
        Replay replay = new Replay("0");
        ModelForm owner = steve();
        ModelForm lifted = steve();
        BodyPart part = part(owner, lifted, 0F, 0F);
        String chain = "bp/" + part.getUid() + "/";

        film.replays.add(replay);
        replay.form.set(owner);

        Form played = replay.form.get();
        Form child = played.parts.getAllTyped().get(0).getForm();
        KeyframeChannel<Transform> rise = (KeyframeChannel<Transform>) replay.properties.getOrCreate(played, FormUtils.getPropertyPath(child.transform));
        Transform up = new Transform();

        up.translate.y = 3F;
        rise.insert(0F, new Transform());
        rise.insert(10F, up);

        List<SurfaceTarget> targets = List.of(new SurfaceTarget("self", "", "", red), new SurfaceTarget(chain + "self", chain, "", red));
        float rest = height(played, targets, chain, null);
        float posed = height(played, targets, chain, new PoseSnapshot(replay, 10F));

        check(posed > rest + 1F, "a snapshot places the part where the film has it at its tick (" + rest + " -> " + posed + ")");
        check(height(played, targets, chain, new PoseSnapshot(replay, 10F)) == posed, "and gives the same each time");

        up.translate.y = 6F;
        rise.get(1).setValue(up.copy(), true);
        rise.preNotify();
        rise.postNotify();

        float edited = height(played, targets, chain, new PoseSnapshot(replay, 10F));

        check(edited > posed + 0.5F, "an edit of the film is looked at again (" + posed + " -> " + edited + ")");

        TransitionTextureModifier transition = new TransitionTextureModifier();
        String id = transition.instanceId.get();
        ModifierKeyframeBank bank = replay.modifierKeyframes.getActiveBank(id);

        transition.mode.set((float) TransitionTextureMode.DISSIPATION.ordinal());
        transition.replace.set(true);
        transition.edgeHardness.set(1F);
        transition.originY.set(0F);
        replay.contextModifiers.addModifier(transition);

        for (String track : new String[] {"self", chain + "self"})
        {
            KeyframeChannel<Link> channel = (KeyframeChannel<Link>) replay.modifierKeyframes.getOrCreate(OverlayTextureTracks.pathOf(id, bank, track), KeyframeFactories.LINK);

            channel.insert(0F, red);
            channel.insert(20F, green);
        }

        int still = reached(played, child, replay);
        KeyframeChannel<Boolean> snapshot = (KeyframeChannel<Boolean>) replay.modifierKeyframes.getOrCreate(ModifierKeyframePaths.path(id, bank, "pose_snapshot"), KeyframeFactories.BOOLEAN);

        snapshot.insert(10F, true);
        check(reached(played, child, replay) == still, "before its first key the wave is on the rest layout");

        snapshot.removeAll();
        snapshot.insert(5F, false);
        snapshot.insert(6F, true);
        rise.insert(6F, up.copy());

        int moved = reached(played, child, replay);

        check(moved < still, "from a snapshot key on, the wave gets to the lifted part later (" + still + " -> " + moved + ")");
    }

    private static float height(Form form, List<SurfaceTarget> targets, String chain, PoseSnapshot snapshot)
    {
        TextureSurface surface = TextureTweenBridge.surfaces(form, targets, 0.5F, 0F, 0.5F, snapshot).get(chain + "self");

        return surface == null ? 0F : surface.toSpace().transformPosition(new Vector3f()).y;
    }

    /** How many texels of the part the wave has turned at tick 8 of the film. */
    private static int reached(Form form, Form part, Replay replay)
    {
        FilmModifierPlayback.apply(form, replay, 8F);

        int count = count(texture(part), GREEN);

        FilmModifierPlayback.clearTree(form);

        return count;
    }

    /* No world on the title screen, so no mob: the faces of a vanilla model part go the way those of a mob do */
    private static void checkMobFaces()
    {
        ModelPart root = TexturedModelData.of(BipedEntityModel.getModelData(Dilation.NONE, 0F), 64, 64).createModel();
        MobFaceRecorder recorder = new MobFaceRecorder();

        root.render(new MatrixStack(), recorder, 0, 0);

        List<float[]> quads = recorder.quads();

        check(quads.size() == 42, "the recorder keeps the quads of the seven cubes of a biped (" + quads.size() + ")");

        float low = Float.POSITIVE_INFINITY;
        float high = Float.NEGATIVE_INFINITY;
        boolean inside = true;

        for (float[] quad : quads)
        {
            for (int i = 0; i < 4; i++)
            {
                low = Math.min(low, quad[i * MobFaceRecorder.CORNER + 1]);
                high = Math.max(high, quad[i * MobFaceRecorder.CORNER + 1]);
                inside &= quad[i * MobFaceRecorder.CORNER + 3] >= 0F && quad[i * MobFaceRecorder.CORNER + 3] <= 1F
                    && quad[i * MobFaceRecorder.CORNER + 4] >= 0F && quad[i * MobFaceRecorder.CORNER + 4] <= 1F;
            }
        }

        check(high - low > 1.9F && inside, "in blocks, with coordinates of the image (" + (high - low) + ")");
        check(MobRestFaces.of(new MobForm()).isEmpty(), "and a mob with no world gives none, without failing");
    }

    private static Link shown(Form flat)
    {
        return flat instanceof BillboardForm billboard ? billboard.texture.get() : ((ExtrudedForm) flat).texture.get();
    }

    /** What the film draws for each copy of an Array: the properties and the modifiers of the replay read at the time of the copy. */
    @SuppressWarnings("unchecked")
    private static void checkCopies()
    {
        BillboardForm form = new BillboardForm();
        Replay replay = new Replay("0");
        ArrayModifier array = new ArrayModifier();

        form.texture.set(blue);
        replay.form.set(form);
        array.count.set(3F);
        array.delay.set(5F);

        KeyframeChannel<Link> track = (KeyframeChannel<Link>) replay.properties.getOrCreate(form, "texture");

        track.insert(0F, red);
        track.insert(20F, green);
        track.get(0).getTextureTweenSettings().setMode(TextureTweenMode.COLOR_BLEND);

        replay.contextModifiers.addModifier(array);

        List<Integer> keyed = copies(replay, 15F);

        check(keyed.size() == 2 && !keyed.get(0).equals(keyed.get(1)), "a tween of the texture track runs at the time of each copy " + keyed);

        track.get(0).getTextureTweenSettings().setMode(TextureTweenMode.DIRECT_REPLACEMENT);

        TransitionTextureModifier transition = new TransitionTextureModifier();
        String id = transition.instanceId.get();

        replay.contextModifiers.removeModifier(array);
        replay.contextModifiers.addModifier(transition);
        replay.contextModifiers.addModifier(array);

        KeyframeChannel<Link> own = (KeyframeChannel<Link>) replay.modifierKeyframes.getOrCreate(
            OverlayTextureTracks.pathOf(id, replay.modifierKeyframes.getActiveBank(id), "self"), KeyframeFactories.LINK);

        own.insert(0F, red);
        own.insert(20F, green);

        List<Integer> before = copies(replay, 15F);

        check(before.size() == 2 && !before.get(0).equals(before.get(1)), "a Texture Transition before the Array runs at the time of each copy " + before);

        replay.contextModifiers.removeModifier(transition);
        replay.contextModifiers.addModifier(transition);

        /* A modifier after the Array runs at the present unless the Array asks for the time of the copy, delayed position or not */
        List<Integer> posed = copies(replay, 15F);

        check(posed.size() == 2 && posed.get(0).equals(posed.get(1)), "after an Array that only delays the pose it runs at the present " + posed);

        array.laterUseCopyTime.set(true);

        List<Integer> wanted = copies(replay, 15F);

        check(wanted.size() == 2 && !wanted.get(0).equals(wanted.get(1)), "and at the time of each copy when it says so " + wanted);

        array.laterUseCopyTime.set(false);
        array.delayPosition.set(true);

        List<Integer> after = copies(replay, 15F);

        check(after.size() == 2 && after.get(0).equals(after.get(1)), "after an Array that delays the position it runs at the present " + after);

        array.laterUseCopyTime.set(true);

        List<Integer> asked = copies(replay, 15F);

        check(asked.size() == 2 && !asked.get(0).equals(asked.get(1)), "and at the time of each copy when the Array says so " + asked);

        TrailModifier trail = new TrailModifier();

        trail.copies.set(2);
        trail.delay.set(5F);
        trail.hideWhenStill.set(false);
        trail.fadeIn.set(0F);
        replay.contextModifiers.removeModifier(array);
        replay.contextModifiers.removeModifier(transition);
        replay.contextModifiers.addModifier(transition);
        replay.contextModifiers.addModifier(trail);

        List<Integer> trailed = copies(replay, 15F);

        check(trailed.size() == 2 && !trailed.get(0).equals(trailed.get(1)), "a Texture Transition before a Trail runs at the time of each copy " + trailed);

        replay.contextModifiers.removeModifier(transition);
        track.get(0).getTextureTweenSettings().setMode(TextureTweenMode.COLOR_BLEND);

        List<Integer> tweened = copies(replay, 15F);

        check(tweened.size() == 2 && !tweened.get(0).equals(tweened.get(1)), "and so does a tween of the texture track " + tweened);
    }

    /** The first texel of the texture of each copy, read as the film reads it. */
    private static List<Integer> copies(Replay replay, float now)
    {
        Form form = replay.form.get();
        ModifierKeyframeMaps maps = replay.modifierKeyframes;
        List<Modifier> ordered = ModifierEvaluationOrder.merge(form.modifiers, replay.contextModifiers);
        List<CopyGenerator> generators = CopyAdapters.active(ordered, ModifierKeyframeContext.FILM_REPLAY, maps, now);
        List<CopyNesting.Level> levels = CopyAdapters.levels(
            generators, ordered, ModifierKeyframeContext.FILM_REPLAY, maps, 0D, now, true,
            new CopyEnvironment((trail, distance) -> null, CopyAdapters.formSize(form), null)
        );
        List<CopyInstance> plan = CopyNesting.plan(levels, now);
        List<Integer> texels = new ArrayList<>();

        for (int i = 1; i < plan.size(); i++)
        {
            CopyInstance instance = plan.get(i);
            float time = (float) instance.poseTime(now);

            replay.properties.applyProperties(form, time, 1F, (channel, pose, at) -> at);
            FilmModifierPlayback.apply(form, replay, time, CopyTiming.modifierTicks(ordered, generators, instance, now, ModifierKeyframeContext.FILM_REPLAY, maps), instance.context());
            texels.add(texture(form)[0]);
            FilmModifierPlayback.clearTree(form);
        }

        return texels;
    }

    private static ModelForm steve()
    {
        ModelForm form = new ModelForm();

        form.model.set("player/steve");

        return form;
    }

    private static BodyPart part(Form owner, Form child, float x, float y)
    {
        BodyPart part = new BodyPart("");

        part.setForm(child);
        part.transform.get().translate.set(x, y, 0F);
        owner.parts.addBodyPart(part);

        return part;
    }

    private static int[] texture(Form form)
    {
        return texels(form instanceof ModelForm model ? model.texture.get() : ((BillboardForm) form).texture.get());
    }

    private static int[] material(ModelForm form, String name)
    {
        return texels(OverlayTextureTracks.valueOf(form, ValueMaterials.key(name)).get());
    }

    private static int[] texels(Link link)
    {
        Pixels pixels;

        try
        {
            pixels = BBSModClient.getTextures().getPixels(link);
        }
        catch (Exception e)
        {
            pixels = null;
        }

        if (pixels == null)
        {
            System.out.println("no pixels for " + link);

            return new int[1];
        }

        int[] texels = new int[pixels.width * pixels.height];

        for (int i = 0; i < texels.length; i++)
        {
            texels[i] = pixels.getRgba(i % pixels.width, i / pixels.width);
        }

        pixels.delete();

        return texels;
    }

    private static int count(int[] texels, int color)
    {
        int count = 0;

        for (int texel : texels)
        {
            count += texel == color ? 1 : 0;
        }

        return count;
    }

    private static Link image(File folder, String name, int color) throws Exception
    {
        BufferedImage image = new BufferedImage(SIDE, SIDE, BufferedImage.TYPE_INT_ARGB);

        for (int x = 0; x < SIDE; x++)
        {
            for (int y = 0; y < SIDE; y++)
            {
                /* RGBA to the ARGB of the image */
                image.setRGB(x, y, Integer.rotateRight(color, 8));
            }
        }

        ImageIO.write(image, "png", new File(folder, name + ".png"));

        return Link.assets(FOLDER + "/" + name + ".png");
    }

    /** A glTF with two squares of different materials, each on the whole image: one from height 0 to 1 and one from 3 to 4. */
    private static void scene(File file) throws Exception
    {
        ByteBuffer data = ByteBuffer.allocate(2 * (4 * 3 * 4 + 4 * 2 * 4 + 6 * 2 + 4)).order(ByteOrder.LITTLE_ENDIAN);
        StringBuilder views = new StringBuilder();
        StringBuilder accessors = new StringBuilder();

        for (int square = 0; square < 2; square++)
        {
            float bottom = square == 0 ? 0F : 3F;
            float[][] corners = {{0F, 0F}, {1F, 0F}, {1F, 1F}, {0F, 1F}};
            int positions = data.position();

            for (float[] corner : corners)
            {
                data.putFloat(corner[0]).putFloat(bottom + corner[1]).putFloat(0F);
            }

            int uv = data.position();

            for (float[] corner : corners)
            {
                data.putFloat(corner[0]).putFloat(corner[1]);
            }

            int indices = data.position();

            for (int index : new int[] {0, 1, 2, 0, 2, 3})
            {
                data.putShort((short) index);
            }

            while (data.position() % 4 != 0)
            {
                data.put((byte) 0);
            }

            String comma = square == 0 ? "" : ",";
            int view = square * 3;

            views.append(comma).append(view(positions, 48)).append(',').append(view(uv, 32)).append(',').append(view(indices, 12));
            accessors.append(comma)
                .append("{\"bufferView\":" + view + ",\"componentType\":5126,\"count\":4,\"type\":\"VEC3\",\"min\":[0," + bottom + ",0],\"max\":[1," + (bottom + 1F) + ",0]},")
                .append("{\"bufferView\":" + (view + 1) + ",\"componentType\":5126,\"count\":4,\"type\":\"VEC2\"},")
                .append("{\"bufferView\":" + (view + 2) + ",\"componentType\":5123,\"count\":6,\"type\":\"SCALAR\"}");
        }

        String json = "{\"asset\":{\"version\":\"2.0\"},\"scene\":0,\"scenes\":[{\"nodes\":[0]}],\"nodes\":[{\"mesh\":0,\"name\":\"squares\"}],"
            + "\"materials\":[{\"name\":\"low\"},{\"name\":\"high\"}],"
            + "\"meshes\":[{\"primitives\":["
            + "{\"attributes\":{\"POSITION\":0,\"TEXCOORD_0\":1},\"indices\":2,\"material\":0},"
            + "{\"attributes\":{\"POSITION\":3,\"TEXCOORD_0\":4},\"indices\":5,\"material\":1}]}],"
            + "\"buffers\":[{\"byteLength\":" + data.position() + ",\"uri\":\"data:application/octet-stream;base64," + Base64.getEncoder().encodeToString(data.array()) + "\"}],"
            + "\"bufferViews\":[" + views + "],\"accessors\":[" + accessors + "]}";

        try (FileWriter writer = new FileWriter(file))
        {
            writer.write(json);
        }
    }

    private static String view(int offset, int length)
    {
        return "{\"buffer\":0,\"byteOffset\":" + offset + ",\"byteLength\":" + length + "}";
    }

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static void delete(File folder)
    {
        File[] files = folder.listFiles();

        if (files != null)
        {
            for (File file : files)
            {
                file.delete();
            }
        }

        folder.delete();
    }
}
