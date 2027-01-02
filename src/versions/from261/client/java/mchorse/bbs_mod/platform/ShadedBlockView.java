package mchorse.bbs_mod.platform;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.Direction;
import net.minecraft.world.level.CardinalLighting;

/** A view of blocks that says how dark each of their sides is, in the versions that ask it. */
public interface ShadedBlockView extends BlockAndTintGetter
{
    /** No side is darker than another: the entity layers that draw the forms already shade them by their normal. */
    CardinalLighting UNSHADED = new CardinalLighting(1F, 1F, 1F, 1F, 1F, 1F);

    /** The game does not ask it here: each level has its own table. */
    float getShade(Direction direction, boolean shaded);

    @Override
    default CardinalLighting cardinalLighting()
    {
        return UNSHADED;
    }
}
