package mchorse.bbs_mod.items;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.forms.forms.BlockForm;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.HoeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.ToolMaterials;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Turns the block it is used on into a model block that shows that block as a form. The other mode, importing the block to the open
 * film, is done by the client before the use reaches the server.
 */
public class BlockPickerItem extends HoeItem
{
    public BlockPickerItem(Settings settings)
    {
        /* Without an attack of its own, as the tool of 1.21 that has none */
        super(ToolMaterials.WOOD, 0, 0F, settings);
    }

    /** The form of the block, with the data of its block entity when it has one, placed at the origin. */
    public static BlockForm createBlockForm(World world, BlockPos pos, BlockState state)
    {
        BlockForm form = new BlockForm();

        form.blockState.set(state);

        BlockEntity sourceEntity = world.getBlockEntity(pos);

        if (sourceEntity != null)
        {
            NbtCompound nbt = sourceEntity.createNbtWithId();

            nbt.putInt("x", 0);
            nbt.putInt("y", 0);
            nbt.putInt("z", 0);
            form.blockEntityNbt.set(nbt.toString());
        }

        return form;
    }

    @Override
    public boolean hasGlint(ItemStack stack)
    {
        return true;
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context)
    {
        World world = context.getWorld();

        if (world.isClient)
        {
            return ActionResult.SUCCESS;
        }

        BlockPos pos = context.getBlockPos();
        BlockState source = world.getBlockState(pos);

        /* In the import mode the client does the work, and the server only sees the use that comes with it */
        if (context.getPlayer() == null || source.isOf(BBSMod.MODEL_BLOCK) || BlockPickerModes.get(context.getPlayer().getUuid()) != BlockPickerMode.MODEL_BLOCK)
        {
            return ActionResult.PASS;
        }

        BlockForm form = createBlockForm(world, pos, source);
        BlockState state = BBSMod.MODEL_BLOCK.getDefaultState()
            .with(Properties.WATERLOGGED, world.getFluidState(pos).isOf(Fluids.WATER));

        if (!world.setBlockState(pos, state, 3) || !(world.getBlockEntity(pos) instanceof ModelBlockEntity modelBlock))
        {
            return ActionResult.PASS;
        }

        float hardness = source.getHardness(world, pos);

        modelBlock.getProperties().setForm(form);
        modelBlock.getProperties().setHitbox(true);

        /* Unbreakable blocks report a negative hardness, which the property cannot hold */
        if (hardness >= 0F)
        {
            modelBlock.getProperties().setHardness(hardness);
        }

        modelBlock.markDirty();
        world.updateListeners(pos, state, state, 3);

        return ActionResult.SUCCESS;
    }
}
