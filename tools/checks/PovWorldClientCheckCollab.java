import mchorse.bbs_mod.collab.locks.AssetTombstones;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;
import mchorse.bbs_mod.collab.permissions.CollabModelCommands;

import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandOutput;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;

import com.mojang.authlib.GameProfile;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Exercises the real registered recovery command on the integrated server with native player roles. */
public final class PovWorldClientCheckCollab
{
    private CompletableFuture<Void> result;

    public void steps(int tick)
    {
        if (tick == 50)
        {
            MinecraftServer server = MinecraftClient.getInstance().getServer();
            this.result = CompletableFuture.runAsync(() -> verify(server), server);
        }
        if (this.result != null && (this.result.isDone() || tick >= 250))
        {
            if (!this.result.isDone()) throw new AssertionError("Native collaboration command checks did not complete");
            this.result.join();
            this.result = null;
        }
    }

    private static void verify(MinecraftServer server)
    {
        try
        {
            UUID id = UUID.randomUUID();
            ServerPlayerEntity player = new ServerPlayerEntity(server, server.getOverworld(), new GameProfile(id, "CollabFixture"), SyncedClientOptions.createDefault());
            ServerCommandSource source = player.getCommandSource().withLevel(0).withOutput(CommandOutput.DUMMY).withSilent();
            require(!CollabModelCommands.canRestore(source), "An ordinary player can restore model tombstones");
            require(server.getCommandManager().getDispatcher().parse("bbs collab assets restore test", source).getContext().getNodes().stream()
                .noneMatch(node -> node.getNode().getName().equals("restore")), "Brigadier exposed restore to a non-administrator");
            String model = "collab-command-fixture-" + id;
            AssetTombstones.markDeleted(model);
            require(AssetTombstones.isTombstoned(model), "The fixture model was not marked deleted");
            BbsOpManager.setLevel(server, id, 2);
            require(CollabModelCommands.canRestore(source), "A BBS administrator could not restore a tombstone");
            int restored = server.getCommandManager().getDispatcher().execute("bbs collab assets restore " + model, source);
            require(restored == 1 && !AssetTombstones.isTombstoned(model), "The registered restore command did not clear the persistent deletion mark");
            require(server.getCommandManager().getDispatcher().execute("bbs collab assets restore ../escape", source) == 0,
                "The restore command accepted a traversal path");
            require(CollabModelCommands.canRestore(source.withLevel(2)), "Vanilla operator permissions were rejected");
            BbsOpManager.setLevel(server, id, 0);
            System.out.println("PASS: registered native restore command, ordinary-player denial, BBS admin/vanilla operator permission, persistent tombstone recovery and traversal rejection");
        }
        catch (Exception error)
        {
            throw new RuntimeException(error);
        }
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
