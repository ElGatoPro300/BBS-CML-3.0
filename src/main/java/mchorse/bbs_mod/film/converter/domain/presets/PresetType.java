package mchorse.bbs_mod.film.converter.domain.presets;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.FilmDetector.Kind;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.function.BiFunction;
import java.util.function.Function;

/** The kinds of preset that can be converted: where each is kept, how it is told apart and how it is converted. */
public enum PresetType
{
    POSES("poses", null, PresetDetector::poses, PosePresetMigrator::convert),
    KEYFRAMES("keyframes", "keyframes", PresetDetector::keyframes, KeyframePresetMigrator::convert),
    CLIPS("clips", "clips", PresetDetector::clips, ClipPresetMigrator::convert),
    BODY_PARTS("body_parts", "body_parts", PresetDetector::bodyParts, BodyPartPresetMigrator::convert),
    ANIMATION_STATES("animation_states", "animation_states", PresetDetector::animationState, AnimationStatePresetMigrator::convert),
    GUNS("guns", "guns", PresetDetector::gun, GunPresetMigrator::convert);

    public final String id;
    /** The folder under {@code presets} of the settings, or {@code null} for the poses, which are kept with each model. */
    public final String folder;
    private final Function<MapType, Kind> detector;
    private final BiFunction<MapType, MigrationContext, MapType> migrator;

    PresetType(String id, String folder, Function<MapType, Kind> detector, BiFunction<MapType, MigrationContext, MapType> migrator)
    {
        this.id = id;
        this.folder = folder;
        this.detector = detector;
        this.migrator = migrator;
    }

    public Kind detect(MapType data)
    {
        return this.detector.apply(data);
    }

    public MapType convert(MapType data, MigrationContext context)
    {
        return this.migrator.apply(data, context);
    }
}
