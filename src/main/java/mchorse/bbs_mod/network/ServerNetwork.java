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
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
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

    public static final Identifier CLIENT_CLICKED_MODEL_BLOCK_PACKET = Identifier.of(BBSMod.MOD_ID, "c1");
    public static final Identifier CLIENT_PLAYER_FORM_PACKET = Identifier.of(BBSMod.MOD_ID, "c2");
    public static final Identifier CLIENT_PLAY_FILM_PACKET = Identifier.of(BBSMod.MOD_ID, "c3");
    public static final Identifier CLIENT_MANAGER_DATA_PACKET = Identifier.of(BBSMod.MOD_ID, "c4");
    public static final Identifier CLIENT_STOP_FILM_PACKET = Identifier.of(BBSMod.MOD_ID, "c5");
    public static final Identifier CLIENT_HANDSHAKE = Identifier.of(BBSMod.MOD_ID, "c6");
    public static final Identifier CLIENT_RECORDED_ACTIONS = Identifier.of(BBSMod.MOD_ID, "c7");
    public static final Identifier CLIENT_ANIMATION_STATE_TRIGGER = Identifier.of(BBSMod.MOD_ID, "c8");
    public static final Identifier CLIENT_CHEATS_PERMISSION = Identifier.of(BBSMod.MOD_ID, "c9");
    public static final Identifier CLIENT_SHARED_FORM = Identifier.of(BBSMod.MOD_ID, "c10");
    public static final Identifier CLIENT_ENTITY_FORM = Identifier.of(BBSMod.MOD_ID, "c11");
    public static final Identifier CLIENT_ACTORS = Identifier.of(BBSMod.MOD_ID, "c12");
    public static final Identifier CLIENT_GUN_PROPERTIES = Identifier.of(BBSMod.MOD_ID, "c13");
    public static final Identifier CLIENT_PAUSE_FILM = Identifier.of(BBSMod.MOD_ID, "c14");
    public static final Identifier CLIENT_SELECTED_SLOT = Identifier.of(BBSMod.MOD_ID, "c15");
    public static final Identifier CLIENT_ANIMATION_STATE_MODEL_BLOCK_TRIGGER = Identifier.of(BBSMod.MOD_ID, "c16");
    public static final Identifier CLIENT_REFRESH_MODEL_BLOCKS = Identifier.of(BBSMod.MOD_ID, "c17");
    public static final Identifier CLIENT_MOB_COMBAT_ACTION = Identifier.of(BBSMod.MOD_ID, "c18");
    public static final Identifier CLIENT_MOB_CONVERSION = Identifier.of(BBSMod.MOD_ID, "c19");
    public static final Identifier CLIENT_ITEM_COLLECTED = Identifier.of(BBSMod.MOD_ID, "c20");
    public static final Identifier CLIENT_SKIN = Identifier.of(BBSMod.MOD_ID, "c21");
    public static final Identifier CLIENT_ENTITY_SPAWNED = Identifier.of(BBSMod.MOD_ID, "c22");
    public static final Identifier CLIENT_FILM_ENTITY = Identifier.of(BBSMod.MOD_ID, "c23");

    public static final byte MOB_COMBAT_KIND_MELEE = 0;
    public static final byte MOB_COMBAT_KIND_PROJECTILE = 1;
    public static final byte MOB_COMBAT_KIND_DAMAGE = 2;

    public static final Identifier SERVER_MODEL_BLOCK_FORM_PACKET = Identifier.of(BBSMod.MOD_ID, "s1");
    public static final Identifier SERVER_MODEL_BLOCK_TRANSFORMS_PACKET = Identifier.of(BBSMod.MOD_ID, "s2");
    public static final Identifier SERVER_PLAYER_FORM_PACKET = Identifier.of(BBSMod.MOD_ID, "s3");
    public static final Identifier SERVER_MANAGER_DATA_PACKET = Identifier.of(BBSMod.MOD_ID, "s4");
    public static final Identifier SERVER_ACTION_RECORDING = Identifier.of(BBSMod.MOD_ID, "s5");
    public static final Identifier SERVER_TOGGLE_FILM = Identifier.of(BBSMod.MOD_ID, "s6");
    public static final Identifier SERVER_ACTION_CONTROL = Identifier.of(BBSMod.MOD_ID, "s7");
    public static final Identifier SERVER_FILM_DATA_SYNC = Identifier.of(BBSMod.MOD_ID, "s8");
    public static final Identifier SERVER_PLAYER_TP = Identifier.of(BBSMod.MOD_ID, "s9");
    public static final Identifier SERVER_ANIMATION_STATE_TRIGGER = Identifier.of(BBSMod.MOD_ID, "s10");
    public static final Identifier SERVER_SHARED_FORM = Identifier.of(BBSMod.MOD_ID, "s11");
    public static final Identifier SERVER_ZOOM = Identifier.of(BBSMod.MOD_ID, "s12");
    public static final Identifier SERVER_PAUSE_FILM = Identifier.of(BBSMod.MOD_ID, "s13");
    public static final Identifier SERVER_APPLY_FILM_PLAYER_SETTINGS = Identifier.of(BBSMod.MOD_ID, "s14");
    public static final Identifier SERVER_SET_GAME_MODE = Identifier.of(BBSMod.MOD_ID, "s15");
    public static final Identifier SERVER_BLOCK_PICKER_MODE = Identifier.of(BBSMod.MOD_ID, "s16");
    public static final Identifier SERVER_MOB_CAPTURE = Identifier.of(BBSMod.MOD_ID, "s17");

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

    public static CustomPayload.Id<BufPayload> idFor(Identifier identifier)
    {
        return new CustomPayload.Id<>(identifier);
    }

    public static void registerC2S(Identifier identifier)
    {
        PayloadTypeRegistry.playC2S().register(idFor(identifier), BufPayload.codecFor(idFor(identifier)));
    }

    public static void registerS2C(Identifier identifier)
    {
        PayloadTypeRegistry.playS2C().register(idFor(identifier), BufPayload.codecFor(idFor(identifier)));
    }

    public static void setup()
    {
        registerC2S(SERVER_MODEL_BLOCK_FORM_PACKET);
        registerC2S(SERVER_MODEL_BLOCK_TRANSFORMS_PACKET);
        registerC2S(SERVER_PLAYER_FORM_PACKET);
        registerC2S(SERVER_MANAGER_DATA_PACKET);
        registerC2S(SERVER_ACTION_RECORDING);
        registerC2S(SERVER_TOGGLE_FILM);
        registerC2S(SERVER_ACTION_CONTROL);
        registerC2S(SERVER_FILM_DATA_SYNC);
        registerC2S(SERVER_PLAYER_TP);
        registerC2S(SERVER_ANIMATION_STATE_TRIGGER);
        registerC2S(SERVER_SHARED_FORM);
        registerC2S(SERVER_ZOOM);
        registerC2S(SERVER_PAUSE_FILM);
        registerC2S(SERVER_APPLY_FILM_PLAYER_SETTINGS);
        registerC2S(SERVER_SET_GAME_MODE);
        registerC2S(SERVER_BLOCK_PICKER_MODE);
        registerC2S(SERVER_MOB_CAPTURE);

        registerS2C(CLIENT_CLICKED_MODEL_BLOCK_PACKET);
        registerS2C(CLIENT_PLAYER_FORM_PACKET);
        registerS2C(CLIENT_PLAY_FILM_PACKET);
        registerS2C(CLIENT_MANAGER_DATA_PACKET);
        registerS2C(CLIENT_STOP_FILM_PACKET);
        registerS2C(CLIENT_HANDSHAKE);
        registerS2C(CLIENT_RECORDED_ACTIONS);
        registerS2C(CLIENT_ANIMATION_STATE_TRIGGER);
        registerS2C(CLIENT_CHEATS_PERMISSION);
        registerS2C(CLIENT_SHARED_FORM);
        registerS2C(CLIENT_ENTITY_FORM);
        registerS2C(CLIENT_ACTORS);
        registerS2C(CLIENT_GUN_PROPERTIES);
        registerS2C(CLIENT_PAUSE_FILM);
        registerS2C(CLIENT_SELECTED_SLOT);
        registerS2C(CLIENT_ANIMATION_STATE_MODEL_BLOCK_TRIGGER);
        registerS2C(CLIENT_REFRESH_MODEL_BLOCKS);
        registerS2C(CLIENT_MOB_COMBAT_ACTION);
        registerS2C(CLIENT_MOB_CONVERSION);
        registerS2C(CLIENT_ITEM_COLLECTED);
        registerS2C(CLIENT_SKIN);
        registerS2C(CLIENT_ENTITY_SPAWNED);
        registerS2C(CLIENT_FILM_ENTITY);

        CollabPermissionNetwork.registerServer();
        CollabLockNetwork.registerServer();
        CollabBehaviorNetwork.registerServer();
        CollabAssetNetwork.registerServer();
        CollabFilmNetwork.registerServer();
        CollabCommitNetwork.registerServer();
        CollabCoopNetwork.registerServer();

        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_MODEL_BLOCK_FORM_PACKET), (payload, context) -> ServerPlayerPacketHandlers.handleModelBlockFormPacket(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_MODEL_BLOCK_TRANSFORMS_PACKET), (payload, context) -> ServerPlayerPacketHandlers.handleModelBlockTransformsPacket(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_PLAYER_FORM_PACKET), (payload, context) -> ServerPlayerPacketHandlers.handlePlayerFormPacket(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_MANAGER_DATA_PACKET), (payload, context) -> ServerFilmRepositoryHandler.handleManagerDataPacket(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_ACTION_RECORDING), (payload, context) -> ServerFilmActionHandlers.handleActionRecording(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_TOGGLE_FILM), (payload, context) -> ServerFilmActionHandlers.handleToggleFilm(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_ACTION_CONTROL), (payload, context) -> ServerFilmActionHandlers.handleActionControl(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_FILM_DATA_SYNC), (payload, context) -> ServerFilmActionHandlers.handleSyncData(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_PLAYER_TP), (payload, context) -> ServerPlayerPacketHandlers.handleTeleportPlayer(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_ANIMATION_STATE_TRIGGER), (payload, context) -> ServerPlayerPacketHandlers.handleAnimationStateTriggerPacket(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_SHARED_FORM), (payload, context) -> ServerPlayerPacketHandlers.handleSharedFormPacket(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_ZOOM), (payload, context) -> ServerPlayerPacketHandlers.handleZoomPacket(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_PAUSE_FILM), (payload, context) -> ServerFilmActionHandlers.handlePauseFilmPacket(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_APPLY_FILM_PLAYER_SETTINGS), (payload, context) -> ServerPlayerPacketHandlers.handleApplyFilmPlayerSettings(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_BLOCK_PICKER_MODE), (payload, context) -> ServerPlayerPacketHandlers.handleBlockPickerModePacket(context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_MOB_CAPTURE), (payload, context) -> ServerFilmActionHandlers.handleMobCapture(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_SET_GAME_MODE), (payload, context) -> ServerPlayerPacketHandlers.handleSetGameModePacket(context.server(), context.player(), payload.asPacketByteBuf()));
    }

    public record BufPayload(byte[] data, CustomPayload.Id<BufPayload> id) implements CustomPayload
    {
        public static BufPayload from(PacketByteBuf buf, CustomPayload.Id<BufPayload> id)
        {
            byte[] bytes = new byte[buf.readableBytes()];

            /* The buffer is copied and not consumed, as the same one is sent to several players */
            buf.getBytes(buf.readerIndex(), bytes);

            return new BufPayload(bytes, id);
        }

        public PacketByteBuf asPacketByteBuf()
        {
            PacketByteBuf out = PacketByteBufs.create();

            out.writeBytes(this.data);

            return out;
        }

        @Override
        public CustomPayload.Id<? extends CustomPayload> getId()
        {
            return this.id;
        }

        public static PacketCodec<RegistryByteBuf, BufPayload> codecFor(CustomPayload.Id<BufPayload> id)
        {
            return new PacketCodec<>()
            {
                @Override
                public BufPayload decode(RegistryByteBuf byteBuf)
                {
                    byte[] bytes = new byte[byteBuf.readableBytes()];

                    byteBuf.readBytes(bytes);

                    return new BufPayload(bytes, id);
                }

                @Override
                public void encode(RegistryByteBuf byteBuf, BufPayload payload)
                {
                    byteBuf.writeBytes(payload.data);
                }
            };
        }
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

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_CLICKED_MODEL_BLOCK_PACKET)));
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
                BBSMod.getActions().play(player, (ServerWorld) player.getEntityWorld(), film, 0);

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

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_STOP_FILM_PACKET)));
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
        packetSender.sendPacket(BufPayload.from(createHandshakeBuf(server), idFor(CLIENT_HANDSHAKE)));
    }

    public static void sendHandshake(MinecraftServer server, ServerPlayerEntity player)
    {
        ServerPlayNetworking.send(player, BufPayload.from(createHandshakeBuf(server), idFor(CLIENT_HANDSHAKE)));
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

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_CHEATS_PERMISSION)));
    }

    /** An item picked up by someone the client does not know, and where it flies to. */
    public static void sendItemCollected(ServerPlayerEntity player, int itemId, Vec3d into)
    {
        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeInt(itemId);
        buf.writeDouble(into.x);
        buf.writeDouble(into.y);
        buf.writeDouble(into.z);

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_ITEM_COLLECTED)));
    }

    /** A skin saved with the get skin command, for every player to keep with the name it was saved with. */
    public static void sendSkinToAll(MinecraftServer server, byte[] bytes, String playerName)
    {
        for (ServerPlayerEntity player : PlayerLookup.all(server))
        {
            PacketByteBuf buf = PacketByteBufs.create();

            buf.writeString(playerName);
            buf.writeByteArray(bytes);

            ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_SKIN)));
        }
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

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_ACTORS)));
    }

    public static void sendGunProperties(ServerPlayerEntity player, GunProjectileEntity projectile)
    {
        PacketByteBuf buf = PacketByteBufs.create();
        GunProperties properties = projectile.getProperties();

        buf.writeInt(projectile.getEntityId());
        properties.toNetwork(buf);

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_GUN_PROPERTIES)));
    }

    public static void sendPauseFilm(ServerPlayerEntity player, String filmId)
    {
        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeString(filmId);

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_PAUSE_FILM)));
    }

    public static void sendSelectedSlot(ServerPlayerEntity player, int slot)
    {
        player.getInventory().selectedSlot = slot;

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeInt(slot);

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_SELECTED_SLOT)));
    }

    public static void sendMobCombatAction(ServerPlayerEntity player, int victimEntityId, int sourceEntityId, int projectileEntityId, float amount, byte kind)
    {
        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeInt(victimEntityId);
        buf.writeInt(sourceEntityId);
        buf.writeInt(projectileEntityId);
        buf.writeFloat(amount);
        buf.writeByte(kind);

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_MOB_COMBAT_ACTION)));
    }

    public static void sendMobConversion(ServerPlayerEntity player, int oldEntityId, int newEntityId)
    {
        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeInt(oldEntityId);
        buf.writeInt(newEntityId);

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_MOB_CONVERSION)));
    }

    /** An entity was born near a player that captures the ones that appear. */
    public static void sendEntitySpawned(ServerPlayerEntity player, int entityId)
    {
        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeInt(entityId);

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_ENTITY_SPAWNED)));
    }

    /** A film made the entity: the clients can't tell it from the ones of the world. */
    public static void sendFilmEntity(ServerWorld world, int entityId)
    {
        for (ServerPlayerEntity player : PlayerLookup.world(world))
        {
            PacketByteBuf buf = PacketByteBufs.create();

            buf.writeInt(entityId);

            ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_FILM_ENTITY)));
        }
    }

    public static void sendModelBlockState(ServerPlayerEntity player, BlockPos pos, String trigger)
    {
        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeBlockPos(pos);
        buf.writeString(trigger);

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_ANIMATION_STATE_MODEL_BLOCK_TRIGGER)));
    }

    public static void sendReloadModelBlocks(ServerPlayerEntity player, int tickRandom)
    {
        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeInt(tickRandom);

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_REFRESH_MODEL_BLOCKS)));
    }
}
