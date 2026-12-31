package mchorse.bbs_mod.network;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.actions.ActionState;
import mchorse.bbs_mod.api.client.multiplayer.ClientMorphApi;
import mchorse.bbs_mod.api.client.multiplayer.ClientSessionApi;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BlockPickerClient;
import mchorse.bbs_mod.collab.behaviors.CollabBehaviorClient;
import mchorse.bbs_mod.collab.coop.CoopSessionClient;
import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.network.CollabAssetClientNetwork;
import mchorse.bbs_mod.collab.network.CollabBehaviorClientNetwork;
import mchorse.bbs_mod.collab.network.CollabCommitClientNetwork;
import mchorse.bbs_mod.collab.network.CollabCoopClientNetwork;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.collab.network.CollabLockClientNetwork;
import mchorse.bbs_mod.collab.network.CollabPermissionClientNetwork;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.sync.CollabAssetSyncClient;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.entity.GunProjectileEntity;
import mchorse.bbs_mod.entity.IEntityFormProvider;
import mchorse.bbs_mod.film.CollectedItemFlight;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.capture.MobCaptureHooks;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.items.GunProperties;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.storage.ClientServerFilmStorage;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockPanel;
import mchorse.bbs_mod.ui.morphing.UIMorphingPanel;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.repos.RepositoryOperation;
import mchorse.bbs_mod.utils.skin.SkinDownloader;
import mchorse.bbs_mod.utils.skin.SkinManager;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

public class ClientNetwork
{
    private static int ids = 0;
    private static Map<Integer, Consumer<BaseType>> callbacks = new HashMap<>();
    private static ClientPacketCrusher crusher = new ClientPacketCrusher();

    private static boolean isBBSModOnServer;

    public static void receiveCrushed(PacketByteBuf buf, IBufferReceiver receiver)
    {
        if (buf != null && receiver != null)
        {
            crusher.receive(buf, receiver);
        }
    }

    public static void sendCrushed(Identifier channel, BaseType data, Consumer<PacketByteBuf> header)
    {
        if (!isBBSModOnServer)
        {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();

        if (client != null && client.player != null && data != null)
        {
            synchronized (crusher)
            {
                crusher.send(client.player, channel, data, header);
            }
        }
    }

    public static void sendCrushed(Identifier channel, byte[] bytes, Consumer<PacketByteBuf> header)
    {
        if (!isBBSModOnServer)
        {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();

        if (client != null && client.player != null && bytes != null)
        {
            synchronized (crusher)
            {
                crusher.send(client.player, channel, bytes, header);
            }
        }
    }

    public static void resetHandshake()
    {
        isBBSModOnServer = false;
        crusher.reset();
        ClientServerFilmStorage.reset();
        BbsOpClientState.reset();
        AssetLockClient.reset();
        CollabBehaviorClient.reset();
        CollabAssetSyncClient.reset();
        CollabFilmClientNetwork.reset();
        CollabCommitClientNetwork.reset();
        CoopSessionClient.reset();
        ClientSessionApi.notifySessionChanged();
    }

    public static boolean isIsBBSModOnServer()
    {
        return isBBSModOnServer;
    }

    /* Network */

    public static void setup()
    {
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_CLICKED_MODEL_BLOCK_PACKET), (payload, context) -> handleClientModelBlockPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_PLAYER_FORM_PACKET), (payload, context) -> handlePlayerFormPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_PLAY_FILM_PACKET), (payload, context) -> handlePlayFilmPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_MANAGER_DATA_PACKET), (payload, context) -> handleManagerDataPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_STOP_FILM_PACKET), (payload, context) -> handleStopFilmPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_HANDSHAKE), (payload, context) -> handleHandshakePacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_RECORDED_ACTIONS), (payload, context) -> handleRecordedActionsPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_ANIMATION_STATE_TRIGGER), (payload, context) -> handleFormTriggerPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_ITEM_COLLECTED), (payload, context) -> handleItemCollectedPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_SKIN), (payload, context) -> handleSkinPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_CHEATS_PERMISSION), (payload, context) -> handleCheatsPermissionPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_SHARED_FORM), (payload, context) -> handleShareFormPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_ENTITY_FORM), (payload, context) -> handleEntityFormPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_ACTORS), (payload, context) -> handleActorsPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_GUN_PROPERTIES), (payload, context) -> handleGunPropertiesPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_PAUSE_FILM), (payload, context) -> handlePauseFilmPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_SELECTED_SLOT), (payload, context) -> handleSelectedSlotPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_ANIMATION_STATE_MODEL_BLOCK_TRIGGER), (payload, context) -> handleAnimationStateModelBlockPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_REFRESH_MODEL_BLOCKS), (payload, context) -> handleRefreshModelBlocksPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_MOB_COMBAT_ACTION), (payload, context) -> handleMobCombatPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_MOB_CONVERSION), (payload, context) -> handleMobConversionPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_ENTITY_SPAWNED), (payload, context) -> handleEntitySpawnedPacket(context.client(), payload.asPacketByteBuf()));
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(ServerNetwork.CLIENT_FILM_ENTITY), (payload, context) -> handleFilmEntityPacket(context.client(), payload.asPacketByteBuf()));
        CollabPermissionClientNetwork.registerClient();
        CollabLockClientNetwork.registerClient();
        CollabBehaviorClientNetwork.registerClient();
        CollabAssetClientNetwork.registerClient();
        CollabFilmClientNetwork.registerClient();
        CollabCommitClientNetwork.registerClient();
        CollabCoopClientNetwork.registerClient();
    }

    /* Handlers */

    private static void handleClientModelBlockPacket(MinecraftClient client, PacketByteBuf buf)
    {
        BlockPos pos = buf.readBlockPos();

        client.execute(() ->
        {
            BlockEntity entity = client.world.getBlockEntity(pos);

            if (!(entity instanceof ModelBlockEntity))
            {
                return;
            }

            UIBaseMenu menu = UIScreen.getCurrentMenu();
            UIDashboard dashboard = BBSModClient.getDashboard();

            if (menu != dashboard)
            {
                UIScreen.open(dashboard);
            }

            UIModelBlockPanel panel = dashboard.getPanels().getPanel(UIModelBlockPanel.class);

            dashboard.setPanel(panel);
            panel.fill((ModelBlockEntity) entity, true);
        });
    }

    private static void handlePlayerFormPacket(MinecraftClient client, PacketByteBuf buf)
    {
        crusher.receive(buf, (bytes, packetByteBuf) ->
        {
            int id = packetByteBuf.readInt();
            Form form = FormUtils.fromData(DataStorageUtils.readFromBytes(bytes));

            final Form finalForm = form;

            client.execute(() ->
            {
                Entity entity = client.world.getEntityById(id);
                Morph morph = Morph.getMorph(entity);

                if (morph != null)
                {
                    morph.setForm(finalForm);
                }
            });
        });
    }

    private static void handlePlayFilmPacket(MinecraftClient client, PacketByteBuf buf)
    {
        crusher.receive(buf, (bytes, packetByteBuf) ->
        {
            String filmId = packetByteBuf.readString();
            boolean withCamera = packetByteBuf.readBoolean();
            Film film = new Film();

            film.setId(filmId);
            film.fromData(DataStorageUtils.readFromBytes(bytes));

            client.execute(() -> Films.playFilm(film, withCamera));
        });
    }

    private static void handleManagerDataPacket(MinecraftClient client, PacketByteBuf buf)
    {
        crusher.receive(buf, (bytes, packetByteBuf) ->
        {
            int callbackId = packetByteBuf.readInt();
            RepositoryOperation op = RepositoryOperation.values()[packetByteBuf.readInt()];
            BaseType data = DataStorageUtils.readFromBytes(bytes);

            client.execute(() ->
            {
                Consumer<BaseType> callback = callbacks.remove(callbackId);

                if (callback != null)
                {
                    callback.accept(data);
                }
            });
        });
    }

    private static void handleStopFilmPacket(MinecraftClient client, PacketByteBuf buf)
    {
        String filmId = buf.readString();

        client.execute(() -> Films.stopFilm(filmId));
    }

    private static void handleHandshakePacket(MinecraftClient client, PacketByteBuf buf)
    {
        isBBSModOnServer = true;
        client.execute(() ->
        {
            CollabAssetSyncClient.onServerReady();
            ClientSessionApi.notifySessionChanged();
            sendBlockPickerMode(BlockPickerClient.getMode().index);
        });
    }

    private static void handleRecordedActionsPacket(MinecraftClient client, PacketByteBuf buf)
    {
        crusher.receive(buf, (bytes, packetByteBuf) ->
        {
            String filmId = packetByteBuf.readString();
            int replayId = packetByteBuf.readInt();
            int tick = packetByteBuf.readInt();
            BaseType data = DataStorageUtils.readFromBytes(bytes);

            client.execute(() ->
            {
                BBSModClient.getDashboard().getPanels().getPanel(UIFilmPanel.class).receiveActions(filmId, replayId, tick, data);
            });
        });
    }

    private static void handleFormTriggerPacket(MinecraftClient client, PacketByteBuf buf)
    {
        int id = buf.readInt();
        String triggerId = buf.readString();
        int type = buf.readInt();

        client.execute(() ->
        {
            Entity entity = client.world.getEntityById(id);
            Morph morph = Morph.getMorph(entity);

            if (morph != null && morph.getForm() != null)
            {
                morph.getForm().playState(triggerId);
            }

            if (entity instanceof LivingEntity livingEntity && type > 0)
            {
                ItemStack stackInHand = livingEntity.getStackInHand(type == 1 ? Hand.MAIN_HAND : Hand.OFF_HAND);
                ModelProperties properties = BBSModClient.getItemStackProperties(stackInHand);

                if (properties != null && properties.getForm() != null)
                {
                    properties.getForm().playState(triggerId);
                }
            }
        });
    }

    private static void handleSkinPacket(MinecraftClient client, PacketByteBuf buf)
    {
        String playerName = buf.readString(64);
        byte[] bytes = buf.readByteArray(SkinDownloader.MAX_BYTES);

        client.execute(() ->
        {
            try
            {
                SkinManager.saveSkin(playerName, bytes);
            }
            catch (IOException e)
            {
                e.printStackTrace();
            }
        });
    }

    private static void handleItemCollectedPacket(MinecraftClient client, PacketByteBuf buf)
    {
        int itemId = buf.readInt();
        double x = buf.readDouble();
        double y = buf.readDouble();
        double z = buf.readDouble();

        /*
         * Not queued: this runs on the thread of the client already, and queuing it again would put it behind the packet
         * that removes the item, which the server sends right after.
         */
        CollectedItemFlight.fly(client, itemId, x, y, z);
    }

    private static void handleCheatsPermissionPacket(MinecraftClient client, PacketByteBuf buf)
    {
        boolean cheats = buf.readBoolean();

        client.execute(() ->
        {
            client.player.setClientPermissionLevel(cheats ? 4 : 0);
        });
    }

    private static void handleShareFormPacket(MinecraftClient client, PacketByteBuf buf)
    {
        crusher.receive(buf, (bytes, packetByteBuf) ->
        {
            final Form finalForm = FormUtils.fromData(DataStorageUtils.readFromBytes(bytes));

            if (finalForm == null)
            {
                return;
            }

            client.execute(() ->
            {
                UIBaseMenu menu = UIScreen.getCurrentMenu();
                UIDashboard dashboard = BBSModClient.getDashboard();

                if (menu == null)
                {
                    UIScreen.open(dashboard);
                }

                dashboard.setPanel(dashboard.getPanel(UIMorphingPanel.class));
                BBSModClient.getFormCategories().getRecentForms().getCategories().get(0).addForm(finalForm);
                dashboard.context.notifyInfo(UIKeys.FORMS_SHARED_NOTIFICATION.format(finalForm.getDisplayName()));
            });
        });
    }

    private static void handleEntityFormPacket(MinecraftClient client, PacketByteBuf buf)
    {
        crusher.receive(buf, (bytes, packetByteBuf) ->
        {
            final Form finalForm = FormUtils.fromData(DataStorageUtils.readFromBytes(bytes));

            if (finalForm == null)
            {
                return;
            }

            int entityId = buf.readInt();

            client.execute(() ->
            {
                Entity entity = client.world.getEntityById(entityId);

                if (entity instanceof IEntityFormProvider provider)
                {
                    provider.setForm(finalForm);
                }
            });
        });
    }

    private static void handleActorsPacket(MinecraftClient client, PacketByteBuf buf)
    {
        Map<String, Integer> actors = new HashMap<>();
        String filmId = buf.readString();

        for (int i = 0, c = buf.readInt(); i < c; i++)
        {
            String key = buf.readString();
            int entityId = buf.readInt();

            actors.put(key, entityId);
        }

        client.execute(() ->
        {
            UIDashboard dashboard = BBSModClient.getDashboard();
            UIFilmPanel panel = dashboard.getPanel(UIFilmPanel.class);

            panel.updateActors(filmId, actors);
            BBSModClient.getFilms().updateActors(filmId, actors);
        });
    }

    private static void handleGunPropertiesPacket(MinecraftClient client, PacketByteBuf buf)
    {
        GunProperties properties = new GunProperties();
        int entityId = buf.readInt();

        properties.fromNetwork(buf);

        client.execute(() ->
        {
            Entity entity = client.world.getEntityById(entityId);

            if (entity instanceof GunProjectileEntity projectile)
            {
                projectile.setProperties(properties);
                projectile.calculateDimensions();
            }
        });
    }

    private static void handlePauseFilmPacket(MinecraftClient client, PacketByteBuf buf)
    {
        String filmId = buf.readString();

        client.execute(() ->
        {
            Films.togglePauseFilm(filmId);
        });
    }

    private static void handleSelectedSlotPacket(MinecraftClient client, PacketByteBuf buf)
    {
        int slot = buf.readInt();

        client.execute(() ->
        {
            client.player.getInventory().selectedSlot = slot;
        });
    }

    private static void handleMobCombatPacket(MinecraftClient client, PacketByteBuf buf)
    {
        int victimId = buf.readInt();
        int sourceId = buf.readInt();
        int projectileId = buf.readInt();
        float amount = buf.readFloat();
        byte kind = buf.readByte();

        client.execute(() -> MobCaptureHooks.onCombat(victimId, sourceId, projectileId, amount, kind));
    }

    private static void handleMobConversionPacket(MinecraftClient client, PacketByteBuf buf)
    {
        int oldEntityId = buf.readInt();
        int newEntityId = buf.readInt();

        client.execute(() -> MobCaptureHooks.onConversion(oldEntityId, newEntityId));
    }

    private static void handleEntitySpawnedPacket(MinecraftClient client, PacketByteBuf buf)
    {
        int entityId = buf.readInt();

        client.execute(() -> MobCaptureHooks.onEntitySpawned(entityId));
    }

    private static void handleFilmEntityPacket(MinecraftClient client, PacketByteBuf buf)
    {
        int entityId = buf.readInt();

        client.execute(() -> BBSModClient.getFilms().getWorldEntities().add(entityId));
    }

    private static void handleAnimationStateModelBlockPacket(MinecraftClient client, PacketByteBuf buf)
    {
        BlockPos pos = buf.readBlockPos();
        String state = buf.readString();

        client.execute(() ->
        {
            BlockEntity blockEntity = client.world.getBlockEntity(pos);

            if (blockEntity instanceof ModelBlockEntity block)
            {
                if (block.getProperties().getForm() != null)
                {
                    block.getProperties().getForm().playState(state);
                }
            }
        });
    }

    private static void handleRefreshModelBlocksPacket(MinecraftClient client, PacketByteBuf buf)
    {
        int range = buf.readInt();

        client.execute(() ->
        {
            for (ModelBlockEntity mb : BBSRendering.capturedModelBlocks)
            {
                ModelProperties properties = mb.getProperties();
                int random = (int) (Math.random() * range);

                properties.setForm(FormUtils.copy(properties.getForm()));

                while (random > 0)
                {
                    properties.update(mb.getEntity());

                    random -= 1;
                }
            }
        });
    }

    /* API */

    private static void sendIfConnected(Identifier channel, PacketByteBuf buf)
    {
        if (!isBBSModOnServer)
        {
            return;
        }

        ClientPlayNetworking.send(ServerNetwork.BufPayload.from(buf, ServerNetwork.idFor(channel)));
    }

    public static void sendModelBlockForm(BlockPos pos, ModelBlockEntity modelBlock)
    {
        if (!isBBSModOnServer)
        {
            return;
        }

        crusher.send(MinecraftClient.getInstance().player, ServerNetwork.SERVER_MODEL_BLOCK_FORM_PACKET, modelBlock.getProperties().toData(), (packetByteBuf) ->
        {
            packetByteBuf.writeBlockPos(pos);
        });
    }

    public static void sendPlayerForm(Form form)
    {
        if (!isBBSModOnServer)
        {
            MinecraftClient client = MinecraftClient.getInstance();

            if (client != null && client.player != null)
            {
                ClientMorphApi.setLocalMorph(client.player, form);
                ClientMorphApi.getTransports().notifyMorphChanged(client.player.getUuid(), form);
            }

            return;
        }

        MapType mapType = FormUtils.toData(form);

        crusher.send(MinecraftClient.getInstance().player, ServerNetwork.SERVER_PLAYER_FORM_PACKET, mapType == null ? new MapType() : mapType, (packetByteBuf) ->
        {});
    }

    public static void sendModelBlockTransforms(MapType data)
    {
        if (!isBBSModOnServer)
        {
            return;
        }

        crusher.send(MinecraftClient.getInstance().player, ServerNetwork.SERVER_MODEL_BLOCK_TRANSFORMS_PACKET, data, (packetByteBuf) ->
        {});
    }

    public static void sendManagerDataLoad(String id, Consumer<BaseType> consumer)
    {
        MapType mapType = new MapType();

        mapType.putString("id", id);
        ClientNetwork.sendManagerData(RepositoryOperation.LOAD, mapType, consumer);
    }

    public static void sendManagerData(RepositoryOperation op, BaseType data, Consumer<BaseType> consumer)
    {
        if (!isBBSModOnServer)
        {
            return;
        }

        int id = ids;

        callbacks.put(id, consumer);
        sendManagerData(id, op, data);

        ids += 1;
    }

    public static void sendManagerData(int callbackId, RepositoryOperation op, BaseType data)
    {
        if (!isBBSModOnServer)
        {
            return;
        }

        crusher.send(MinecraftClient.getInstance().player, ServerNetwork.SERVER_MANAGER_DATA_PACKET, data, (packetByteBuf) ->
        {
            packetByteBuf.writeInt(callbackId);
            packetByteBuf.writeInt(op.ordinal());
        });
    }

    public static void sendActionRecording(String filmId, int replayId, int tick, int countdown, boolean state, boolean ropes, boolean orbs)
    {
        if (!isBBSModOnServer)
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeString(filmId);
        buf.writeInt(replayId);
        buf.writeInt(tick);
        buf.writeInt(countdown);
        buf.writeBoolean(state);
        buf.writeBoolean(ropes);
        buf.writeBoolean(orbs);

        sendIfConnected(ServerNetwork.SERVER_ACTION_RECORDING, buf);
    }

    /** Whether the server can tell what happens to the mobs around: it needs the mod, in a version that knows how. */
    public static boolean isMobCaptureOnServer()
    {
        return isBBSModOnServer && ClientPlayNetworking.canSend(ServerNetwork.idFor(ServerNetwork.SERVER_MOB_CAPTURE));
    }

    /**
     * Tells the server that a capture started or ended, so it tells what happens to the mobs around: their hits and conversions.
     * A server with an older mod does not know this, and is not told.
     *
     * @param births whether the entities that appear are wanted too
     */
    public static void sendMobCapture(boolean running, boolean births)
    {
        if (!isMobCaptureOnServer())
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeBoolean(running);
        buf.writeBoolean(births);

        sendIfConnected(ServerNetwork.SERVER_MOB_CAPTURE, buf);
    }

    public static void sendToggleFilm(String filmId, boolean withCamera)
    {
        if (!isBBSModOnServer)
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeString(filmId);
        buf.writeBoolean(withCamera);

        sendIfConnected(ServerNetwork.SERVER_TOGGLE_FILM, buf);
    }

    public static void sendActionState(String filmId, ActionState state, int tick)
    {
        if (!isBBSModOnServer)
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeString(filmId);
        buf.writeByte(state.ordinal());
        buf.writeInt(tick);

        sendIfConnected(ServerNetwork.SERVER_ACTION_CONTROL, buf);
    }

    public static void sendSyncData(String filmId, BaseValue data)
    {
        if (!isBBSModOnServer)
        {
            return;
        }

        crusher.send(MinecraftClient.getInstance().player, ServerNetwork.SERVER_FILM_DATA_SYNC, data.toData(), (packetByteBuf) ->
        {
            DataPath path = data.getPath();

            packetByteBuf.writeString(filmId);
            packetByteBuf.writeInt(path.strings.size());

            for (String string : path.strings)
            {
                packetByteBuf.writeString(string);
            }
        });
    }

    public static void sendTeleport(PlayerEntity entity, double x, double y, double z)
    {
        sendTeleport(x, y, z, entity.getHeadYaw(), entity.getHeadYaw(), entity.getPitch());
    }

    public static void sendTeleport(double x, double y, double z, float yaw, float bodyYaw, float pitch)
    {
        if (!isBBSModOnServer)
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeFloat(yaw);
        buf.writeFloat(bodyYaw);
        buf.writeFloat(pitch);

        sendIfConnected(ServerNetwork.SERVER_PLAYER_TP, buf);
    }

    public static void sendFormTrigger(String triggerId, int type)
    {
        if (!isBBSModOnServer)
        {
            MinecraftClient client = MinecraftClient.getInstance();

            if (client != null && client.player != null)
            {
                ClientMorphApi.getTransports().notifyFormTrigger(client.player.getUuid(), triggerId, type);
            }

            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeString(triggerId);
        buf.writeInt(type);

        sendIfConnected(ServerNetwork.SERVER_ANIMATION_STATE_TRIGGER, buf);
    }

    public static void sendSharedForm(Form form, UUID uuid)
    {
        if (!isBBSModOnServer)
        {
            return;
        }

        MapType mapType = FormUtils.toData(form);

        crusher.send(MinecraftClient.getInstance().player, ServerNetwork.SERVER_SHARED_FORM, mapType == null ? new MapType() : mapType, (packetByteBuf) ->
        {
            packetByteBuf.writeUuid(uuid);
        });
    }

    public static void sendBlockPickerMode(int mode)
    {
        if (!isBBSModOnServer)
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeInt(mode);

        sendIfConnected(ServerNetwork.SERVER_BLOCK_PICKER_MODE, buf);
    }

    public static void sendZoom(boolean zoom)
    {
        if (!isBBSModOnServer)
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeBoolean(zoom);

        sendIfConnected(ServerNetwork.SERVER_ZOOM, buf);
    }

    public static void sendPauseFilm(String filmId)
    {
        if (!isBBSModOnServer)
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeString(filmId);

        sendIfConnected(ServerNetwork.SERVER_PAUSE_FILM, buf);
    }

    /**
     * Ask the server to change this client's game mode without chat feedback
     */
    public static void sendSetGameMode(GameMode mode)
    {
        sendSetGameMode(mode, -1);
    }

    /**
     * @param flying 1 or 0 to set the flying flag once the mode changed, -1 to leave it
     */
    public static void sendSetGameMode(GameMode mode, int flying)
    {
        if (!isBBSModOnServer || mode == null || MinecraftClient.getInstance().player == null)
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeVarInt(mode.getId());
        buf.writeVarInt(flying);
        sendIfConnected(ServerNetwork.SERVER_SET_GAME_MODE, buf);
    }

    public static void sendApplyFilmPlayerSettingsToPlayer(Film film)
    {
        if (!isBBSModOnServer)
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeFloat(film.hp.get());
        buf.writeFloat(film.hunger.get());
        buf.writeInt(film.xpLevel.get());
        buf.writeFloat(film.xpProgress.get());

        byte[] invBytes = DataStorageUtils.writeToBytes(film.inventory.toData());

        buf.writeInt(invBytes.length);
        buf.writeBytes(invBytes);

        sendIfConnected(ServerNetwork.SERVER_APPLY_FILM_PLAYER_SETTINGS, buf);
    }
}
