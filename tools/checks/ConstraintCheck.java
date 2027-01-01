import mchorse.bbs_mod.BBSSettings;

import mchorse.bbs_mod.modifiers.constraint.LookAtGoal;
import mchorse.bbs_mod.modifiers.constraint.LookAtModifier;
import mchorse.bbs_mod.modifiers.constraint.LookAtWay;
import mchorse.bbs_mod.cubic.ik.SplineIkApplier;
import mchorse.bbs_mod.cubic.ik.CurveFit;
import mchorse.bbs_mod.modifiers.constraint.SplineIkGoal;
import mchorse.bbs_mod.modifiers.constraint.SplineIkModifier;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.forms.path.PathCurve;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.modifiers.LiveModifierClock;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.modifiers.constraint.BodyPartConstraints;
import mchorse.bbs_mod.modifiers.constraint.ConstraintGraph;
import mchorse.bbs_mod.modifiers.constraint.ConstraintMember;
import mchorse.bbs_mod.modifiers.constraint.ConstraintNode;
import mchorse.bbs_mod.modifiers.constraint.ConstraintPose;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTarget;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTargets;
import mchorse.bbs_mod.modifiers.constraint.LimbConstraint;
import mchorse.bbs_mod.modifiers.constraint.LimbConstraints;
import mchorse.bbs_mod.cubic.constraints.BoneConstraintApplier;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.ik.RestFrames;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.runtime.ModifierHostChain;
import mchorse.bbs_mod.utils.pose.Transform;
import org.joml.Quaternionf;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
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
 * mix, what depends on itself and what is not there. Everything that draws or follows an actor reads the same matrix. Then the same on the
 * body parts of a form and on the bones of a model.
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

        /** The shadow it has without constraints. */
        private float held()
        {
            return AnchorResolver.resolve(this, new ActorHold(new Anchor()), this.places.get(1)).shadow();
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

    private static LookAtGoal look(LookAtWay way, ConstraintAxis forward, ConstraintAxis up, float limit)
    {
        return new LookAtGoal(way, forward, up, ConstraintAxis.Y, limit, new Vector3f(), new LookAtGoal.Slide(3F, -1F, 2F, -1F, 1F));
    }

    private static void near(float value, float expected, String name)
    {
        expect(Math.abs(value - expected) < 1E-3F, name + " " + value + " " + expected);
    }

    /** Every way of looking at something, with any side of it. */
    private static void checkLook()
    {
        ConstraintPose own = new ConstraintPose(new Vector3f(1F, 2F, 3F), new Quaternionf().rotationYXZ(0.5F, 0.2F, 0.9F), new Vector3f(2F));

        for (Vector3f place : List.of(new Vector3f(6F, 5F, 1F), new Vector3f(-4F, 2F, 3F), new Vector3f(0F, -7F, 4F), new Vector3f(1F, 9F, 3F), new Vector3f(1F, -9F, 3F)))
        {
            Matrix4f target = new Matrix4f().translation(place).rotateY(1F);
            Vector3f way = new Vector3f(place).sub(own.place()).normalize();

            for (ConstraintAxis forward : ConstraintAxis.values())
            {
                for (ConstraintAxis up : ConstraintAxis.values())
                {
                    ConstraintPose pose = look(LookAtWay.UP, forward, up, 180F).solve(own, target, null);
                    Vector3f top = pose.turn().transform(ConstraintAxis.getTop(forward, up));

                    near(pose.turn().transform(forward.get()), way, "the side goes to the target: " + forward + " " + up);
                    near(pose.place(), own.place(), "it stays where it is");
                    near(pose.size(), own.size(), "as big as it was");
                    expect(Math.abs(way.y) > 0.999F || top.y > -1E-3F && Math.abs(top.cross(way, new Vector3f()).y) < 1E-3F, "the top is up: " + forward + " " + up);
                }

                ConstraintPose least = look(LookAtWay.LEAST, forward, ConstraintAxis.Y, 180F).solve(own, target, null);

                near(least.turn().transform(forward.get()), way, "turned as little as it can it gets there: " + forward);
                near(angle(own.turn(), least.turn()), own.turn().transform(forward.get()).angle(way), "and no more than that: " + forward);

                if (!forward.isAlong(ConstraintAxis.Y))
                {
                    ConstraintPose around = look(LookAtWay.AXIS, forward, ConstraintAxis.Y, 180F).solve(own, target, null);
                    Vector3f axis = own.turn().transform(new Vector3f(0F, 1F, 0F));

                    near(around.turn().transform(new Vector3f(0F, 1F, 0F)), axis, "its axis stays: " + forward);
                    expect(around.turn().transform(forward.get()).dot(way) >= own.turn().transform(forward.get()).dot(way) - 1E-3F, "and it goes as far to it as it can: " + forward);
                }
            }

            near(Math.min(20F, (float) Math.toDegrees(angle(own.turn(), look(LookAtWay.LEAST, ConstraintAxis.Z, ConstraintAxis.Y, 180F).solve(own, target, null).turn()))),
                (float) Math.toDegrees(angle(own.turn(), look(LookAtWay.LEAST, ConstraintAxis.Z, ConstraintAxis.Y, 20F).solve(own, target, null).turn())), "no further than its limit");
        }

        expect(look(LookAtWay.UP, ConstraintAxis.Z, ConstraintAxis.Y, 180F).solve(own, new Matrix4f().translation(own.place()), null) == null, "it is the target: there is no way to go");

        LookAtGoal raised = new LookAtGoal(LookAtWay.UP, ConstraintAxis.Z, ConstraintAxis.Y, ConstraintAxis.Y, 180F, new Vector3f(1F, 0F, 0F), null);
        Matrix4f turned = new Matrix4f().translation(1F, 2F, 9F).rotateY((float) Math.PI / 2F).scale(3F);

        near(raised.solve(own, turned, null).turn().transform(new Vector3f(0F, 0F, 1F)), new Vector3f(1F, 2F, 8F).sub(own.place()).normalize(), "the offset is in the axes of the target and in blocks");
        checkSlide();
    }

    private static float angle(Quaternionf a, Quaternionf b)
    {
        return 2F * (float) Math.acos(Math.min(1F, Math.abs(a.dot(b))));
    }

    /** A flat eye goes over the face to the side of the target, up to its limits. */
    private static void checkSlide()
    {
        Quaternionf turn = new Quaternionf().rotationYXZ(0.7F, 0.3F, 0F);
        ConstraintPose own = new ConstraintPose(new Vector3f(1F, 2F, 3F), turn, new Vector3f(2F));
        LookAtGoal look = look(LookAtWay.SLIDE, ConstraintAxis.Z, ConstraintAxis.Y, 180F);
        float[][] cases = {{0F, 0F, 5F, 0F, 0F}, {5F, 0F, 0F, 2F, 0F}, {-5F, 0F, 0F, -1F, 0F}, {0F, 5F, 0F, 0F, 1F}, {0.5F, 0F, 5F, 3F * 0.5F / (float) Math.sqrt(25.25F), 0F}, {0.01F, 0F, -5F, 2F, 0F}};

        for (float[] value : cases)
        {
            Matrix4f target = new Matrix4f().translation(turn.transform(new Vector3f(value[0], value[1], value[2])).add(own.place()));
            ConstraintPose pose = look.solve(own, target, null);
            Vector3f moved = new Quaternionf(turn).conjugate().transform(new Vector3f(pose.place()).sub(own.place())).mul(16F / 2F);

            near(moved, new Vector3f(value[3], value[4], 0F), "it slides to the side of the target: " + value[0] + " " + value[1] + " " + value[2]);
            near(pose.turn().transform(new Vector3f(0F, 0F, 1F)), turn.transform(new Vector3f(0F, 0F, 1F)), "without turning");
        }
    }

    /** Two replays that look at each other, and one that looks at a body part. */
    private static void checkLookingReplays()
    {
        Scene scene = new Scene();
        LookAtModifier look = new LookAtModifier();

        look.targetReplay.set("replay-2");
        look.offsetY.set(1.5F);
        scene.context.addModifier(look);

        Vector3f way = new Vector3f(-6F, 1.5F, 0F).sub(9F, 5F, 4F).normalize();

        near(scene.actor().transformDirection(new Vector3f(0F, 0F, 1F)).normalize(), way, "a replay looks at another");
        near(place(scene), new Vector3f(9F, 5F, 4F), "and stays where it is");
        expect(scene.resolve(1).shadow() == scene.held(), "its shadow too");
        look.envelope.set(0F);
        near(scene.actor(), scene.places.get(1), "none of it");
        look.envelope.set(1F);

        LookAtModifier back = new LookAtModifier();

        back.targetReplay.set("replay-1");
        scene.forms.get(2).modifiers.addModifier(back);
        /* It would turn with the other one, which looks back */
        look.offsetY.set(0F);
        way = new Vector3f(-6F, 0F, 0F).sub(9F, 5F, 4F).normalize();
        near(scene.actor().transformDirection(new Vector3f(0F, 0F, 1F)).normalize(), way, "the other one can look back: it is where it was");
        near(scene.resolve(2).matrix().transformDirection(new Vector3f(0F, 0F, 1F)).normalize(), new Vector3f(9F, 5F, 4F).sub(-6F, 0F, 0F).normalize(), "and sees this one");

        look.targetMember.set("nowhere");
        near(scene.actor(), scene.places.get(1), "a part that is not there");

        Modifier copy = ModifierRegistry.INSTANCE.fromData(ModifierRegistry.INSTANCE.toData(look).asMap());

        expect(copy instanceof LookAtModifier && copy.toData().equals(look.toData()), "it is saved and loaded");
    }

    /** On body parts, and on two bones where one carries the other. */
    private static void checkLookingParts()
    {
        LiveModifierClock.set(0F);

        Tree tree = new Tree();
        LookAtModifier look = new LookAtModifier();

        look.targetMember.set("2");
        look.targetFilter.scope.set(ModifierScope.LIMB.id);
        look.targetFilter.targets.set(Set.of(Tree.self(tree.cart)));
        tree.root.modifiers.addModifier(look);

        MatrixCache matrices = FormUtilsClient.collectMatrices(tree.root, null, 0F);
        Matrix4f cart = matrices.get("0").matrix();
        Vector3f way = matrices.get("2").matrix().getTranslation(new Vector3f()).sub(cart.getTranslation(new Vector3f())).normalize();

        near(cart.transformDirection(new Vector3f(0F, 0F, 1F)).normalize(), way, "a body part looks at another one of its form, which is not a path for it");

        look.targetMember.set("7/hand");
        matrices = FormUtilsClient.collectMatrices(tree.root, null, 0F);
        near(matrices.get("0").matrix(), Tree.partOf(tree.cart).transform.get().createMatrix(), "at nothing it stays");
        expect(tree.root.modifierPlayback.getConstraintTargets().getProblem(look.instanceId.get()) == ConstraintTarget.Status.NO_MEMBER, "and it says why");
        LiveModifierClock.clear();

        Model model = createTail(true);
        Matrix4f placed = new Matrix4f().translation(1F, 0F, 2F).rotateY(0.5F);
        Matrix4f goal = new Matrix4f().translation(6F, 3F, -4F);
        ConstraintTargets targets = new ConstraintTargets();
        LookAtGoal turn = look(LookAtWay.UP, ConstraintAxis.Z, ConstraintAxis.Y, 180F);

        targets.setOwn(Map.of(
            new ConstraintTargets.Key(look.instanceId.get(), ConstraintMember.moved("", "tail0")), ConstraintTarget.found(goal, null),
            new ConstraintTargets.Key(look.instanceId.get(), ConstraintMember.moved("", "tail3")), ConstraintTarget.found(goal, null)
        ));
        /* The one below comes first in the list */
        BoneConstraintApplier.apply(model, List.of(new LimbConstraint(look, "tail3", "", "x", 1F, turn), new LimbConstraint(look, "tail0", "", "x", 1F, turn)), placed, "", targets);

        for (String bone : List.of("tail0", "tail3"))
        {
            Matrix4f matrix = getBone(model, placed, bone);
            Vector3f to = goal.getTranslation(new Vector3f()).sub(matrix.getTranslation(new Vector3f())).normalize();
            Quaternionf rest = RestFrames.get(model.getGroup(bone)).getUnnormalizedRotation(new Quaternionf()).mul(RestFrames.getRotation(model.getGroup(bone)));
            Quaternionf half = new Quaternionf().rotationY((float) Math.PI);
            /* Without the turn it has at rest, what is attached to it looks ahead */
            Quaternionf ahead = matrix.getUnnormalizedRotation(new Quaternionf()).mul(half).mul(rest.conjugate()).mul(half);

            near(ahead.transform(new Vector3f(0F, 0F, 1F)), to, "the one above goes first, wherever it is in the list: " + bone);
        }
    }

    /** A form with two body parts, turned and scaled, and a path; the first part has another one on it. */
    private static final class Tree
    {
        private final LabelForm root = new LabelForm();
        private final Form cart = this.add(this.root, new LabelForm(), 1F, 2F, 0.5F);
        private final Form wagon = this.add(this.root, new LabelForm(), -2F, 0F, 1.2F);
        private final PathForm path = this.add(this.root, createPath(false), 3F, 1F, -0.8F);
        private final Form flag = this.add(this.cart, new LabelForm(), 0F, 1F, 0.3F);
        /** Where a path that is on the cart is. */
        private final PathForm carried = this.add(this.cart, createPath(false), 0F, 2F, 0F);

        private <T extends Form> T add(Form parent, T form, float x, float y, float turn)
        {
            BodyPart part = new BodyPart(String.valueOf(parent.parts.getAllTyped().size()));

            part.setForm(form);
            part.transform.get().translate.set(x, y, 0F);
            part.transform.get().rotate.set(0.2F, turn, 0F);
            part.transform.get().scale.set(2F);
            parent.parts.addBodyPart(part);

            return form;
        }

        private static BodyPart partOf(Form form)
        {
            return (BodyPart) form.getParent();
        }

        private static String self(Form form)
        {
            return ModifierHostChain.of(form).prefixFrom(0) + LimbTarget.SELF_SEGMENT;
        }

        private FollowPathModifier follow(ModifierStack stack, String member, Form... on)
        {
            FollowPathModifier modifier = new FollowPathModifier();
            Set<String> targets = new HashSet<>();

            modifier.targetMember.set(member);
            modifier.progress.set(0.5F);
            stack.addModifier(modifier);

            for (Form form : on)
            {
                targets.add(self(form));
            }

            if (!targets.isEmpty())
            {
                modifier.targetFilter.scope.set(ModifierScope.LIMB.id);
                modifier.targetFilter.targets.set(targets);
            }

            return modifier;
        }

        /** Where a body part is, from the root: the same walk as the draw and the matrices do. */
        private Matrix4f place(Form form)
        {
            if (form == this.root)
            {
                return new Matrix4f();
            }

            BodyPart part = partOf(form);
            Matrix4f parent = this.place(part.getManager().getOwner());
            Transform own = part.transform.get();

            return new Matrix4f(parent).mul(BodyPartConstraints.apply(form, parent, own, 0F).createMatrix());
        }

        private Matrix4f along(PathForm path, float progress)
        {
            return this.place(path).mul(path.getCurve().getMatrix(progress, false));
        }

        private ConstraintGraph graph()
        {
            return new ConstraintGraph(this.root, ConstraintNode.of(this.root, 0F), (form, bone) -> null);
        }

        /** Finds the targets as the client does, with its own walk. */
        private int solve()
        {
            ConstraintGraph graph = this.graph();
            Map<ConstraintTargets.Key, ConstraintTarget> own = new HashMap<>();
            ConstraintTargets targets = this.root.modifierPlayback.getConstraintTargets();

            this.root.modifierPlayback.setInstance(null);
            targets.setOwn(own);

            for (int i = 0; i < graph.getDepth(); i++)
            {
                for (ConstraintNode node : ConstraintNode.of(this.root, 0F))
                {
                    PathForm path = PathForm.find(this.root, node.constraint().member());

                    if (path != null && !graph.isCycle(node))
                    {
                        own.put(node.key(), ConstraintTarget.found(this.place(path), path));
                    }
                }

                targets.setOwn(own);
            }

            return graph.getDepth();
        }
    }

    private static void checkMembers()
    {
        expect(ConstraintMember.toRoot("", "2").equals("2"), "from the root it is the same");
        expect(ConstraintMember.toRoot("0/1", "../../2").equals("2"), "up to the root");
        expect(ConstraintMember.toRoot("0", "../..") == null, "past the root there is nothing");

        for (String owner : new String[] {"", "0", "0/1", "2"})
        {
            for (String member : new String[] {"0", "2", "0/1", "0/1/3", "1/0"})
            {
                expect(member.equals(ConstraintMember.toRoot(owner, ConstraintMember.fromRoot(owner, member))), "there and back: " + owner + " " + member);
            }
        }

        Tree tree = new Tree();

        expect(ConstraintMember.getCarriers(tree.root, "0/1", (form, bone) -> null).equals(List.of("#", "0#", "0/1#")), "what takes a part with it");
        expect(ConstraintMember.getCarriers(tree.root, "hand", (form, bone) -> bone.equals("hand") ? "arm" : null).equals(List.of("#", "#hand", "#arm")), "and a bone");
    }

    private static void checkBodyParts()
    {
        Tree tree = new Tree();
        Matrix4f rest = tree.place(tree.cart);

        expect(LimbConstraints.of(tree.cart, 0F) == LimbConstraints.NONE && tree.solve() == 0, "no constraints, nothing to do");

        FollowPathModifier follow = tree.follow(tree.root.modifiers, "2", tree.cart);

        expect(tree.solve() == 1, "one look is enough");

        /* The place and the turn are the ones of the path, and the size its own */
        Matrix4f placed = tree.place(tree.cart);
        Matrix4f goal = tree.along(tree.path, 0.5F);

        near(placed.getTranslation(new Vector3f()), goal.getTranslation(new Vector3f()), "a body part on a path of the same form");
        near(new Matrix4f().rotation(placed.getUnnormalizedRotation(new Quaternionf())), new Matrix4f().rotation(goal.getUnnormalizedRotation(new Quaternionf())), "turned with it");
        near(placed.getScale(new Vector3f()), rest.getScale(new Vector3f()), "with its size");

        follow.envelope.set(0.5F);
        tree.solve();
        near(tree.place(tree.cart).getTranslation(new Vector3f()), rest.getTranslation(new Vector3f()).lerp(goal.getTranslation(new Vector3f()), 0.5F), "half of the way");
        follow.envelope.set(0F);
        tree.solve();
        near(tree.place(tree.cart), rest, "none of it");
        follow.envelope.set(1F);

        /* What hangs from it goes with it, and is not constrained itself */
        tree.solve();
        near(tree.place(tree.flag), tree.place(tree.cart).mul(Tree.partOf(tree.flag).transform.get().createMatrix()), "what is on it");
        expect(ConstraintTable.collect(tree.root, (uid) -> 0).isEmpty(), "the whole form is not on the path");

        /* A form that brought its constraint from when it was the root of its own tree */
        Tree nested = new Tree();

        nested.follow(nested.cart.modifiers, ConstraintMember.fromRoot("0", "2"));
        nested.solve();
        near(nested.place(nested.cart), placed, "a constraint of the body part itself");
    }

    private static void checkCycles()
    {
        Tree tree = new Tree();
        Matrix4f rest = tree.place(tree.cart);

        tree.follow(tree.root.modifiers, "0/1", tree.cart);
        expect(tree.solve() == 0, "it carries its own path");
        near(tree.place(tree.cart), rest, "so it stays");

        /* The wagon goes on the path of the cart, which goes on the other path: looked for twice */
        tree = new Tree();
        tree.follow(tree.root.modifiers, "0/1", tree.wagon);
        tree.follow(tree.root.modifiers, "2", tree.cart);
        expect(tree.solve() == 2, "one after the other");
        near(tree.place(tree.wagon).getTranslation(new Vector3f()), tree.along(tree.carried, 0.5F).getTranslation(new Vector3f()), "a path that is taken along another");
        near(tree.place(tree.cart).getTranslation(new Vector3f()), tree.along(tree.path, 0.5F).getTranslation(new Vector3f()), "and the one that takes it");
    }

    /** The matrices the anchors, the gizmos and the picking read are the ones of the client: they find the targets by themselves. */
    private static void checkCollected()
    {
        LiveModifierClock.set(0F);

        Tree tree = new Tree();

        tree.follow(tree.root.modifiers, "0/1", tree.wagon);
        tree.follow(tree.root.modifiers, "2", tree.cart);
        tree.follow(tree.flag.modifiers, ConstraintMember.fromRoot("0/0", "2")).progress.set(0.2F);
        tree.follow(tree.root.modifiers, "0/1", tree.path);

        /* The path that carries the cart follows the one on the cart: neither of them can be known */
        tree.root.modifiers.getAllTyped().get(2).enabled.set(false);

        MatrixCache matrices = FormUtilsClient.collectMatrices(tree.root, null, 0F);

        for (Form form : new Form[] {tree.cart, tree.wagon, tree.flag, tree.path, tree.carried})
        {
            near(matrices.get(FormUtils.getPath(form)).matrix(), tree.place(form), "the matrices of the client have it in the same place: " + FormUtils.getPath(form));
        }

        near(tree.place(tree.flag).getTranslation(new Vector3f()), tree.along(tree.path, 0.2F).getTranslation(new Vector3f()), "a part of a part, from its own list");
        expect(tree.root.modifierPlayback.getConstraintTargets().getProblem(tree.root.modifiers.getAllTyped().get(0).instanceId.get()) == null, "nothing to tell");

        tree.root.modifiers.getAllTyped().get(2).enabled.set(true);
        FormUtilsClient.collectMatrices(tree.root, null, 0F);
        expect(tree.root.modifierPlayback.getConstraintTargets().getProblem(tree.root.modifiers.getAllTyped().get(1).instanceId.get()) == ConstraintTarget.Status.CYCLE, "each one carries the other");
        near(FormUtilsClient.collectPosedMatrices(tree.root, null, 0F).get("0").matrix(), Tree.partOf(tree.cart).transform.get().createMatrix(), "the pose alone has no constraints");
        LiveModifierClock.clear();
    }

    /** A bone of an arm, turned at rest and by its pose, on a path that is somewhere else. */
    private static void checkBones()
    {
        for (boolean inherits : new boolean[] {true, false})
        {
            Model model = new Model(new MolangParser());
            ModelGroup arm = createBone("arm", 4F, 20F, 0F);
            ModelGroup hand = createBone("hand", 6F, 8F, 1F);

            hand.initial.rotate.set(10F, 0F, 35F);
            hand.inheritsScale = inherits;
            arm.children.add(hand);
            model.topGroups.add(arm);
            model.initialize();
            model.resetPose();
            arm.current.rotate.set(40F, 20F, -15F);
            arm.current.scale.set(1.5F);
            hand.current.rotate.add(0F, 25F, 0F);
            hand.current.translate.add(1F, -2F, 3F);

            Matrix4f placed = new Matrix4f().translation(2F, 1F, 5F).rotateY(0.6F).scale(0.5F);
            Matrix4f goal = new Matrix4f().translation(-1F, 3F, 2F).rotateXYZ(0.3F, 1.1F, -0.2F);
            FollowPathModifier source = new FollowPathModifier();
            LimbConstraint constraint = new LimbConstraint(source, "hand", "", "0", 1F, (own, target, path) -> new ConstraintPose(
                target.getTranslation(new Vector3f()), target.getUnnormalizedRotation(new Quaternionf()), new Vector3f(own.size()).mul(2F)
            ));
            ConstraintTargets targets = new ConstraintTargets();
            Vector3f size = getBone(model, placed, "hand").getScale(new Vector3f());

            targets.setOwn(Map.of(new ConstraintTargets.Key(source.instanceId.get(), ConstraintMember.moved("", "hand")), ConstraintTarget.found(goal, null)));
            BoneConstraintApplier.apply(model, List.of(constraint), placed, "", targets);

            Matrix4f moved = getBone(model, placed, "hand");
            Quaternionf rest = RestFrames.get(hand).getUnnormalizedRotation(new Quaternionf()).mul(RestFrames.getRotation(hand));
            /* What is attached to a bone looks ahead when the bone is at rest without a turn of its own */
            Quaternionf expected = goal.getUnnormalizedRotation(new Quaternionf()).mul(new Quaternionf().rotationY((float) Math.PI)).mul(rest).mul(new Quaternionf().rotationY((float) Math.PI));

            near(moved.getTranslation(new Vector3f()), goal.getTranslation(new Vector3f()), "a bone on its place, taking the scale of the ones above: " + inherits);
            near(new Matrix4f().rotation(moved.getUnnormalizedRotation(new Quaternionf())), new Matrix4f().rotation(expected), "turned from how it is at rest: " + inherits);
            near(moved.getScale(new Vector3f()), size.mul(2F), "twice as big: " + inherits);
        }
    }

    /** The same on a skinned model, whose bones have axes of their own. */
    private static void checkSkinnedBones()
    {
        BOBJArmature armature = new BOBJArmature("armature");

        armature.addBone(new BOBJBone(0, "arm", "", new Matrix4f().translation(0.3F, 1.2F, 0F).rotateZ(1.2F)));
        armature.addBone(new BOBJBone(1, "hand", "arm", new Matrix4f().translation(0.8F, 0.9F, 0.1F).rotateXYZ(0.4F, 0.3F, 1.5F)));
        armature.initArmature();
        armature.bones.get("arm").transform.rotate.set(0.5F, 0.2F, -0.7F);
        armature.bones.get("hand").transform.translate.set(0.1F, 0.2F, 0F);

        Matrix4f placed = new Matrix4f().translation(2F, 1F, 5F).rotateY(0.6F).scale(0.5F);
        Matrix4f goal = new Matrix4f().translation(-1F, 3F, 2F).rotateXYZ(0.3F, 1.1F, -0.2F);
        FollowPathModifier source = new FollowPathModifier();
        LimbConstraint constraint = new LimbConstraint(source, "hand", "", "0", 1F, (own, target, path) -> new ConstraintPose(
            target.getTranslation(new Vector3f()), target.getUnnormalizedRotation(new Quaternionf()), own.size()
        ));
        ConstraintTargets targets = new ConstraintTargets();

        targets.setOwn(Map.of(new ConstraintTargets.Key(source.instanceId.get(), ConstraintMember.moved("", "hand")), ConstraintTarget.found(goal, null)));
        BoneConstraintApplier.apply(new BOBJModel(armature, null, false), List.of(constraint), placed, "", targets);
        armature.setupMatrices();

        BOBJBone hand = armature.bones.get("hand");
        Matrix4f moved = new Matrix4f(placed).mul(hand.mat);

        near(moved.getTranslation(new Vector3f()), goal.getTranslation(new Vector3f()), "a skinned bone on its place");
        near(new Matrix4f().rotation(moved.getUnnormalizedRotation(new Quaternionf())), new Matrix4f().rotation(goal.getUnnormalizedRotation(new Quaternionf()).mul(hand.boneMat.getUnnormalizedRotation(new Quaternionf()))), "turned from how it is at rest");
    }

    /** A tail of four bones with a cube at the end, turned at rest and by the pose, on a body that is scaled. */
    private static Model createTail(boolean bent)
    {
        Model model = new Model(new MolangParser());
        ModelGroup body = createBone("body", 0F, 12F, 0F);
        ModelGroup above = body;

        for (int i = 0; i < 4; i++)
        {
            ModelGroup bone = createBone("tail" + i, 0F, 12F - i * 0.5F, 4F + i * 5F);

            bone.initial.rotate.x = i == 1 ? 15F : 0F;
            above.children.add(bone);
            above = bone;
        }

        ModelCube cube = new ModelCube();

        cube.origin.set(-1F, 9.5F, 19F);
        cube.size.set(2F, 2F, 6F);
        above.cubes.add(cube);
        model.topGroups.add(body);
        model.initialize();
        model.resetPose();
        body.current.scale.set(1.25F);
        body.current.rotate.set(10F, 30F, 0F);

        if (bent)
        {
            model.getGroup("tail1").current.rotate.add(-25F, 20F, 0F);
            model.getGroup("tail2").current.rotate.add(-10F, 40F, 0F);
            model.getGroup("tail3").current.rotate.add(30F, 0F, 0F);
        }

        return model;
    }

    private static final List<String> TAIL = List.of("tail0", "tail1", "tail2", "tail3");

    private static SplineIkApplier.Chain chain(SplineIkGoal goal, float amount, PathForm path, List<String> bones)
    {
        return new SplineIkApplier.Chain(goal, amount, new Matrix4f().translation(0.2F, 1F, 0.1F).rotateY(0.4F).scale(0.3F), path.getCurve(), bones);
    }

    /** The places of the joints, as what is drawn with them has them. */
    private static List<Vector3f> getPlaces(Model model)
    {
        List<Vector3f> places = new ArrayList<>();

        for (String bone : TAIL)
        {
            places.add(pose(model.getGroup(bone)).transformPosition(new Vector3f(model.getGroup(bone).current.pivot).div(16F)));
        }

        places.add(pose(model.getGroup("tail3")).transformPosition(new Vector3f(0F, 10.5F, 25F).div(16F)));

        return places;
    }

    private static void checkSplines()
    {
        PathForm path = createPath(false);
        SplineIkGoal plain = new SplineIkGoal(4, false, false, false, 0F);

        for (boolean bent : new boolean[] {false, true})
        {
            Model model = createTail(bent);
            List<Vector3f> before = getPlaces(model);
            SplineIkApplier.Chain chain = chain(plain, 1F, path, TAIL);

            for (int i = 0; i < before.size(); i++)
            {
                near(SplineIkApplier.getJoints(model, TAIL).get(i), before.get(i), "the joints are where the bones are drawn: " + i);
            }

            SplineIkApplier.apply(model, chain);

            List<Vector3f> places = getPlaces(model);

            near(places.get(0), chain.target().transformPosition(path.getCurve().getPoint(0)), "it starts where the path does");

            for (int i = 0; i < places.size(); i++)
            {
                Vector3f local = chain.target().invert(new Matrix4f()).transformPosition(new Vector3f(places.get(i)));

                expect(getDistance(path.getCurve(), local) < 0.02F, "every joint is on the path: " + i + " " + getDistance(path.getCurve(), local));
                expect(i == 0 || Math.abs(places.get(i).distance(places.get(i - 1)) - before.get(i).distance(before.get(i - 1))) < 1E-3F, "the bones keep their length: " + i);
            }

            /* The same with its place kept */
            model = createTail(bent);
            SplineIkApplier.apply(model, chain(new SplineIkGoal(4, true, false, false, 0F), 1F, path, TAIL));
            near(getPlaces(model).get(0), before.get(0), "the path comes to it");
            near(new Vector3f(getPlaces(model).get(4)).sub(before.get(0)), new Vector3f(places.get(4)).sub(places.get(0)), "with the same shape");

            /* Stretched, and as thick as the points say: the joints are where they have to be all the same */
            model = createTail(bent);
            chain = chain(new SplineIkGoal(4, false, true, true, 0F), 1F, path, TAIL);
            SplineIkApplier.apply(model, chain);
            places = getPlaces(model);
            near(places.get(4), chain.target().transformPosition(path.getCurve().getPoint(path.getCurve().getSize() - 1)), "it ends where the path does");

            for (int i = 0; i < places.size(); i++)
            {
                Vector3f local = chain.target().invert(new Matrix4f()).transformPosition(new Vector3f(places.get(i)));

                expect(getDistance(path.getCurve(), local) < 0.02F, "stretched, every joint is on the path: " + i);
            }

            /* No influence */
            model = createTail(bent);
            SplineIkApplier.apply(model, chain(plain, 0F, path, TAIL));

            for (int i = 0; i < before.size(); i++)
            {
                near(getPlaces(model).get(i), before.get(i), "none of it: " + i);
            }
        }

        checkThickness(path);
        checkSingle(path);
        checkTwist(path);
    }

    /** A bone that is thicker does not make the next one thicker too, nor leans it. */
    private static void checkThickness(PathForm path)
    {
        Model model = createTail(true);

        SplineIkApplier.apply(model, chain(new SplineIkGoal(4, false, false, true, 0F), 1F, path, TAIL));

        for (String bone : TAIL)
        {
            Matrix4f matrix = pose(model.getGroup(bone));
            Vector3f x = matrix.getColumn(0, new Vector3f());
            Vector3f y = matrix.getColumn(1, new Vector3f());
            Vector3f z = matrix.getColumn(2, new Vector3f());

            expect(Math.abs(x.dot(y)) + Math.abs(y.dot(z)) + Math.abs(z.dot(x)) < 1E-3F, "nothing leans: " + bone);
            expect(Math.abs(x.length() - y.length()) < 1E-3F && x.length() > 1.2F && x.length() < 2.6F, "as thick as the points: " + bone + " " + x.length());
        }

        expect(Math.abs(pose(model.getGroup("tail0")).getColumn(0, new Vector3f()).length() - pose(model.getGroup("tail3")).getColumn(0, new Vector3f()).length()) > 0.05F, "each one its own");
    }

    /** One bone does not bend: it points along the path. */
    private static void checkSingle(PathForm path)
    {
        Model model = createTail(false);
        SplineIkApplier.Chain chain = chain(new SplineIkGoal(1, false, false, false, 0F), 1F, path, List.of("tail3"));

        SplineIkApplier.apply(model, chain);

        Vector3f way = getPlaces(model).get(4).sub(getPlaces(model).get(3)).normalize();
        Vector3f start = chain.target().transformPosition(path.getCurve().getPoint(0));

        near(getPlaces(model).get(3), start, "one bone starts on the path");
        expect(way.dot(chain.target().transformPosition(path.getCurve().getPoint(4)).sub(start).normalize()) > 0.95F, "and goes along it");
    }

    private static void checkTwist(PathForm path)
    {
        Model plain = createTail(false);
        Model turned = createTail(false);

        SplineIkApplier.apply(plain, chain(new SplineIkGoal(4, false, false, false, 0F), 1F, path, TAIL));
        SplineIkApplier.apply(turned, chain(new SplineIkGoal(4, false, false, false, 90F), 1F, path, TAIL));

        for (int i = 0; i < 4; i++)
        {
            Quaternionf from = pose(plain.getGroup(TAIL.get(i))).getUnnormalizedRotation(new Quaternionf());
            Quaternionf to = pose(turned.getGroup(TAIL.get(i))).getUnnormalizedRotation(new Quaternionf());

            near(getPlaces(turned).get(i), getPlaces(plain).get(i), "turned around itself it stays on the path: " + i);
            expect(Math.abs(to.mul(from.conjugate()).angle() - Math.PI / 2D) < 0.01D, "by as much as it says: " + i);
        }
    }

    private static float getDistance(PathCurve curve, Vector3f place)
    {
        float best = Float.MAX_VALUE;

        for (int i = 1; i < curve.getSize(); i++)
        {
            Vector3f from = curve.getPoint(i - 1);
            Vector3f way = curve.getPoint(i).sub(from);
            float along = Math.max(0F, Math.min(1F, new Vector3f(place).sub(from).dot(way) / way.lengthSquared()));

            best = Math.min(best, place.distance(from.fma(along, way)));
        }

        return best;
    }

    /** The curve that is made for a chain leaves it where it is, with fewer points than bones when it can. */
    private static void checkCreated()
    {
        List<Vector3f> straight = new ArrayList<>();
        List<Vector3f> curled = new ArrayList<>();

        for (int i = 0; i <= 12; i++)
        {
            straight.add(new Vector3f(0F, 0F, i * 0.3F));
            curled.add(new Vector3f((float) Math.sin(i * 0.25F), i * 0.1F, (float) Math.cos(i * 0.25F)));
        }

        expect(CurveFit.create(straight, 12).size() == 5, "a point for every three bones: " + CurveFit.create(straight, 12).size());
        expect(CurveFit.create(straight.subList(0, 2), 12).size() == 2, "one bone has two");

        for (boolean bent : new boolean[] {false, true})
        {
            Model model = createTail(bent);
            List<Vector3f> before = getPlaces(model);
            PathForm path = new PathForm();

            path.points.set(CurveFit.create(SplineIkApplier.getJoints(model, TAIL), path.detail.get()));
            SplineIkApplier.apply(model, new SplineIkApplier.Chain(new SplineIkGoal(4, false, false, false, 0F), 1F, new Matrix4f(), path.getCurve(), TAIL));

            for (int i = 0; i < before.size(); i++)
            {
                expect(getPlaces(model).get(i).distance(before.get(i)) < 0.01F, "the model does not move: " + i + " " + getPlaces(model).get(i).distance(before.get(i)));
            }
        }

        PathForm path = new PathForm();

        path.points.set(CurveFit.create(curled, path.detail.get()));
        expect(path.points.get().size() < curled.size(), "fewer points than joints on a smooth curl: " + path.points.get().size());
    }

    /** The same on a skinned model, where the scale of a bone is taken from the one above too. */
    private static void checkSkinnedSplines()
    {
        BOBJArmature armature = new BOBJArmature("armature");

        armature.addBone(new BOBJBone(0, "body", "", new Matrix4f().translation(0F, 1F, 0F)));

        for (int i = 0; i < 3; i++)
        {
            armature.addBone(new BOBJBone(i + 1, "tail" + i, i == 0 ? "body" : "tail" + (i - 1), new Matrix4f().translation(0F, 1F, 0.3F + i * 0.4F).rotateX((float) Math.PI / 2F).rotateY(i * 0.3F)));
        }

        armature.initArmature();
        armature.bones.get("body").transform.scale.set(1.5F);
        armature.bones.get("tail1").transform.rotate.set(0.3F, 0F, 0.5F);

        BOBJModel model = new BOBJModel(armature, null, false);
        PathForm path = createPath(false);
        List<String> bones = List.of("tail0", "tail1", "tail2");

        for (boolean shaped : new boolean[] {false, true})
        {
            List<Vector3f> before = SplineIkApplier.getJoints(model, bones);
            SplineIkApplier.Chain chain = chain(new SplineIkGoal(3, false, shaped, shaped, 0F), 1F, path, bones);

            SplineIkApplier.apply(model, chain);
            armature.setupMatrices();

            for (int i = 0; i < bones.size(); i++)
            {
                Vector3f place = armature.bones.get(bones.get(i)).mat.getTranslation(new Vector3f());

                expect(getDistance(path.getCurve(), chain.target().invert(new Matrix4f()).transformPosition(new Vector3f(place))) < 0.02F, "a skinned joint is on the path: " + i + " " + shaped);
                near(SplineIkApplier.getJoints(model, bones).get(i), place, "and it is measured there");
            }

            expect(shaped || Math.abs(SplineIkApplier.getJoints(model, bones).get(3).distance(SplineIkApplier.getJoints(model, bones).get(2)) - before.get(3).distance(before.get(2))) < 1E-3F, "the last one keeps its length");
        }
    }

    /** A path that hangs from any bone of the chain goes with it. */
    private static void checkSplineCycles()
    {
        ConstraintMember.BoneParents parents = (form, bone) -> bone.startsWith("tail") && !bone.equals("tail0") ? "tail" + (Integer.parseInt(bone.substring(4)) - 1) : bone.equals("tail0") ? "body" : null;

        for (int chain = 0; chain <= 4; chain++)
        {
            ModelForm root = new ModelForm();
            BodyPart part = new BodyPart("0");
            SplineIkModifier modifier = new SplineIkModifier();

            part.setForm(createPath(false));
            part.bone.set("tail1");
            root.parts.addBodyPart(part);
            modifier.targetMember.set("0");
            modifier.chainLength.set(chain);
            modifier.targetFilter.targets.set(Set.of("limb/tail3"));
            root.modifiers.addModifier(modifier);

            List<ConstraintNode> nodes = ConstraintNode.of(root, 0F);

            expect(nodes.size() == 1 && nodes.get(0).problem() == null, "it is on the bone");
            expect(new ConstraintGraph(root, nodes, parents).isCycle(nodes.get(0)) == (chain == 0 || chain >= 3), "the path hangs from the chain: " + chain);
            expect(nodes.get(0).constraint().goal().solve(null, null, null) == null, "the stage of the constraints leaves it alone");
        }

        Modifier copy = ModifierRegistry.INSTANCE.fromData(ModifierRegistry.INSTANCE.toData(new SplineIkModifier()).asMap());

        expect(copy instanceof SplineIkModifier && copy.targetFilter.getScope() == ModifierScope.LIMB, "it is saved and loaded, for bones");
    }

    private static ModelGroup createBone(String id, float x, float y, float z)
    {
        ModelGroup group = new ModelGroup(id);

        group.initial.translate.set(x, y, z);
        group.initial.pivot.set(x, y, z);

        return group;
    }

    /** Where a bone ends up, as what is attached to it goes. */
    private static Matrix4f getBone(Model model, Matrix4f placed, String bone)
    {
        ModelGroup group = model.getGroup(bone);
        Vector3f pivot = group.current.pivot;

        return new Matrix4f(placed).rotateY((float) Math.PI).mul(pose(group)).translate(pivot.x / 16F, pivot.y / 16F, pivot.z / 16F).rotateY((float) Math.PI);
    }

    /** What the renderers of a model do to a group and the ones above it. */
    private static Matrix4f pose(ModelGroup group)
    {
        Matrix4f matrix = group.parent == null ? new Matrix4f() : pose(group.parent);
        Matrix4f unscale = group.createUnscaleMatrix();
        Vector3f translate = group.current.translate;
        Vector3f pivot = group.current.pivot;

        matrix.translate(-(translate.x - pivot.x) / 16F, (translate.y - pivot.y) / 16F, (translate.z - pivot.z) / 16F).translate(pivot.x / 16F, pivot.y / 16F, pivot.z / 16F);

        if (unscale != null)
        {
            matrix.mul(unscale);
        }

        return matrix.rotate(group.evaluatedRotation()).scale(group.current.scale).translate(-pivot.x / 16F, -pivot.y / 16F, -pivot.z / 16F);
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
        checkMembers();
        checkBodyParts();
        checkCycles();
        checkCollected();
        checkBones();
        checkSkinnedBones();
        checkSplines();
        checkCreated();
        checkSkinnedSplines();
        checkSplineCycles();
        checkLook();
        checkLookingReplays();
        checkLookingParts();
        System.out.println("The constraints take the actors where they have to.");
    }
}
