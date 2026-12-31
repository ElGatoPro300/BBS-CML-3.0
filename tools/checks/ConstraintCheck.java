import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.replays.runtime.ActorHold;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.film.replays.runtime.ConstraintResolver;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.path.PathPoint;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.modifiers.constraint.ConstraintAxis;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.constraint.ConstraintRequest;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTable;
import mchorse.bbs_mod.modifiers.constraint.FollowPathModifier;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * The constraints on a whole replay, from the modifiers of a film to the matrix of the actor: where Follow Path puts it, how two of them
 * mix, what depends on itself and what is not there. Everything that draws or follows an actor reads the same matrix.
 */
public final class ConstraintCheck
{
    private static final String ACTOR = "replay-";

    /** A path that stands somewhere turned, an actor that has the constraints and another path. */
    private static final class Scene implements AnchorResolver.Source
    {
        private final List<Form> forms = new ArrayList<>();
        private final ModifierStack context = new ModifierStack(ModifiersConstants.CONTEXT_STACK_ID, ModifierStackKind.REPLAY);
        private final ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        private final List<Matrix4f> places = new ArrayList<>();
        private float tick;

        private Scene()
        {
            this.add(createPath(false), new Matrix4f().translation(3F, 1F, -2F).rotateY(0.7F));
            this.add(new LabelForm(), new Matrix4f().translation(9F, 5F, 4F).rotateY(-0.4F));
            this.add(createPath(true), new Matrix4f().translation(-6F, 0F, 0F));
        }

        private void add(Form form, Matrix4f place)
        {
            this.forms.add(form);
            this.places.add(place);
        }

        private int find(int owner, String uid)
        {
            int index = uid.startsWith(ACTOR) ? Integer.parseInt(uid.substring(ACTOR.length())) : ConstraintRequest.NO_ACTOR;

            return index == owner ? ConstraintRequest.NO_ACTOR : index;
        }

        private FollowPathModifier follow(int target)
        {
            FollowPathModifier modifier = new FollowPathModifier();

            modifier.targetReplay.set("replay-" + target);
            this.context.addModifier(modifier);

            return modifier;
        }

        private ActorHold hold(int index)
        {
            Form form = this.forms.get(index);

            form.modifierPlayback.set(ModifierKeyframeContext.FILM_REPLAY, this.maps, this.tick, index == 1 ? this.context : null);

            return form.getHold().with(ConstraintTable.collect(form, (uid) -> this.find(index, uid)));
        }

        private AnchorResolver.Result resolve(int index)
        {
            return AnchorResolver.resolve(this, this.hold(index), this.places.get(index));
        }

        private Matrix4f actor()
        {
            return this.resolve(1).matrix();
        }

        /** Where the path has something, without its size. */
        private Matrix4f along(int path, float progress)
        {
            return new Matrix4f(this.places.get(path)).mul(((PathForm) this.forms.get(path)).getCurve().getMatrix(progress, false));
        }

        private AnchorResolver.Status check(Modifier modifier)
        {
            return ConstraintResolver.check(this, this.hold(1), modifier);
        }

        private <T> void key(Modifier modifier, String param, IKeyframeFactory<T> factory, float tick, T value)
        {
            @SuppressWarnings("unchecked")
            KeyframeChannel<T> channel = (KeyframeChannel<T>) this.maps.getOrCreate(ModifierKeyframePaths.path(modifier.instanceId.get(), param), factory);

            channel.insert(tick, value);
        }

        @Override
        public AnchorResolver.Node node(int replay)
        {
            return replay < 0 || replay >= this.places.size() ? null : new AnchorResolver.Node(new Matrix4f(this.places.get(replay)), this.hold(replay));
        }

        @Override
        public Matrix4f attachment(int replay, String path)
        {
            return path.isEmpty() ? new Matrix4f() : null;
        }

        @Override
        public PathForm path(int replay, String attachment)
        {
            return PathForm.find(this.forms.get(replay), attachment);
        }
    }

    private static PathForm createPath(boolean closed)
    {
        PathForm form = new PathForm();
        PathPoints points = new PathPoints();

        points.add(new PathPoint(0F, 0F, 0F));
        points.add(new PathPoint(4F, 1F, 3F));
        points.add(new PathPoint(9F, 0F, 0F));
        points.get(1).setSize(2F);
        form.points.set(points);
        form.closed.set(closed);

        return form;
    }

    private static void checkPlace()
    {
        Scene scene = new Scene();

        expect(scene.hold(1).constraints().isEmpty(), "no constraints, nothing to do");
        near(scene.actor(), scene.places.get(1), "without constraints it is where it was");

        FollowPathModifier follow = scene.follow(0);

        for (float progress : new float[] {0F, 0.3F, 0.5F, 1F})
        {
            follow.progress.set(progress);
            near(scene.actor(), scene.along(0, progress), "on the path, with its front ahead: " + progress);
        }

        expect(scene.resolve(1).shadow() == 0F, "its shadow is not under its movement any more");

        float length = ((PathForm) scene.forms.get(0)).getCurve().getLength();

        follow.byDistance.set(true);
        follow.distance.set(length * 0.3F);
        near(scene.actor(), scene.along(0, 0.3F), "by distance");
        follow.byDistance.set(false);

        follow.progress.set(0.5F);
        follow.offsetX.set(1F);
        follow.offsetZ.set(2F);
        near(scene.actor(), scene.along(0, 0.5F).translate(1F, 0F, 2F), "the offset is in the axes of the path");
        follow.offsetX.set(0F);
        follow.offsetZ.set(0F);

        follow.follow.set(false);
        near(scene.actor(), new Matrix4f(scene.places.get(1)).setTranslation(scene.along(0, 0.5F).getTranslation(new Vector3f())), "without following the direction it keeps its turn");
        follow.follow.set(true);

        follow.pointSize.set(true);
        near(scene.actor(), new Matrix4f(scene.places.get(0)).mul(((PathForm) scene.forms.get(0)).getCurve().getMatrix(0.5F)), "with the size of the points");
        follow.pointSize.set(false);

        follow.targetReplay.set("replay-2");
        follow.progress.set(1.25F);
        near(scene.actor(), scene.along(2, 0.25F), "a closed path goes around");
    }

    /** Whatever side is chosen is the one that goes ahead, and nothing is mirrored. */
    private static void checkAxes()
    {
        Scene scene = new Scene();
        FollowPathModifier follow = scene.follow(0);
        Vector3f ahead = scene.along(0, 0.4F).transformDirection(new Vector3f(0F, 0F, 1F));
        Vector3f top = scene.along(0, 0.4F).transformDirection(new Vector3f(0F, 1F, 0F));

        follow.progress.set(0.4F);

        for (ConstraintAxis forward : ConstraintAxis.values())
        {
            for (ConstraintAxis up : ConstraintAxis.values())
            {
                follow.forward.set((float) forward.ordinal());
                follow.up.set((float) up.ordinal());

                Matrix4f actor = scene.actor();

                expect(actor.transformDirection(forward.get()).distance(ahead) < 1E-4F, "goes ahead: " + forward + " " + up);
                expect(Math.abs(actor.determinant3x3() - 1F) < 1E-4F, "is not mirrored: " + forward + " " + up);
                expect(forward.isAlong(up) || actor.transformDirection(up.get()).distance(top) < 1E-4F, "stays up: " + forward + " " + up);
            }
        }
    }

    private static void checkMix()
    {
        Scene scene = new Scene();
        FollowPathModifier first = scene.follow(0);
        Vector3f own = scene.places.get(1).getTranslation(new Vector3f());
        Vector3f one = scene.along(0, 0F).getTranslation(new Vector3f());
        Vector3f two = scene.along(2, 0F).getTranslation(new Vector3f());

        first.envelope.set(0.25F);
        near(place(scene), new Vector3f(own).lerp(one, 0.25F), "a part of the influence");
        expect(Math.abs(scene.resolve(1).shadow() - 0.75F) < 1E-5F, "and of the shadow");

        FollowPathModifier second = scene.follow(2);

        first.envelope.set(1F);
        second.envelope.set(0.5F);
        near(place(scene), new Vector3f(one).lerp(two, 0.5F), "the second one starts from what the first one left");

        second.enabled.set(false);
        near(place(scene), one, "one that is turned off does nothing");
        second.enabled.set(true);
        second.envelope.set(0F);
        near(place(scene), one, "nor one without influence");

        BBSSettings.constraintsEnabled.set(false);
        near(place(scene), own, "nor any of them with the constraints off");
        BBSSettings.constraintsEnabled.set(true);
        BBSSettings.modifiersEnabled.set(false);
        near(place(scene), one, "but they do with only the modifiers off");
        BBSSettings.modifiersEnabled.set(true);
    }

    private static void checkTracks()
    {
        Scene scene = new Scene();
        FollowPathModifier follow = scene.follow(0);

        scene.key(follow, "progress", KeyframeFactories.FLOAT, 0F, 0F);
        scene.key(follow, "progress", KeyframeFactories.FLOAT, 20F, 1F);
        scene.key(follow, ConstraintModifier.TARGET_REPLAY, KeyframeFactories.STRING, 0F, "replay-0");
        scene.key(follow, ConstraintModifier.TARGET_REPLAY, KeyframeFactories.STRING, 10F, "replay-2");

        scene.tick = 5F;
        near(scene.actor(), scene.along(0, 0.25F), "a quarter of the way at a quarter of the time");
        scene.tick = 9.5F;
        near(scene.actor(), scene.along(0, 0.475F), "the path steps, so right before the keyframe it is the first one");
        scene.tick = 15F;
        near(scene.actor(), scene.along(2, 0.75F), "and then the second one");
    }

    private static void checkProblems()
    {
        Scene scene = new Scene();
        FollowPathModifier follow = scene.follow(0);
        Matrix4f own = scene.places.get(1);

        expect(scene.check(follow) == AnchorResolver.Status.RESOLVED, "a path that is there");

        follow.targetReplay.set("");
        near(scene.actor(), own, "no path does nothing");
        expect(scene.check(follow) == null, "and asks for nothing");

        for (String uid : List.of("gone", "replay-1"))
        {
            follow.targetReplay.set(uid);
            near(scene.actor(), own, "nobody and itself do nothing");
            expect(scene.check(follow) == AnchorResolver.Status.MISSING_ACTOR, "and it is told");
        }

        follow.targetReplay.set("replay-0");
        follow.targetMember.set("0");
        near(scene.actor(), own, "a part that is not there does nothing");
        expect(scene.check(follow) == AnchorResolver.Status.MISSING_ATTACHMENT, "and it is told too");
        follow.targetMember.set("");

        /* The path hangs from who follows it */
        scene.forms.get(0).anchor.set(new Anchor(1, "", false, false));
        near(scene.actor(), own, "a loop does nothing");
        near(scene.resolve(0).matrix(), own, "and the path is still where its anchor puts it");
        expect(scene.check(follow) == AnchorResolver.Status.CYCLE, "a loop is told");

        /* What is anchored to an actor goes along with it */
        Scene train = new Scene();

        train.follow(0).progress.set(0.6F);
        train.forms.get(2).anchor.set(new Anchor(1, "", false, false));
        near(train.resolve(2).matrix(), train.along(0, 0.6F), "what hangs from it goes along");
    }

    private static void checkData()
    {
        FollowPathModifier follow = new FollowPathModifier();

        follow.targetReplay.set("someone");
        follow.targetMember.set("0/1");
        follow.byDistance.set(true);
        follow.distance.set(3.5F);
        follow.forward.set((float) ConstraintAxis.NEGATIVE_X.ordinal());

        Modifier copy = ModifierRegistry.INSTANCE.fromData(ModifierRegistry.INSTANCE.toData(follow).asMap());

        expect(copy instanceof FollowPathModifier && copy.toData().equals(follow.toData()), "it is saved and loaded");
    }

    private static Vector3f place(Scene scene)
    {
        return scene.actor().getTranslation(new Vector3f());
    }

    private static void near(Matrix4f value, Matrix4f expected, String name)
    {
        expect(value.equals(expected, 1E-3F), name + "\n" + value + "\n" + expected);
    }

    private static void near(Vector3f value, Vector3f expected, String name)
    {
        expect(value.distance(expected) < 1E-3F, name + " " + value + " " + expected);
    }

    private static void expect(boolean value, String name)
    {
        if (!value)
        {
            throw new AssertionError(name);
        }
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "constraint-check.json")));
        BBSSettings.modifiersEnabled.set(true);
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        checkPlace();
        checkAxes();
        checkMix();
        checkTracks();
        checkProblems();
        checkData();
        System.out.println("The constraints take the actors where they have to.");
    }
}
