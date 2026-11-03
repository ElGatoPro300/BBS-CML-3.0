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

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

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

    private static void check(ServerPlayer player)
    {
        ActionManager actions = BBSMod.getActions();
        ServerLevel world = player.level();
        BlockPos pos = player.blockPosition().atY(200);
        Film film = new Film();
        film.setId("damage-control-fixture");
        boolean enabled = BBSSettings.damageControl.get();

        try
        {
            BBSSettings.damageControl.set(true);
            world.setBlock(pos, Blocks.OAK_LOG.defaultBlockState(), 2);

            /* The recording playback can disappear before the user stops recording. */
            actions.startRecording(film, player, 0, 0, -1);
            world.destroyBlock(pos, false);
            actions.tick();
            require(actions.getPlayer(film.getId()) == null, "Empty film playback did not finish");
            require(actions.isTracking(world), "Recording lost its capture at the film end");
            require(actions.stopRecording(player) != null, "Recording was not retained");
            require(world.getBlockState(pos).is(Blocks.OAK_LOG), "Late recording stop did not restore the log");
            require(!actions.isTracking(world), "Late recording stop leaked a capture");
            require(actions.stopRecording(player) == null, "Stopping twice released another capture");
            System.out.println("PASS: recording outlives its playback and restores broken logs");

            /* Stopping before the playback finishes must release exactly one capture. */
            actions.trackDamage(world);
            actions.startRecording(film, player, 0, 0, -1);
            world.destroyBlock(pos, false);
            actions.stopRecording(player);
            require(actions.isTracking(world), "Recording stop released the independent capture");
            actions.stopDamage(world);
            require(!actions.isTracking(world), "Early recording stop leaked a nested capture");
            require(world.getBlockState(pos).is(Blocks.OAK_LOG), "Nested recording lost the original log");
            System.out.println("PASS: early recording stop balances nested capture ownership");

            for (int i = 0; i < 3; i++)
            {
                ActionPlayer playback = actions.play(player, world, film, 0, PlayerType.FILM_EDITOR);
                playback.syncing = true;
                playback.playing = false;
                world.destroyBlock(pos, false);
                actions.stop(film.getId());
                require(world.getBlockState(pos).is(Blocks.OAK_LOG), "Repeated restart failed to restore the log");
                require(!actions.isTracking(world), "Repeated restart leaked a capture");
            }
            System.out.println("PASS: repeated editor playback restarts restore the same log");

            ServerLevel nether = world.getServer().getLevel(Level.NETHER);
            require(nether != null, "Fixture requires the Nether");
            BlockPos other = new BlockPos(pos.getX(), 100, pos.getZ());
            nether.setBlock(other, Blocks.GOLD_BLOCK.defaultBlockState(), 2);
            world.setBlock(other, Blocks.OAK_LOG.defaultBlockState(), 2);
            actions.trackDamage(world);
            actions.trackDamage(nether);
            world.destroyBlock(other, false);
            nether.setBlock(other, Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
            actions.stopDamage(world);
            actions.stopDamage(nether);
            require(world.getBlockState(other).is(Blocks.OAK_LOG), "Overworld baseline was lost");
            require(nether.getBlockState(other).is(Blocks.GOLD_BLOCK), "Block capture crossed dimensions");
            System.out.println("PASS: simultaneous captures at identical coordinates stay in their own dimensions");

            BBSSettings.damageControl.set(false);
            actions.startRecording(film, player, 0, 0, -1);
            world.destroyBlock(pos, false);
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
            if (!this.started && client.gui.overlay() == null)
            {
                this.started = true;
                client.createWorldOpenFlows().createFreshLevel("damage-control-fixture",
                    new LevelSettings("damage-control-fixture", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false),
                        true, WorldDataConfiguration.DEFAULT),
                    new WorldOptions(1L, false, false), WorldPresets::createNormalWorldDimensions, client.gui.screen());
            }
            if (this.renderTicks < 0 || client.level == null)
            {
                return;
            }
            this.renderTicks += 1;
            if (this.renderTicks == 40)
            {
                client.levelExtractor.allChanged();
            }
            if (this.renderTicks == 80)
            {
                System.out.println("PASS: client terrain renders before and after reload");
                client.stop();
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server ->
        {
            if (this.tested || server.getPlayerList().getPlayers().isEmpty())
            {
                return;
            }
            this.tested = true;
            try
            {
                check(server.getPlayerList().getPlayers().getFirst());
                Minecraft.getInstance().execute(() -> this.renderTicks = 0);
            }
            catch (Throwable error)
            {
                error.printStackTrace();
                System.exit(1);
            }
        });
    }
}
