package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorFeature;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorLosses;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorScene;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorSkeleton;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorValue;
import mchorse.bbs_mod.film.groups.GroupPaths;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LightForm;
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

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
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
    private static final double NORMALS = 0.01D;
    /** The colors of the markers of Mine-imator, a bit less bright than with its dark theme. */
    private static final int[] MARKERS = {0xff6059, 0xff9040, 0xf0d84a, 0x74de58, 0x3fd97c, 0x3dd4c5, 0x86acff, 0xcf87f5, 0xff86b8};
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
    private final Map<MineimatorHost, Replay> replays = new HashMap<>();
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
        this.props = new MineimatorProps(project, assets, report, origin);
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
        MineimatorSky sky = new MineimatorSky(this.scene, cameras, this.assets, this.origin);
        MineimatorSounds sounds = new MineimatorSounds(this.project, this.assets.getFiles(), this.report);

        /* A form may be chosen for what an object is at the start */
        this.scene.setLoudness(new MineimatorVisualizer(this.project, sounds));
        this.scene.update(0);
        this.createHosts();

        for (MineimatorHost host : this.hosts.values())
        {
            host.follower = MineimatorFollower.create(host, this.hosts);
            host.limbs = MineimatorLimb.create(host, this.hosts);
            host.beat = host.follower == null ? MineimatorBeat.create(host, sounds::getOnly) : null;
        }

        for (int frame = 0; frame <= last; frame++)
        {
            this.scene.update(frame);
            cameras.record();
            sky.record();

            for (MineimatorHost host : this.hosts.values())
            {
                host.record(frame == 0);
            }
        }

        this.hosts.values().forEach(MineimatorHost::choose);
        this.hosts.values().forEach(MineimatorHost::chooseLimbs);
        MineimatorTangle.remove(this.hosts.values());
        this.hosts.values().forEach(MineimatorHost::wrap);

        for (MineimatorHost host : this.hosts.values())
        {
            if (host.holder == null)
            {
                this.write(this.createReplay(host), host);
            }
        }

        for (MineimatorHost host : this.hosts.values())
        {
            if (host.follower != null)
            {
                host.follower.write(this.project, this.replays, this.origin);
            }

            host.limbs.forEach((limb) -> limb.write(this.project, this.replays));
        }

        this.createGround();
        this.createMarkers();

        cameras.write(this.film, this.origin);
        sky.write(this.film);
        sounds.write(this.film);

        this.reportLosses();

        return this.film;
    }

    private void createMarkers()
    {
        for (MineimatorProject.Marker marker : this.project.markers())
        {
            this.film.markers.addMarker(Math.max(0, Math.round(this.project.toTick(marker.frame()))), marker.name(), MARKERS[Math.floorMod(marker.color(), MARKERS.length)]);
        }
    }

    /** The paths that something follows. */
    private Set<MineimatorNode> findPaths()
    {
        Set<MineimatorNode> paths = new HashSet<>();

        for (MineimatorNode node : this.scene.getNodes())
        {
            paths.addAll(node.getTargets(MineimatorValue.PATH_OBJ));
        }

        return paths;
    }

    private void reportLosses()
    {
        MineimatorLosses.find(this.project).forEach((feature) -> this.report.addFeature(feature, null));

        for (MineimatorNode node : this.scene.getNodes())
        {
            if (!node.timeline.hidden())
            {
                MineimatorLosses.find(this.project, node).forEach((feature) -> this.report.addFeature(feature, this.getName(node)));

                if (this.hosts.containsKey(node) && this.hosts.get(node).form instanceof LightForm)
                {
                    this.report.addFeature(MineimatorFeature.LIGHTS, this.getName(node));
                }

                if (this.hosts.containsKey(node) && !(this.hosts.get(node).form instanceof ModelForm) && this.hosts.get(node).colors.hasSurface())
                {
                    this.report.addFeature(MineimatorFeature.SURFACE, this.getName(node));
                }

                if (this.hosts.containsKey(node) && this.hosts.get(node).bent)
                {
                    this.report.addFeature(MineimatorFeature.PATH_SHAPE, this.getName(node));
                }

                if (MineimatorLights.isLight(node) && this.props.isPartial(node))
                {
                    this.report.addFeature(MineimatorFeature.LIGHT_PATTERN, this.getName(node));
                }

                if (MineimatorSpawners.isSpawner(node) && this.props.isPartial(node))
                {
                    this.report.addFeature(MineimatorFeature.PARTICLES, this.getName(node));
                }

                MineimatorLosses.findUnknown(node.timeline).forEach((name) -> this.report.add(MineimatorReport.Reason.UNKNOWN, name));
            }
        }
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

        Set<MineimatorNode> paths = this.findPaths();

        for (MineimatorNode node : this.scene.getNodes())
        {
            if (node.getOwner() != null || HOLDERS.contains(node.timeline.type()) && !node.isTube() && !(paths.contains(node) && node.timeline.is("path")) || this.props.isEmpty(node))
            {
                continue;
            }

            MineimatorHost host = this.createHost(node, parts.getOrDefault(node, List.of()));

            if (host == null)
            {
                /* One that shows nothing is not missed */
                if (node.timeline.is("path") && !node.isTube())
                {
                    continue;
                }

                this.report.add(MODELS.contains(node.timeline.type()) ? MineimatorReport.Reason.MODEL : MineimatorReport.Reason.OBJECT, this.getName(node));

                continue;
            }

            this.hosts.put(node, host);
            host.curve = host.tracks.stream().filter(MineimatorPoint.class::isInstance).map((track) -> ((MineimatorPoint) track).getCurve()).findFirst().orElse(null);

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

        MineimatorChoice<Link> texture = new MineimatorChoice<>(node, form.texture, () -> node.getPictures().toText(), (text) -> this.assets.getTexture(text, node.timeline.template(), model));
        MineimatorRecorded<Float> normals = MineimatorRecorded.ofNumber(node, form.pbrNormalIntensity, NORMALS, node::getNormalStrength);

        return this.createHost(node, new MineimatorProp(form, new Vector3d(), List.of(texture, normals)), skeleton);
    }

    private MineimatorHost createHost(MineimatorNode node, MineimatorProp prop, MineimatorSkeleton skeleton)
    {
        MineimatorColors colors = new MineimatorColors(node, this.project, this.assets, skeleton, this.getMaterial(node));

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

                return hides ? new MineimatorHost(this.scene, node, prop, skeleton, null, null, colors) : new MineimatorHost(this.scene, node, prop, skeleton, holder, bone, colors);
            }
        }

        return new MineimatorHost(this.scene, node, prop, skeleton, null, null, colors);
    }

    /** The picture of the material that the template of an object says, or {@code ""}. */
    private String getMaterial(MineimatorNode node)
    {
        JsonObject template = node.timeline.template() == null ? null : this.project.templates().get(node.timeline.template());

        if (template == null)
        {
            return "";
        }

        return MODELS.contains(node.timeline.type()) ? MineimatorAssets.getText(template, "model_tex_material") : MineimatorProps.getMaps(template).material();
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

        this.replays.put(host, replay);
        replay.group.set(group);
        replay.label.set(this.getName(host.node));
        /* Nothing in a project has a round shadow */
        replay.shadow.set(false);
        replay.form.set(host.getOuterForm());
        replay.keyframes.x.insert(0F, this.origin.x + host.start.x);
        replay.keyframes.y.insert(0F, this.origin.y + host.start.y);
        replay.keyframes.z.insert(0F, this.origin.z + host.start.z);

        return replay;
    }

    private void createGround()
    {
        ModelForm form = MineimatorGround.create(this.project.background(), this.assets);

        if (form != null)
        {
            Replay replay = this.film.replays.addReplay();

            replay.label.set("ground");
            replay.shadow.set(false);
            replay.form.set(form);
            replay.keyframes.x.insert(0F, this.origin.x);
            replay.keyframes.y.insert(0F, this.origin.y);
            replay.keyframes.z.insert(0F, this.origin.z);
        }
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

        if (host.isWrapped())
        {
            this.write(replay, host.getOuterForm().transform, host.getPlaces().getAround(), MineimatorTracks::createTransform);
            this.write(replay, form.transform, host.getPlaces().getInside(), MineimatorTracks::createTransform);
        }
        else
        {
            this.write(replay, form.transform, host.getPlaces().getWhole(), MineimatorTracks::createTransform);
        }

        if (host.beat != null)
        {
            host.beat.write(host.getOuterForm());
        }

        this.write(replay, form.visible, host.visible, (value) -> value[0] > 0D);

        if (!light && form.get("color") instanceof ValueColor color)
        {
            this.write(replay, color, host.tint, (value) -> MineimatorTracks.createColor(value, 0, host.colors.isPainted()));
        }

        if (form instanceof ModelForm model && host.skeleton != null)
        {
            MineimatorAssets.Rigged rigged = this.assets.getModel(host.node.timeline.template());

            this.writePose(replay, model, host, (value) -> this.assets.getTexture(host.skeleton.getTexture(value), host.node.timeline.template(), rigged));
        }

        host.tracks.forEach((track) -> this.writeTrack(replay, track));

        if (!light)
        {
            if (host.skeleton == null && host.colors.isPainted())
            {
                this.writeTrack(replay, host.shine);
            }

            host.colors.write(replay, form);
        }

        if (host.isApproximate())
        {
            this.report.add(MineimatorReport.Reason.SKEWED, this.getName(host.node));
        }
    }

    private <T> void writeTrack(Replay replay, MineimatorTrack<T> track)
    {
        if (track instanceof MineimatorPulse pulse)
        {
            this.writePulse(replay, pulse);

            return;
        }

        this.write(replay, track.getProperty(), track.getRecording(), track::create);
    }

    @SuppressWarnings("unchecked")
    private void writePulse(Replay replay, MineimatorPulse pulse)
    {
        if (!pulse.isEmpty())
        {
            pulse.write(replay.properties.getOrCreate(replay.form.get(), FormUtils.getPropertyPath(pulse.getProperty())));
        }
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

    private void writePose(Replay replay, ModelForm form, MineimatorHost host, Function<Double, Link> textures)
    {
        Pose pose = new Pose();
        MineimatorSkeleton skeleton = host.skeleton;
        boolean painted = host.colors.isPainted();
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
                List<MineimatorRecording.Key> keys = host.getRecording(bone).getKeys();

                if (drawn.equals(bone.name))
                {
                    this.writeBone(replay, path, bone.name, keys, still, (value) -> MineimatorTracks.createPose(value, painted, textures));
                }
                else
                {
                    this.writeBone(replay, path, bone.name, keys, still, (value) -> removeLook(MineimatorTracks.createPose(value, painted, textures)));
                    this.writeBone(replay, path, drawn, keys, look, (value) -> createLook(MineimatorTracks.createPose(value, painted, textures)));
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
        transform.lighting = 0F;
        transform.visible = true;
        transform.texture = null;

        return transform;
    }

    private static PoseTransform createLook(PoseTransform from)
    {
        PoseTransform transform = new PoseTransform();

        transform.color.copy(from.color);
        transform.lighting = from.lighting;
        transform.visible = from.visible;
        transform.texture = from.texture;

        return transform;
    }
}
