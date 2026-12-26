package mchorse.bbs_mod.film.converter.domain.mineimator;

import java.util.Map;

/**
 * @param frame in frames of the project
 * @param values only what the file writes: the others are the defaults of the timeline, not the ones of the keyframe before
 * @param easing how it goes to the next keyframe
 */
public record MineimatorKeyframe(double frame, Map<MineimatorValue, Object> values, MineimatorEasing easing)
{}
