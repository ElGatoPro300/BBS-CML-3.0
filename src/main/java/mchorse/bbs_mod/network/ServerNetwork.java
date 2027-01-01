package mchorse.bbs_mod.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.network.CollabAssetNetwork;
import mchorse.bbs_mod.collab.network.CollabBehaviorNetwork;
import mchorse.bbs_mod.collab.network.CollabCommitNetwork;
import mchorse.bbs_mod.collab.network.CollabCoopNetwork;
import mchorse.bbs_mod.collab.network.CollabFilmNetwork;
import mchorse.bbs_mod.collab.network.CollabLockNetwork;
import mchorse.bbs_mod.collab.network.CollabPermissionNetwork;
import mchorse.bbs_mod.collab.network.ServerCrusherPool;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.entity.GunProjectileEntity;
import mchorse.bbs_mod.entity.IEntityFormProvider;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.items.GunProperties;
import mchorse.bbs_mod.platform.Ids;
import mchorse.bbs_mod.platform.ServerPackets;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.repos.RepositoryOperation;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.function.Consumer;

public class ServerNetwork
{
    public static final int STATE_TRIGGER_MORPH = 0;
    public static final int STATE_TRIGGER_MAIN_HAND_ITEM = 1;
    public static final int STATE_TRIGGER_OFF_HAND_ITEM = 2;

    public static final ResourceLocation CLIENT_CLICKED_MODEL_BLOCK_PACKET = Ids.of(BBSMod.MOD_ID, "c1");
    public static final ResourceLocation CLIENT_PLAYER_FORM_PACKET = Ids.of(BBSMod.MOD_ID, "c2");
    public static final ResourceLocation CLIENT_PLAY_FILM_PACKET = Ids.of(BBSMod.MOD_ID, "c3");
    public static final ResourceLocation CLIENT_MANAGER_DATA_PACKET = Ids.of(BBSMod.MOD_ID, "c4");
    public static final ResourceLocation CLIENT_STOP_FILM_PACKET = Ids.of(BBSMod.MOD_ID, "c5");
    public static final ResourceLocation CLIENT_HANDSHAKE = Ids.of(BBSMod.MOD_ID, "c6");
    public static final ResourceLocation CLIENT_RECORDED_ACTIONS = Ids.of(BBSMod.MOD_ID, "c7");
    public static final ResourceLocation CLIENT_ANIMATION_STATE_TRIGGER = Ids.of(BBSMod.MOD_ID, "c8");
    public static final ResourceLocation CLIENT_CHEATS_PERMISSION = Ids.of(BBSMod.MOD_ID, "c9");
    public static final ResourceLocation CLIENT_SHARED_FORM = Ids.of(BBSMod.MOD_ID, "c10");
    public static final ResourceLocation CLIENT_ENTITY_FORM = Ids.of(BBSMod.MOD_ID, "c11");
    public static final ResourceLocation CLIENT_ACTORS = Ids.of(BBSMod.MOD_ID, "c12");
    public static final ResourceLocation CLIENT_GUN_PROPERTIES = Ids.of(BBSMod.MOD_ID, "c13");
    public static final ResourceLocation CLIENT_PAUSE_FILM = Ids.of(BBSMod.MOD_ID, "c14");
    public static final ResourceLocation CLIENT_SELECTED_SLOT = Ids.of(BBSMod.MOD_ID, "c15");
    public static final ResourceLocation CLIENT_ANIMATION_STATE_MODEL_BLOCK_TRIGGER = Ids.of(BBSMod.MOD_ID, "c16");
    public static final ResourceLocation CLIENT_REFRESH_MODEL_BLOCKS = Ids.of(BBSMod.MOD_ID, "c17");
    public static final ResourceLocation CLIENT_MOB_COMBAT_ACTION = Ids.of(BBSMod.MOD_ID, "c18");
    public static final ResourceLocation CLIENT_MOB_CONVERSION = Ids.of(BBSMod.MOD_ID, "c19");
    public static final ResourceLocation CLIENT_ITEM_COLLECTED = Ids.of(BBSMod.MOD_ID, "c20");
    public static final ResourceLocation CLIENT_SKIN = Ids.of(BBSMod.MOD_ID, "c21");
    public static final ResourceLocation CLIENT_ENTITY_SPAWNED = Ids.of(BBSMod.MOD_ID, "c22");
    public static final ResourceLocation CLIENT_FILM_ENTITY = Ids.of(BBSMod.MOD_ID, "c23");

    public static final byte MOB_COMBAT_KIND_MELEE = 0;
    public static final byte MOB_COMBAT_KIND_PROJECTILE = 1;
    public static final byte MOB_COMBAT_KIND_DAMAGE = 2;

    public static final ResourceLocation SERVER_MODEL_BLOCK_FORM_PACKET = Ids.of(BBSMod.MOD_ID, "s1");
    public static final ResourceLocation SERVER_MODEL_BLOCK_TRANSFORMS_PACKET = Ids.of(BBSMod.MOD_ID, "s2");
    public static final ResourceLocation SERVER_PLAYER_FORM_PACKET = Ids.of(BBSMod.MOD_ID, "s3");
    public static final ResourceLocation SERVER_MANAGER_DATA_PACKET = Ids.of(BBSMod.MOD_ID, "s4");
    public static final ResourceLocation SERVER_ACTION_RECORDING = Ids.of(BBSMod.MOD_ID, "s5");
    public static final ResourceLocation SERVER_TOGGLE_FILM = Ids.of(BBSMod.MOD_ID, "s6");
    public static final ResourceLocation SERVER_ACTION_CONTROL = Ids.of(BBSMod.MOD_ID, "s7");
    public static final ResourceLocation SERVER_FILM_DATA_SYNC = Ids.of(BBSMod.MOD_ID, "s8");
    public static final ResourceLocation SERVER_PLAYER_TP = Ids.of(BBSMod.MOD_ID, "s9");
    public static final ResourceLocation SERVER_ANIMATION_STATE_TRIGGER = Ids.of(BBSMod.MOD_ID, "s10");
    public static final ResourceLocation SERVER_SHARED_FORM = Ids.of(BBSMod.MOD_ID, "s11");
    public static final ResourceLocation SERVER_ZOOM = Ids.of(BBSMod.MOD_ID, "s12");
    public static final ResourceLocation SERVER_PAUSE_FILM = Ids.of(BBSMod.MOD_ID, "s13");
    public static final ResourceLocation SERVER_APPLY_FILM_PLAYER_SETTINGS = Ids.of(BBSMod.MOD_ID, "s14");
    public static final ResourceLocation SERVER_SET_GAME_MODE = Ids.of(BBSMod.MOD_ID, "s15");
    public static final ResourceLocation SERVER_BLOCK_PICKER_MODE = Ids.of(BBSMod.MOD_ID, "s16");
    public static final ResourceLocation SERVER_MOB_CAPTURE = Ids.of(BBSMod.MOD_ID, "s17");

    private static ServerPacketCrusher crusher = new ServerPacketCrusher();

    public static void sendCrushed(ServerPlayer player, ResourceLocation channel, BaseType data, Consumer<FriendlyByteBuf> header)
    {
        if (player != null && data != null)
        {
            ServerPacketCrusher pool = ServerCrusherPool.get(player.getUUID());

            synchronized (pool)
            {
                pool.send(player, channel, data, header);
            }
        }
    }

    public static void sendCrushed(ServerPlayer player, ResourceLocation channel, byte[] bytes, Consumer<FriendlyByteBuf> header)
    {
        if (player != null && bytes != null)
        {
            ServerPacketCrusher pool = ServerCrusherPool.get(player.getUUID());

            synchronized (pool)
            {
                pool.send(player, channel, bytes, header);
            }
        }
    }

    public static void receiveCrushed(ServerPlayer player, FriendlyByteBuf buf, IBufferReceiver receiver)
    {
        if (player != null && buf != null && receiver != null)
        {
            ServerCrusherPool.get(player.getUUID()).receive(buf, receiver);
        }
    }

    public static void reset()
    {
        crusher.reset();
        ServerCrusherPool.reset();
    }

    public static void setup()
    {
        ServerPackets.registerC2S(SERVER_MODEL_BLOCK_FORM_PACKET);
        ServerPackets.registerC2S(SERVER_MODEL_BLOCK_TRANSFORMS_PACKET);
        ServerPackets.registerC2S(SERVER_PLAYER_FORM_PACKET);
        ServerPackets.registerC2S(SERVER_MANAGER_DATA_PACKET);
        ServerPackets.registerC2S(SERVER_ACTION_RECORDING);
        ServerPackets.registerC2S(SERVER_TOGGLE_FILM);
        ServerPackets.registerC2S(SERVER_ACTION_CONTROL);
        ServerPackets.registerC2S(SERVER_FILM_DATA_SYNC);
        ServerPackets.registerC2S(SERVER_PLAYER_TP);
        ServerPackets.registerC2S(SERVER_ANIMATION_STATE_TRIGGER);
        ServerPackets.registerC2S(SERVER_SHARED_FORM);
        ServerPackets.registerC2S(SERVER_ZOOM);
        ServerPackets.registerC2S(SERVER_PAUSE_FILM);
        ServerPackets.registerC2S(SERVER_APPLY_FILM_PLAYER_SETTINGS);
        ServerPackets.registerC2S(SERVER_SET_GAME_MODE);
        ServerPackets.registerC2S(SERVER_BLOCK_PICKER_MODE);
        ServerPackets.registerC2S(SERVER_MOB_CAPTURE);

        ServerPackets.registerS2C(CLIENT_CLICKED_MODEL_BLOCK_PACKET);
        ServerPackets.registerS2C(CLIENT_PLAYER_FORM_PACKET);
        ServerPackets.registerS2C(CLIENT_PLAY_FILM_PACKET);
        ServerPackets.registerS2C(CLIENT_MANAGER_DATA_PACKET);
        ServerPackets.registerS2C(CLIENT_STOP_FILM_PACKET);
        ServerPackets.registerS2C(CLIENT_HANDSHAKE);
        ServerPackets.registerS2C(CLIENT_RECORDED_ACTIONS);
        ServerPackets.registerS2C(CLIENT_ANIMATION_STATE_TRIGGER);
        ServerPackets.registerS2C(CLIENT_CHEATS_PERMISSION);
        ServerPackets.registerS2C(CLIENT_SHARED_FORM);
        ServerPackets.registerS2C(CLIENT_ENTITY_FORM);
        ServerPackets.registerS2C(CLIENT_ACTORS);
        ServerPackets.registerS2C(CLIENT_GUN_PROPERTIES);
        ServerPackets.registerS2C(CLIENT_PAUSE_FILM);
        ServerPackets.registerS2C(CLIENT_SELECTED_SLOT);
        ServerPackets.registerS2C(CLIENT_ANIMATION_STATE_MODEL_BLOCK_TRIGGER);
        ServerPackets.registerS2C(CLIENT_REFRESH_MODEL_BLOCKS);
        ServerPackets.registerS2C(CLIENT_MOB_COMBAT_ACTION);
        ServerPackets.registerS2C(CLIENT_MOB_CONVERSION);
        ServerPackets.registerS2C(CLIENT_ITEM_COLLECTED);
        ServerPackets.registerS2C(CLIENT_SKIN);
        ServerPackets.registerS2C(CLIENT_ENTITY_SPAWNED);
        ServerPackets.registerS2C(CLIENT_FILM_ENTITY);

        CollabPermissionNetwork.registerServer();
        CollabLockNetwork.registerServer();
        CollabBehaviorNetwork.registerServer();
        CollabAssetNetwork.registerServer();
        CollabFilmNetwork.registerServer();
        CollabCommitNetwork.registerServer();
        CollabCoopNetwork.registerServer();

        ServerPackets.receive(SERVER_MODEL_BLOCK_FORM_PACKET, (server, player, buf) -> ServerPlayerPacketHandlers.handleModelBlockFormPacket(server, player, buf));
        ServerPackets.receive(SERVER_MODEL_BLOCK_TRANSFORMS_PACKET, (server, player, buf) -> ServerPlayerPacketHandlers.handleModelBlockTransformsPacket(server, player, buf));
        ServerPackets.receive(SERVER_PLAYER_FORM_PACKET, (server, player, buf) -> ServerPlayerPacketHandlers.handlePlayerFormPacket(server, player, buf));
        ServerPackets.receive(SERVER_MANAGER_DATA_PACKET, (server, player, buf) -> ServerFilmRepositoryHandler.handleManagerDataPacket(server, player, buf));
        ServerPackets.receive(SERVER_ACTION_RECORDING, (server, player, buf) -> ServerFilmActionHandlers.handleActionRecording(server, player, buf));
        ServerPackets.receive(SERVER_TOGGLE_FILM, (server, player, buf) -> ServerFilmActionHandlers.handleToggleFilm(server, player, buf));
        ServerPackets.receive(SERVER_ACTION_CONTROL, (server, player, buf) -> ServerFilmActionHandlers.handleActionControl(server, player, buf));
        ServerPackets.receive(SERVER_FILM_DATA_SYNC, (server, player, buf) -> ServerFilmActionHandlers.handleSyncData(server, player, buf));
        ServerPackets.receive(SERVER_PLAYER_TP, (server, player, buf) -> ServerPlayerPacketHandlers.handleTeleportPlayer(server, player, buf));
        ServerPackets.receive(SERVER_ANIMATION_STATE_TRIGGER, (server, player, buf) -> ServerPlayerPacketHandlers.handleAnimationStateTriggerPacket(server, player, buf));
        ServerPackets.receive(SERVER_SHARED_FORM, (server, player, buf) -> ServerPlayerPacketHandlers.handleSharedFormPacket(server, player, buf));
        ServerPackets.receive(SERVER_ZOOM, (server, player, buf) -> ServerPlayerPacketHandlers.handleZoomPacket(server, player, buf));
        ServerPackets.receive(SERVER_PAUSE_FILM, (server, player, buf) -> ServerFilmActionHandlers.handlePauseFilmPacket(server, player, buf));
        ServerPackets.receive(SERVER_APPLY_FILM_PLAYER_SETTINGS, (server, player, buf) -> ServerPlayerPacketHandlers.handleApplyFilmPlayerSettings(server, player, buf));
        ServerPackets.receive(SERVER_BLOCK_PICKER_MODE, (server, player, buf) -> ServerPlayerPacketHandlers.handleBlockPickerModePacket(player, buf));
        ServerPackets.receive(SERVER_MOB_CAPTURE, (server, player, buf) -> ServerFilmActionHandlers.handleMobCapture(server, player, buf));
        ServerPackets.receive(SERVER_SET_GAME_MODE, (server, player, buf) -> ServerPlayerPacketHandlers.handleSetGameModePacket(server, player, buf));
    }

    /* API */

    public static void sendMorph(ServerPlayer player, int playerId, Form form)
    {
        crusher.send(player, CLIENT_PLAYER_FORM_PACKET, FormUtils.toData(form), (packetByteBuf) ->
        {
            packetByteBuf.writeInt(playerId);
        });
    }

    public static void sendMorphToTracked(ServerPlayer player, Form form)
    {
        sendMorph(player, player.getId(), form);

        for (ServerPlayer otherPlayer : PlayerLookup.tracking(player))
        {
            sendMorph(otherPlayer, player.getId(), form);
        }
    }

    public static void sendClickedModelBlock(ServerPlayer player, BlockPos pos)
    {
        FriendlyByteBuf buf = PacketByteBufs.create();

        buf.writeBlockPos(pos);

        ServerPackets.send(player, CLIENT_CLICKED_MODEL_BLOCK_PACKET, buf);
    }

    public static void sendPlayFilm(ServerPlayer player, ServerLevel world, String filmId, boolean withCamera)
    {
        try
        {
            Film film = BBSMod.getFilms().load(filmId);

            if (film != null)
            {
                BBSMod.getActions().play(player, world, film, 0);

                BaseType data = film.toData();

                crusher.send(world.players().stream().map((p) -> (Player) p).toList(), CLIENT_PLAY_FILM_PACKET, data, (packetByteBuf) ->
                {
                    packetByteBuf.writeUtf(filmId);
                    packetByteBuf.writeBoolean(withCamera);
                });
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public static void sendPlayFilm(ServerPlayer player, String filmId, boolean withCamera)
    {
        try
        {
            Film film = BBSMod.getFilms().load(filmId);

            if (film != null)
            {
                BBSMod.getActions().play(player, player.serverLevel(), film, 0);

                crusher.send(player, CLIENT_PLAY_FILM_PACKET, film.toData(), (packetByteBuf) ->
                {
                    packetByteBuf.writeUtf(filmId);
                    packetByteBuf.writeBoolean(withCamera);
                });
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public static void sendStopFilm(ServerPlayer player, String filmId)
    {
        FriendlyByteBuf buf = PacketByteBufs.create();

        buf.writeUtf(filmId);

        ServerPackets.send(player, CLIENT_STOP_FILM_PACKET, buf);
    }

    public static void sendManagerData(ServerPlayer player, int callbackId, RepositoryOperation op, BaseType data)
    {
        crusher.send(player, CLIENT_MANAGER_DATA_PACKET, data, (packetByteBuf) ->
        {
            packetByteBuf.writeInt(callbackId);
            packetByteBuf.writeInt(op.ordinal());
        });
    }

    public static void sendRecordedActions(ServerPlayer player, String filmId, int replayId, int tick, Clips clips)
    {
        crusher.send(player, CLIENT_RECORDED_ACTIONS, clips.toData(), (packetByteBuf) ->
        {
            packetByteBuf.writeUtf(filmId);
            packetByteBuf.writeInt(replayId);
            packetByteBuf.writeInt(tick);
        });
    }

    public static void sendHandshake(MinecraftServer server, PacketSender packetSender)
    {
        ServerPackets.send(packetSender, CLIENT_HANDSHAKE, createHandshakeBuf(server));
    }

    public static void sendHandshake(MinecraftServer server, ServerPlayer player)
    {
        ServerPackets.send(player, CLIENT_HANDSHAKE, createHandshakeBuf(server));
    }

    private static FriendlyByteBuf createHandshakeBuf(MinecraftServer server)
    {
        FriendlyByteBuf buf = PacketByteBufs.create();
        String id = "";

        if (server.isSingleplayer())
        {
            id = "";
        }

        buf.writeUtf(id);

        return buf;
    }

    public static void sendCheatsPermission(ServerPlayer player, boolean cheats)
    {
        FriendlyByteBuf buf = PacketByteBufs.create();

        buf.writeBoolean(cheats);

        ServerPackets.send(player, CLIENT_CHEATS_PERMISSION, buf);
    }

    /** An item picked up by someone the client does not know, and where it flies to. */
    public static void sendItemCollected(ServerPlayer player, int itemId, Vec3 into)
    {
        FriendlyByteBuf buf = PacketByteBufs.create();

        buf.writeInt(itemId);
        buf.writeDouble(into.x);
        buf.writeDouble(into.y);
        buf.writeDouble(into.z);

        ServerPackets.send(player, CLIENT_ITEM_COLLECTED, buf);
    }

    /** A skin saved with the get skin command, for every player to keep with the name it was saved with. */
    public static void sendSkinToAll(MinecraftServer server, byte[] bytes, String playerName)
    {
        for (ServerPlayer player : PlayerLookup.all(server))
        {
            FriendlyByteBuf buf = PacketByteBufs.create();

            buf.writeUtf(playerName);
            buf.writeByteArray(bytes);

            ServerPackets.send(player, CLIENT_SKIN, buf);
        }
    }

    public static void sendSharedForm(ServerPlayer player, MapType data)
    {
        crusher.send(player, CLIENT_SHARED_FORM, data, (packetByteBuf) ->
        {});
    }

    public static void sendEntityForm(ServerPlayer player, IEntityFormProvider actor)
    {
        crusher.send(player, CLIENT_ENTITY_FORM, FormUtils.toData(actor.getForm()), (packetByteBuf) ->
        {
            packetByteBuf.writeInt(actor.getEntityId());
        });
    }

    public static void sendActors(ServerPlayer player, String filmId, Map<String, LivingEntity> actors)
    {
        FriendlyByteBuf buf = PacketByteBufs.create();

        buf.writeUtf(filmId);
        buf.writeInt(actors.size());

        for (Map.Entry<String, LivingEntity> entry : actors.entrySet())
        {
            buf.writeUtf(entry.getKey());
            buf.writeInt(entry.getValue().getId());
        }

        ServerPackets.send(player, CLIENT_ACTORS, buf);
    }

    public static void sendGunProperties(ServerPlayer player, GunProjectileEntity projectile)
    {
        FriendlyByteBuf buf = PacketByteBufs.create();
        GunProperties properties = projectile.getProperties();

        buf.writeInt(projectile.getEntityId());
        properties.toNetwork(buf);

        ServerPackets.send(player, CLIENT_GUN_PROPERTIES, buf);
    }

    public static void sendPauseFilm(ServerPlayer player, String filmId)
    {
        FriendlyByteBuf buf = PacketByteBufs.create();

        buf.writeUtf(filmId);

        ServerPackets.send(player, CLIENT_PAUSE_FILM, buf);
    }

    public static void sendSelectedSlot(ServerPlayer player, int slot)
    {
        player.getInventory().selected = slot;

        FriendlyByteBuf buf = PacketByteBufs.create();

        buf.writeInt(slot);

        ServerPackets.send(player, CLIENT_SELECTED_SLOT, buf);
    }

    public static void sendMobCombatAction(ServerPlayer player, int victimEntityId, int sourceEntityId, int projectileEntityId, float amount, byte kind)
    {
        FriendlyByteBuf buf = PacketByteBufs.create();

        buf.writeInt(victimEntityId);
        buf.writeInt(sourceEntityId);
        buf.writeInt(projectileEntityId);
        buf.writeFloat(amount);
        buf.writeByte(kind);

        ServerPackets.send(player, CLIENT_MOB_COMBAT_ACTION, buf);
    }

    public static void sendMobConversion(ServerPlayer player, int oldEntityId, int newEntityId)
    {
        FriendlyByteBuf buf = PacketByteBufs.create();

        buf.writeInt(oldEntityId);
        buf.writeInt(newEntityId);

        ServerPackets.send(player, CLIENT_MOB_CONVERSION, buf);
    }

    /** An entity was born near a player that captures the ones that appear. */
    public static void sendEntitySpawned(ServerPlayer player, int entityId)
    {
        FriendlyByteBuf buf = PacketByteBufs.create();

        buf.writeInt(entityId);

        ServerPackets.send(player, CLIENT_ENTITY_SPAWNED, buf);
    }

    /** A film made the entity: the clients can't tell it from the ones of the world. */
    public static void sendFilmEntity(ServerLevel world, int entityId)
    {
        for (ServerPlayer player : PlayerLookup.world(world))
        {
            FriendlyByteBuf buf = PacketByteBufs.create();

            buf.writeInt(entityId);

            ServerPackets.send(player, CLIENT_FILM_ENTITY, buf);
        }
    }

    public static void sendModelBlockState(ServerPlayer player, BlockPos pos, String trigger)
    {
        FriendlyByteBuf buf = PacketByteBufs.create();

        buf.writeBlockPos(pos);
        buf.writeUtf(trigger);

        ServerPackets.send(player, CLIENT_ANIMATION_STATE_MODEL_BLOCK_TRIGGER, buf);
    }

    public static void sendReloadModelBlocks(ServerPlayer player, int tickRandom)
    {
        FriendlyByteBuf buf = PacketByteBufs.create();

        buf.writeInt(tickRandom);

        ServerPackets.send(player, CLIENT_REFRESH_MODEL_BLOCKS, buf);
    }
}
