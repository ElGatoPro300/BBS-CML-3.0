import mchorse.bbs_mod.BBSSettings;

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
            return new ConstraintGraph(ConstraintNode.of(this.root, 0F), (member) -> ConstraintMember.getCarriers(this.root, member, (form, bone) -> null));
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
        System.out.println("The constraints take the actors where they have to.");
    }
}
