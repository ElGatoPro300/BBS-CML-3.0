package mchorse.bbs_mod.forms;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.api.FormPropertyAliases;
import mchorse.bbs_mod.cubic.ik.IKReaches;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackId;
import mchorse.bbs_mod.film.replays.runtime.ActorLinks;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.IPosedForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.utils.IDynamicTrackContainer;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.core.ValuePose;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.function.Predicate;

public class FormUtils
{
    public static final String PATH_SEPARATOR = "/";

    private static final List<String> path = new ArrayList<>();

    public static boolean isPoseProperty(String name)
    {
        return name.startsWith("transform")
            || name.startsWith("pose")
            || name.startsWith("pose_overlay")
            || name.startsWith("shape_keys");
    }

    public static Vector3f additivePoseRotationBase(ValuePose editedTrack, String bone)
    {
        return additivePoseRotationBase(editedTrack, bone, null);
    }

    public static Vector3f additivePoseRotationBase(ValuePose editedTrack, String bone, Vector3f evaluatedRadians)
    {
        Form form = getForm(editedTrack);
        List<ValuePose> tracks = new ArrayList<>();

        if (form instanceof IPosedForm posedForm)
        {
            tracks.add(posedForm.getPose());
            tracks.add(posedForm.getPoseOverlay());

            if (form instanceof ModelForm modelForm)
            {
                tracks.addAll(modelForm.additionalOverlays);
            }
        }
        else
        {
            return null;
        }

        if (!tracks.contains(editedTrack))
        {
            return null;
        }

        Vector3f trackSum = new Vector3f();
        Vector3f editedContribution = new Vector3f();

        for (ValuePose track : tracks)
        {
            PoseTransform transform = track.get().transforms.get(bone);

            if (transform == null)
            {
                continue;
            }

            if (transform.rotationMode == Transform.RotationMode.QUATERNION || transform.fix != 0F)
            {
                return null;
            }

            if (track == editedTrack)
            {
                editedContribution.set(transform.rotate);
            }
            else
            {
                trackSum.add(transform.rotate);
            }
        }

        return evaluatedRadians == null ? trackSum : new Vector3f(evaluatedRadians).sub(editedContribution);
    }

    public static Form fromData(BaseType data)
    {
        if (data instanceof MapType map)
        {
            return fromData(map);
        }

        return null;
    }

    public static Form fromData(MapType data)
    {
        try
        {
            return data == null ? null : BBSMod.getForms().fromData(data);
        }
        catch (Exception e)
        {}

        return null;
    }

    public static MapType toData(Form form)
    {
        return form == null ? null : BBSMod.getForms().toData(form);
    }

    public static Form copy(Form form)
    {
        if (form != null)
        {
            FormArchitect forms = BBSMod.getForms();

            return forms.fromData(forms.toData(form));
        }

        return null;
    }

    public static Form getRoot(Form form)
    {
        while (form.getParent() != null)
        {
            form = form.getParentForm();
        }

        return form;
    }

    public static Form getForm(BaseValue property)
    {
        while (property != null)
        {
            if (property.getParent() instanceof Form form)
            {
                return form;
            }

            property = property.getParent();
        }

        return null;
    }

    public static Form getForm(Form form, String path)
    {
        String[] split = path.split(PATH_SEPARATOR);

        for (String s : split)
        {
            try
            {
                int index = Integer.parseInt(s);
                BodyPart safe = CollectionUtils.getSafe(form.parts.getAllTyped(), index);

                if (safe != null)
                {
                    form = safe.getForm();
                }
                else
                {
                    break;
                }
            }
            catch (Exception e)
            {
                break;
            }
        }

        return form;
    }

    public static String getPath(Form form)
    {
        if (form.getParent() == null)
        {
            return "";
        }

        path.clear();

        while (form != null)
        {
            Form parent = form.getParentForm();

            if (parent != null)
            {
                int i = 0;

                for (BodyPart part : parent.parts.getAllTyped())
                {
                    if (part.getForm() == form)
                    {
                        path.add(String.valueOf(i));
                    }

                    i += 1;
                }
            }

            form = parent;
        }

        Collections.reverse(path);

        return String.join(PATH_SEPARATOR, path);
    }

    /* Form properties utils */

    public static String getPropertyPath(BaseValue property)
    {
        if (property == null)
        {
            return "";
        }

        path.clear();
        path.add(property.getId());

        for (BaseValue parent = property.getParent(); parent != null && !(parent instanceof Form); parent = parent.getParent())
        {
            path.add(parent.getId());
        }

        Form form = getForm(property);

        while (form != null)
        {
            Form parent = form.getParentForm();

            if (parent != null)
            {
                int i = 0;

                for (BodyPart part : parent.parts.getAllTyped())
                {
                    if (part.getForm() == form)
                    {
                        path.add(String.valueOf(i));
                    }

                    i += 1;
                }
            }

            form = parent;
        }

        Collections.reverse(path);

        return String.join(PATH_SEPARATOR, path);
    }

    public static List<String> collectPropertyPaths(Form form)
    {
        return collectPropertyPaths(form, null);
    }

    /**
     * @param hasKeys whether a track, by its path, has keys; the containers with many entries (the emitters of a Particle group) list
     *                only the tracks that have. {@code null} lists them all.
     */
    public static List<String> collectPropertyPaths(Form form, Predicate<String> hasKeys)
    {
        return collectPropertyPaths(form, hasKeys, true);
    }

    /**
     * @param pages whether the timeline has the control that goes through the entries of a paged container; without it those containers
     *              list all their tracks, since the ones left out could not be reached
     */
    public static List<String> collectPropertyPaths(Form form, Predicate<String> hasKeys, boolean pages)
    {
        List<String> properties = new ArrayList<>();

        collectPropertyPaths(form, properties, "", hasKeys, pages);

        /* There is no need to animate body part anchor properties */
        Iterator<String> it = properties.iterator();

        while (it.hasNext())
        {
            String path = it.next();

            /* The progress along a path, the links and what the IK reaches for are listed by the timeline of a replay, only when they are used */
            if (path.endsWith("/anchor") || path.endsWith("path_progress") || path.endsWith(IKReaches.TRACK) || ActorLinks.Kind.of(StringUtils.fileName(path)) != null)
            {
                it.remove();
            }
        }

        return properties;
    }

    public static void collectPropertyPaths(Form form, List<String> properties, String prefix)
    {
        collectPropertyPaths(form, properties, prefix, null, true);
    }

    private static void collectPropertyPaths(Form form, List<String> properties, String prefix, Predicate<String> hasKeys, boolean pages)
    {
        if (form == null || !form.animatable.get())
        {
            return;
        }

        for (BaseValue property : form.getAll())
        {
            if (property.isVisible() && !(form instanceof PathForm path && !path.isUsed(property)))
            {
                if (property instanceof IDynamicTrackContainer container)
                {
                    String owner = StringUtils.combinePaths(prefix, property.getId());
                    List<String> paths = hasKeys == null || !pages && container.isPaged()
                        ? container.getTrackPaths()
                        : container.getTrackPaths((path) -> hasKeys.test(owner + "/" + path));

                    for (String path : paths)
                    {
                        properties.add(StringUtils.combinePaths(prefix, property.getId() + "/" + path));
                    }
                }
                else properties.add(StringUtils.combinePaths(prefix, property.getId()));
            }
        }

        List<BodyPart> all = form.parts.getAllTyped();

        for (int i = 0; i < all.size(); i++)
        {
            String newPrefix = StringUtils.combinePaths(prefix, String.valueOf(i));

            collectPropertyPaths(all.get(i).getForm(), properties, newPrefix, hasKeys, pages);
        }
    }

    public static BaseValueBasic getProperty(Form form, String path)
    {
        if (form == null)
        {
            return null;
        }

        path = FormPropertyAliases.resolvePath(path);

        /* The track of an NBT key or of a data entry is not a property of the form: its path must not find the one of a form whose name it holds */
        if (NbtTrackId.isAnyTrack(path))
        {
            return null;
        }

        BaseValueBasic direct = form.getAllMap().get(path);
        if (direct != null) return direct;
        if (form instanceof ModelForm model)
        {
            BaseValueBasic legacy = model.materials.legacyProperty(path);
            if (legacy != null) return legacy;
        }
        if (!path.contains(PATH_SEPARATOR)) return null;

        String[] segments = path.split(PATH_SEPARATOR);

        for (int i = 0; i < segments.length; i++)
        {
            String segment = segments[i];
            if (i + 2 < segments.length && form.get(segment) instanceof IDynamicTrackContainer container)
            {
                return container.findTrack(segments[i + 1], segments[i + 2]);
            }
            BaseValueBasic property = form.getAllMap().get(segment);

            if (property == null)
            {
                try
                {
                    int index = Integer.parseInt(segment);

                    if (CollectionUtils.inRange(form.parts.getAll(), index))
                    {
                        form = form.parts.getAllTyped().get(index).getForm();

                        if (form == null)
                        {
                            return null;
                        }
                    }
                    else
                    {
                        return null;
                    }
                }
                catch (Exception e)
                {}
            }
            else
            {
                return property;
            }
        }

        return null;
    }

    /**
     * Prior to 1.6, there was a mechanism called state triggers (commissioned by Checkpoint).
     *
     * It was a way to override form properties by pressing a key. In 1.6, they were superseded
     * by animation states mechanism. This code converts the data from state trigger format into
     * animation states. It's not 1-to-1, but better than nothing.
     */
    public static void readOldStateTriggers(Form form, MapType map)
    {
        if (map.has("stateTriggers") && map.getMap("stateTriggers").has("list"))
        {
            ListType list = map.getMap("stateTriggers").getList("list");

            for (BaseType type : list)
            {
                if (!type.isMap())
                {
                    continue;
                }

                MapType stateTrigger = type.asMap();
                AnimationState state = new AnimationState("");
                MapType states = stateTrigger.getMap("states");

                state.id.set(stateTrigger.getString("id"));
                state.keybind.set(stateTrigger.getInt("hotkey"));

                for (String key : states.keys())
                {
                    BaseType stateData = states.get(key);
                    KeyframeChannel channel = state.properties.getOrCreate(form, key);

                    if (channel != null)
                    {
                        Object o = channel.getFactory().fromData(stateData);

                        channel.insert(0F, o);
                    }
                }

                form.states.add(state);
            }
        }

        form.states.sync();
    }
}
