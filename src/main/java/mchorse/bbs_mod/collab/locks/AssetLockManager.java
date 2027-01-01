package mchorse.bbs_mod.collab.locks;

import mchorse.bbs_mod.blocks.ModelBlock;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.collab.network.CollabLockNetwork;
import mchorse.bbs_mod.collab.network.ModelBlockPacketGuard;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;
import mchorse.bbs_mod.collab.permissions.BbsOpStore;
import mchorse.bbs_mod.platform.Ids;
import mchorse.bbs_mod.platform.Notices;
import mchorse.bbs_mod.platform.Players;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;

import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side asset lock manager bridging {@link AssetLockStore} with Minecraft lifecycle,
 * block break/use guards, film repository guards, and lock sync networking.
 */
public final class AssetLockManager
{
    private static final long NOTICE_COOLDOWN_MS = 5000L;

    private static final AssetLockStore STORE = new AssetLockStore();
    private static final Map<UUID, String> KNOWN_PLAYERS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> NOTICE_TIMESTAMPS = new ConcurrentHashMap<>();

    public static void registerBlockEvents()
    {
        PlayerBlockBreakEvents.BEFORE.register(AssetLockManager::onBlockBreak);
        PlayerBlockBreakEvents.CANCELED.register(AssetLockManager::onBlockBreakCanceled);
        UseBlockCallback.EVENT.register(AssetLockManager::onBlockUse);
    }

    public static void onServerStarted(MinecraftServer server)
    {
        if (server == null)
        {
            return;
        }

        KNOWN_PLAYERS.clear();
        NOTICE_TIMESTAMPS.clear();

        Path path = server.getWorldPath(LevelResource.ROOT).resolve("bbs").resolve("asset_locks.json");

        STORE.load(path);
        seedKnownPlayersFromLocks();
    }

    public static void onServerStopping(MinecraftServer server)
    {
        STORE.save();
    }

    public static void onServerStopped()
    {
        STORE.save();
        STORE.reset();
        KNOWN_PLAYERS.clear();
        NOTICE_TIMESTAMPS.clear();
    }

    public static void onPlayerJoin(MinecraftServer server, ServerPlayer player)
    {
        if (server == null || player == null)
        {
            return;
        }

        UUID uuid = player.getUUID();
        String name = player.getGameProfile() != null ? Players.name(player.getGameProfile()) : player.getName().getString();

        if (uuid != null && name != null && !name.isEmpty())
        {
            String cleaned = AssetLock.cleanName(name);
            String previous = KNOWN_PLAYERS.put(uuid, cleaned);

            if (!cleaned.equals(previous))
            {
                broadcast(server);

                return;
            }
        }

        CollabLockNetwork.sendAssetLocks(player);
    }

    private static void seedKnownPlayersFromLocks()
    {
        for (AssetLock lock : STORE.snapshot())
        {
            recordKnown(lock.owner, lock.ownerName);

            for (Map.Entry<UUID, String> entry : lock.whitelist.entrySet())
            {
                recordKnown(entry.getKey(), entry.getValue());
            }

            for (Map.Entry<UUID, String> entry : lock.blacklist.entrySet())
            {
                recordKnown(entry.getKey(), entry.getValue());
            }
        }
    }

    private static void recordKnown(UUID uuid, String name)
    {
        if (uuid != null && name != null && !name.isEmpty())
        {
            KNOWN_PLAYERS.putIfAbsent(uuid, name);
        }
    }

    public static String modelBlockId(Level world, BlockPos pos)
    {
        String dimension = world == null ? "" : Ids.of(world.dimension()).toString();

        return dimension + "|" + pos.getX() + "|" + pos.getY() + "|" + pos.getZ();
    }

    public static AssetLock get(AssetLockType type, String assetId)
    {
        return STORE.get(type, assetId);
    }

    public static List<AssetLock> snapshot()
    {
        return STORE.snapshot();
    }

    public static Map<UUID, String> snapshotKnownPlayers()
    {
        return Collections.unmodifiableMap(new LinkedHashMap<>(KNOWN_PLAYERS));
    }

    public static boolean canEdit(ServerPlayer player, AssetLockType type, String assetId)
    {
        if (player == null)
        {
            return false;
        }

        return STORE.canEdit(player.getUUID(), BbsOpManager.getLevel(player), type, assetId);
    }

    public static boolean canWriteFilm(ServerPlayer player, String filmId)
    {
        if (player == null || filmId == null || filmId.isEmpty())
        {
            return false;
        }

        return BbsOpManager.canEdit(player, BbsOpDomain.FILM) && canEdit(player, AssetLockType.FILM, filmId);
    }

    public static boolean canWriteFilmFolder(ServerPlayer player, String folder, Collection<String> filmIds)
    {
        if (player == null || folder == null || folder.isEmpty())
        {
            return false;
        }

        if (!BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return false;
        }

        if (STORE.hasLockedFilmUnder(folder, player.getUUID(), BbsOpManager.getLevel(player)))
        {
            return false;
        }

        if (filmIds != null)
        {
            String prefix = folder.endsWith("/") ? folder : folder + "/";

            for (String id : filmIds)
            {
                if ((id.equals(folder) || id.startsWith(prefix)) && !canEdit(player, AssetLockType.FILM, id))
                {
                    return false;
                }
            }
        }

        return true;
    }

    public static boolean set(ServerPlayer actor, AssetLockType type, String assetId, AssetLockMode mode, Map<UUID, String> members)
    {
        if (actor == null || BbsOpManager.getLevel(actor) < BbsOpStore.LEVEL_ADMIN)
        {
            return false;
        }

        String actorName = actor.getGameProfile() != null ? Players.name(actor.getGameProfile()) : actor.getName().getString();
        boolean changed = STORE.set(actor.getUUID(), actorName, type, assetId, mode, members);

        if (changed)
        {
            if (members != null)
            {
                for (Map.Entry<UUID, String> entry : members.entrySet())
                {
                    recordKnown(entry.getKey(), entry.getValue());
                }
            }

            broadcast(actor.level().getServer());
        }

        return changed;
    }

    public static void removeForAsset(MinecraftServer server, AssetLockType type, String assetId)
    {
        STORE.removeForAsset(type, assetId);
        broadcast(server);
    }

    public static void rename(MinecraftServer server, AssetLockType type, String oldId, String newId)
    {
        STORE.rename(type, oldId, newId);
        broadcast(server);
    }

    public static void renamePrefix(MinecraftServer server, AssetLockType type, String oldPrefix, String newPrefix)
    {
        STORE.renamePrefix(type, oldPrefix, newPrefix);
        broadcast(server);
    }

    public static void broadcast(MinecraftServer server)
    {
        CollabLockNetwork.broadcastAssetLocks(server);
    }

    public static void notifyLocked(MinecraftServer server, ServerPlayer player, AssetLockType type)
    {
        if (server == null || player == null)
        {
            return;
        }

        UUID id = player.getUUID();
        long now = System.currentTimeMillis();
        Long last = NOTICE_TIMESTAMPS.get(id);

        if (last != null && now - last < NOTICE_COOLDOWN_MS)
        {
            return;
        }

        NOTICE_TIMESTAMPS.put(id, now);

        String translationKey = switch (type)
        {
            case FILM -> "bbs.collab.locks.notify.film_locked";
            case MODEL -> "bbs.collab.locks.notify.model_locked";
            case MODEL_BLOCK -> "bbs.collab.locks.notify.model_block_locked";
        };

        server.execute(() -> Notices.chat(player, Component.translatable(translationKey)));
    }

    private static boolean onBlockBreak(Level world, Player player, BlockPos pos, BlockState state, BlockEntity blockEntity)
    {
        if (world.isClientSide())
        {
            return true;
        }

        BlockEntity entity = blockEntity != null ? blockEntity : world.getBlockEntity(pos);

        if (!(entity instanceof ModelBlockEntity))
        {
            return true;
        }

        if (!(player instanceof ServerPlayer serverPlayer))
        {
            return false;
        }

        String id = modelBlockId(world, pos);

        if (canEdit(serverPlayer, AssetLockType.MODEL_BLOCK, id))
        {
            return true;
        }

        notifyLocked(serverPlayer.level().getServer(), serverPlayer, AssetLockType.MODEL_BLOCK);

        return false;
    }

    private static void onBlockBreakCanceled(Level world, Player player, BlockPos pos, BlockState state, BlockEntity blockEntity)
    {
        if (world.isClientSide() || !(player instanceof ServerPlayer serverPlayer))
        {
            return;
        }

        BlockEntity entity = blockEntity != null ? blockEntity : world.getBlockEntity(pos);

        if (!(entity instanceof ModelBlockEntity))
        {
            return;
        }

        serverPlayer.connection.send(new ClientboundBlockUpdatePacket(world, pos));

        if (ModelBlockPacketGuard.nbtSize(entity) <= ModelBlockPacketGuard.MAX_NBT_BYTES)
        {
            serverPlayer.connection.send(ClientboundBlockEntityDataPacket.create(entity));
        }
    }

    private static InteractionResult onBlockUse(Player player, Level world, InteractionHand hand, BlockHitResult hit)
    {
        if (world.isClientSide() || hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer serverPlayer))
        {
            return InteractionResult.PASS;
        }

        BlockPos pos = hit.getBlockPos();

        if (!(world.getBlockState(pos).getBlock() instanceof ModelBlock))
        {
            return InteractionResult.PASS;
        }

        String id = modelBlockId(world, pos);

        if (get(AssetLockType.MODEL_BLOCK, id) == null)
        {
            return InteractionResult.PASS;
        }

        if (BbsOpManager.canEdit(serverPlayer, BbsOpDomain.MODEL_BLOCKS) && canEdit(serverPlayer, AssetLockType.MODEL_BLOCK, id))
        {
            return InteractionResult.PASS;
        }

        notifyLocked(serverPlayer.level().getServer(), serverPlayer, AssetLockType.MODEL_BLOCK);

        return InteractionResult.FAIL;
    }

    private AssetLockManager()
    {}
}
