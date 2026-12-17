package mchorse.bbs_mod.modifiers.particleeffects;

import java.util.List;

/**
 * Ways of giving particles off that the game itself has, as values of the modifier: choosing one writes them, nothing is
 * stored of the choice. They are approximations of what the game does. Pure Java.
 */
public final class ParticleEffectsPresets
{
    /** The potion swirls of the game: the colour of a swirl is set by the arguments. */
    public static final Preset POTION = new Preset("potion", "minecraft:entity_effect", "{\"color\":[0.3,0.8,1.0,1.0]}", 1, 1, 0.25F, 0F, 0F, 0F);
    public static final Preset SMOKE = new Preset("smoke", "minecraft:smoke", "", 1, 2, 1F, 0F, 0.02F, 0.01F);
    public static final Preset HEARTS = new Preset("hearts", "minecraft:heart", "", 1, 10, 1F, 0.5F, 0F, 0F);
    public static final List<Preset> ALL = List.of(POTION, SMOKE, HEARTS);

    private ParticleEffectsPresets()
    {}

    /**
     * @param id        the name of the preset, which the panel looks its text up by
     * @param offsetY   how far over the middle of the hitbox the particles appear
     * @param velocityY how fast the particles rise
     */
    public record Preset(String id, String particle, String arguments, int count, int frequency, float chance,
        float offsetY, float velocityY, float scatter)
    {}
}
