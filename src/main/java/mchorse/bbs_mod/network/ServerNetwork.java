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
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.repos.RepositoryOperation;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.Map;
import java.util.function.Consumer;

public class ServerNetwork
{
    public static final int STATE_TRIGGER_MORPH = 0;
    public static final int STATE_TRIGGER_MAIN_HAND_ITEM = 1;
    public static final int STATE_TRIGGER_OFF_HAND_ITEM = 2;

    public static final Identifier CLIENT_CLICKED_MODEL_BLOCK_PACKET = new Identifier(BBSMod.MOD_ID, "c1");
    public static final Identifier CLIENT_PLAYER_FORM_PACKET = new Identifier(BBSMod.MOD_ID, "c2");
    public static final Identifier CLIENT_PLAY_FILM_PACKET = new Identifier(BBSMod.MOD_ID, "c3");
    public static final Identifier CLIENT_MANAGER_DATA_PACKET = new Identifier(BBSMod.MOD_ID, "c4");
    public static final Identifier CLIENT_STOP_FILM_PACKET = new Identifier(BBSMod.MOD_ID, "c5");
    public static final Identifier CLIENT_HANDSHAKE = new Identifier(BBSMod.MOD_ID, "c6");
    public static final Identifier CLIENT_RECORDED_ACTIONS = new Identifier(BBSMod.MOD_ID, "c7");
    public static final Identifier CLIENT_ANIMATION_STATE_TRIGGER = new Identifier(BBSMod.MOD_ID, "c8");
    public static final Identifier CLIENT_CHEATS_PERMISSION = new Identifier(BBSMod.MOD_ID, "c9");
    public static final Identifier CLIENT_SHARED_FORM = new Identifier(BBSMod.MOD_ID, "c10");
    public static final Identifier CLIENT_ENTITY_FORM = new Identifier(BBSMod.MOD_ID, "c11");
    public static final Identifier CLIENT_ACTORS = new Identifier(BBSMod.MOD_ID, "c12");
    public static final Identifier CLIENT_GUN_PROPERTIES = new Identifier(BBSMod.MOD_ID, "c13");
    public static final Identifier CLIENT_PAUSE_FILM = new Identifier(BBSMod.MOD_ID, "c14");
    public static final Identifier CLIENT_SELECTED_SLOT = new Identifier(BBSMod.MOD_ID, "c15");
    public static final Identifier CLIENT_ANIMATION_STATE_MODEL_BLOCK_TRIGGER = new Identifier(BBSMod.MOD_ID, "c16");
    public static final Identifier CLIENT_REFRESH_MODEL_BLOCKS = new Identifier(BBSMod.MOD_ID, "c17");
    public static final Identifier CLIENT_MOB_COMBAT_ACTION = new Identifier(BBSMod.MOD_ID, "c18");
    public static final Identifier CLIENT_MOB_CONVERSION = new Identifier(BBSMod.MOD_ID, "c19");
    public static final Identifier CLIENT_ITEM_COLLECTED = new Identifier(BBSMod.MOD_ID, "c20");
    public static final Identifier CLIENT_SKIN = new Identifier(BBSMod.MOD_ID, "c21");
    public static final Identifier CLIENT_ENTITY_SPAWNED = new Identifier(BBSMod.MOD_ID, "c22");
    public static final Identifier CLIENT_FILM_ENTITY = new Identifier(BBSMod.MOD_ID, "c23");

    public static final byte MOB_COMBAT_KIND_MELEE = 0;
    public static final byte MOB_COMBAT_KIND_PROJECTILE = 1;
    public static final byte MOB_COMBAT_KIND_DAMAGE = 2;

    public static final Identifier SERVER_MODEL_BLOCK_FORM_PACKET = new Identifier(BBSMod.MOD_ID, "s1");
    public static final Identifier SERVER_MODEL_BLOCK_TRANSFORMS_PACKET = new Identifier(BBSMod.MOD_ID, "s2");
    public static final Identifier SERVER_PLAYER_FORM_PACKET = new Identifier(BBSMod.MOD_ID, "s3");
    public static final Identifier SERVER_MANAGER_DATA_PACKET = new Identifier(BBSMod.MOD_ID, "s4");
    public static final Identifier SERVER_ACTION_RECORDING = new Identifier(BBSMod.MOD_ID, "s5");
    public static final Identifier SERVER_TOGGLE_FILM = new Identifier(BBSMod.MOD_ID, "s6");
    public static final Identifier SERVER_ACTION_CONTROL = new Identifier(BBSMod.MOD_ID, "s7");
    public static final Identifier SERVER_FILM_DATA_SYNC = new Identifier(BBSMod.MOD_ID, "s8");
    public static final Identifier SERVER_PLAYER_TP = new Identifier(BBSMod.MOD_ID, "s9");
    public static final Identifier SERVER_ANIMATION_STATE_TRIGGER = new Identifier(BBSMod.MOD_ID, "s10");
    public static final Identifier SERVER_SHARED_FORM = new Identifier(BBSMod.MOD_ID, "s11");
    public static final Identifier SERVER_ZOOM = new Identifier(BBSMod.MOD_ID, "s12");
    public static final Identifier SERVER_PAUSE_FILM = new Identifier(BBSMod.MOD_ID, "s13");
    public static final Identifier SERVER_APPLY_FILM_PLAYER_SETTINGS = new Identifier(BBSMod.MOD_ID, "s14");
    public static final Identifier SERVER_SET_GAME_MODE = new Identifier(BBSMod.MOD_ID, "s15");
    public static final Identifier SERVER_BLOCK_PICKER_MODE = new Identifier(BBSMod.MOD_ID, "s16");
    public static final Identifier SERVER_MOB_CAPTURE = new Identifier(BBSMod.MOD_ID, "s17");

    private static ServerPacketCrusher crusher = new ServerPacketCrusher();

    public static void sendCrushed(ServerPlayerEntity player, Identifier channel, BaseType data, Consumer<PacketByteBuf> header)
    {
        if (player != null && data != null)
        {
            ServerPacketCrusher pool = ServerCrusherPool.get(player.getUuid());

            synchronized (pool)
            {
                pool.send(player, channel, data, header);
            }
        }
    }

    public static void sendCrushed(ServerPlayerEntity player, Identifier channel, byte[] bytes, Consumer<PacketByteBuf> header)
    {
        if (player != null && bytes != null)
        {
            ServerPacketCrusher pool = ServerCrusherPool.get(player.getUuid());

            synchronized (pool)
            {
                pool.send(player, channel, bytes, header);
            }
        }
    }

    public static void receiveCrushed(ServerPlayerEntity player, PacketByteBuf buf, IBufferReceiver receiver)
    {
        if (player != null && buf != null && receiver != null)
        {
            ServerCrusherPool.get(player.getUuid()).receive(buf, receiver);
        }
    }

    public static void reset()
    {
        crusher.reset();
        ServerCrusherPool.reset();
    }

    public static void setup()
    {
        ServerPlayNetworking.registerGlobalReceiver(SERVER_MODEL_BLOCK_FORM_PACKET, (server, player, handler, buf, responder) -> ServerPlayerPacketHandlers.handleModelBlockFormPacket(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_MODEL_BLOCK_TRANSFORMS_PACKET, (server, player, handler, buf, responder) -> ServerPlayerPacketHandlers.handleModelBlockTransformsPacket(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_PLAYER_FORM_PACKET, (server, player, handler, buf, responder) -> ServerPlayerPacketHandlers.handlePlayerFormPacket(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_MANAGER_DATA_PACKET, (server, player, handler, buf, responder) -> ServerFilmRepositoryHandler.handleManagerDataPacket(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_ACTION_RECORDING, (server, player, handler, buf, responder) -> ServerFilmActionHandlers.handleActionRecording(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_TOGGLE_FILM, (server, player, handler, buf, responder) -> ServerFilmActionHandlers.handleToggleFilm(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_ACTION_CONTROL, (server, player, handler, buf, responder) -> ServerFilmActionHandlers.handleActionControl(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_FILM_DATA_SYNC, (server, player, handler, buf, responder) -> ServerFilmActionHandlers.handleSyncData(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_PLAYER_TP, (server, player, handler, buf, responder) -> ServerPlayerPacketHandlers.handleTeleportPlayer(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_ANIMATION_STATE_TRIGGER, (server, player, handler, buf, responder) -> ServerPlayerPacketHandlers.handleAnimationStateTriggerPacket(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_SHARED_FORM, (server, player, handler, buf, responder) -> ServerPlayerPacketHandlers.handleSharedFormPacket(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_ZOOM, (server, player, handler, buf, responder) -> ServerPlayerPacketHandlers.handleZoomPacket(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_PAUSE_FILM, (server, player, handler, buf, responder) -> ServerFilmActionHandlers.handlePauseFilmPacket(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_APPLY_FILM_PLAYER_SETTINGS, (server, player, handler, buf, responder) -> ServerPlayerPacketHandlers.handleApplyFilmPlayerSettings(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_SET_GAME_MODE, (server, player, handler, buf, responder) -> ServerPlayerPacketHandlers.handleSetGameModePacket(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_BLOCK_PICKER_MODE, (server, player, handler, buf, responder) -> ServerPlayerPacketHandlers.handleBlockPickerModePacket(player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_MOB_CAPTURE, (server, player, handler, buf, responder) -> ServerFilmActionHandlers.handleMobCapture(server, player, buf));

        CollabPermissionNetwork.registerServer();
        CollabLockNetwork.registerServer();
        CollabBehaviorNetwork.registerServer();
        CollabAssetNetwork.registerServer();
        CollabFilmNetwork.registerServer();
        CollabCommitNetwork.registerServer();
        CollabCoopNetwork.registerServer();
    }

    /* API */

    public static void sendMorph(ServerPlayerEntity player, int playerId, Form form)
    {
        crusher.send(player, CLIENT_PLAYER_FORM_PACKET, FormUtils.toData(form), (packetByteBuf) ->
        {
            packetByteBuf.writeInt(playerId);
        });
    }

    public static void sendMorphToTracked(ServerPlayerEntity player, Form form)
    {
        sendMorph(player, player.getId(), form);

        for (ServerPlayerEntity otherPlayer : PlayerLookup.tracking(player))
        {
            sendMorph(otherPlayer, player.getId(), form);
        }
    }

    public static void sendClickedModelBlock(ServerPlayerEntity player, BlockPos pos)
    {
        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeBlockPos(pos);

        ServerPlayNetworking.send(player, CLIENT_CLICKED_MODEL_BLOCK_PACKET, buf);
    }

    public static void sendPlayFilm(ServerPlayerEntity player, ServerWorld world, String filmId, boolean withCamera)
    {
        try
        {
            Film film = BBSMod.getFilms().load(filmId);

            if (film != null)
            {
                BBSMod.getActions().play(player, world, film, 0);

                BaseType data = film.toData();

                crusher.send(world.getPlayers().stream().map((p) -> (PlayerEntity) p).toList(), CLIENT_PLAY_FILM_PACKET, data, (packetByteBuf) ->
                {
                    packetByteBuf.writeString(filmId);
                    packetByteBuf.writeBoolean(withCamera);
                });
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public static void sendPlayFilm(ServerPlayerEntity player, String filmId, boolean withCamera)
    {
        try
        {
            Film film = BBSMod.getFilms().load(filmId);

            if (film != null)
            {
                BBSMod.getActions().play(player, player.getServerWorld(), film, 0);

                crusher.send(player, CLIENT_PLAY_FILM_PACKET, film.toData(), (packetByteBuf) ->
                {
                    packetByteBuf.writeString(filmId);
                    packetByteBuf.writeBoolean(withCamera);
                });
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public static void sendStopFilm(ServerPlayerEntity player, String filmId)
    {
        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeString(filmId);

        ServerPlayNetworking.send(player, CLIENT_STOP_FILM_PACKET, buf);
    }

    public static void sendManagerData(ServerPlayerEntity player, int callbackId, RepositoryOperation op, BaseType data)
    {
        crusher.send(player, CLIENT_MANAGER_DATA_PACKET, data, (packetByteBuf) ->
        {
            packetByteBuf.writeInt(callbackId);
            packetByteBuf.writeInt(op.ordinal());
        });
    }

    public static void sendRecordedActions(ServerPlayerEntity player, String filmId, int replayId, int tick, Clips clips)
    {
        crusher.send(player, CLIENT_RECORDED_ACTIONS, clips.toData(), (packetByteBuf) ->
        {
            packetByteBuf.writeString(filmId);
            packetByteBuf.writeInt(replayId);
            packetByteBuf.writeInt(tick);
        });
    }

    public static void sendHandshake(MinecraftServer server, PacketSender packetSender)
    {
        packetSender.sendPacket(ServerNetwork.CLIENT_HANDSHAKE, createHandshakeBuf(server));
    }

    public static void sendHandshake(MinecraftServer server, ServerPlayerEntity player)
    {
        ServerPlayNetworking.send(player, ServerNetwork.CLIENT_HANDSHAKE, createHandshakeBuf(server));
    }

    private static PacketByteBuf createHandshakeBuf(MinecraftServer server)
    {
        PacketByteBuf buf = PacketByteBufs.create();
        String id = "";

        if (server.isSingleplayer())
        {
            id = "";
        }

        buf.writeString(id);

        return buf;
    }

    public static void sendCheatsPermission(ServerPlayerEntity player, boolean cheats)
    {
        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeBoolean(cheats);

        ServerPlayNetworking.send(player, ServerNetwork.CLIENT_CHEATS_PERMISSION, buf);
    }

    public static void sendSharedForm(ServerPlayerEntity player, MapType data)
    {
        crusher.send(player, CLIENT_SHARED_FORM, data, (packetByteBuf) ->
        {});
    }

    public static void sendEntityForm(ServerPlayerEntity player, IEntityFormProvider actor)
    {
        crusher.send(player, CLIENT_ENTITY_FORM, FormUtils.toData(actor.getForm()), (packetByteBuf) ->
        {
            packetByteBuf.writeInt(actor.getEntityId());
        });
    }

    public static void sendActors(ServerPlayerEntity player, String filmId, Map<String, LivingEntity> actors)
    {
        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeString(filmId);
        buf.writeInt(actors.size());

        for (Map.Entry<String, LivingEntity> entry : actors.entrySet())
        {
            buf.writeString(entry.getKey());
            buf.writeInt(entry.getValue().getId());
        }

        ServerPlayNetworking.send(player, CLIENT_ACTORS, buf);
    }

    public static void sendGunProperties(ServerPlayerEntity player, GunProjectileEntity projectile)
    {
        PacketByteBuf buf = PacketByteBufs.create();
        GunProperties properties = projectile.getProperties();

        buf.writeInt(projectile.getEntityId());
        properties.toNetwork(buf);

        ServerPlayNetworking.send(player, CLIENT_GUN_PROPERTIES, buf);
    }

    public static void sendPauseFilm(ServerPlayerEntity player, String filmId)
    {
        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeString(filmId);

        ServerPlayNetworking.send(player, CLIENT_PAUSE_FILM, buf);
    }

    public static void sendSelectedSlot(ServerPlayerEntity player, int slot)
    {
        player.getInventory().selectedSlot = slot;

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeInt(slot);

        ServerPlayNetworking.send(player, CLIENT_SELECTED_SLOT, buf);
    }

    public static void sendModelBlockState(ServerPlayerEntity player, BlockPos pos, String trigger)
    {
        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeBlockPos(pos);
        buf.writeString(trigger);

        ServerPlayNetworking.send(player, CLIENT_ANIMATION_STATE_MODEL_BLOCK_TRIGGER, buf);
    }

    public static void sendReloadModelBlocks(ServerPlayerEntity player, int tickRandom)
    {
        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeInt(tickRandom);

        ServerPlayNetworking.send(player, CLIENT_REFRESH_MODEL_BLOCKS, buf);
    }

    /** An item picked up by someone the client does not know, and where it flies to. */
    public static void sendItemCollected(ServerPlayerEntity player, int itemId, Vec3d into)
    {
        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeInt(itemId);
        buf.writeDouble(into.x);
        buf.writeDouble(into.y);
        buf.writeDouble(into.z);

        ServerPlayNetworking.send(player, CLIENT_ITEM_COLLECTED, buf);
    }

    /** A skin saved with the get skin command, for every player to keep with the name it was saved with. */
    public static void sendSkinToAll(MinecraftServer server, byte[] bytes, String playerName)
    {
        for (ServerPlayerEntity player : PlayerLookup.all(server))
        {
            PacketByteBuf buf = PacketByteBufs.create();

            buf.writeString(playerName);
            buf.writeByteArray(bytes);

            ServerPlayNetworking.send(player, CLIENT_SKIN, buf);
        }
    }

    public static void sendMobCombatAction(ServerPlayerEntity player, int victimEntityId, int sourceEntityId, int projectileEntityId, float amount, byte kind)
    {
        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeInt(victimEntityId);
        buf.writeInt(sourceEntityId);
        buf.writeInt(projectileEntityId);
        buf.writeFloat(amount);
        buf.writeByte(kind);

        ServerPlayNetworking.send(player, CLIENT_MOB_COMBAT_ACTION, buf);
    }

    public static void sendMobConversion(ServerPlayerEntity player, int oldEntityId, int newEntityId)
    {
        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeInt(oldEntityId);
        buf.writeInt(newEntityId);

        ServerPlayNetworking.send(player, CLIENT_MOB_CONVERSION, buf);
    }

    /** An entity was born near a player that captures the ones that appear. */
    public static void sendEntitySpawned(ServerPlayerEntity player, int entityId)
    {
        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeInt(entityId);

        ServerPlayNetworking.send(player, CLIENT_ENTITY_SPAWNED, buf);
    }

    /** A film made the entity: the clients can't tell it from the ones of the world. */
    public static void sendFilmEntity(ServerWorld world, int entityId)
    {
        for (ServerPlayerEntity player : PlayerLookup.world(world))
        {
            PacketByteBuf buf = PacketByteBufs.create();

            buf.writeInt(entityId);

            ServerPlayNetworking.send(player, CLIENT_FILM_ENTITY, buf);
        }
    }
}
