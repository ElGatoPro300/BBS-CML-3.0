package mchorse.bbs_mod.client.structurepicker;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.items.StructurePickerExporter;
import mchorse.bbs_mod.items.StructurePickerExporter.BlockSnapshot;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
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
 * What the buttons of the panel do with the blocks of the selection, and how each one is undone. They work on the world of the
 * integrated server, so they are for single player: on a server there is no world to read the blocks from.
 */
public class StructurePickerActions
{
    private final StructurePickerSession session;
    private final StructurePickerHistory history;

    public StructurePickerActions(StructurePickerSession session, StructurePickerHistory history)
    {
        this.session = session;
        this.history = history;
    }

    public static boolean isAvailable()
    {
        return MinecraftClient.getInstance().getServer() != null;
    }

    public static boolean canImportToFilm()
    {
        UIFilmPanel panel = getOpenFilmPanel();

        return panel != null && panel.getData() != null;
    }

    /**
     * The film panel, without creating the dashboard: a dashboard made here is never opened nor closed, so its film
     * panel would keep its camera on top of the player's after the picker closes.
     */
    private static UIFilmPanel getOpenFilmPanel()
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();

        return dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);
    }

    /** The blocks of the selection that are not air. */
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
            BlockSnapshot previous = StructurePickerExporter.capture(world, placement);
            String structure = StructurePickerExporter.export(world, blocks);

            if (structure != null && StructurePickerExporter.placeModelBlock(world, placement, structure))
            {
                mc.execute(() -> this.history.push(new ModelBlockEntry(placement.toImmutable(), previous, structure)));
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
                mc.execute(() ->
                {
                    Replay replay = addReplay(structure, placement);

                    if (replay != null)
                    {
                        this.history.push(new FilmEntry(structure, placement.toImmutable(), replay));
                    }
                });
            }
        });
    }

    private static Replay addReplay(String structure, BlockPos placement)
    {
        UIFilmPanel panel = getOpenFilmPanel();

        if (panel == null || panel.getData() == null)
        {
            return null;
        }

        StructureForm form = new StructureForm();

        form.structure.set(structure);
        form.solidHitbox.set(true);

        return panel.replayEditor.replaysList.replays.importForm(form, new Vector3d(placement.getX() + 0.5D, placement.getY(), placement.getZ() + 0.5D));
    }

    private static void removeReplay(Replay replay)
    {
        UIFilmPanel panel = getOpenFilmPanel();

        if (replay != null && panel != null && panel.getData() != null)
        {
            panel.getData().replays.remove(replay);
            panel.replayEditor.replaysList.replays.refreshReplayList();
        }
    }

    /** Breaks the blocks of the selection and forgets the regions, as there is nothing left to select in them; both are undone together. */
    public void breakSelection()
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        List<BlockPos> blocks = this.getBlocks(mc.world);
        StructurePickerSession.State before = this.session.capture();

        this.session.unrecorded(this.session::removeTargets);

        StructurePickerSession.State after = this.session.capture();

        runOnServer(mc, (world) ->
        {
            List<BlockSnapshot> snapshots = StructurePickerExporter.capture(world, blocks);

            StructurePickerExporter.removeBlocks(world, blocks);
            mc.execute(() -> this.history.push(new BreakEntry(this.session, before, after, snapshots)));
        });
    }

    private static void runOnServer(MinecraftClient mc, Consumer<ServerWorld> task)
    {
        if (mc.getServer() == null || mc.player == null)
        {
            return;
        }

        RegistryKey<World> key = mc.player.getEntityWorld().getRegistryKey();

        mc.getServer().execute(() ->
        {
            ServerWorld world = mc.getServer().getWorld(key);

            if (world != null)
            {
                task.accept(world);
            }
        });
    }

    private record ModelBlockEntry(BlockPos placement, BlockSnapshot previous, String structure) implements StructurePickerHistory.Entry
    {
        @Override
        public void undo()
        {
            runOnServer(MinecraftClient.getInstance(), (world) -> StructurePickerExporter.restore(world, List.of(this.previous)));
        }

        @Override
        public void redo()
        {
            runOnServer(MinecraftClient.getInstance(), (world) -> StructurePickerExporter.placeModelBlock(world, this.placement, this.structure));
        }
    }

    private static final class FilmEntry implements StructurePickerHistory.Entry
    {
        private final String structure;
        private final BlockPos placement;
        private Replay replay;

        private FilmEntry(String structure, BlockPos placement, Replay replay)
        {
            this.structure = structure;
            this.placement = placement;
            this.replay = replay;
        }

        @Override
        public void undo()
        {
            removeReplay(this.replay);
            this.replay = null;
        }

        @Override
        public void redo()
        {
            this.replay = addReplay(this.structure, this.placement);
        }
    }

    private record BreakEntry(StructurePickerSession session, StructurePickerSession.State before, StructurePickerSession.State after, List<BlockSnapshot> snapshots) implements StructurePickerHistory.Entry
    {
        @Override
        public void undo()
        {
            runOnServer(MinecraftClient.getInstance(), (world) -> StructurePickerExporter.restore(world, this.snapshots));
            this.session.restore(this.before);
        }

        @Override
        public void redo()
        {
            List<BlockPos> blocks = new ArrayList<>();

            for (BlockSnapshot snapshot : this.snapshots)
            {
                blocks.add(snapshot.pos());
            }

            runOnServer(MinecraftClient.getInstance(), (world) -> StructurePickerExporter.removeBlocks(world, blocks));
            this.session.restore(this.after);
        }
    }
}
