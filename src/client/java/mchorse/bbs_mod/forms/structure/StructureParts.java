package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.forms.utils.BlockGridLayout;
import mchorse.bbs_mod.modifiers.constraint.ConstraintMember;
import mchorse.bbs_mod.modifiers.constraint.KeptTargets;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.block.AbstractBannerBlock;
import net.minecraft.block.AbstractSignBlock;
import net.minecraft.block.BellBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.EnderChestBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.HangingSignBlock;
import net.minecraft.block.LeverBlock;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.block.WallHangingSignBlock;
import net.minecraft.block.enums.ChestType;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.EmptyBlockView;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The blocks of a structure that move in the game (chests, doors, signs...) as body parts of it, for each one to be animated. */
public final class StructureParts
{
    /** What the ids of the parts that come from here begin with; the place of the block goes after it. */
    private static final String UID = "cell:";

    /**
     * A block that moves.
     *
     * @param other the other half of a door or of a double chest, or {@code null}
     */
    public record Moving(BlockPos pos, BlockPos other, BlockState state)
    {
        public String getName()
        {
            return StructureParts.getName(this.state);
        }
    }

    private StructureParts()
    {}

    private static String getName(BlockState state)
    {
        return state.getBlock().getName().getString();
    }

    /** The blocks that can be separated: the ones that are drawn by the structure. */
    public static List<Moving> find(StructureForm form)
    {
        StructureRenderData data = getData(form);
        List<Moving> list = new ArrayList<>();
        Set<BlockPos> halves = new HashSet<>();

        if (data == null)
        {
            return list;
        }

        data = data.without(StructureHidden.parse(form.hiddenBlocks.get()));

        for (Map.Entry<BlockPos, BlockState> entry : data.getBlocks().entrySet())
        {
            BlockPos pos = entry.getKey();
            BlockPos other = isMoving(entry.getValue().getBlock()) ? findHalf(data, pos, entry.getValue()) : null;

            if (!isMoving(entry.getValue().getBlock()) || halves.contains(pos))
            {
                continue;
            }

            if (other != null)
            {
                halves.add(other);

                if (isSecond(entry.getValue()))
                {
                    BlockPos first = other;

                    other = pos;
                    pos = first;
                }
            }

            list.add(new Moving(pos, other, data.getBlockState(pos)));
        }

        return list;
    }

    private static StructureRenderData getData(StructureForm form)
    {
        StructureRenderData data = StructureManager.get(form.structure.get());

        return data == null ? null : data.withVariant(form.paletteIndex.get(), form.blockOverrides.get()).repeated(BlockGridLayout.from(form));
    }

    private static boolean isMoving(Block block)
    {
        return block instanceof ChestBlock || block instanceof EnderChestBlock || block instanceof ShulkerBoxBlock
            || block instanceof DoorBlock || block instanceof TrapdoorBlock || block instanceof FenceGateBlock
            || block instanceof AbstractSignBlock || block instanceof AbstractBannerBlock
            || block instanceof LeverBlock || block instanceof BellBlock;
    }

    /** Where the other half of a door or of a double chest is, or {@code null}. */
    private static BlockPos findHalf(StructureRenderData data, BlockPos pos, BlockState state)
    {
        BlockPos other = null;

        if (state.getBlock() instanceof DoorBlock)
        {
            other = isSecond(state) ? pos.down() : pos.up();
        }
        else if (state.getBlock() instanceof ChestBlock && state.get(ChestBlock.CHEST_TYPE) != ChestType.SINGLE)
        {
            other = pos.offset(ChestBlock.getFacing(state));
        }

        if (other == null)
        {
            return null;
        }

        BlockState half = data.getBlockState(other);

        return half.isOf(state.getBlock()) && isSecond(half) != isSecond(state) && (!half.contains(ChestBlock.CHEST_TYPE) || half.get(ChestBlock.CHEST_TYPE) != ChestType.SINGLE) ? other : null;
    }

    /** Whether it is the half that hangs from the other one. */
    private static boolean isSecond(BlockState state)
    {
        return state.contains(Properties.DOUBLE_BLOCK_HALF) && state.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
            || state.contains(ChestBlock.CHEST_TYPE) && state.get(ChestBlock.CHEST_TYPE) == ChestType.RIGHT;
    }

    /** Makes a body part of each block, and the structure does not draw them anymore. */
    public static void separate(StructureForm form, List<Moving> list)
    {
        StructureRenderData data = getData(form);
        Set<StructureHidden.Cell> hidden = StructureHidden.parse(form.hiddenBlocks.get());

        if (data == null)
        {
            return;
        }

        for (Moving moving : list)
        {
            BodyPart part = createPart(form, data, moving.pos, new Vector3f(
                moving.pos.getX() + 0.5F - data.size.getX() / 2F, moving.pos.getY(), moving.pos.getZ() + 0.5F - data.size.getZ() / 2F
            ));

            part.getForm().transform.set(createHinge(moving.state));
            part.uid.set(UID + toCell(moving.pos));
            hidden.add(toCell(moving.pos));

            if (moving.other != null)
            {
                Vec3i offset = moving.other.subtract(moving.pos);

                part.getForm().parts.addBodyPart(createPart(form, data, moving.other, new Vector3f(offset.getX(), offset.getY(), offset.getZ())));
                hidden.add(toCell(moving.other));
            }

            form.parts.addBodyPart(part);
        }

        form.hiddenBlocks.set(StructureHidden.format(hidden));
    }

    /** Draws all the blocks with the structure again, without the body parts that were made of them. */
    public static void restore(StructureForm form)
    {
        for (BodyPart part : List.copyOf(form.parts.getAllTyped()))
        {
            if (part.getUid().startsWith(UID))
            {
                KeptTargets.keep(ConstraintMember.getRoot(form), () -> form.parts.removeBodyPart(part));
            }
        }

        form.hiddenBlocks.set("");
    }

    private static BodyPart createPart(StructureForm form, StructureRenderData data, BlockPos pos, Vector3f place)
    {
        BlockForm block = new BlockForm();
        BodyPart part = new BodyPart("");
        NbtCompound nbt = data.getBlockEntities().get(pos);
        Transform transform = new Transform();

        block.blockState.set(data.getBlockState(pos));
        block.name.set(getName(data.getBlockState(pos)));
        block.blockEntityNbt.set(nbt == null ? "" : nbt.toString());
        block.biome.set(form.biome.get());
        block.color.set(form.color.get().copy());
        block.emitLight.set(form.emitLight.get());
        block.lightIntensity.set(form.lightIntensity.get());
        transform.translate.set(place);
        part.transform.set(transform);
        part.setForm(block);

        return part;
    }

    /** What a block turns around, from the middle of its base. */
    private static Transform createHinge(BlockState state)
    {
        Transform transform = new Transform();

        if (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapdoorBlock)
        {
            /* The open one and the closed one only have the hinge in common */
            Box closed = getBox(state.with(Properties.OPEN, false));
            Box open = getBox(state.with(Properties.OPEN, true));
            Vec3d hinge = closed.intersection(open).getCenter();

            transform.pivot.set((float) hinge.x - 0.5F, state.getBlock() instanceof DoorBlock ? 0F : (float) hinge.y, (float) hinge.z - 0.5F);
        }
        else if (state.getBlock() instanceof HangingSignBlock || state.getBlock() instanceof WallHangingSignBlock || state.getBlock() instanceof BellBlock)
        {
            transform.pivot.set(0F, 1F, 0F);
        }

        return transform;
    }

    private static Box getBox(BlockState state)
    {
        return state.getOutlineShape(EmptyBlockView.INSTANCE, BlockPos.ORIGIN).getBoundingBox();
    }

    private static StructureHidden.Cell toCell(BlockPos pos)
    {
        return new StructureHidden.Cell(pos.getX(), pos.getY(), pos.getZ());
    }
}
