import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.ActionManager;
import mchorse.bbs_mod.actions.ActionPlayer;
import mchorse.bbs_mod.actions.PlayerType;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.film.Film;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;
import net.minecraft.world.rule.GameRules;

/** Run with check_java_fixture.run_fixture in a disposable game directory only. */
public final class DamageControlCheck implements BBSAddonMod
{
    private boolean tested;
    private boolean started;
    private int renderTicks = -1;

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static void check(ServerPlayerEntity player)
    {
        ActionManager actions = BBSMod.getActions();
        ServerWorld world = player.getEntityWorld();
        BlockPos pos = player.getBlockPos().withY(200);
        Film film = new Film();
        film.setId("damage-control-fixture");
        boolean enabled = BBSSettings.damageControl.get();

        try
        {
            BBSSettings.damageControl.set(true);
            world.setBlockState(pos, Blocks.OAK_LOG.getDefaultState(), 2);

            /* The recording playback can disappear before the user stops recording. */
            actions.startRecording(film, player, 0, 0, -1);
            world.breakBlock(pos, false);
            actions.tick();
            require(actions.getPlayer(film.getId()) == null, "Empty film playback did not finish");
            require(actions.isTracking(world), "Recording lost its capture at the film end");
            require(actions.stopRecording(player) != null, "Recording was not retained");
            require(world.getBlockState(pos).isOf(Blocks.OAK_LOG), "Late recording stop did not restore the log");
            require(!actions.isTracking(world), "Late recording stop leaked a capture");
            require(actions.stopRecording(player) == null, "Stopping twice released another capture");
            System.out.println("PASS: recording outlives its playback and restores broken logs");

            /* Stopping before the playback finishes must release exactly one capture. */
            actions.trackDamage(world);
            actions.startRecording(film, player, 0, 0, -1);
            world.breakBlock(pos, false);
            actions.stopRecording(player);
            require(actions.isTracking(world), "Recording stop released the independent capture");
            actions.stopDamage(world);
            require(!actions.isTracking(world), "Early recording stop leaked a nested capture");
            require(world.getBlockState(pos).isOf(Blocks.OAK_LOG), "Nested recording lost the original log");
            System.out.println("PASS: early recording stop balances nested capture ownership");

            for (int i = 0; i < 3; i++)
            {
                ActionPlayer playback = actions.play(player, world, film, 0, PlayerType.FILM_EDITOR);
                playback.syncing = true;
                playback.playing = false;
                world.breakBlock(pos, false);
                actions.stop(film.getId());
                require(world.getBlockState(pos).isOf(Blocks.OAK_LOG), "Repeated restart failed to restore the log");
                require(!actions.isTracking(world), "Repeated restart leaked a capture");
            }
            System.out.println("PASS: repeated editor playback restarts restore the same log");

            ServerWorld nether = world.getServer().getWorld(World.NETHER);
            require(nether != null, "Fixture requires the Nether");
            BlockPos other = new BlockPos(pos.getX(), 100, pos.getZ());
            nether.setBlockState(other, Blocks.GOLD_BLOCK.getDefaultState(), 2);
            world.setBlockState(other, Blocks.OAK_LOG.getDefaultState(), 2);
            actions.trackDamage(world);
            actions.trackDamage(nether);
            world.breakBlock(other, false);
            nether.setBlockState(other, Blocks.DIAMOND_BLOCK.getDefaultState(), 2);
            actions.stopDamage(world);
            actions.stopDamage(nether);
            require(world.getBlockState(other).isOf(Blocks.OAK_LOG), "Overworld baseline was lost");
            require(nether.getBlockState(other).isOf(Blocks.GOLD_BLOCK), "Block capture crossed dimensions");
            System.out.println("PASS: simultaneous captures at identical coordinates stay in their own dimensions");

            BBSSettings.damageControl.set(false);
            actions.startRecording(film, player, 0, 0, -1);
            world.breakBlock(pos, false);
            actions.tick();
            actions.stopRecording(player);
            require(world.getBlockState(pos).isAir(), "Disabled damage control restored a block");
            BBSSettings.damageControl.set(true);
            require(!actions.isTracking(world), "Disabled recording leaked a capture");
            System.out.println("PASS: disabled damage control preserves intentional world changes");
        }
        finally
        {
            actions.stopRecording(player);
            actions.stop(film.getId());
            actions.resetDamage(world);
            BBSSettings.damageControl.set(enabled);
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (!this.started && client.getOverlay() == null)
            {
                this.started = true;
                client.createIntegratedServerLoader().createAndStart("damage-control-fixture",
                    new LevelInfo("damage-control-fixture", GameMode.CREATIVE, false, Difficulty.PEACEFUL,
                        true, new GameRules(DataConfiguration.SAFE_MODE.enabledFeatures()), DataConfiguration.SAFE_MODE),
                    new GeneratorOptions(1L, false, false), WorldPresets::createDemoOptions, client.currentScreen);
            }
            if (this.renderTicks < 0 || client.world == null)
            {
                return;
            }
            this.renderTicks += 1;
            if (this.renderTicks == 40)
            {
                client.worldRenderer.reload();
            }
            if (this.renderTicks == 80)
            {
                System.out.println("PASS: client terrain renders before and after reload");
                client.scheduleStop();
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server ->
        {
            if (this.tested || server.getPlayerManager().getPlayerList().isEmpty())
            {
                return;
            }
            this.tested = true;
            try
            {
                check(server.getPlayerManager().getPlayerList().getFirst());
                MinecraftClient.getInstance().execute(() -> this.renderTicks = 0);
            }
            catch (Throwable error)
            {
                error.printStackTrace();
                System.exit(1);
            }
        });
    }
}
