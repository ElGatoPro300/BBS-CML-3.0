import mchorse.bbs_mod.BBSSettings;

import mchorse.bbs_mod.film.FilmEntities;
import mchorse.bbs_mod.forms.entities.IEntity;
import java.lang.reflect.Proxy;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.cubic.render.ModelPivotFrames;
import java.util.Random;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.modifiers.types.variables.DeclaredVariable;
import mchorse.bbs_mod.modifiers.types.variables.RuleLink;
import mchorse.bbs_mod.modifiers.types.variables.RuleShape;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.settings.values.core.ValueForm;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.film.replays.ModifierParts;
import mchorse.bbs_mod.film.replays.ReplayReferences;
import mchorse.bbs_mod.forms.PartMoves;
import mchorse.bbs_mod.forms.PartPlaces;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.modifiers.array.ArrayModifier;
import mchorse.bbs_mod.camera.clips.modifiers.TrackerClip;
import mchorse.bbs_mod.cubic.ik.IKReach;
import mchorse.bbs_mod.modifiers.trail.TrailCopyPath;
import java.util.function.DoubleFunction;
import mchorse.bbs_mod.modifiers.trail.CopyGroups;
import mchorse.bbs_mod.modifiers.trail.TrailAnchor;
import mchorse.bbs_mod.modifiers.trail.CopyEnvironment;
import mchorse.bbs_mod.modifiers.trail.CopyInstance;
import mchorse.bbs_mod.modifiers.trail.TrailAxis;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.constraint.KeptTargets;
import mchorse.bbs_mod.modifiers.constraint.SplineThickness;
import mchorse.bbs_mod.modifiers.constraint.LimitRotationGoal;
import mchorse.bbs_mod.cubic.ik.BoneTail;
import mchorse.bbs_mod.film.replays.ReplayCopies;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.modifiers.constraint.FollowPathGoal;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.forms.path.HandleKind;
import mchorse.bbs_mod.forms.path.PathHandles;
import mchorse.bbs_mod.forms.path.PathCurveKind;
import mchorse.bbs_mod.forms.path.PathPointKeys;
import mchorse.bbs_mod.forms.path.PathPointTransform;
import mchorse.bbs_mod.forms.path.PathPointTracks;
import mchorse.bbs_mod.forms.path.ValuePathPoint;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.cubic.ik.RigBones;
import mchorse.bbs_mod.cubic.ik.RigControls;
import mchorse.bbs_mod.cubic.ik.RigLooks;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import java.nio.file.Files;
import java.nio.file.Path;
import mchorse.bbs_mod.modifiers.constraint.ConstraintFrame;
import mchorse.bbs_mod.modifiers.constraint.ConstraintGoal;
import mchorse.bbs_mod.modifiers.constraint.ConstraintReading;
import mchorse.bbs_mod.modifiers.constraint.ConstraintSpace;
import mchorse.bbs_mod.modifiers.constraint.CopyAxes;
import mchorse.bbs_mod.modifiers.constraint.CopyGoal;
import mchorse.bbs_mod.modifiers.constraint.CopyKind;
import mchorse.bbs_mod.modifiers.constraint.CopyLocationModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyMix;
import mchorse.bbs_mod.modifiers.constraint.CopyModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyRotationModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyScaleModifier;
import org.joml.Vector3d;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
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
import mchorse.bbs_mod.cubic.constraints.BoneSpace;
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
        /** Where the camera is: the matrices are measured from it. */
        private final Vector3d origin = new Vector3d();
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
        public Vector3d origin()
        {
            return new Vector3d(this.origin);
        }

        /** Takes the camera somewhere else. */
        private void look(double x, double y, double z)
        {
            this.origin.add(x, y, z);
            this.places.forEach((place) -> place.translateLocal((float) -x, (float) -y, (float) -z));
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
        return new LookAtGoal(way, false, forward, up, ConstraintAxis.Y, limit, new Vector3f(), new LookAtGoal.Slide(3F, -1F, 2F, -1F, 1F), 0F);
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

        LookAtGoal raised = new LookAtGoal(LookAtWay.UP, false, ConstraintAxis.Z, ConstraintAxis.Y, ConstraintAxis.Y, 180F, new Vector3f(1F, 0F, 0F), null, 0F);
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

    private static CopyModifier copy(CopyKind kind)
    {
        return switch (kind)
        {
            case LOCATION -> new CopyLocationModifier();
            case ROTATION -> new CopyRotationModifier();
            case SCALE -> new CopyScaleModifier();
        };
    }

    private static void keep(CopyModifier copy, Vector3f offset, String name)
    {
        expect(offset != null, "there is something to keep: " + name);
        copy.offsetX.set(offset.x);
        copy.offsetY.set(offset.y);
        copy.offsetZ.set(offset.z);
    }

    private static Matrix4f turn(Matrix4f matrix)
    {
        return new Matrix4f().rotation(matrix.getUnnormalizedRotation(new Quaternionf()));
    }

    /** From a replay to another: every way to mix them, and the numbers of the world wherever the camera is. */
    private static void checkCopies()
    {
        Scene scene = new Scene();
        CopyModifier copy = copy(CopyKind.LOCATION);
        Matrix4f own = new Matrix4f(scene.places.get(1));

        copy.targetReplay.set("replay-0");
        scene.context.addModifier(copy);
        near(scene.actor(), new Matrix4f(own).setTranslation(3F, 1F, -2F), "where the target is, turned as it was");
        expect(scene.resolve(1).shadow() == 0F, "its shadow goes with it");
        copy.y.set(false);
        copy.offsetX.set(1F);
        near(place(scene), new Vector3f(4F, 5F, -2F), "some of the axes and an offset");
        copy.invertX.set(true);
        scene.look(20D, 3D, -7D);
        near(place(scene), new Vector3f(-2F, 5F, -2F).sub(20F, 3F, -7F), "the other side of the world, wherever the camera is");
        copy.mix.set(CopyMix.ADD.id);
        near(place(scene), new Vector3f(7F, 5F, 2F).sub(20F, 3F, -7F), "added to its own");
        scene.look(-20D, -3D, 7D);

        scene = new Scene();
        copy = copy(CopyKind.ROTATION);
        copy.targetReplay.set("replay-0");
        scene.context.addModifier(copy);
        scene.places.get(0).rotateX(0.3F);

        Quaternionf mine = own.getUnnormalizedRotation(new Quaternionf());
        Quaternionf target = scene.places.get(0).getUnnormalizedRotation(new Quaternionf());

        near(scene.actor(), new Matrix4f(own).rotate(new Quaternionf(mine).conjugate().mul(target)), "turned as the target, where it was");
        copy.mix.set(CopyMix.BEFORE.id);
        near(turn(scene.actor()), new Matrix4f().rotation(new Quaternionf(target).mul(mine)), "as if the target carried it");
        copy.mix.set(CopyMix.AFTER.id);
        near(turn(scene.actor()), new Matrix4f().rotation(new Quaternionf(mine).mul(target)), "as if the target hung from it");
        copy.mix.set(CopyMix.ADD.id);
        near(turn(scene.actor()), new Matrix4f().rotationYXZ(0.7F - 0.4F, 0.3F, 0F), "each angle added");
        copy.mix.set(CopyMix.REPLACE.id);
        copy.x.set(false);
        copy.invertY.set(true);
        near(turn(scene.actor()), new Matrix4f().rotationYXZ(-0.7F, 0F, 0F), "only some axes, and the other way");

        scene = new Scene();

        CopyScaleModifier scale = new CopyScaleModifier();

        scale.targetReplay.set("replay-0");
        scene.context.addModifier(scale);
        scene.places.get(0).scale(1F, 2F, 4F);
        scene.places.get(1).scale(3F);
        near(scene.actor().getScale(new Vector3f()), new Vector3f(1F, 2F, 4F), "as big as the target");
        scale.even.set(true);
        near(scene.actor().getScale(new Vector3f()), new Vector3f(2F), "as big on every axis");
        scale.mix.set(CopyMix.MULTIPLY.id);
        scale.invertX.set(true);
        scale.offsetZ.set(1F);
        near(scene.actor().getScale(new Vector3f()), new Vector3f(1.5F, 6F, 9F), "that many times its own");
        expect(ModifierRegistry.INSTANCE.fromData(ModifierRegistry.INSTANCE.toData(scale).asMap()).toData().equals(scale.toData()), "it is saved and loaded");
    }

    /** What a replay is by itself is measured from its anchor, and the kept offset leaves everything where it was. */
    private static void checkCopiedSpaces()
    {
        for (CopyKind kind : CopyKind.values())
        {
            for (CopyMix mix : kind.mixes)
            {
                for (int i = 0; i < 4; i++)
                {
                    String name = kind + " " + mix + " " + i;
                    Scene scene = new Scene();
                    CopyModifier copy = copy(kind);
                    Anchor anchor = new Anchor(0, "", false, false);

                    anchor.offset.translation(1F, 2F, 3F).rotateYXZ(0.2F, 0.5F, 0.1F).scale(2F);
                    scene.forms.get(2).anchor.set(anchor);
                    scene.places.get(0).rotateX(0.3F);
                    scene.places.get(1).rotateZ(0.4F).scale(1.5F);
                    scene.look(4D, -2D, 9D);

                    Matrix4f before = scene.actor();

                    copy.targetReplay.set("replay-2");
                    copy.mix.set(mix.id);
                    copy.targetLocal.set(i % 2 == 1);
                    copy.ownLocal.set(i > 1);
                    copy.invertY.set(i == 3);
                    scene.context.addModifier(copy);

                    if (mix == CopyMix.REPLACE && i == 1)
                    {
                        /* The actor has no anchor, so what the other one does on its own goes to the world */
                        ConstraintPose local = ConstraintPose.of(anchor.offset);
                        ConstraintPose reached = ConstraintPose.of(scene.actor());

                        switch (kind)
                        {
                            case LOCATION -> near(reached.place(), new Vector3f(local.place()).sub(4F, -2F, 9F), "the place on its anchor");
                            case ROTATION -> near(new Matrix4f().rotation(reached.turn()), new Matrix4f().rotation(local.turn()), "the turn on its anchor");
                            case SCALE -> near(reached.size(), local.size(), "the size on its anchor");
                        }
                    }

                    keep(copy, ConstraintResolver.findKept(scene, scene.hold(1), scene.places.get(1), 1, copy.instanceId.get()), name);
                    near(scene.actor(), before, "it stays where it is: " + name);
                }
            }
        }
    }

    /** On body parts of the same form: what one does on what it hangs from. */
    private static void checkCopiedParts()
    {
        LiveModifierClock.set(0F);

        for (CopyKind kind : CopyKind.values())
        {
            Tree tree = new Tree();
            CopyModifier copy = copy(kind);
            Transform flag = Tree.partOf(tree.flag).transform.get();

            flag.scale.set(3F);
            copy.targetMember.set("0/0");
            copy.targetLocal.set(true);
            copy.ownLocal.set(true);
            copy.targetFilter.scope.set(ModifierScope.LIMB.id);
            copy.targetFilter.targets.set(Set.of(Tree.self(tree.wagon)));
            tree.root.modifiers.addModifier(copy);

            Matrix4f before = Tree.partOf(tree.wagon).transform.get().createMatrix();
            ConstraintPose reached = ConstraintPose.of(FormUtilsClient.collectMatrices(tree.root, null, 0F).get("1").matrix());
            ConstraintPose local = ConstraintPose.of(flag.createMatrix());

            near(kind == CopyKind.LOCATION ? local.place() : new Vector3f(-2F, 0F, 0F), reached.place(), "its place on what it hangs from: " + kind);
            near(new Matrix4f().rotation(kind == CopyKind.ROTATION ? local.turn() : ConstraintPose.of(before).turn()), new Matrix4f().rotation(reached.turn()), "its turn on it: " + kind);
            near(kind == CopyKind.SCALE ? local.size() : new Vector3f(2F), reached.size(), "its size on it: " + kind);

            keep(copy, tree.root.modifierPlayback.getConstraintTargets().findKept(copy.instanceId.get(), () -> FormUtilsClient.collectMatrices(tree.root, null, 0F)), "a part " + kind);
            near(FormUtilsClient.collectMatrices(tree.root, null, 0F).get("1").matrix(), before, "a body part stays where it is: " + kind);
        }

        LiveModifierClock.clear();
    }

    /** What a bone says as a target is what the stage of the bones measures it with, and a copy of it does the same pose. */
    private static void checkCopiedBones()
    {
        checkCopiedBones(createArms(), "left", "right");

        BOBJArmature armature = new BOBJArmature("armature");

        armature.addBone(new BOBJBone(0, "body", "", new Matrix4f().translation(0.3F, 1.2F, 0F).rotateZ(1.2F)));
        armature.addBone(new BOBJBone(1, "left", "body", new Matrix4f().translation(0.8F, 0.9F, 0.1F).rotateXYZ(0.4F, 0.3F, 1.5F)));
        armature.addBone(new BOBJBone(2, "right", "", new Matrix4f().translation(-0.8F, 0.9F, 0.1F).rotateXYZ(-0.2F, 2.3F, 0.5F)));
        armature.initArmature();
        armature.bones.get("body").transform.rotate.set(0.5F, 0.2F, -0.7F);
        armature.bones.get("left").transform.translate.set(0.1F, 0.2F, 0.3F);
        armature.bones.get("left").transform.rotate.set(0.3F, -0.4F, 0.6F);
        armature.bones.get("left").transform.scale.set(1F, 2F, 3F);
        armature.bones.get("right").transform.rotate.set(0.1F, 0.1F, 0.9F);
        checkCopiedBones(new BOBJModel(armature, null, false), "left", "right");
    }

    private static Model createArms()
    {
        Model model = new Model(new MolangParser());
        ModelGroup body = createBone("body", 0F, 12F, 0F);
        ModelGroup left = createBone("left", 4F, 20F, 0F);
        ModelGroup right = createBone("right", -4F, 20F, 2F);

        body.initial.rotate.set(20F, 10F, 0F);
        left.initial.rotate.set(10F, 0F, 35F);
        right.initial.rotate.set(0F, 50F, -15F);
        body.children.add(left);
        model.topGroups.add(body);
        model.topGroups.add(right);
        model.initialize();
        model.resetPose();
        body.current.rotate.add(40F, 20F, -15F);
        body.current.scale.set(1.5F);
        left.current.rotate.add(25F, -30F, 12F);
        left.current.translate.add(1F, -2F, 3F);
        left.current.scale.set(1F, 2F, 3F);
        right.current.rotate.add(5F, 5F, 50F);

        return model;
    }

    private static ConstraintReading read(IModel model, String bone)
    {
        MatrixCache matrices = new MatrixCache();

        new ModelInstance("check", model, null, null).captureMatrices(matrices);

        return BoneSpace.read(model, model.getBone(bone), matrices.get(bone));
    }

    /** As it is captured and drawn by the walk of a form. */
    private static Matrix4f capture(IModel model, Matrix4f placed, String bone)
    {
        MatrixCache matrices = new MatrixCache();

        new ModelInstance("check", model, null, null).captureMatrices(matrices);

        return new Matrix4f(placed).rotateY((float) Math.PI).mul(matrices.get(bone).matrix());
    }

    private static void near(ConstraintFrame frame, ConstraintFrame expected, String name)
    {
        near(new Vector3f((float) frame.place().x, (float) frame.place().y, (float) frame.place().z), new Vector3f((float) expected.place().x, (float) expected.place().y, (float) expected.place().z), "place: " + name);
        near(new Matrix4f().rotation(frame.turn()), new Matrix4f().rotation(expected.turn()), "turn: " + name);
        near(frame.size(), expected.size(), "size: " + name);
    }

    private static void checkCopiedBones(IModel model, String from, String to)
    {
        String name = model.getClass().getSimpleName() + " ";
        Matrix4f placed = new Matrix4f().translation(2F, 1F, 5F).rotateY(0.6F).scale(0.5F);
        CopyModifier[] copies = new CopyModifier[CopyKind.values().length];
        List<LimbConstraint> constraints = new ArrayList<>();
        Map<ConstraintTargets.Key, ConstraintTarget> own = new HashMap<>();
        ConstraintTargets targets = new ConstraintTargets();
        ConstraintFrame local = read(model, from).local();

        for (int i = 0; i < copies.length; i++)
        {
            CopyModifier copy = copy(CopyKind.values()[i]);

            copies[i] = copy;
            constraints.add(new LimbConstraint(copy, to, "", from, 1F, new CopyGoal(
                copy.getKind(), CopyMix.REPLACE, true, true, new CopyAxes(true, true, true), new CopyAxes(false, false, false), new Vector3f(), false, 0F
            )));
            own.put(new ConstraintTargets.Key(copy.instanceId.get(), ConstraintMember.moved("", to)), ConstraintTarget.found(capture(model, placed, from), null, read(model, from)));
        }

        /* What the stage measures of a bone and what it says as a target are the same numbers */
        for (String bone : List.of(from, to))
        {
            Modifier source = new CopyLocationModifier();
            ConstraintTargets probe = new ConstraintTargets();
            ConstraintFrame[] measured = new ConstraintFrame[1];

            probe.setOwn(Map.of(new ConstraintTargets.Key(source.instanceId.get(), ConstraintMember.moved("", bone)), ConstraintTarget.found(capture(model, placed, bone), null, read(model, bone))));
            BoneConstraintApplier.apply(model, List.of(new LimbConstraint(source, bone, "", bone, 1F, new ConstraintGoal()
            {
                @Override
                public boolean readsSpace()
                {
                    return true;
                }

                @Override
                public ConstraintPose solve(ConstraintPose pose, Matrix4f target, PathForm path)
                {
                    return null;
                }

                @Override
                public ConstraintPose solve(ConstraintPose pose, ConstraintSpace space)
                {
                    measured[0] = space.base().toLocal(pose);
                    near(ConstraintFrame.of(pose), ConstraintFrame.of(space.seen()), name + "a bone is seen where it is " + bone);
                    near(measured[0], space.local(), name + "as a target and as the one that is constrained " + bone);

                    return null;
                }
            })), placed, "", probe);
            expect(measured[0] != null, name + "it was asked for");
        }

        targets.setOwn(own);
        BoneConstraintApplier.apply(model, constraints, placed, "", targets);
        near(read(model, to).local(), local, name + "the other bone does the same pose");

        /* In the scene: turned as the other, whatever axes each one has at rest */
        LimbConstraint seen = new LimbConstraint(copies[1], to, "", from, 1F, new CopyGoal(
            CopyKind.ROTATION, CopyMix.REPLACE, false, false, new CopyAxes(true, true, true), new CopyAxes(false, false, false), new Vector3f(), false, 0F
        ));

        BoneConstraintApplier.apply(model, List.of(seen), placed, "", targets);

        Quaternionf a = capture(model, placed, from).getUnnormalizedRotation(new Quaternionf()).mul(read(model, from).front());
        Quaternionf b = capture(model, placed, to).getUnnormalizedRotation(new Quaternionf()).mul(read(model, to).front());

        near(new Matrix4f().rotation(b), new Matrix4f().rotation(a), name + "turned the same in the scene");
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

            for (int i = 0; i < graph.getDepth((node) -> true); i++)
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

            return graph.getDepth((node) -> true);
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

    /** Many parts that follow the one before with several constraints each: every one of them is worked out once. */
    private static void checkChain()
    {
        LabelForm root = new LabelForm();
        int links = 40;

        for (int i = 0; i <= links; i++)
        {
            BodyPart part = new BodyPart(String.valueOf(i));

            part.setForm(new LabelForm());
            root.parts.addBodyPart(part);

            for (CopyModifier copy : i == 0 ? List.<CopyModifier>of() : List.of(new CopyLocationModifier(), new CopyRotationModifier(), new CopyScaleModifier()))
            {
                copy.targetMember.set("../" + (i - 1));
                part.getForm().modifiers.addModifier(copy);
            }
        }

        ConstraintGraph graph = new ConstraintGraph(root, ConstraintNode.of(root, 0F), (form, bone) -> null);

        expect(graph.getDepth((node) -> true) == links, "the chain is posed once for each link: " + graph.getDepth((node) -> true));
        expect(graph.getDepth((node) -> node.constraint().source() instanceof CopyScaleModifier) == links, "only the ones that are asked for count");
    }

    /** The bones that are placed alone are where they are when the whole model is. */
    private static void checkPlacedAlone()
    {
        Random random = new Random(7L);

        for (int i = 0; i < 50; i++)
        {
            int count = 2 + random.nextInt(20);
            Model model = new Model(new MolangParser());
            BOBJArmature armature = new BOBJArmature("armature");
            List<ModelGroup> groups = new ArrayList<>();
            Set<String> all = new HashSet<>();

            for (int j = 0; j < count; j++)
            {
                int above = j == 0 ? -1 : random.nextInt(j + 1) - 1;
                ModelGroup group = createBone("bone" + j, random.nextFloat() * 8F, random.nextFloat() * 20F, random.nextFloat() * 8F);

                group.inheritsScale = random.nextBoolean();
                group.initial.rotate.set(random.nextFloat() * 90F, 0F, random.nextFloat() * 90F);
                (above < 0 ? model.topGroups : groups.get(above).children).add(group);
                groups.add(group);
                all.add(group.id);
                armature.addBone(new BOBJBone(j, group.id, above < 0 ? "" : "bone" + above, new Matrix4f().translation(random.nextFloat(), random.nextFloat(), 0F).rotateXYZ(random.nextFloat(), 0F, random.nextFloat())));
            }

            model.initialize();
            model.resetPose();
            armature.initArmature();

            BOBJModel skinned = new BOBJModel(armature, null, false);

            for (IModel each : new IModel[] {model, skinned})
            {
                /* What was there before is of another pose */
                ModelPivotFrames.collect(each, all, new HashMap<>(), null, true);

                for (int j = 0; j < count; j++)
                {
                    Transform pose = each.getBone("bone" + j).getBoneTransform();

                    pose.rotate.add(random.nextFloat() * 2F, random.nextFloat() * 2F, 0F);
                    pose.translate.add(random.nextFloat(), 0F, random.nextFloat());
                    pose.scale.set(0.5F + random.nextFloat());
                }

                Set<String> wanted = Set.of("bone" + random.nextInt(count), "missing");
                Map<String, CubicRenderer.PivotFrame> alone = ModelPivotFrames.get(each, wanted);
                Map<String, CubicRenderer.PivotFrame> whole = new HashMap<>();

                ModelPivotFrames.collect(each, all, whole, null, true);
                whole.keySet().retainAll(wanted);
                expect(alone.size() == 1 && alone.equals(whole), "a bone placed alone: " + alone + " and with all of them: " + whole);
            }
        }
    }

    /** The pose of a replay that many follow is collected once while it is shared, and again when it changes. */
    private static void checkSharedPoses()
    {
        FilmEntities entities = new FilmEntities();
        LabelForm form = new LabelForm();

        /* Only its form is asked for: the stub of the mod needs classes of the game */
        entities.put(3, (IEntity) Proxy.newProxyInstance(IEntity.class.getClassLoader(), new Class<?>[] {IEntity.class}, (proxy, method, arguments) -> method.getName().equals("getForm") ? form : null));

        MatrixCache before = FilmEntities.matrices(entities, 3, 0F);

        expect(FilmEntities.matrices(entities, 3, 0F) != before, "nothing is kept when they are not shared");
        entities.share(() ->
        {
            MatrixCache shared = FilmEntities.matrices(entities, 3, 0F);

            expect(FilmEntities.matrices(entities, 3, 0F) == shared && FilmEntities.matrices(entities, 3, 0.5F) != shared, "once for each moment");
            entities.forget(2);
            expect(FilmEntities.matrices(entities, 3, 0F) == shared, "another one changes nothing");
            entities.forget(3);
            expect(FilmEntities.matrices(entities, 3, 0F) != shared, "once it changes it is collected again");
        });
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

    /** A Variables that was added to the constraints changes one of them, also with the modifiers off: in the list of the form, and in the one of a body part. */
    private static void checkRules()
    {
        for (boolean part : new boolean[] {false, true})
        {
            Tree tree = new Tree();
            Form on = part ? tree.flag : tree.cart;
            ModifierStack stack = part ? tree.flag.modifiers : tree.root.modifiers;
            FollowPathModifier follow = part ? tree.follow(stack, ConstraintMember.fromRoot("0/0", "2")) : tree.follow(stack, "2", tree.cart);
            VariablesModifier variables = new VariablesModifier();
            ModifierKeyframeMaps maps = new ModifierKeyframeMaps("maps");
            DeclaredVariable variable = new DeclaredVariable();

            variable.name.set("along");
            variable.value.set(0.4F);
            variables.configureForHost(ModifierFamily.CONSTRAINT, stack.getAllTyped());
            variables.variables.addVariable(variable);
            variables.rules.addRule(RuleLink.create(follow.instanceId.get(), "progress", RuleShape.VALUE, variable));
            stack.addModifier(variables);

            for (Form form : new Form[] {tree.root, tree.cart, tree.wagon, tree.flag, tree.path, tree.carried})
            {
                form.modifierPlayback.set(ModifierKeyframeContext.FILM_REPLAY, maps, 0F, null);
            }

            BBSSettings.modifiersEnabled.set(false);
            tree.solve();
            near(tree.place(on).getTranslation(new Vector3f()), tree.along(tree.path, 0.4F).getTranslation(new Vector3f()), "a rule of the constraints moves it along the path, in the list of a part: " + part);
            BBSSettings.modifiersEnabled.set(true);
        }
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

    private static Model createFace(float turn)
    {
        Model model = new Model(new MolangParser());
        ModelGroup head = createBone("head", 0F, 24F, 0F);

        head.children.add(createBone("pupil_l", 2F, 28F, -4F));
        head.children.add(createBone("pupil_r", -2F, 28F, -4F));
        model.topGroups.add(head);
        model.topGroups.add(createBone("controller_head", 0F, 26F, -20F));
        model.initialize();
        RigBones.create(model, List.of("pupil_l", "pupil_r"));
        model.resetPose();
        head.current.rotate.set(turn, turn * 2F, turn / 2F);

        return model;
    }

    private static Vector3f getSlide(Model model, String bone)
    {
        ModelGroup group = model.getGroup(bone);

        return new Vector3f(group.current.translate).sub(group.initial.translate);
    }

    private static MapType readPresets(String model) throws Exception
    {
        return DataToString.mapFromString(Files.readString(Path.of("src/client/resources/assets/bbs/assets/models/player/" + model + "/ik_presets.json")));
    }

    /** The controls of a face, as the mod gives them, and a bone that looks at another one of its model. */
    private static void checkFaces() throws Exception
    {
        ModelForm form = new ModelForm();
        MapType rig = RigControls.find(createFace(0F), readPresets("eyes"));

        expect(!RigControls.isOn(form, rig), "off at first");
        RigControls.turnOn(form, rig);
        expect(RigControls.isOn(form, rig) && form.modifiers.size() == 2, "the two eyes look: " + form.modifiers.size());
        RigControls.turnOn(form, rig);
        RigControls.turnOff(form, rig);
        expect(!RigControls.isOn(form, rig) && form.modifiers.size() == 2 && LimbConstraints.of(form, 0F).bones().isEmpty(), "off again, and not twice");

        ModelForm other = new ModelForm();

        RigControls.turnOn(form, rig);
        RigLooks.load(other, rig, RigLooks.write(form, new MapType()));
        RigLooks.load(other, rig, RigLooks.write(form, new MapType()));
        expect(other.modifiers.size() == 2 && RigControls.isOn(other, rig), "they go with a preset: " + other.modifiers.size());
        RigLooks.load(other, rig, new MapType());
        expect(other.modifiers.size() == 0, "and another preset takes them away");

        List<LimbConstraint> looks = LimbConstraints.of(other = copy(form), 0F).bones();

        for (Matrix4f placed : new Matrix4f[] {null, new Matrix4f().translation(3F, 1F, 2F).rotateY(0.8F).scale(1.3F)})
        {
            Model model = createFace(25F);

            BoneConstraintApplier.apply(model, looks, placed, "", new ConstraintTargets());
            expect(getSlide(model, "pupil_l").length() < 1E-3F && getSlide(model, "pupil_r").length() < 1E-3F, "at rest both look ahead");

            model = createFace(25F);
            model.getGroup("controller_look").current.translate.z += 13F;
            BoneConstraintApplier.apply(model, looks, placed, "", new ConstraintTargets());
            near(getSlide(model, "pupil_l").x, -getSlide(model, "pupil_r").x, "they cross for what is near");
            expect(Math.abs(getSlide(model, "pupil_l").x) > 0.9F, "and it is seen: " + getSlide(model, "pupil_l"));

            model = createFace(25F);
            model.getGroup("controller_look").current.translate.x += 300F;
            BoneConstraintApplier.apply(model, looks, placed, "", new ConstraintTargets());
            near(new Vector3f(getSlide(model, "pupil_l").x, getSlide(model, "pupil_r").x, 0F), new Vector3f(1F, 0.25F, 0F), "up to the limits of each one");
        }

        checkHead();
        checkOrder(looks);
        checkInside();
    }

    private static ModelForm copy(ModelForm form)
    {
        ModelForm copy = new ModelForm();

        copy.modifiers.fromData(form.modifiers.toData());

        return copy;
    }

    /** The head comes off, as its control would take it from the one who wears the model. */
    private static void checkHead() throws Exception
    {
        ModelForm form = new ModelForm();
        MapType rig = RigControls.find(createFace(0F), readPresets("steve"));

        RigControls.turnOn(form, rig);

        LookAtModifier look = (LookAtModifier) form.modifiers.getAllTyped().get(0);

        expect(form.modifiers.size() == 1 && !look.enabled.get() && look.rest.get() && look.getWay() == LookAtWay.LEAST && look.limit.get() == 80F, "the head can look, and is off");
        look.enabled.set(true);

        Model model = createFace(0F);

        model.getGroup("controller_head").current.translate.y += 20F;
        BoneConstraintApplier.apply(model, LimbConstraints.of(form, 0F).bones(), null, "", new ConstraintTargets());

        /* From 2 pixels up and 20 ahead to 22 up */
        near((float) Math.toDegrees(angle(model.getGroup("head").evaluatedRotation(), new Quaternionf())), (float) Math.toDegrees(Math.atan2(22D, 20D) - Math.atan2(2D, 20D)), "as much as its control went");
    }

    /** What is looked at can be moved by another constraint, which is later in the list. */
    private static void checkOrder(List<LimbConstraint> looks)
    {
        Matrix4f placed = new Matrix4f().translation(3F, 1F, 2F).rotateY(0.8F);
        Matrix4f goal = new Matrix4f().translation(6F, 4F, 1F);
        FollowPathModifier source = new FollowPathModifier();
        LimbConstraint moving = new LimbConstraint(source, "controller_look", "", "0", 1F, (own, target, path) -> new ConstraintPose(target.getTranslation(new Vector3f()), own.turn(), own.size()));
        ConstraintTargets targets = new ConstraintTargets();
        List<LimbConstraint> all = new ArrayList<>(looks);
        Model model = createFace(10F);
        Model expected = createFace(10F);

        targets.setOwn(Map.of(new ConstraintTargets.Key(source.instanceId.get(), ConstraintMember.moved("", "controller_look")), ConstraintTarget.found(goal, null)));
        all.add(moving);
        BoneConstraintApplier.apply(model, all, placed, "", targets);
        BoneConstraintApplier.apply(expected, List.of(moving), placed, "", targets);
        BoneConstraintApplier.apply(expected, looks, placed, "", targets);
        expect(getSlide(model, "pupil_l").length() > 0.1F, "they look where it went");
        near(getSlide(model, "pupil_l"), getSlide(expected, "pupil_l"), "after what moves their target");
    }

    /** Read where the bones are posed, a target is where it would be if the whole tree was posed before. */
    private static void checkInside()
    {
        Matrix4f placed = new Matrix4f().translation(3F, 1F, 2F).rotateXYZ(0.3F, 0.8F, 0.1F).scale(0.7F);

        for (LookAtWay way : LookAtWay.values())
        {
            LookAtGoal goal = new LookAtGoal(way, false, ConstraintAxis.Z, ConstraintAxis.Y, ConstraintAxis.Y, 180F, new Vector3f(0.5F, 0.3F, -0.4F), new LookAtGoal.Slide(3F, -2F, 2F, -2F, 2F), 0F);
            LookAtModifier source = new LookAtModifier();
            Model[] models = {createFace(20F), createFace(20F)};

            for (Model model : models)
            {
                model.getGroup("controller_head").current.rotate.set(30F, -50F, 10F);
                model.getGroup("controller_head").current.translate.add(9F, 4F, 2F);
            }

            ConstraintTargets targets = new ConstraintTargets();

            targets.setOwn(Map.of(new ConstraintTargets.Key(source.instanceId.get(), ConstraintMember.moved("", "head")), ConstraintTarget.found(getBone(models[1], placed, "controller_head"), null)));
            BoneConstraintApplier.apply(models[0], List.of(new LimbConstraint(source, "head", "", "controller_head", 1F, goal)), placed, "", new ConstraintTargets());
            BoneConstraintApplier.apply(models[1], List.of(new LimbConstraint(source, "head", "", "controller_head", 1F, (own, target, path) -> goal.solve(own, target, path))), placed, "", targets);
            near(getBone(models[0], placed, "head"), getBone(models[1], placed, "head"), "the same as with the tree posed before: " + way);
        }

        LimbConstraint carried = new LimbConstraint(new LookAtModifier(), "head", "", "pupil_l", 1F, look(LookAtWay.LEAST, ConstraintAxis.Z, ConstraintAxis.Y, 180F));

        expect(!BoneConstraintApplier.isInside(createFace(0F), carried, ""), "a bone cannot look at what goes with it");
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
        SplineIkGoal plain = new SplineIkGoal(4, false, false, false, 0F, false, SplineThickness.SAME);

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
            SplineIkApplier.apply(model, chain(new SplineIkGoal(4, true, false, false, 0F, false, SplineThickness.SAME), 1F, path, TAIL));
            near(getPlaces(model).get(0), before.get(0), "the path comes to it");
            near(new Vector3f(getPlaces(model).get(4)).sub(before.get(0)), new Vector3f(places.get(4)).sub(places.get(0)), "with the same shape");

            /* Stretched, and as thick as the points say: the joints are where they have to be all the same */
            model = createTail(bent);
            chain = chain(new SplineIkGoal(4, false, true, true, 0F, false, SplineThickness.SAME), 1F, path, TAIL);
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

        SplineIkApplier.apply(model, chain(new SplineIkGoal(4, false, false, true, 0F, false, SplineThickness.SAME), 1F, path, TAIL));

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
        SplineIkApplier.Chain chain = chain(new SplineIkGoal(1, false, false, false, 0F, false, SplineThickness.SAME), 1F, path, List.of("tail3"));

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

        SplineIkApplier.apply(plain, chain(new SplineIkGoal(4, false, false, false, 0F, false, SplineThickness.SAME), 1F, path, TAIL));
        SplineIkApplier.apply(turned, chain(new SplineIkGoal(4, false, false, false, 90F, false, SplineThickness.SAME), 1F, path, TAIL));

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
            SplineIkApplier.apply(model, new SplineIkApplier.Chain(new SplineIkGoal(4, false, false, false, 0F, false, SplineThickness.SAME), 1F, new Matrix4f(), path.getCurve(), TAIL));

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
            SplineIkApplier.Chain chain = chain(new SplineIkGoal(3, false, shaped, shaped, 0F, false, SplineThickness.SAME), 1F, path, bones);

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

    private static float getGap(PathCurve a, PathCurve b)
    {
        float worst = 0F;

        for (int i = 0; i <= 200; i++)
        {
            worst = Math.max(worst, a.getMatrix(i / 200F).getTranslation(new Vector3f()).distance(b.getMatrix(i / 200F).getTranslation(new Vector3f())));
        }

        return worst;
    }
    /** What is out of the limits goes to the closest one around the circle, or as a number, as it did in 3.0. */
    private static void checkClosestLimit()
    {
        float[][] cases = {{340F, 0F, 90F, 0F, 90F}, {-100F, 0F, 90F, 0F, 0F}, {200F, 0F, 90F, 90F, 90F}, {370F, -45F, 45F, 10F, 45F}, {30F, 0F, 90F, 30F, 30F}, {-170F, 90F, 180F, -180F, 90F}, {50F, 90F, 0F, 50F, 50F}};

        for (float[] numbers : cases)
        {
            for (boolean closest : new boolean[] {true, false})
            {
                Vector3f angles = new Vector3f(numbers[0]);
                float expected = numbers[closest ? 3 : 4];

                new LimitRotationGoal(new CopyAxes(true, false, true), new Vector3f(numbers[1]), new Vector3f(numbers[2]), closest).clamp(angles, 1F);
                expect(Math.abs(Math.IEEEremainder(angles.x - expected, 360D)) < 1E-3D && angles.y == numbers[0] && angles.z == angles.x, "limited " + numbers[0] + " " + closest + ": " + angles.x);
            }
        }
    }

    /** A place along a bone: where the only bone after it starts is where it ends. */
    private static void checkAlong()
    {
        Matrix4f placed = new Matrix4f().translation(2F, 1F, 5F).rotateY(0.6F).scale(0.5F);
        Model model = new Model(new MolangParser());
        ModelGroup arm = createBone("arm", 4F, 20F, 0F);

        arm.initial.rotate.set(10F, 30F, 0F);
        arm.children.add(createBone("hand", 6F, 8F, 1F));
        model.topGroups.add(arm);
        model.topGroups.add(createBone("eye", 0F, 24F, 6F));
        model.initialize();
        model.resetPose();
        arm.current.rotate.add(40F, 20F, -15F);
        arm.current.scale.set(1.5F, 2F, 1F);

        BOBJArmature armature = new BOBJArmature("armature");

        armature.addBone(new BOBJBone(0, "arm", "", new Matrix4f().translation(0.3F, 1.2F, 0F).rotateZ(1.2F)));
        armature.addBone(new BOBJBone(1, "hand", "arm", new Matrix4f().translation(0.8F, 0.9F, 0.1F).rotateXYZ(0.4F, 0.3F, 1.5F)));
        armature.addBone(new BOBJBone(2, "eye", "", new Matrix4f().translation(0F, 1.5F, 0.4F)));
        armature.initArmature();
        armature.bones.get("arm").transform.rotate.set(0.5F, 0.2F, -0.7F);
        armature.bones.get("arm").transform.scale.set(1.5F, 2F, 1F);

        for (IModel each : List.of(model, new BOBJModel(armature, null, false)))
        {
            String name = each.getClass().getSimpleName();
            Vector3f tail = BoneTail.getAttached(each, each.getBone("arm"));
            LookAtGoal goal = new LookAtGoal(LookAtWay.LEAST, false, ConstraintAxis.Z, ConstraintAxis.Y, ConstraintAxis.Y, 180F, new Vector3f(), null, 1F);
            Vector3f hand = capture(each, placed, "hand").getTranslation(new Vector3f());

            near(goal.reach(capture(each, placed, "arm"), () -> tail).getTranslation(new Vector3f()), hand, name + " a bone ends where the next one starts");
            near(goal.reach(new Matrix4f(), () -> null), new Matrix4f(), name + " what is no bone has no end");

            /* A bone of the same model looks at the end of the other one */
            BoneConstraintApplier.apply(each, List.of(new LimbConstraint(new LookAtModifier(), "eye", "", "arm", 1F, goal)), placed, "", new ConstraintTargets());

            Matrix4f eye = capture(each, placed, "eye");
            Vector3f ahead = eye.getUnnormalizedRotation(new Quaternionf()).mul(read(each, "eye").front()).transform(new Vector3f(0F, 0F, 1F));

            near(ahead, hand.sub(eye.getTranslation(new Vector3f())).normalize(), name + " a bone looks at the end of another one");
        }

        /* From rest nothing turns, also towards the end of the bone */
        model.resetPose();

        Matrix4f still = capture(model, placed, "eye");

        BoneConstraintApplier.apply(model, List.of(new LimbConstraint(
            new LookAtModifier(), "eye", "", "arm", 1F, new LookAtGoal(LookAtWay.LEAST, true, ConstraintAxis.Z, ConstraintAxis.Y, ConstraintAxis.Y, 180F, new Vector3f(), null, 1F)
        )), placed, "", new ConstraintTargets());
        near(capture(model, placed, "eye"), still, "a model at rest stays at rest");
    }

    /** The two ways a stretched chain is shared out, and how thick its bones are then. */
    private static void checkStretched()
    {
        PathForm path = createPath(false);

        for (SplineThickness thickness : SplineThickness.values())
        {
            for (boolean even : new boolean[] {true, false})
            {
                Model model = createTail(false);
                List<Vector3f> before = getPlaces(model);

                SplineIkApplier.apply(model, chain(new SplineIkGoal(4, false, true, false, 0F, even, thickness), 1F, path, TAIL));

                List<Vector3f> places = getPlaces(model);
                Matrix4f target = chain(null, 1F, path, TAIL).target();

                for (int i = 0; i < 4; i++)
                {
                    float stretch = places.get(i + 1).distance(places.get(i)) / before.get(i + 1).distance(before.get(i));
                    /* The body is 1.25 times as big */
                    float across = pose(model.getGroup(TAIL.get(i))).getColumn(0, new Vector3f()).length() / 1.25F;

                    near(across, thickness.get(stretch), "as thick as it is told: " + thickness + " " + even);
                    expect(!even || places.get(i + 1).distance(target.transformPosition(path.getCurve().getMatrix((i + 1) / 4F).getTranslation(new Vector3f()))) < 5E-3F, "each bone covers as much of the path: " + i);
                }
            }
        }

        near(SplineThickness.VOLUME.get(4F), 0.5F, "four times longer is half as thick");
        near(SplineThickness.INVERSE.get(4F), 0.25F, "or a quarter");
        expect(SplineThickness.VOLUME.get(0F) == 1F && SplineThickness.of("?") == SplineThickness.SAME, "what has no length, and what is not known");
    }

    private static CopyInstance copyAt(double time, TrailAnchor anchor)
    {
        return new CopyInstance(1, anchor != TrailAnchor.WORLD, time, true, 1D, false, anchor.ordinal(), 0D, 0D, 0D, 1D, 1D, 1D, InstanceContext.ROOT);
    }

    /** The copies of an actor are where its groups had it, and what sets them apart is measured there. */
    private static void checkCopiesInGroups()
    {
        /* One goes along X and turns, and the other one is inside of it */
        DoubleFunction<Matrix4f> group = (time) -> new Matrix4f().translation((float) time, 0F, 0F).rotateY((float) Math.toRadians(time * 4.5D)).translate(3F, 0F, 0F).scale(2F);
        Matrix4f now = new Matrix4f().translation(5F, 1F, 2F).rotateY((float) Math.toRadians(-90D));
        Matrix4f then = new Matrix4f().translation(4F, 1F, 2F).rotateY((float) Math.toRadians(-30D));
        /* One that goes with the actor is already where the actor is, turned as it was then or as it is now */
        Matrix4f turned = new Matrix4f(then).setTranslation(5F, 1F, 2F);
        CopyGroups groups = CopyGroups.of(group, now, 20F);
        Matrix4f actor = new Matrix4f(now).mul(group.apply(20D));
        Matrix4f left = new Matrix4f(then).mul(group.apply(10D));

        near(groups.place(then, copyAt(10D, TrailAnchor.WORLD), 10F), left, "a copy is where the groups had the actor at its moment");
        near(groups.place(then, copyAt(10D, TrailAnchor.FOLLOW_ALL), 10F), left, "one that shows the form as it is now stays where it was left too");
        near(groups.place(now, copyAt(10D, TrailAnchor.FOLLOW_ROTATION), 10F), actor, "a copy that goes with the actor is where the groups have it now");
        near(
            groups.place(turned, copyAt(10D, TrailAnchor.FOLLOW_POSITION), 10F), new Matrix4f(left).setTranslation(actor.getTranslation(new Vector3f())),
            "one that only goes with its position keeps the turn the groups gave it then"
        );
        near(groups.place(now, copyAt(20D, TrailAnchor.WORLD), 20F), actor, "the one of now is on the actor");
        expect(CopyGroups.of(null, now, 20F).place(then, copyAt(10D, TrailAnchor.WORLD), 10F) == then, "without groups nothing changes");

        /* An actor that stands still and is only moved by its groups, with what its form has of its own */
        Vector3f own = new Vector3f(0.5F, 1F, -2F);
        DoubleFunction<Vector3f> drawn = (time) -> new Matrix4f(now).mul(group.apply(time)).transformPosition(new Vector3f(own));
        /* The own one is not turned by the body where the way is measured, as before the groups were */
        Vector3f apart = new Vector3f(own).sub(now.transformDirection(new Vector3f(own)));
        CopyEnvironment.FormPath form = (time) -> CopyEnvironment.FormPlace.of(5D, 1D, 2D, own, 90D, group.apply(time));
        CopyEnvironment.FormPlace place = form.at(20D);

        near(new Vector3f((float) place.x(), (float) place.y(), (float) place.z()).sub(apart), drawn.apply(20D), "the way goes through where the actor is drawn");

        TrailAxis way = TrailCopyPath.axis(form, List.of(), (time) -> true, 0D, 0D);
        float length = 0F;

        for (int i = 0; i < 80; i++)
        {
            length += drawn.apply(i / 4D).distance(drawn.apply((i + 1) / 4D));
        }

        expect(length > 10F, "the groups move it: " + length);
        near((float) (way.value(20D) - way.value(0D)), length, "the way counts what the groups move");

        double[] aside = place.toWorld(1D, 0D, 2D);

        near(new Vector3f((float) aside[0], (float) aside[1], (float) aside[2]), actor.transformDirection(new Vector3f(1F, 0F, 2F)), "what is in the axes of the form turns and grows with the groups");

        CopyEnvironment.FormPlace alone = CopyEnvironment.FormPlace.of(5D, 1D, 2D, own, 90D, null);

        aside = alone.toWorld(1D, 2D, 0D);
        near(new Vector3f((float) alone.x(), (float) alone.y(), (float) alone.z()), new Vector3f(5.5F, 2F, 0F), "without groups it is where it was");
        near(new Vector3f((float) aside[0], (float) aside[1], (float) aside[2]), new Vector3f(0F, 2F, 1F), "and only the body turns it");
    }

    private static BodyPart addPart(Form form, Form child)
    {
        BodyPart part = new BodyPart("");

        part.setForm(child);
        form.parts.addBodyPart(part);

        return part;
    }

    private static KeyframeChannel<Float> addTrack(FormProperties properties, String id, float value)
    {
        KeyframeChannel<Float> channel = properties.registerChannel(id, KeyframeFactories.FLOAT);

        channel.insert(0F, value);

        return channel;
    }

    /** The paths to the body parts of a form that is edited. */
    private static void checkMovedParts()
    {
        Form root = new LabelForm();
        Form arm = new LabelForm();
        BodyPart hat = addPart(root, new LabelForm());
        BodyPart body = addPart(root, arm);
        BodyPart hand = addPart(arm, new LabelForm());
        BodyPart ring = addPart(arm, new LabelForm());
        PartPlaces before = PartPlaces.of(root);

        expect(new PartMoves(before, PartPlaces.of(root)).isNothing(), "nothing moved");
        root.parts.moveBodyPart(body, 0);
        arm.parts.moveBodyPart(ring, 0);

        PartMoves moves = new PartMoves(before, PartPlaces.of(root));

        for (String[] path : new String[][] {{"0/transform", "1/transform"}, {"1", "0"}, {"1/0/pose.bones.head", "0/1/pose.bones.head"}, {"1/1/color", "0/0/color"}, {"1/7/color", "0/7/color"}, {"transform", "transform"}, {"head", "head"}, {"5/color", "5/color"}, {"", ""}})
        {
            expect(moves.follow(path[0]).equals(path[1]), path[0] + " goes to " + moves.follow(path[0]));
        }

        PartPlaces swapped = PartPlaces.of(root);

        root.parts.removeBodyPart(body);

        PartMoves gone = new PartMoves(swapped, PartPlaces.of(root));
        String kept = gone.follow("0/1/color");

        expect(gone.follow("1/color").equals("0/color") && kept.equals("~" + body.getUid() + "/~" + hand.getUid() + "/color"), "the one that goes takes its own away: " + kept);

        PartPlaces without = PartPlaces.of(root);

        root.parts.addBodyPart(body);

        PartMoves back = new PartMoves(without, PartPlaces.of(root));

        expect(back.follow(kept).equals("1/1/color") && back.follow("0/color").equals("0/color"), "and has them again when it is back: " + back.follow(kept));

        /* One that was cut and put in another part, which is found by its id */
        PartPlaces apart = PartPlaces.of(root);

        root.parts.removeBodyPart(body);
        hat.getForm().parts.addBodyPart(body);

        PartMoves inside = new PartMoves(apart, PartPlaces.of(root));

        expect(inside.follow("1/1/color").equals("0/0/1/color") && inside.follow("1/color").equals("0/0/color") && inside.follow("0/color").equals("0/color"), "in another part: " + inside.follow("1/1/color"));
        hat.getForm().parts.removeBodyPart(body);
        root.parts.addBodyPart(body);

        /* A new part does not take what the only one there was had */
        Form other = new LabelForm();
        BodyPart old = addPart(other, new LabelForm());
        PartPlaces alone = PartPlaces.of(other);

        addPart(other, new LabelForm());
        other.parts.removeBodyPart(old);
        expect(new PartMoves(alone, PartPlaces.of(other)).follow("0/color").equals("~" + old.getUid() + "/color"), "it has its own");
    }

    /** The tracks go with their parts, and none of them is lost. */
    private static void checkMovedTracks()
    {
        Form root = new LabelForm();
        BodyPart a = addPart(root, new LabelForm());
        BodyPart b = addPart(root, new LabelForm());
        PartPlaces before = PartPlaces.of(root);
        FormProperties tracks = new FormProperties("properties");

        addTrack(tracks, "0/lighting", 1F);
        addTrack(tracks, "1/lighting", 2F);
        addTrack(tracks, "lighting", 3F);
        /* Of a part that went before they were followed */
        addTrack(tracks, "2/lighting", 4F);
        tracks.registerChannel("1/empty", KeyframeFactories.FLOAT);

        root.parts.moveBodyPart(b, 0);
        tracks.rename(new PartMoves(before, PartPlaces.of(root)).follow(tracks.properties.keySet()));
        expect(value(tracks, "1/lighting") == 1F && value(tracks, "0/lighting") == 2F && value(tracks, "lighting") == 3F && value(tracks, "2/lighting") == 4F, "two of them change places");
        expect(!tracks.properties.containsKey("1/empty") && !tracks.properties.containsKey("0/empty") && tracks.getAll().size() == 4, "the empty ones are not kept");

        before = PartPlaces.of(root);
        addPart(root, new LabelForm());
        root.parts.moveBodyPart(a, 2);
        root.parts.removeBodyPart(b);
        tracks.rename(new PartMoves(before, PartPlaces.of(root)).follow(tracks.properties.keySet()));
        expect(value(tracks, "1/lighting") == 1F && value(tracks, "~" + b.getUid() + "/lighting") == 2F && !tracks.properties.containsKey("0/lighting"), "the new one has none");

        before = PartPlaces.of(root);
        addPart(root, new LabelForm());
        root.parts.moveBodyPart(a, 2);
        tracks.rename(new PartMoves(before, PartPlaces.of(root)).follow(tracks.properties.keySet()));
        expect(value(tracks, "2/lighting") == 1F && value(tracks, "~2/lighting") == 4F && tracks.getAll().size() == 4, "what was in the way is set aside");
        expect(tracks.get("2/lighting") == tracks.properties.get("2/lighting"), "both lists have the same one");

        FormProperties loaded = new FormProperties("properties");

        loaded.fromData(tracks.toData());
        expect(value(loaded, "~2/lighting") == 4F && value(loaded, "~" + b.getUid() + "/lighting") == 2F && value(loaded, "2/lighting") == 1F, "what is set aside is saved and loaded");

        /* The only part of another one goes, and one that was there takes its place: each track keeps being of its own */
        PartPlaces first = new PartPlaces("", List.of(new PartPlaces("a", List.of()), new PartPlaces("b", List.of(new PartPlaces("c", List.of(new PartPlaces("d", List.of()), new PartPlaces("e", List.of())))))));
        PartPlaces second = new PartPlaces("", List.of(new PartPlaces("b", List.of(new PartPlaces("a", List.of())))));
        PartPlaces third = new PartPlaces("", List.of(new PartPlaces("b", List.of(new PartPlaces("a", List.of()), new PartPlaces("c", List.of(new PartPlaces("e", List.of()), new PartPlaces("d", List.of())))))));
        Map<String, String> went = new PartMoves(first, second).follow(List.of("0/x", "1/x", "1/0/x", "1/0/0/x", "1/0/1/x"));

        expect(went.equals(Map.of("0/x", "0/0/x", "1/x", "0/x", "1/0/x", "0/~c/x", "1/0/0/x", "0/~c/~d/x", "1/0/1/x", "0/~c/~e/x")), "one in the place of another: " + went);
        expect(new PartMoves(second, third).follow(List.of("0/~c/~d/x", "0/~c/x", "0/0/x")).equals(Map.of("0/~c/~d/x", "0/1/1/x", "0/~c/x", "0/1/x")), "what was inside is found, also when it changed places");
        /* One is taken out of another before that one goes */
        expect(new PartMoves(third, new PartPlaces("", List.of(new PartPlaces("e", List.of()), new PartPlaces("a", List.of())))).follow("0/1/0/x").equals("0/x"), "out of one that is gone");
        /* One that comes back has its tracks before one that is of nothing */
        expect(
            new PartMoves(new PartPlaces("", List.of(new PartPlaces("a", List.of()))), new PartPlaces("", List.of(new PartPlaces("a", List.of()), new PartPlaces("b", List.of())))).follow(List.of("1/x", "~b/x"))
                .equals(Map.of("~b/x", "1/x", "1/x", "~1/x")), "back to where something was left"
        );

        /* The states of a form, while it is edited */
        AnimationState state = new AnimationState("0");

        root.states.add(state);
        addTrack(state.properties, "2/lighting", 5F);
        addTrack(state.properties, "0/lighting", 6F);
        KeptTargets.keep(root, () -> root.parts.moveBodyPart(a, 0));
        expect(value(state.properties, "0/lighting") == 5F && value(state.properties, "1/lighting") == 6F, "the tracks of a state too");
        KeptTargets.keep(root, () -> root.parts.removeBodyPart(a));
        expect(value(state.properties, "0/lighting") == 6F && value(state.properties, "~" + a.getUid() + "/lighting") == 5F, "without the part");
        KeptTargets.keep(root, () -> root.parts.addBodyPart(a));
        expect(value(state.properties, "0/lighting") == 6F && value(state.properties, (root.parts.getAllTyped().size() - 1) + "/lighting") == 5F, "and with it again");
        expect(PathForm.find(root, "~" + a.getUid()) == null && ConstraintMember.findForm(root, "~x/head") == root, "a path to a part that is gone goes to nothing");
    }

    private static float value(FormProperties tracks, String id)
    {
        return tracks.properties.get(id) == null ? Float.NaN : (Float) tracks.properties.get(id).interpolate(0F);
    }

    private static void run(List<Runnable> edits)
    {
        edits.forEach(Runnable::run);
        edits.clear();
    }

    /** What a film points to in an actor whose form is edited. */
    private static void checkMovedTargets()
    {
        Form root = new LabelForm();
        Form cart = new LabelForm();
        LookAtModifier inside = new LookAtModifier();

        addPart(root, new LabelForm());

        BodyPart moving = addPart(root, cart);
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        KeyframeChannel<String> insideTrack = (KeyframeChannel<String>) maps.getOrCreate(ModifierKeyframePaths.path(inside.instanceId.get(), ConstraintModifier.TARGET_MEMBER), KeyframeFactories.STRING);

        cart.modifiers.addModifier(inside);
        insideTrack.insert(0F, "../0/head");

        /* The form as it was, which is another object with the same parts and the same modifiers */
        Form before = new LabelForm();
        Form wagon = new LabelForm();
        LookAtModifier twin = new LookAtModifier();

        for (BodyPart part : root.parts.getAllTyped())
        {
            addPart(before, part == moving ? wagon : new LabelForm()).uid.set(part.getUid());
        }

        twin.instanceId.set(inside.instanceId.get());
        wagon.modifiers.addModifier(twin);
        root.parts.moveBodyPart(moving, 0);

        ModifierParts parts = new ModifierParts("actor", new PartMoves(PartPlaces.of(before), PartPlaces.of(root)), before, root);
        List<Runnable> edits = new ArrayList<>();
        LookAtModifier look = new LookAtModifier();
        KeyframeChannel<String> who = (KeyframeChannel<String>) maps.getOrCreate(ModifierKeyframePaths.path(look.instanceId.get(), ConstraintModifier.TARGET_REPLAY), KeyframeFactories.STRING);
        KeyframeChannel<String> what = (KeyframeChannel<String>) maps.getOrCreate(ModifierKeyframePaths.path(look.instanceId.get(), ConstraintModifier.TARGET_MEMBER), KeyframeFactories.STRING);

        /* A constraint of the film on the same actor */
        look.targetMember.set("1/head");
        parts.followStored(look, true, edits);
        run(edits);
        expect(look.targetMember.get().equals("0/head"), "in the same form: " + look.targetMember.get());
        /* The same one on another actor, which looks at something of its own, and then at this one */
        parts.followStored(look, false, edits);
        run(edits);
        expect(look.targetMember.get().equals("0/head"), "another actor has its own parts");
        look.targetReplay.set("actor");
        parts.followStored(look, false, edits);
        run(edits);
        expect(look.targetMember.get().equals("1/head"), "or looks at this one");

        who.insert(0F, "actor");
        who.insert(10F, "other");
        what.insert(0F, "1/head");
        what.insert(10F, "1/head");
        parts.followTracks(look, maps, ModifierKeyframeContext.FILM_REPLAY, false, edits);
        run(edits);
        expect(what.get(0).getValue().equals("0/head") && what.get(1).getValue().equals("1/head"), "only the keyframes that are of this one: " + what.get(0).getValue() + " " + what.get(1).getValue());

        parts.followTracks(inside, maps, ModifierKeyframeContext.FILM_REPLAY, true, edits);
        run(edits);
        expect(insideTrack.get(0).getValue().equals("../1/head"), "a constraint of a body part is measured from it: " + insideTrack.get(0).getValue());

        ArrayModifier array = new ArrayModifier();

        array.objectReplay.set("actor");
        array.objectMember.set("0");
        parts.followStored(array, false, edits);
        run(edits);
        expect(array.objectMember.get().equals("1"), "the object of an Array");

        /* What is tied to it, and the camera */
        Form tied = new LabelForm();
        ModelForm model = new ModelForm();
        IKReach reach = new IKReach();
        TrackerClip tracker = new TrackerClip();
        PartMoves moves = new PartMoves(PartPlaces.of(before), PartPlaces.of(root));

        tied.anchor.set(new Anchor(3, "1/hand", true, false));
        addPart(tied, model);
        reach.link.actor = 3;
        reach.link.attachment = "0";
        model.ikReach.get().controls.put("hand", reach);
        ReplayReferences.follow(tied, 2, moves::follow);
        expect(tied.anchor.get().attachment.equals("1/hand") && model.ikReach.get().controls.get("hand").link.attachment.equals("0"), "tied to another actor");
        ReplayReferences.follow(tied, 3, moves::follow);
        expect(tied.anchor.get().attachment.equals("0/hand") && model.ikReach.get().controls.get("hand").link.attachment.equals("1"), "tied to this one");

        /* A film is told of what changes in the form of a replay, which does not know it */
        ValueForm held = new ValueForm("form");
        List<BaseValue> told = new ArrayList<>();

        tied.anchor.set(new Anchor(3, "1/hand", true, false));
        held.setDirect(tied);
        held.preCallback((value, flag) -> told.add(value));
        ReplayReferences.follow(held, 5, moves::follow);
        expect(told.isEmpty(), "nothing changes in it");
        ReplayReferences.follow(held, 3, moves::follow);
        expect(told.size() == 1 && told.get(0) == held && tied.anchor.get().attachment.equals("0/hand"), "its anchor does");

        /* Two keyframes can have the same anchor */
        KeyframeChannel<Anchor> anchors = new KeyframeChannel<>("anchor", KeyframeFactories.ANCHOR);
        Anchor shared = new Anchor(3, "1", true, false);

        anchors.insert(0F, shared);
        anchors.insert(10F, shared);
        anchors.get(1).setValue(anchors.get(0).getValue());
        ReplayReferences.follow(anchors, 3, moves::follow);
        expect(anchors.get(0).getValue().attachment.equals("0") && anchors.get(1).getValue().attachment.equals("0"), "both are followed, and once");

        tracker.selector.set(3);
        tracker.group.set("1");
        tracker.keyframeTarget.insert(0F, 3D);
        tracker.keyframeTarget.insert(20F, 4D);
        tracker.keyframeAttachment.insert(0F, "1/head");
        tracker.keyframeAttachment.insert(20F, "1/head");
        ReplayReferences.follow(tracker, 3, moves::follow);
        expect(tracker.group.get().equals("0") && tracker.keyframeAttachment.get(0).getValue().equals("0/head") && tracker.keyframeAttachment.get(1).getValue().equals("1/head"), "the camera that follows it");
    }

    /** What is hidden by having no size is still somewhere, for what looks at it or copies its place. */
    private static void checkHidden()
    {
        ConstraintPose own = ConstraintPose.of(new Matrix4f().translation(1F, 2F, 3F));
        Matrix4f hidden = new Matrix4f().translation(4F, 2F, 3F).scale(0F);
        ConstraintPose looking = look(LookAtWay.UP, ConstraintAxis.Z, ConstraintAxis.Y, 180F).solve(own, hidden, null);
        CopyGoal copy = new CopyGoal(CopyKind.LOCATION, CopyMix.REPLACE, false, false, new CopyAxes(true, true, true), new CopyAxes(false, false, false), new Vector3f(), false, 0F);

        expect(looking != null, "it is looked at");
        near(looking.turn().transform(new Vector3f(0F, 0F, 1F)), new Vector3f(1F, 0F, 0F), "where it is");
        near(copy.solve(own, hidden, null).place(), new Vector3f(4F, 2F, 3F), "and its place is copied");
        expect(new CopyGoal(CopyKind.ROTATION, CopyMix.REPLACE, false, false, new CopyAxes(true, true, true), new CopyAxes(false, false, false), new Vector3f(), false, 0F).solve(own, hidden, null) == null, "it has no turn to copy");

        FollowPathModifier whole = new FollowPathModifier();

        expect(whole.isOnForm(), "a constraint is on its form");
        whole.targetFilter.scope.set(ModifierScope.LIMB.id);
        whole.targetFilter.targets.set(Set.of(LimbTarget.boneId("head")));
        expect(!whole.isOnForm(), "or only on a bone of it");
        whole.targetFilter.targets.set(Set.of(LimbTarget.boneId("head"), LimbTarget.SELF_SEGMENT));
        expect(whole.isOnForm(), "or on both");
    }

    /** A constraint goes on with its target when the body parts of its form change places. */
    private static void checkKeptTargets()
    {
        Form root = new LabelForm();
        Form cart = new LabelForm();
        List<BodyPart> parts = new ArrayList<>();
        PathForm path = new PathForm();

        for (Form form : List.of(new LabelForm(), cart, path, new LabelForm()))
        {
            BodyPart part = new BodyPart("");

            part.setForm(form);
            root.parts.addBodyPart(part);
            parts.add(part);
        }

        FollowPathModifier own = new FollowPathModifier();
        LookAtModifier bone = new LookAtModifier();
        LookAtModifier other = new LookAtModifier();
        FollowPathModifier top = new FollowPathModifier();

        own.targetMember.set("../2");
        bone.targetMember.set("../0/head");
        other.targetReplay.set("someone");
        other.targetMember.set("0");
        top.targetMember.set("2");
        cart.modifiers.addModifier(own);
        cart.modifiers.addModifier(bone);
        cart.modifiers.addModifier(other);
        root.modifiers.addModifier(top);

        KeptTargets.keep(root, () -> root.parts.moveBodyPart(parts.get(2), 0));
        expect(own.targetMember.get().equals("../0") && top.targetMember.get().equals("0") && bone.targetMember.get().equals("../1/head"), "moved: " + own.targetMember.get() + " " + top.targetMember.get() + " " + bone.targetMember.get());
        KeptTargets.keep(root, () -> root.parts.removeBodyPart(parts.get(0)));
        expect(own.targetMember.get().equals("../0") && bone.targetMember.get().isEmpty(), "the target of one of them is gone");
        KeptTargets.keep(root, () -> root.parts.moveBodyPart(parts.get(2), 2));
        expect(PathForm.find(root, top.targetMember.get()) == path && ConstraintMember.toRoot(FormUtils.getPath(cart), own.targetMember.get()).equals(top.targetMember.get()), "and it is still the same path");
        expect(other.targetMember.get().equals("0"), "the ones of another replay are not of this form");
    }

    /** What a copied replay had in another one that was copied too is in the copy of that one. */
    private static void checkCopiesTogether()
    {
        MapType follower = new MapType();
        MapType path = new MapType();
        MapType constraint = new MapType();
        ListType keys = new ListType();

        path.putString("uid", "path");
        keys.addString("path");
        keys.addString("other");
        constraint.putString("target_replay", "path");
        constraint.put("keys", keys);
        follower.putString("uid", "");
        follower.put("constraint", constraint);

        for (boolean there : new boolean[] {true, false})
        {
            List<MapType> copies = ReplayCopies.relink(List.of(follower, path), there ? Set.of("path") : Set.of(), new HashMap<>());
            String uid = copies.get(1).getString("uid");

            expect(there != uid.equals("path") && !uid.isEmpty(), "a copy has an id of its own, and what was cut keeps the one it had: " + there);
            expect(copies.get(0).getMap("constraint").getString("target_replay").equals(uid) && copies.get(0).getMap("constraint").getList("keys").getString(0).equals(uid), "it follows the copy");
            expect(copies.get(0).getMap("constraint").getList("keys").getString(1).equals("other") && copies.get(0).getString("uid").isEmpty(), "what was not copied stays");
        }

        expect(constraint.getString("target_replay").equals("path"), "the ones that are copied do not change");
    }

    /**
     * A scene that is seen in a mirror (a form with a negative size) ends as the same scene does, seen in the mirror. The turn of something that is mirrored
     * is none that a quaternion can have, so it has to be told apart from it.
     */
    private static void checkMirrored()
    {
        Matrix4f mirror = new Matrix4f().scaling(-1F, 1F, 1F);
        Matrix4f placed = new Matrix4f().translation(2F, 1F, 5F).rotateXYZ(0.2F, 0.6F, -0.3F).scale(0.5F);
        Matrix4f target = new Matrix4f().translation(-3F, 4F, 9F).rotateXYZ(0.3F, 1.1F, -0.2F);
        Matrix4f base = new Matrix4f().translation(1F, 2F, 0F).rotateXYZ(-0.4F, 0.9F, 0.5F);
        PathForm path = createPath(false);
        Map<String, ConstraintGoal> goals = new HashMap<>();

        for (LookAtWay way : LookAtWay.values())
        {
            for (ConstraintAxis side : List.of(ConstraintAxis.Z, ConstraintAxis.X, ConstraintAxis.NEGATIVE_X))
            {
                goals.put(way + " " + side, new LookAtGoal(way, false, side, ConstraintAxis.Y, ConstraintAxis.Y, 180F, new Vector3f(1F, 0.5F, 0F), new LookAtGoal.Slide(3F, -1F, 2F, -1F, 1F), 0F));
            }
        }

        for (CopyKind kind : CopyKind.values())
        {
            goals.put("copy " + kind, new CopyGoal(kind, CopyMix.REPLACE, true, true, new CopyAxes(true, true, false), new CopyAxes(true, false, false), new Vector3f(0.5F, 0F, 1F), false, 0F));
        }

        goals.put("follow", new FollowPathGoal(0.4F, false, true, ConstraintAxis.getTurn(ConstraintAxis.X, ConstraintAxis.Y), true, new Vector3f(1F, 0F, 0F)));

        goals.forEach((name, goal) ->
        {
            /* Something in the scene */
            Matrix4f own = new Matrix4f().translation(0.5F, 1F, -2F).rotateXYZ(0.7F, -0.2F, 0.4F).scale(1.5F);
            Matrix4f[] moved = new Matrix4f[2];

            /* A bone of a model */
            Matrix4f[] bones = new Matrix4f[2];

            for (int i = 0; i < 2; i++)
            {
                Matrix4f seen = i == 0 ? new Matrix4f() : mirror;
                Matrix4f there = new Matrix4f(seen).mul(target);
                Matrix4f matrix = new Matrix4f(seen).mul(own);
                ConstraintPose pose = ConstraintPose.of(matrix);
                ConstraintFrame hung = ConstraintFrame.of(ConstraintPose.of(new Matrix4f(seen).mul(base)));
                ConstraintFrame local = hung.toLocal(ConstraintPose.of(there));

                moved[i] = pose.move(matrix, goal.readsSpace()
                    ? goal.solve(pose, new ConstraintSpace(ConstraintFrame.none(), hung, ConstraintPose.of(there), local))
                    : goal.solve(pose, there, path), 1F);

                Model model = createArms();
                FollowPathModifier source = new FollowPathModifier();
                ConstraintTargets targets = new ConstraintTargets();
                MatrixCache matrices = new MatrixCache();

                new ModelInstance("check", model, null, null).captureMatrices(matrices);

                MatrixCacheEntry entry = matrices.get("right");
                MatrixCacheEntry captured = new MatrixCacheEntry(new Matrix4f(seen).mul(entry.matrix()), new Matrix4f(seen).mul(entry.origin()), null, null, entry.move());

                targets.setOwn(Map.of(
                    new ConstraintTargets.Key(source.instanceId.get(), ConstraintMember.moved("", "left")),
                    ConstraintTarget.found(there, path, goal.readsSpace() ? BoneSpace.read(model, model.getBone("right"), captured) : null)
                ));
                BoneConstraintApplier.apply(model, List.of(new LimbConstraint(source, "left", "", "0", 0.7F, goal)), new Matrix4f(seen).mul(placed), "", targets);
                bones[i] = capture(model, new Matrix4f(seen).mul(placed), "left");
            }

            near(moved[1], new Matrix4f(mirror).mul(moved[0]), "seen in a mirror: " + name);
            near(bones[1], new Matrix4f(mirror).mul(bones[0]), "a bone seen in a mirror: " + name);
            expect(!moved[0].equals(own, 1E-2F), "it does something: " + name);
        });
    }

    private static boolean hasCorner(PathForm form, int index)
    {
        Vector3f in = PathHandles.get(form.points.get(), index, form.closed.get(), PathHandles.Side.BEFORE);
        Vector3f out = PathHandles.get(form.points.get(), index, form.closed.get(), PathHandles.Side.AFTER);

        return in.length() > 1E-4F && out.length() > 1E-4F && in.normalize().dot(out.normalize()) > -0.9999F;
    }

    /** The handles go with the keyframes of their point, and how they work is of the form. */
    @SuppressWarnings("unchecked")
    private static void checkHandleKeyframes()
    {
        KeyframeFactories.setup();

        PathForm form = new PathForm();
        FormProperties properties = new FormProperties("properties");
        String track = PathPointTracks.getTrack("", "p2");

        form.curveKind.set(PathCurveKind.BEZIER.id);

        /* A track of before the handles */
        KeyframeChannel<Transform> old = new KeyframeChannel<>(track, KeyframeFactories.TRANSFORM);
        Transform high = form.points.get().get(1).transform.copy();

        high.translate.y = 3F;
        old.insert(0F, new Transform(), false);
        old.get(0).getValue().translate.set(1.5F, 0F, 2F);
        old.insert(10F, new Transform(), false);
        old.get(1).getValue().translate.set(high.translate);
        properties.fromData(new MapType());
        properties.properties.put(track, old);
        properties.add(old);
        properties.applyProperties(form, 5F);

        KeyframeChannel<Transform> channel = properties.getOrCreate(form, track);

        expect(channel.getFactory() == KeyframeFactories.PATH_POINT && channel.get(1).getValue() instanceof PathPointTransform && Math.abs(form.points.get().get(1).getPlace().y - 1.5F) < 1E-5F, "a track of before is read");

        /* Aligned at once: the curve stays at the cursor and at every keyframe */
        PathPointKeys keys = new PathPointKeys(form, "", properties);
        ValuePathPoint value = form.points.getPoint("p2");
        PathCurve[] before = new PathCurve[2];

        for (int i = 0; i < 2; i++)
        {
            properties.applyProperties(form, i * 10F);
            before[i] = form.getCurve();
        }

        keys.prepare(0F, (points) -> PathHandles.change(points, 1, false, HandleKind.ALIGNED)).run();

        for (int i = 0; i < 2; i++)
        {
            properties.applyProperties(form, i * 10F);
            expect(form.getCurve() != before[i] && getGap(before[i], form.getCurve()) < 1E-3F, "another kind of handles keeps the curve at each keyframe: " + getGap(before[i], form.getCurve()));
        }

        /* One of them moves in one keyframe only, and the other one turns with it */
        Vector3f still = keys.getHandle(value, channel.get(0), PathHandles.Side.AFTER);

        keys.moveHandle(value, PathHandles.Side.AFTER, channel.get(1), List.of(), new Vector3f(0F, 3F, -1F));
        expect(keys.getHandle(value, channel.get(1), PathHandles.Side.AFTER).equals(new Vector3f(0F, 3F, -1F), 1E-5F) && keys.getHandle(value, channel.get(0), PathHandles.Side.AFTER).equals(still, 1E-5F), "a handle is moved in its keyframe");

        for (int i = 0; i <= 40; i++)
        {
            properties.applyProperties(form, i / 4F);
            expect(!hasCorner(form, 1), "an aligned point has no corner at any tick: " + i / 4F);
        }

        /* Several at once move as much */
        Vector3f first = keys.getHandle(value, channel.get(0), PathHandles.Side.BEFORE);
        Vector3f second = keys.getHandle(value, channel.get(1), PathHandles.Side.BEFORE);

        keys.prepare(0F, (points) -> PathHandles.change(points, 1, false, HandleKind.FREE)).run();
        keys.moveHandle(value, PathHandles.Side.BEFORE, channel.get(0), List.of(channel.get(1)), new Vector3f(first).add(1F, 0F, 0F));
        expect(keys.getHandle(value, channel.get(1), PathHandles.Side.BEFORE).equals(new Vector3f(second).add(1F, 0F, 0F), 1E-5F), "the keyframes that are picked move together");

        /* A point more next to it: the curve stays at the keyframes */
        PathCurve[] whole = new PathCurve[2];
        PathPoint[] added = new PathPoint[1];

        for (int i = 0; i < 2; i++)
        {
            properties.applyProperties(form, i * 10F);
            whole[i] = PathCurve.create(form.points.get(), false, PathCurveKind.BEZIER, 400, true);
        }

        Runnable cut = keys.prepare(0F, (points) -> added[0] = added[0] == null ? PathHandles.split(points, 0, 0.5F, false) : keep(added[0], PathHandles.split(points, 0, 0.5F, false)));

        cut.run();
        form.points.insert(1, added[0]);
        properties.applyProperties(form, 0F);
        expect(getGap(whole[0], PathCurve.create(form.points.get(), false, PathCurveKind.BEZIER, 400, true)) < 0.02F, "a point more keeps the curve");

        /* Turned around, the keyframes stay as they are and say the other way */
        BaseType saved = channel.toData();

        properties.applyProperties(form, 7F);

        PathCurve way = form.getCurve();

        form.points.reverse();
        properties.applyProperties(form, 7F);

        PathCurve back = form.getCurve();

        for (int i = 0; i <= 20; i++)
        {
            expect(way.getMatrix(i / 20F).getTranslation(new Vector3f()).distance(back.getMatrix(1F - i / 20F).getTranslation(new Vector3f())) < 1E-2F, "turned around with keyframes");
        }

        expect(saved.equals(channel.toData()), "and the keyframes stay as they are");

        /* Saved and read */
        PathForm read = new PathForm();
        FormProperties tracks = new FormProperties("properties");

        read.points.fromData(form.points.toData());
        tracks.fromData(properties.toData());
        tracks.applyProperties(read, 7F);
        expect(read.points.get().equals(form.points.get()), "the handles of the keyframes are saved");

        /* Halfway from a keyframe without handles they are the ones there are, and a transform of another kind takes none away */
        PathPointTransform plain = new PathPointTransform();
        PathPointTransform handled = new PathPointTransform();
        PathPointTransform mixed = new PathPointTransform();

        handled.setHandles(new Vector3f(-1F, 0F, 0F), new Vector3f(1F, 0F, 0F));
        mixed.lerp(plain, plain, handled, handled, Interpolations.LINEAR, 0.5F);
        expect(mixed.hasSameHandles(handled), "no handles are not handles of nothing");
        mixed.copy(new Transform());
        expect(mixed.hasSameHandles(handled) && !mixed.equals(new Transform()) && !mixed.equals(plain) && plain.equals(new Transform()), "a transform without handles");
    }

    private static PathPoint keep(PathPoint first, PathPoint other)
    {
        return first;
    }

    public static void main(String[] args) throws Exception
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
        checkChain();
        checkPlacedAlone();
        checkSharedPoses();
        checkCollected();
        checkRules();
        checkBones();
        checkFaces();
        checkSkinnedBones();
        checkSplines();
        checkCreated();
        checkSkinnedSplines();
        checkSplineCycles();
        checkLook();
        checkLookingReplays();
        checkLookingParts();
        checkCopies();
        checkCopiedSpaces();
        checkCopiedParts();
        checkCopiedBones();
        checkHandleKeyframes();
        checkMirrored();
        checkClosestLimit();
        checkAlong();
        checkStretched();
        checkCopiesTogether();
        checkKeptTargets();
        checkHidden();
        checkCopiesInGroups();
        checkMovedParts();
        checkMovedTracks();
        checkMovedTargets();
        System.out.println("The constraints take the actors where they have to.");
    }
}
