package mchorse.bbs_mod.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.ActionManager;
import mchorse.bbs_mod.actions.ActionPlayer;
import mchorse.bbs_mod.actions.ActionRecorder;
import mchorse.bbs_mod.actions.ActionState;
import mchorse.bbs_mod.actions.PlayerType;
import mchorse.bbs_mod.api.events.FilmLoadEvent;
import mchorse.bbs_mod.api.events.FilmRepositoryRequestEvent;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.collab.behaviors.BehaviorLogManager;
import mchorse.bbs_mod.collab.behaviors.BehaviorType;
import mchorse.bbs_mod.collab.behaviors.ModelBlockTracker;
import mchorse.bbs_mod.collab.commits.FilmLoadContext;
import mchorse.bbs_mod.collab.film.CollabFilmBranchBridge;
import mchorse.bbs_mod.collab.film.CollabFilmServer;
import mchorse.bbs_mod.collab.film.CollabFilmWriteGuard;
import mchorse.bbs_mod.collab.locks.AssetLockManager;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.network.CollabAssetNetwork;
import mchorse.bbs_mod.collab.network.CollabBehaviorNetwork;
import mchorse.bbs_mod.collab.network.CollabCommitNetwork;
import mchorse.bbs_mod.collab.network.CollabCoopNetwork;
import mchorse.bbs_mod.collab.network.CollabFilmNetwork;
import mchorse.bbs_mod.collab.network.CollabLockNetwork;
import mchorse.bbs_mod.collab.network.CollabPermissionNetwork;
import mchorse.bbs_mod.collab.network.ServerCrusherPool;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ByteType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.entity.GunProjectileEntity;
import mchorse.bbs_mod.entity.IEntityFormProvider;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmManager;
import mchorse.bbs_mod.film.replays.Inventory;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.items.GunProperties;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.network.ServerNetwork.BufPayload;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.EnumUtils;
import mchorse.bbs_mod.utils.PermissionUtils;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.repos.RepositoryOperation;

import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

import io.netty.buffer.Unpooled;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

public class ServerNetwork
{
    public static final int STATE_TRIGGER_MORPH = 0;
    public static final int STATE_TRIGGER_MAIN_HAND_ITEM = 1;
    public static final int STATE_TRIGGER_OFF_HAND_ITEM = 2;

    public static final Identifier CLIENT_CLICKED_MODEL_BLOCK_PACKET = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "c1");
    public static final Identifier CLIENT_PLAYER_FORM_PACKET = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "c2");
    public static final Identifier CLIENT_PLAY_FILM_PACKET = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "c3");
    public static final Identifier CLIENT_MANAGER_DATA_PACKET = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "c4");
    public static final Identifier CLIENT_STOP_FILM_PACKET = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "c5");
    public static final Identifier CLIENT_HANDSHAKE = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "c6");
    public static final Identifier CLIENT_RECORDED_ACTIONS = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "c7");
    public static final Identifier CLIENT_ANIMATION_STATE_TRIGGER = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "c8");
    public static final Identifier CLIENT_CHEATS_PERMISSION = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "c9");
    public static final Identifier CLIENT_SHARED_FORM = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "c10");
    public static final Identifier CLIENT_ENTITY_FORM = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "c11");
    public static final Identifier CLIENT_ACTORS = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "c12");
    public static final Identifier CLIENT_GUN_PROPERTIES = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "c13");
    public static final Identifier CLIENT_PAUSE_FILM = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "c14");
    public static final Identifier CLIENT_SELECTED_SLOT = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "c15");
    public static final Identifier CLIENT_ANIMATION_STATE_MODEL_BLOCK_TRIGGER = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "c16");
    public static final Identifier CLIENT_REFRESH_MODEL_BLOCKS = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "c17");

    public static final Identifier SERVER_MODEL_BLOCK_FORM_PACKET = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "s1");
    public static final Identifier SERVER_MODEL_BLOCK_TRANSFORMS_PACKET = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "s2");
    public static final Identifier SERVER_PLAYER_FORM_PACKET = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "s3");
    public static final Identifier SERVER_MANAGER_DATA_PACKET = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "s4");
    public static final Identifier SERVER_ACTION_RECORDING = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "s5");
    public static final Identifier SERVER_TOGGLE_FILM = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "s6");
    public static final Identifier SERVER_ACTION_CONTROL = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "s7");
    public static final Identifier SERVER_FILM_DATA_SYNC = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "s8");
    public static final Identifier SERVER_PLAYER_TP = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "s9");
    public static final Identifier SERVER_ANIMATION_STATE_TRIGGER = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "s10");
    public static final Identifier SERVER_SHARED_FORM = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "s11");
    public static final Identifier SERVER_ZOOM = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "s12");
    public static final Identifier SERVER_PAUSE_FILM = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "s13");
    public static final Identifier SERVER_APPLY_FILM_PLAYER_SETTINGS = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "s14");
    public static final Identifier SERVER_SET_GAME_MODE = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "s15");

    private static ServerPacketCrusher crusher = new ServerPacketCrusher();

    public static void sendCrushed(ServerPlayer player, Identifier channel, BaseType data, Consumer<FriendlyByteBuf> header)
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

    public static void sendCrushed(ServerPlayer player, Identifier channel, byte[] bytes, Consumer<FriendlyByteBuf> header)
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

    public static CustomPacketPayload.Type<BufPayload> idFor(Identifier identifier)
    {
        return new CustomPacketPayload.Type<>(identifier);
    }

    public static void registerC2S(Identifier identifier)
    {
        PayloadTypeRegistry.serverboundPlay().register(idFor(identifier), BufPayload.codecFor(idFor(identifier)));
    }

    public static void registerS2C(Identifier identifier)
    {
        PayloadTypeRegistry.clientboundPlay().register(idFor(identifier), BufPayload.codecFor(idFor(identifier)));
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
        CollabPermissionNetwork.registerServer();
        CollabLockNetwork.registerServer();
        CollabBehaviorNetwork.registerServer();
        CollabAssetNetwork.registerServer();
        CollabFilmNetwork.registerServer();
        CollabCommitNetwork.registerServer();
        CollabCoopNetwork.registerServer();

        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_MODEL_BLOCK_FORM_PACKET), (payload, context) -> handleModelBlockFormPacket(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_MODEL_BLOCK_TRANSFORMS_PACKET), (payload, context) -> handleModelBlockTransformsPacket(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_PLAYER_FORM_PACKET), (payload, context) -> handlePlayerFormPacket(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_MANAGER_DATA_PACKET), (payload, context) -> handleManagerDataPacket(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_ACTION_RECORDING), (payload, context) -> handleActionRecording(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_TOGGLE_FILM), (payload, context) -> handleToggleFilm(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_ACTION_CONTROL), (payload, context) -> handleActionControl(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_FILM_DATA_SYNC), (payload, context) -> handleSyncData(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_PLAYER_TP), (payload, context) -> handleTeleportPlayer(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_ANIMATION_STATE_TRIGGER), (payload, context) -> handleAnimationStateTriggerPacket(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_SHARED_FORM), (payload, context) -> handleSharedFormPacket(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_ZOOM), (payload, context) -> handleZoomPacket(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_PAUSE_FILM), (payload, context) -> handlePauseFilmPacket(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_APPLY_FILM_PLAYER_SETTINGS), (payload, context) -> handleApplyFilmPlayerSettings(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(idFor(SERVER_SET_GAME_MODE), (payload, context) -> handleSetGameModePacket(context.server(), context.player(), payload.asPacketByteBuf()));
    }

    public record BufPayload(byte[] data, CustomPacketPayload.Type<BufPayload> id) implements CustomPacketPayload
    {
        public static BufPayload from(FriendlyByteBuf buf, CustomPacketPayload.Type<BufPayload> id)
        {
            byte[] bytes = new byte[buf.readableBytes()];
            buf.readBytes(bytes);
            return new BufPayload(bytes, id);
        }

        public FriendlyByteBuf asPacketByteBuf()
        {
            FriendlyByteBuf out = new FriendlyByteBuf(Unpooled.buffer());
            out.writeBytes(this.data);
            return out;
        }

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type()
        {
            return this.id;
        }

        public static StreamCodec<RegistryFriendlyByteBuf, BufPayload> codecFor(CustomPacketPayload.Type<BufPayload> id)
        {
            return new StreamCodec<>()
            {
                @Override
                public BufPayload decode(RegistryFriendlyByteBuf byteBuf)
                {
                    byte[] bytes = new byte[byteBuf.readableBytes()];
                    byteBuf.readBytes(bytes);
                    return new BufPayload(bytes, id);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf byteBuf, BufPayload payload)
                {
                    byteBuf.writeBytes(payload.data);
                }
            };
        }
    }

    /* Handlers */

    private static void handleModelBlockFormPacket(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (!PermissionUtils.arePanelsAllowed(server, player) || !BbsOpManager.canEdit(player, BbsOpDomain.MODEL_BLOCKS))
        {
            return;
        }

        ServerCrusherPool.get(player.getUUID()).receive(buf, (bytes, packetByteBuf) ->
        {
            BlockPos pos = packetByteBuf.readBlockPos();

            try
            {
                MapType data = (MapType) DataStorageUtils.readFromBytes(bytes);

                server.execute(() ->
                {
                    Level world = player.level();
                    BlockEntity be = world.getBlockEntity(pos);

                    if (be instanceof ModelBlockEntity modelBlock)
                    {
                        String blockId = AssetLockManager.modelBlockId(world, pos);

                        if (!AssetLockManager.canEdit(player, AssetLockType.MODEL_BLOCK, blockId))
                        {
                            AssetLockManager.notifyLocked(server, player, AssetLockType.MODEL_BLOCK);

                            return;
                        }

                        ModelBlockTracker.arm(pos, player.getUUID());
                        modelBlock.updateForm(data, world);
                    }
                });
            }
            catch (Exception e)
            {}
        });
    }

    private static void handleModelBlockTransformsPacket(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (!PermissionUtils.arePanelsAllowed(server, player) || !BbsOpManager.canEdit(player, BbsOpDomain.MODEL_BLOCKS))
        {
            return;
        }

        ServerCrusherPool.get(player.getUUID()).receive(buf, (bytes, packetByteBuf) ->
        {
            try
            {
                MapType data = (MapType) DataStorageUtils.readFromBytes(bytes);

                server.execute(() ->
                {
                    ItemStack stack = player.getItemBySlot(EquipmentSlot.MAINHAND).copy();

                    if (stack.getItem() == BBSMod.MODEL_BLOCK_ITEM)
                    {
                        TypedEntityData<BlockEntityType<?>> beComponent = stack.get(DataComponents.BLOCK_ENTITY_DATA);
                        CompoundTag beNbt = beComponent != null ? beComponent.copyTagWithoutId() : new CompoundTag();

                        beNbt.put("Properties", DataStorageUtils.toNbt(data));
                        stack.set(DataComponents.BLOCK_ENTITY_DATA, TypedEntityData.of(BBSMod.MODEL_BLOCK_ENTITY, beNbt));
                    }
                    else if (stack.getItem() == BBSMod.GUN_ITEM)
                    {
                        CustomData customComponent = stack.get(DataComponents.CUSTOM_DATA);
                        CompoundTag customNbt = customComponent != null ? customComponent.copyTag() : new CompoundTag();

                        customNbt.put("GunData", DataStorageUtils.toNbt(data));
                        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(customNbt));
                    }

                    player.setItemSlot(EquipmentSlot.MAINHAND, stack);
                });
            }
            catch (Exception e)
            {}
        });
    }

    private static void handlePlayerFormPacket(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (!PermissionUtils.arePanelsAllowed(server, player) || !BbsOpManager.canEdit(player, BbsOpDomain.MORPH))
        {
            return;
        }

        ServerCrusherPool.get(player.getUUID()).receive(buf, (bytes, packetByteBuf) ->
        {
            Form form = null;

            try
            {
                if (DataStorageUtils.readFromBytes(bytes) instanceof MapType data)
                {
                    form = BBSMod.getForms().fromData(data);
                }
            }
            catch (Exception e)
            {}

            final Form finalForm = form;

            server.execute(() ->
            {
                Morph.getMorph(player).setForm(FormUtils.copy(finalForm));

                sendMorphToTracked(player, finalForm);
            });
        });
    }

    private static void handleManagerDataPacket(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        ServerCrusherPool.get(player.getUUID()).receive(buf, (bytes, packetByteBuf) ->
        {
            MapType data = (MapType) DataStorageUtils.readFromBytes(bytes);
            int callbackId = packetByteBuf.readInt();
            int opOrdinal = packetByteBuf.readInt();

            if (opOrdinal < 0 || opOrdinal >= RepositoryOperation.values().length)
            {
                return;
            }

            RepositoryOperation op = RepositoryOperation.values()[opOrdinal];
            FilmManager films = BBSMod.getFilms();

            if (op != RepositoryOperation.LOAD && op != RepositoryOperation.KEYS)
            {
                if (!PermissionUtils.arePanelsAllowed(server, player) || !BbsOpManager.canEdit(player, BbsOpDomain.FILM))
                {
                    if (callbackId >= 0)
                    {
                        sendManagerData(player, callbackId, op, new ByteType(false));
                    }

                    return;
                }

                String source = switch (op)
                {
                    case RENAME, RENAME_FOLDER -> data.getString("from");
                    case ADD_FOLDER, DELETE_FOLDER -> data.getString("folder");
                    default -> data.getString("id");
                };
                String destination = op == RepositoryOperation.RENAME || op == RepositoryOperation.RENAME_FOLDER ? data.getString("to") : source;
                boolean folderWrite = op == RepositoryOperation.RENAME_FOLDER || op == RepositoryOperation.DELETE_FOLDER;
                boolean lockAllowed = folderWrite
                    ? AssetLockManager.canWriteFilmFolder(player, source, films.getKeys())
                    : (op == RepositoryOperation.ADD_FOLDER
                        || (AssetLockManager.canEdit(player, AssetLockType.FILM, source)
                            && (destination.equals(source) || AssetLockManager.canEdit(player, AssetLockType.FILM, destination))));

                if (!lockAllowed || CollabFilmWriteGuard.isExtraLocked(source, CollabFilmBranchBridge.branchOf(source, player.getUUID())))
                {
                    if (!lockAllowed)
                    {
                        AssetLockManager.notifyLocked(server, player, AssetLockType.FILM);
                    }

                    if (callbackId >= 0)
                    {
                        sendManagerData(player, callbackId, op, new ByteType(false));
                    }

                    return;
                }

                FilmRepositoryRequestEvent event = new FilmRepositoryRequestEvent(films, player.getUUID(), op, source, destination);

                BBSMod.events.post(event);

                if (event.isRejected())
                {
                    if (callbackId >= 0)
                    {
                        sendManagerData(player, callbackId, op, new ByteType(false));
                    }

                    return;
                }
            }

            if (op == RepositoryOperation.LOAD)
            {
                String id = data.getString("id");
                Film film;

                FilmLoadContext.set(player);

                try
                {
                    film = films.load(id);
                }
                finally
                {
                    FilmLoadContext.clear();
                }

                if (film == null)
                {
                    sendManagerData(player, callbackId, op, new IntType(0));
                }
                else
                {
                    MapType loaded = film.toData().asMap();
                    loaded.putString(FilmLoadEvent.LOADED_ID, film.getId());
                    CollabCommitNetwork.markBranchStateDelivered(player, id, CollabFilmBranchBridge.branchOf(id, player.getUUID()));
                    sendManagerData(player, callbackId, op, loaded);
                }
            }
            else if (op == RepositoryOperation.SAVE)
            {
                String id = data.getString("id");
                MapType filmData = data.getMap("data");
                boolean saved;

                FilmLoadContext.set(player);

                try
                {
                    saved = films.save(id, filmData);
                }
                finally
                {
                    FilmLoadContext.clear();
                }

                if (saved)
                {
                    CollabFilmServer.unmarkFilmDeleted(id);
                    BehaviorLogManager.record(player, BehaviorType.EDIT.id, BehaviorType.SUB_EDIT_FILM, id, null, null);

                    String branch = CollabFilmBranchBridge.branchOf(id, player.getUUID());

                    CollabFilmServer.replaceWorkingFilmData(id, branch, filmData);
                    CollabCommitNetwork.commitAfterSave(server, player, id, branch, filmData);
                    CollabFilmServer.broadcastFilmSaved(server, id, branch, filmData, player.getUUID());
                    CollabFilmServer.broadcastFilmListChanged(server, player.getUUID());
                }

                if (callbackId >= 0) sendManagerData(player, callbackId, op, new ByteType(saved));
            }
            else if (op == RepositoryOperation.RENAME)
            {
                String from = data.getString("from");
                String to = data.getString("to");
                boolean renamed = films.rename(from, to);

                if (renamed)
                {
                    AssetLockManager.rename(server, AssetLockType.FILM, from, to);
                    CollabFilmServer.markFilmRenamed(server, from, to, player.getUUID());
                    CollabFilmServer.broadcastFilmListChanged(server, player.getUUID());
                }

                if (callbackId >= 0) sendManagerData(player, callbackId, op, new ByteType(renamed));
            }
            else if (op == RepositoryOperation.DELETE)
            {
                String id = data.getString("id");
                boolean deleted = films.delete(id);

                if (deleted)
                {
                    AssetLockManager.removeForAsset(server, AssetLockType.FILM, id);
                    CollabFilmServer.markFilmDeleted(server, id, player.getUUID());
                    CollabFilmServer.broadcastFilmListChanged(server, player.getUUID());
                }

                if (callbackId >= 0) sendManagerData(player, callbackId, op, new ByteType(deleted));
            }
            else if (op == RepositoryOperation.KEYS)
            {
                ListType list = DataStorageUtils.stringListToData(films.getKeys());

                sendManagerData(player, callbackId, op, list);
            }
            else if (op == RepositoryOperation.ADD_FOLDER)
            {
                boolean added = films.addFolder(data.getString("folder"));

                if (added)
                {
                    CollabFilmServer.broadcastFilmListChanged(server, player.getUUID());
                }

                sendManagerData(player, callbackId, op, new ByteType(added));
            }
            else if (op == RepositoryOperation.RENAME_FOLDER)
            {
                String from = data.getString("from");
                String to = data.getString("to");
                boolean renamed = films.renameFolder(from, to);

                if (renamed)
                {
                    AssetLockManager.renamePrefix(server, AssetLockType.FILM, from, to);
                    CollabFilmServer.broadcastFilmListChanged(server, player.getUUID());
                }

                sendManagerData(player, callbackId, op, new ByteType(renamed));
            }
            else if (op == RepositoryOperation.DELETE_FOLDER)
            {
                boolean deleted = films.deleteFolder(data.getString("folder"));

                if (deleted)
                {
                    CollabFilmServer.broadcastFilmListChanged(server, player.getUUID());
                }

                sendManagerData(player, callbackId, op, new ByteType(deleted));
            }
        });
    }

    private static void handleActionRecording(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (!PermissionUtils.arePanelsAllowed(server, player) || !BbsOpManager.canEdit(player, BbsOpDomain.RECORD))
        {
            server.execute(() -> BBSMod.getActions().stopRecording(player));

            return;
        }

        String filmId = buf.readUtf();
        int replayId = buf.readInt();
        int tick = buf.readInt();
        int countdown = buf.readInt();
        boolean recording = buf.readBoolean();

        server.execute(() ->
        {
            if (!AssetLockManager.canEdit(player, AssetLockType.FILM, filmId))
            {
                BBSMod.getActions().stopRecording(player);
                AssetLockManager.notifyLocked(server, player, AssetLockType.FILM);

                return;
            }

            if (recording)
            {
                Film film = CollabFilmServer.getWorkingFilm(filmId, CollabFilmBranchBridge.branchOf(filmId, player.getUUID()));

                if (film != null)
                {
                    BBSMod.getActions().startRecording(film, player, 0, countdown, replayId);
                }
            }
            else
            {
                ActionRecorder recorder = BBSMod.getActions().stopRecording(player);
                if (recorder == null)
                {
                    return;
                }

                Clips clips = recorder.composeClips();

                /* Send recorded clips to the client */
                sendRecordedActions(player, filmId, replayId, tick, clips);
            }
        });
    }

    private static void handleToggleFilm(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (!PermissionUtils.arePanelsAllowed(server, player) || !BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return;
        }

        String filmId = buf.readUtf();
        boolean withCamera = buf.readBoolean();

        server.execute(() ->
        {
            if (!AssetLockManager.canEdit(player, AssetLockType.FILM, filmId))
            {
                AssetLockManager.notifyLocked(server, player, AssetLockType.FILM);

                return;
            }

            ActionPlayer actionPlayer = BBSMod.getActions().getPlayer(filmId);

            if (actionPlayer != null)
            {
                BBSMod.getActions().stop(filmId);

                for (ServerPlayer otherPlayer : server.getPlayerList().getPlayers())
                {
                    sendStopFilm(otherPlayer, filmId);
                }
            }
            else
            {
                sendPlayFilm(player, (ServerLevel) player.level(), filmId, withCamera);
            }
        });
    }

    private static void handleActionControl(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (!PermissionUtils.arePanelsAllowed(server, player) || !BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return;
        }

        ActionManager actions = BBSMod.getActions();
        String filmId = buf.readUtf();
        ActionState state = EnumUtils.getValue(buf.readByte(), ActionState.values(), ActionState.STOP);
        int tick = buf.readInt();

        server.execute(() ->
        {
            if (!AssetLockManager.canEdit(player, AssetLockType.FILM, filmId))
            {
                AssetLockManager.notifyLocked(server, player, AssetLockType.FILM);

                return;
            }

            if (state == ActionState.SEEK)
            {
                ActionPlayer actionPlayer = actions.getPlayer(filmId);

                if (actionPlayer != null)
                {
                    actionPlayer.goTo(tick);
                }
            }
            else if (state == ActionState.PLAY)
            {
                ActionPlayer actionPlayer = actions.getPlayer(filmId);

                if (actionPlayer != null)
                {
                    actionPlayer.goTo(tick);
                    actionPlayer.playing = true;
                }
            }
            else if (state == ActionState.PAUSE)
            {
                ActionPlayer actionPlayer = actions.getPlayer(filmId);

                if (actionPlayer != null)
                {
                    actionPlayer.goTo(tick);
                    actionPlayer.playing = false;
                }
            }
            else if (state == ActionState.RESTART)
            {
                ActionPlayer actionPlayer = actions.getPlayer(filmId);

                if (actionPlayer == null)
                {
                    Film film = BBSMod.getFilms().load(filmId);

                    if (film != null)
                    {
                        actionPlayer = actions.play(player, (ServerLevel) player.level(), film, tick, PlayerType.FILM_EDITOR);
                    }
                }
                else
                {
                    actions.stop(filmId);

                    actionPlayer = actions.play(player, (ServerLevel) player.level(), actionPlayer.film, tick, PlayerType.FILM_EDITOR);
                }

                if (actionPlayer != null)
                {
                    actionPlayer.syncing = true;
                    actionPlayer.playing = false;

                    if (tick == 0)
                    {
                        /* Prime first-tick actions without advancing playback timeline. */
                        actionPlayer.goTo(-1, 0);
                    }
                    else
                    {
                        actionPlayer.goTo(0, tick);
                    }
                }

                sendStopFilm(player, filmId);
            }
            else if (state == ActionState.STOP)
            {
                actions.stop(filmId);
            }
        });
    }

    private static void handleSyncData(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (!PermissionUtils.arePanelsAllowed(server, player) || !BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return;
        }

        ServerCrusherPool.get(player.getUUID()).receive(buf, (bytes, packetByteBuf) ->
        {
            String filmId = packetByteBuf.readUtf();
            List<String> path = new ArrayList<>();

            for (int i = 0, c = packetByteBuf.readInt(); i < c; i++)
            {
                path.add(packetByteBuf.readUtf());
            }

            BaseType data = DataStorageUtils.readFromBytes(bytes);

            server.execute(() ->
            {
                if (!AssetLockManager.canEdit(player, AssetLockType.FILM, filmId))
                {
                    AssetLockManager.notifyLocked(server, player, AssetLockType.FILM);

                    return;
                }

                BBSMod.getActions().syncData(filmId, new DataPath(path), data);
            });
        });
    }

    private static void handleTeleportPlayer(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (!PermissionUtils.arePanelsAllowed(server, player))
        {
            return;
        }

        double x = buf.readDouble();
        double y = buf.readDouble();
        double z = buf.readDouble();
        float yaw = buf.readFloat();
        float bodyYaw = buf.readFloat();
        float pitch = buf.readFloat();

        server.execute(() ->
        {
            player.teleportTo(x, y, z);

            player.setYRot(yaw);
            player.setYHeadRot(yaw);
            player.setYBodyRot(bodyYaw);
            player.setXRot(pitch);
        });
    }

    private static void handleAnimationStateTriggerPacket(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        String string = buf.readUtf();
        int type = buf.readInt();
        FriendlyByteBuf newBuf = new FriendlyByteBuf(Unpooled.buffer());

        newBuf.writeInt(player.getId());
        newBuf.writeUtf(string);
        newBuf.writeInt(type);

        for (ServerPlayer otherPlayer : PlayerLookup.tracking(player))
        {
            ServerPlayNetworking.send(otherPlayer, BufPayload.from(newBuf, idFor(CLIENT_ANIMATION_STATE_TRIGGER)));
        }

        server.execute(() ->
        {
            /* TODO: State Triggers */
        });
    }

    private static void handleSharedFormPacket(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        ServerCrusherPool.get(player.getUUID()).receive(buf, (bytes, packetByteBuf) ->
        {
            UUID playerUuid = packetByteBuf.readUUID();
            MapType data = (MapType) DataStorageUtils.readFromBytes(bytes);

            server.execute(() ->
            {
                ServerPlayer otherPlayer = server.getPlayerList().getPlayer(playerUuid);

                if (otherPlayer != null)
                {
                    sendSharedForm(otherPlayer, data);
                }
            });
        });
    }

    private static void handleZoomPacket(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        boolean zoom = buf.readBoolean();
        ItemStack main = player.getMainHandItem();

        if (main.getItem() == BBSMod.GUN_ITEM)
        {
            GunProperties properties = GunProperties.get(main);
            String command = zoom ? properties.cmdZoomOn : properties.cmdZoomOff;

            if (!command.isEmpty())
            {
                server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
            }
        }
    }

    private static void handlePauseFilmPacket(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (!PermissionUtils.arePanelsAllowed(server, player) || !BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return;
        }

        String filmId = buf.readUtf();

        ActionPlayer actionPlayer = BBSMod.getActions().getPlayer(filmId);

        if (actionPlayer != null)
        {
            actionPlayer.toggle();
        }

        for (ServerPlayer playerEntity : server.getPlayerList().getPlayers())
        {
            sendPauseFilm(playerEntity, filmId);
        }
    }

    /**
     * The Film editor changes the game mode of its player without chat feedback
     */
    private static void handleSetGameModePacket(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        int modeId = buf.readVarInt();
        int flying = buf.isReadable() ? buf.readVarInt() : -1;

        if (!PermissionUtils.arePanelsAllowed(server, player))
        {
            return;
        }

        GameType mode = GameType.byId(modeId);

        if (mode == null)
        {
            return;
        }

        server.execute(() ->
        {
            if (player.gameMode.getGameModeForPlayer() != mode)
            {
                player.setGameMode(mode);
            }

            if (flying >= 0)
            {
                player.getAbilities().flying = flying == 1 && player.getAbilities().mayfly;
                player.onUpdateAbilities();
            }
        });
    }

    private static void handleApplyFilmPlayerSettings(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (!PermissionUtils.arePanelsAllowed(server, player))
        {
            return;
        }

        float hp = buf.readFloat();
        float hunger = buf.readFloat();
        int xpLevel = buf.readInt();
        float xpProgress = buf.readFloat();
        int invSize = buf.readInt();
        byte[] invBytes = invSize > 0 ? new byte[invSize] : null;

        if (invBytes != null)
        {
            buf.readBytes(invBytes);
        }

        final byte[] invBytesFinal = invBytes;

        server.execute(() ->
        {
            ActionPlayer.applyFilmPlayerSettingsTo(player, hp, hunger, xpLevel, xpProgress);

            if (invBytesFinal != null)
            {
                BaseType invData = DataStorageUtils.readFromBytes(invBytesFinal);

                if (invData.isList())
                {
                    Inventory.applyToPlayer(player, invData.asList());
                }
            }
        });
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
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeBlockPos(pos);

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_CLICKED_MODEL_BLOCK_PACKET)));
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
                BBSMod.getActions().play(player, (ServerLevel) player.level(), film, 0);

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
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId);

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_STOP_FILM_PACKET)));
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
        packetSender.sendPacket(BufPayload.from(createHandshakeBuf(server), idFor(CLIENT_HANDSHAKE)));
    }

    public static void sendHandshake(MinecraftServer server, ServerPlayer player)
    {
        ServerPlayNetworking.send(player, BufPayload.from(createHandshakeBuf(server), idFor(CLIENT_HANDSHAKE)));
    }

    private static FriendlyByteBuf createHandshakeBuf(MinecraftServer server)
    {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        String id = "";

        /* No need to do that in singleplayer */
        if (server.isSingleplayer())
        {
            id = "";
        }

        buf.writeUtf(id);

        return buf;
    }

    public static void sendCheatsPermission(ServerPlayer player, boolean cheats)
    {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeBoolean(cheats);

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_CHEATS_PERMISSION)));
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
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId);
        buf.writeInt(actors.size());

        for (Map.Entry<String, LivingEntity> entry : actors.entrySet())
        {
            buf.writeUtf(entry.getKey());
            buf.writeInt(entry.getValue().getId());
        }

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_ACTORS)));
    }

    public static void sendGunProperties(ServerPlayer player, GunProjectileEntity projectile)
    {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        GunProperties properties = projectile.getProperties();

        buf.writeInt(projectile.getEntityId());
        properties.toNetwork(buf);

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_GUN_PROPERTIES)));
    }

    public static void sendPauseFilm(ServerPlayer player, String filmId)
    {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId);

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_PAUSE_FILM)));
    }

    public static void sendSelectedSlot(ServerPlayer player, int slot)
    {
        player.getInventory().selected = slot;

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeInt(slot);

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_SELECTED_SLOT)));
    }

    public static void sendModelBlockState(ServerPlayer player, BlockPos pos, String trigger)
    {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeBlockPos(pos);
        buf.writeUtf(trigger);

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_ANIMATION_STATE_MODEL_BLOCK_TRIGGER)));
    }

    public static void sendReloadModelBlocks(ServerPlayer player, int tickRandom)
    {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeInt(tickRandom);

        ServerPlayNetworking.send(player, BufPayload.from(buf, idFor(CLIENT_REFRESH_MODEL_BLOCKS)));
    }
}
