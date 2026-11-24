package mchorse.bbs_mod.forms.renderers.mob;

/**
 * The values of the entity a vanilla mob animates its bones from, for one group of bones that a Step holds at another time than the rest of the
 * mob (see the Procedural group of the Step): the age the animators read, the swing of the limbs, and the part of the tick the draw interpolates.
 *
 * @param age       the age of the entity at that time
 * @param limbPos   the position of the walk cycle
 * @param limbSpeed the speed of the walk cycle
 * @param limbPrevSpeed the speed of the walk cycle one tick before
 * @param delta     the partial tick to draw with
 */
public record MobMotion(int age, float limbPos, float limbSpeed, float limbPrevSpeed, float delta)
{}
