package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.api.film.ImportedLight;
import mchorse.bbs_mod.api.film.ImportedLightForm;
import mchorse.bbs_mod.api.film.ImportedLights;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorKeyframe;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPattern;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPlacement;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorTimeline;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorValue;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import org.joml.Matrix4d;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/** Makes the lights of a project with the forms of {@link ImportedLights}. */
final class MineimatorLights
{
    private static final String SPOT = "spotlight";
    private static final Set<String> LIGHTS = Set.of("pointlight", SPOT, "lightsource");

    private final MineimatorProject project;
    private final MineimatorAssets assets;
    private final boolean shadows;
    private final boolean volumes;
    /** The lights whose pattern moves in a way that is lost. */
    private final Set<MineimatorNode> partial = new HashSet<>();

    MineimatorLights(MineimatorProject project, MineimatorAssets assets)
    {
        this.project = project;
        this.assets = assets;
        this.shadows = MineimatorProjectReader.flag(project.render(), "render_shadows", true);
        this.volumes = this.hasVolumes();
    }

    static boolean isLight(MineimatorNode node)
    {
        return LIGHTS.contains(node.timeline.type());
    }

    /** Whether there is anything in the air that shows the light. */
    private boolean hasVolumes()
    {
        if (MineimatorProjectReader.number(this.project.background(), "scene_density", 0D) > 0D)
        {
            return true;
        }

        for (MineimatorTimeline timeline : this.project.timelines())
        {
            if (timeline.is("volume") && !timeline.hidden())
            {
                return true;
            }

            for (MineimatorKeyframe keyframe : timeline.keyframes())
            {
                if (keyframe.values().get(MineimatorValue.BG_VOLUME_DENSITY) instanceof Number density && density.doubleValue() > 0D)
                {
                    return true;
                }
            }
        }

        return false;
    }

    /** Whether its pattern moves in a way that is lost. */
    boolean isPartial(MineimatorNode node)
    {
        return this.partial.contains(node);
    }

    MineimatorProp create(MineimatorNode node)
    {
        Supplier<ImportedLight> source = () -> this.read(node);
        ImportedLightForm light = ImportedLights.create(source.get());
        List<MineimatorTrack<?>> tracks = new ArrayList<>();

        for (ImportedLightForm.Amount amount : light.getAmounts())
        {
            tracks.add(new MineimatorRecorded<>(
                amount.property(), MineimatorRecording.ofNumber(node, amount.tolerance()),
                createSource(amount, source), (value) -> (float) value[0]
            ));
        }

        for (ImportedLightForm.Tint tint : light.getColors())
        {
            tracks.add(new MineimatorRecorded<>(tint.property(), MineimatorRecording.ofTint(node), () ->
            {
                Color color = tint.source().apply(source.get());

                return new double[] {color.r, color.g, color.b, 1D};
            }, (value) -> MineimatorTracks.createColor(value, 0)));
        }

        for (ImportedLightForm.Choice<?> choice : light.getChoices())
        {
            tracks.add(createChoice(node, choice, source));
        }

        return new MineimatorProp(light.getForm(), new Vector3d(), tracks);
    }

    private static Supplier<double[]> createSource(ImportedLightForm.Amount amount, Supplier<ImportedLight> light)
    {
        if (!amount.angle())
        {
            return () -> new double[] {amount.source().applyAsDouble(light.get())};
        }

        double[] last = {Double.NaN};

        return () ->
        {
            double angle = amount.source().applyAsDouble(light.get());

            last[0] = Double.isNaN(last[0]) ? angle : last[0] + Math.IEEEremainder(angle - last[0], 360D);

            return new double[] {last[0]};
        };
    }

    private static <T> MineimatorRecorded<T> createChoice(MineimatorNode node, ImportedLightForm.Choice<T> choice, Supplier<ImportedLight> source)
    {
        List<T> values = new ArrayList<>();

        return new MineimatorRecorded<>(choice.property(), MineimatorRecording.ofChoice(node), () ->
        {
            T value = choice.source().apply(source.get());

            if (!values.contains(value))
            {
                values.add(value);
            }

            return new double[] {values.indexOf(value)};
        }, (value) -> values.get((int) value[0]));
    }

    /** What a light is at the frame the project is at. */
    private ImportedLight read(MineimatorNode node)
    {
        boolean spot = node.timeline.is(SPOT);
        Matrix4d place = MineimatorPlacement.toFile(node.getMatrix());
        String picture = spot ? node.text(MineimatorValue.TEXTURE_OBJ) : null;
        Link mask = this.assets.getTexture(picture);
        MineimatorPattern pattern = mask == null ? MineimatorPattern.PLAIN : MineimatorPattern.of(node);

        if (!pattern.exact())
        {
            this.partial.add(node);
        }

        return new ImportedLight(
            spot ? ImportedLight.Kind.SPOT : ImportedLight.Kind.POINT,
            Color.rgb(node.color(MineimatorValue.LIGHT_COLOR)),
            node.get(MineimatorValue.LIGHT_STRENGTH),
            node.get(MineimatorValue.LIGHT_RANGE) / MineimatorPlacement.BLOCK,
            node.get(MineimatorValue.LIGHT_FADE_SIZE),
            node.get(MineimatorValue.LIGHT_SPOT_RADIUS),
            node.get(MineimatorValue.LIGHT_SPOT_SHARPNESS),
            node.get(MineimatorValue.LIGHT_SIZE) / MineimatorPlacement.BLOCK,
            this.shadows && MineimatorProjectReader.flag(node.timeline.data(), "shadows", true),
            this.volumes ? node.get(MineimatorValue.LIGHT_VOLUME_STRENGTH) : 0D,
            pattern.baked() == null ? mask : this.assets.getMaps().place(mask, pattern.baked()),
            pattern.size(),
            place.getColumn(2, new Vector3d()).normalize(),
            place.getColumn(1, new Vector3d()).normalize()
        );
    }
}
