package mchorse.bbs_mod.client.structurepicker;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.items.StructurePickerExporter;
import mchorse.bbs_mod.ui.film.UIFilmPanel;

import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * What the buttons of the panel do with the blocks of the selection. They work on the world of the integrated server, so they are for
 * single player: on a server there is no world to read the blocks from.
 */
public class StructurePickerActions
{
    private final StructurePickerSession session;

    public StructurePickerActions(StructurePickerSession session)
    {
        this.session = session;
    }

    public static boolean isAvailable()
    {
        return MinecraftClient.getInstance().getServer() != null;
    }

    public static boolean canImportToFilm()
    {
        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

        return panel != null && panel.getData() != null;
    }

    /** The blocks of the selection that are not air, with the position the structure shows at. */
    private List<BlockPos> getBlocks(World world)
    {
        List<BlockPos> blocks = new ArrayList<>();

        for (BlockPos pos : this.session.getTargetBlocks())
        {
            if (!world.getBlockState(pos).isAir())
            {
                blocks.add(pos);
            }
        }

        return blocks;
    }

    private static BlockPos placement(List<BlockPos> blocks)
    {
        BlockPos min = blocks.getFirst();
        BlockPos max = blocks.getFirst();

        for (BlockPos pos : blocks)
        {
            min = new BlockPos(Math.min(min.getX(), pos.getX()), Math.min(min.getY(), pos.getY()), Math.min(min.getZ(), pos.getZ()));
            max = new BlockPos(Math.max(max.getX(), pos.getX()), Math.max(max.getY(), pos.getY()), Math.max(max.getZ(), pos.getZ()));
        }

        return StructurePickerExporter.getPlacementPos(min, max);
    }

    public void importToModelBlock()
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        List<BlockPos> blocks = this.getBlocks(mc.world);

        if (blocks.isEmpty())
        {
            return;
        }

        BlockPos placement = placement(blocks);

        runOnServer(mc, (world) ->
        {
            String structure = StructurePickerExporter.export(world, blocks);

            if (structure != null)
            {
                StructurePickerExporter.placeModelBlock(world, placement, structure);
            }
        });
    }

    public void importToFilm()
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        List<BlockPos> blocks = this.getBlocks(mc.world);

        if (blocks.isEmpty() || !canImportToFilm())
        {
            return;
        }

        BlockPos placement = placement(blocks);

        runOnServer(mc, (world) ->
        {
            String structure = StructurePickerExporter.export(world, blocks);

            if (structure != null)
            {
                mc.execute(() -> addReplay(structure, placement));
            }
        });
    }

    private static void addReplay(String structure, BlockPos placement)
    {
        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

        if (panel == null || panel.getData() == null)
        {
            return;
        }

        StructureForm form = new StructureForm();

        form.structure.set(structure);
        form.solidHitbox.set(true);
        panel.replayEditor.replaysList.replays.importForm(form, new Vector3d(placement.getX() + 0.5D, placement.getY(), placement.getZ() + 0.5D));
    }

    /** Breaks the blocks of the selection and forgets the regions, as there is nothing left to select in them. */
    public void breakSelection()
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        List<BlockPos> blocks = this.getBlocks(mc.world);

        runOnServer(mc, (world) -> StructurePickerExporter.removeBlocks(world, blocks));
        this.session.removeTargets();
    }

    private static void runOnServer(MinecraftClient mc, Consumer<ServerWorld> task)
    {
        if (mc.getServer() == null || mc.player == null)
        {
            return;
        }

        RegistryKey<World> key = mc.player.getWorld().getRegistryKey();

        mc.getServer().execute(() ->
        {
            ServerWorld world = mc.getServer().getWorld(key);

            if (world != null)
            {
                task.accept(world);
            }
        });
    }
}
