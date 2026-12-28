package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorScene;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorSkeleton;
import mchorse.bbs_mod.film.groups.GroupPaths;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Makes the film of a project. Every object with something to show is a replay, or a body part of the one it hangs from. The
 * project is played once from start to end, and what everything did is then written with as few keyframes as it takes.
 */
public final class MineimatorFilmBuilder
{
    /** More than an hour at 24 frames for each second. */
    private static final int MAX_FRAMES = 100000;
    private static final String FOLDER = "folder";
    private static final Set<String> MODELS = Set.of("char", "spblock", "model", "bodypart");
    /** What only holds or moves other objects. */
    private static final Set<String> HOLDERS = Set.of(FOLDER, "path", "pathpoint", "camera", "animationlayer", "background", "audio");

    private final MineimatorProject project;
    private final MineimatorAssets assets;
    private final MineimatorReport report;
    private final MineimatorScene scene;
    private final MineimatorProps props;
    private final Vector3d origin;
    private final Film film = new Film();
    private final Map<MineimatorNode, MineimatorHost> hosts = new LinkedHashMap<>();
    /** The path of the group of each folder. */
    private final Map<MineimatorNode, String> groups = new HashMap<>();

    /** @param origin where the center of the project is in the world, in blocks */
    public MineimatorFilmBuilder(MineimatorProject project, MineimatorAssets assets, MineimatorReport report, Vector3d origin)
    {
        this.project = project;
        this.assets = assets;
        this.report = report;
        this.origin = origin;
        this.scene = new MineimatorScene(project, assets.getRigs(), assets.getPivots());
        this.props = new MineimatorProps(project, assets, report);
    }

    /** @throws IllegalArgumentException with {@code too_long} */
    public Film build()
    {
        int last = this.project.getLastFrame();

        if (last > MAX_FRAMES)
        {
            throw new IllegalArgumentException("too_long");
        }

        MineimatorCameras cameras = new MineimatorCameras(this.scene);

        /* A form may be chosen for what an object is at the start */
        this.scene.update(0);
        this.createHosts();

        for (int frame = 0; frame <= last; frame++)
        {
            this.scene.update(frame);
            cameras.record();

            for (MineimatorHost host : this.hosts.values())
            {
                host.record(frame == 0);
            }
        }

        for (MineimatorHost host : this.hosts.values())
        {
            if (host.holder == null)
            {
                this.write(this.createReplay(host), host);
            }
        }

        cameras.write(this.film, this.origin);
        new MineimatorSounds(this.project, this.assets.getFiles(), this.report).write(this.film);

        return this.film;
    }

    private void createHosts()
    {
        Map<MineimatorNode, List<MineimatorNode>> parts = new HashMap<>();

        for (MineimatorNode node : this.scene.getNodes())
        {
            if (node.getOwner() != null)
            {
                parts.computeIfAbsent(node.getOwner(), (key) -> new ArrayList<>()).add(node);
            }
        }

        for (MineimatorNode node : this.scene.getNodes())
        {
            if (node.getOwner() != null || HOLDERS.contains(node.timeline.type()) || this.props.isEmpty(node))
            {
                continue;
            }

            MineimatorHost host = this.createHost(node, parts.getOrDefault(node, List.of()));

            if (host == null)
            {
                this.report.add(MODELS.contains(node.timeline.type()) ? MineimatorReport.Reason.MODEL : MineimatorReport.Reason.OBJECT, this.getName(node));

                continue;
            }

            this.hosts.put(node, host);

            if (host.holder != null)
            {
                BodyPart part = new BodyPart("");

                part.setForm(host.form);
                part.bone.set(host.bone == null ? "" : host.bone.name);
                host.holder.form.parts.addBodyPart(part);
            }
        }
    }

    /** @return {@code null} when there is nothing like it in this mod */
    private MineimatorHost createHost(MineimatorNode node, List<MineimatorNode> parts)
    {
        if (!MODELS.contains(node.timeline.type()))
        {
            MineimatorProp prop = this.props.create(node);

            return prop == null ? null : this.createHost(node, prop, null);
        }

        MineimatorAssets.Rigged model = this.assets.getModel(node.timeline.template());
        boolean single = node.timeline.is("bodypart");

        if (model == null || single && node.part == null)
        {
            return null;
        }

        MineimatorSkeleton skeleton = new MineimatorSkeleton(node, model.rig(), single ? List.of(node) : parts, model.stand());
        ModelForm form = new ModelForm();

        form.model.set(model.id());
        form.texture.set(model.texture());

        MineimatorChoice<Link> texture = new MineimatorChoice<>(node, form.texture, node::getTexture, (id) -> this.getTexture(id, model));

        return this.createHost(node, new MineimatorProp(form, new Vector3d(), List.of(texture)), skeleton);
    }

    private Link getTexture(String resource, MineimatorAssets.Rigged model)
    {
        Link texture = this.assets.getTexture(resource, model.layout());

        return texture == null ? model.texture() : texture;
    }

    private MineimatorHost createHost(MineimatorNode node, MineimatorProp prop, MineimatorSkeleton skeleton)
    {
        MineimatorColors colors = new MineimatorColors(node, this.project);

        prop.form().name.set(this.getName(node));

        /* What it hangs from has to be a form that hides it only when the project does */
        for (MineimatorNode at = node; at.getParent() != null && at.timeline.inherits("visibility"); )
        {
            at = at.getParent();

            MineimatorHost holder = this.hosts.get(at.getOwner() == null ? at : at.getOwner());

            if (holder != null)
            {
                boolean hides = holder.skeleton == null && holder.node.timeline.hidden();
                MineimatorSkeleton.Bone bone = holder.skeleton == null ? null : holder.skeleton.getBone(at);

                return hides ? new MineimatorHost(node, prop, skeleton, null, null, colors) : new MineimatorHost(node, prop, skeleton, holder, bone, colors);
            }
        }

        return new MineimatorHost(node, prop, skeleton, null, null, colors);
    }

    private String getName(MineimatorNode node)
    {
        String name = node.timeline.name();

        if (name.isBlank() && node.timeline.template() != null && this.project.templates().containsKey(node.timeline.template()))
        {
            name = MineimatorAssets.getText(this.project.templates().get(node.timeline.template()), "name");
        }

        return name.isBlank() ? node.timeline.type() : name;
    }

    private Replay createReplay(MineimatorHost host)
    {
        MineimatorNode folder = getFolder(host.node);
        String group = folder == null ? "" : this.createGroup(folder);
        Replay replay = this.film.replays.addReplay();

        replay.group.set(group);
        replay.label.set(this.getName(host.node));
        /* Nothing in a project has a round shadow */
        replay.shadow.set(false);
        replay.form.set(host.form);
        replay.keyframes.x.insert(0F, this.origin.x + host.start.x);
        replay.keyframes.y.insert(0F, this.origin.y + host.start.y);
        replay.keyframes.z.insert(0F, this.origin.z + host.start.z);

        return replay;
    }

    private static MineimatorNode getFolder(MineimatorNode node)
    {
        MineimatorNode folder = node.getParent();

        while (folder != null && !folder.timeline.is(FOLDER))
        {
            folder = folder.getParent();
        }

        return folder;
    }

    /** The path of the group of a folder. A group goes right before its first member, so it is made when it is needed. */
    private String createGroup(MineimatorNode folder)
    {
        if (!this.groups.containsKey(folder))
        {
            MineimatorNode above = getFolder(folder);
            String parent = above == null ? "" : this.createGroup(above);
            Replay group = this.film.replays.addReplay();

            group.isGroup.set(true);
            group.label.set(this.getName(folder));
            group.group.set(parent);
            this.groups.put(folder, GroupPaths.child(parent, group.ensureUid()));
        }

        return this.groups.get(folder);
    }

    /** Writes a form and the ones that hang from it, once they are all in the replay and have their paths. */
    private void write(Replay replay, MineimatorHost root)
    {
        for (MineimatorHost host : this.hosts.values())
        {
            MineimatorHost at = host;

            while (at.holder != null)
            {
                at = at.holder;
            }

            if (at == root)
            {
                this.writeForm(replay, host);
            }
        }
    }

    private void writeForm(Replay replay, MineimatorHost host)
    {
        Form form = host.form;
        /* What it lights has its color, but it takes none from the others */
        boolean light = MineimatorLights.isLight(host.node);

        if (form.getParent() instanceof BodyPart part)
        {
            part.hole.set(host.isHole());
        }

        this.write(replay, form.transform, host.place, MineimatorTracks::createTransform);
        this.write(replay, form.visible, host.visible, (value) -> value[0] > 0D);

        if (!light && form.get("color") instanceof ValueColor color)
        {
            this.write(replay, color, host.tint, (value) -> MineimatorTracks.createColor(value, 0));
        }

        if (form instanceof ModelForm model && host.skeleton != null)
        {
            MineimatorAssets.Rigged rigged = this.assets.getModel(host.node.timeline.template());

            this.writePose(replay, model, host.skeleton, (value) -> this.getTexture(host.skeleton.getTexture(value), rigged));
        }

        host.tracks.forEach((track) -> this.writeTrack(replay, track));

        if (!light)
        {
            host.colors.write(replay, form, this.project);
        }

        if (!host.straight || host.skeleton != null && !host.skeleton.isStraight())
        {
            this.report.add(MineimatorReport.Reason.SKEWED, this.getName(host.node));
        }
    }

    private <T> void writeTrack(Replay replay, MineimatorTrack<T> track)
    {
        this.write(replay, track.getProperty(), track.getRecording(), track::create);
    }

    /** A value that does not change is of the form, and one that does is a track. */
    @SuppressWarnings("unchecked")
    private <T> void write(Replay replay, BaseValueBasic<T> property, MineimatorRecording recording, Function<double[], T> create)
    {
        List<MineimatorRecording.Key> keys = recording.getKeys();

        property.set(create.apply(keys.get(0).value()));

        if (keys.size() > 1)
        {
            KeyframeChannel<T> channel = replay.properties.getOrCreate(replay.form.get(), FormUtils.getPropertyPath(property));

            MineimatorTracks.write(channel, this.project, keys, create);
        }
    }

    private void writePose(Replay replay, ModelForm form, MineimatorSkeleton skeleton, Function<Double, Link> textures)
    {
        Pose pose = new Pose();
        MineimatorSkeleton.Stand stand = skeleton.getStand();
        String path = FormUtils.getPath(form);

        for (MineimatorSkeleton.Bone bone : skeleton.getBones())
        {
            String drawn = stand == null ? bone.name : stand.drawn().getOrDefault(bone.name, bone.name);
            Vector3d pivot = bone.getPivot();
            PoseTransform still = new PoseTransform();
            PoseTransform look = drawn.equals(bone.name) ? still : new PoseTransform();

            pose.transforms.put(bone.name, still);
            pose.transforms.put(drawn, look);

            if (bone.node == null)
            {
                /* Hides what is not of the object: the rest of the model when it is only one part of it */
                look.visible = false;
            }
            else
            {
                List<MineimatorRecording.Key> keys = bone.getRecording().getKeys();

                if (drawn.equals(bone.name))
                {
                    this.writeBone(replay, path, bone.name, keys, still, (value) -> MineimatorTracks.createPose(value, textures));
                }
                else
                {
                    this.writeBone(replay, path, bone.name, keys, still, (value) -> removeLook(MineimatorTracks.createPose(value, textures)));
                    this.writeBone(replay, path, drawn, keys, look, (value) -> createLook(MineimatorTracks.createPose(value, textures)));
                }
            }

            still.pivot.add((float) pivot.x, (float) pivot.y, (float) pivot.z);
        }

        if (stand != null)
        {
            stand.still().forEach((name) -> pose.transforms.computeIfAbsent(name, (key) -> new PoseTransform()));

            /* The animations of the game are not in the project */
            pose.transforms.values().forEach((transform) -> transform.fix = 1F);
        }

        pose.transforms.values().removeIf(PoseTransform::isDefault);
        form.pose.set(pose);
    }

    /** @param still what the bone has without a track, which a track adds to */
    @SuppressWarnings("unchecked")
    private void writeBone(Replay replay, String path, String bone, List<MineimatorRecording.Key> keys, PoseTransform still, Function<double[], PoseTransform> create)
    {
        PoseTransform first = create.apply(keys.get(0).value());

        if (keys.stream().allMatch((key) -> create.apply(key.value()).equals(first)))
        {
            still.copy(first);

            return;
        }

        KeyframeChannel<PoseTransform> channel = replay.properties.registerChannel(PerLimbService.toPoseBoneKey(path, bone), KeyframeFactories.POSE_TRANSFORM);

        MineimatorTracks.write(channel, this.project, keys, create);
    }

    private static PoseTransform removeLook(PoseTransform transform)
    {
        transform.color.copy(Color.white());
        transform.visible = true;
        transform.texture = null;

        return transform;
    }

    private static PoseTransform createLook(PoseTransform from)
    {
        PoseTransform transform = new PoseTransform();

        transform.color.copy(from.color);
        transform.visible = from.visible;
        transform.texture = from.texture;

        return transform;
    }
}
