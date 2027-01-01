package mchorse.bbs_mod.items;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.forms.forms.BlockForm;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;

/**
 * Turns the block it is used on into a model block that shows that block as a form. The other mode, importing the block to the open
 * film, is done by the client before the use reaches the server.
 */
public class BlockPickerItem extends HoeItem
{
    public BlockPickerItem(Properties settings)
    {
        /* Without an attack of its own, as the tool of 1.21 that has none */
        super(Tiers.WOOD, 0, 0F, settings);
    }

    /** The form of the block, with the data of its block entity when it has one, placed at the origin. */
    public static BlockForm createBlockForm(Level world, BlockPos pos, BlockState state)
    {
        BlockForm form = new BlockForm();

        form.blockState.set(state);

        BlockEntity sourceEntity = world.getBlockEntity(pos);

        if (sourceEntity != null)
        {
            CompoundTag nbt = sourceEntity.saveWithId();

            nbt.putInt("x", 0);
            nbt.putInt("y", 0);
            nbt.putInt("z", 0);
            form.blockEntityNbt.set(nbt.toString());
        }

        return form;
    }

    @Override
    public boolean isFoil(ItemStack stack)
    {
        return true;
    }

    @Override
    public InteractionResult useOn(UseOnContext context)
    {
        Level world = context.getLevel();

        if (world.isClientSide)
        {
            return InteractionResult.SUCCESS;
        }

        BlockPos pos = context.getClickedPos();
        BlockState source = world.getBlockState(pos);

        /* In the import mode the client does the work, and the server only sees the use that comes with it */
        if (context.getPlayer() == null || source.is(BBSMod.MODEL_BLOCK) || BlockPickerModes.get(context.getPlayer().getUUID()) != BlockPickerMode.MODEL_BLOCK)
        {
            return InteractionResult.PASS;
        }

        BlockForm form = createBlockForm(world, pos, source);
        BlockState state = BBSMod.MODEL_BLOCK.defaultBlockState()
            .setValue(BlockStateProperties.WATERLOGGED, world.getFluidState(pos).is(Fluids.WATER));

        if (!world.setBlock(pos, state, 3) || !(world.getBlockEntity(pos) instanceof ModelBlockEntity modelBlock))
        {
            return InteractionResult.PASS;
        }

        float hardness = source.getDestroySpeed(world, pos);

        modelBlock.getProperties().setForm(form);
        modelBlock.getProperties().setHitbox(true);

        /* Unbreakable blocks report a negative hardness, which the property cannot hold */
        if (hardness >= 0F)
        {
            modelBlock.getProperties().setHardness(hardness);
        }

        modelBlock.setChanged();
        world.sendBlockUpdated(pos, state, state, 3);

        return InteractionResult.SUCCESS;
    }
}
