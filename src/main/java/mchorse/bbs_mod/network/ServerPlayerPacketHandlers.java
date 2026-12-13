package mchorse.bbs_mod.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.ActionPlayer;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.collab.behaviors.ModelBlockTracker;
import mchorse.bbs_mod.collab.locks.AssetLockManager;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.network.ServerCrusherPool;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.Inventory;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.items.BlockPickerMode;
import mchorse.bbs_mod.items.BlockPickerModes;
import mchorse.bbs_mod.items.GunProperties;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.utils.PermissionUtils;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.TypedEntityData;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;

import java.util.UUID;

/**
 * Server-side player, morph, model-block, item, and game-mode packet handlers
 * extracted from {@link ServerNetwork}.
 */
final class ServerPlayerPacketHandlers
{
    private ServerPlayerPacketHandlers()
    {}

    static void handleModelBlockFormPacket(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        if (!PermissionUtils.arePanelsAllowed(server, player) || !BbsOpManager.canEdit(player, BbsOpDomain.MODEL_BLOCKS))
        {
            return;
        }

        ServerCrusherPool.get(player.getUuid()).receive(buf, (bytes, packetByteBuf) ->
        {
            BlockPos pos = packetByteBuf.readBlockPos();

            try
            {
                MapType data = (MapType) DataStorageUtils.readFromBytes(bytes);

                server.execute(() ->
                {
                    World world = player.getEntityWorld();
                    BlockEntity be = world.getBlockEntity(pos);

                    if (be instanceof ModelBlockEntity modelBlock)
                    {
                        String blockId = AssetLockManager.modelBlockId(world, pos);

                        if (!AssetLockManager.canEdit(player, AssetLockType.MODEL_BLOCK, blockId))
                        {
                            AssetLockManager.notifyLocked(server, player, AssetLockType.MODEL_BLOCK);

                            return;
                        }

                        ModelBlockTracker.arm(pos, player.getUuid());
                        modelBlock.updateForm(data, world);
                    }
                });
            }
            catch (Exception e)
            {}
        });
    }

    static void handleModelBlockTransformsPacket(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        if (!PermissionUtils.arePanelsAllowed(server, player) || !BbsOpManager.canEdit(player, BbsOpDomain.MODEL_BLOCKS))
        {
            return;
        }

        ServerCrusherPool.get(player.getUuid()).receive(buf, (bytes, packetByteBuf) ->
        {
            try
            {
                MapType data = (MapType) DataStorageUtils.readFromBytes(bytes);

                server.execute(() ->
                {
                    ItemStack stack = player.getEquippedStack(EquipmentSlot.MAINHAND).copy();

                    if (stack.getItem() == BBSMod.MODEL_BLOCK_ITEM)
                    {
                        TypedEntityData<BlockEntityType<?>> beComponent = stack.get(DataComponentTypes.BLOCK_ENTITY_DATA);
                        NbtCompound beNbt = beComponent != null ? beComponent.copyNbtWithoutId() : new NbtCompound();

                        beNbt.put("Properties", DataStorageUtils.toNbt(data));
                        stack.set(DataComponentTypes.BLOCK_ENTITY_DATA, TypedEntityData.create(BBSMod.MODEL_BLOCK_ENTITY, beNbt));
                    }
                    else if (stack.getItem() == BBSMod.GUN_ITEM)
                    {
                        NbtComponent customComponent = stack.get(DataComponentTypes.CUSTOM_DATA);
                        NbtCompound customNbt = customComponent != null ? customComponent.copyNbt() : new NbtCompound();

                        customNbt.put("GunData", DataStorageUtils.toNbt(data));
                        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(customNbt));
                    }

                    player.equipStack(EquipmentSlot.MAINHAND, stack);
                });
            }
            catch (Exception e)
            {}
        });
    }

    static void handlePlayerFormPacket(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        if (!PermissionUtils.arePanelsAllowed(server, player) || !BbsOpManager.canEdit(player, BbsOpDomain.MORPH))
        {
            return;
        }

        ServerCrusherPool.get(player.getUuid()).receive(buf, (bytes, packetByteBuf) ->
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

                ServerNetwork.sendMorphToTracked(player, finalForm);
            });
        });
    }

    static void handleTeleportPlayer(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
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
            player.requestTeleport(x, y, z);

            player.setYaw(yaw);
            player.setHeadYaw(yaw);
            player.setBodyYaw(bodyYaw);
            player.setPitch(pitch);
        });
    }

    static void handleAnimationStateTriggerPacket(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        String string = buf.readString();
        int type = buf.readInt();
        PacketByteBuf newBuf = PacketByteBufs.create();

        newBuf.writeInt(player.getId());
        newBuf.writeString(string);
        newBuf.writeInt(type);

        for (ServerPlayerEntity otherPlayer : PlayerLookup.tracking(player))
        {
            ServerPlayNetworking.send(otherPlayer, ServerNetwork.BufPayload.from(newBuf, ServerNetwork.idFor(ServerNetwork.CLIENT_ANIMATION_STATE_TRIGGER)));
        }

        server.execute(() ->
        {
            /* TODO: State Triggers */
        });
    }

    static void handleSharedFormPacket(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        ServerCrusherPool.get(player.getUuid()).receive(buf, (bytes, packetByteBuf) ->
        {
            UUID playerUuid = packetByteBuf.readUuid();
            MapType data = (MapType) DataStorageUtils.readFromBytes(bytes);

            server.execute(() ->
            {
                ServerPlayerEntity otherPlayer = server.getPlayerManager().getPlayer(playerUuid);

                if (otherPlayer != null)
                {
                    ServerNetwork.sendSharedForm(otherPlayer, data);
                }
            });
        });
    }

    static void handleBlockPickerModePacket(ServerPlayerEntity player, PacketByteBuf buf)
    {
        BlockPickerModes.set(player.getUuid(), BlockPickerMode.fromIndex(buf.readInt()));
    }

    static void handleZoomPacket(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        boolean zoom = buf.readBoolean();
        ItemStack main = player.getMainHandStack();

        if (main.getItem() == BBSMod.GUN_ITEM)
        {
            GunProperties properties = GunProperties.get(main);
            String command = zoom ? properties.cmdZoomOn : properties.cmdZoomOff;

            if (!command.isEmpty())
            {
                server.getCommandManager().parseAndExecute(player.getCommandSource(), command);
            }
        }
    }

    static void handleSetGameModePacket(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        int modeId = buf.readVarInt();
        int flying = buf.isReadable() ? buf.readVarInt() : -1;

        if (!PermissionUtils.arePanelsAllowed(server, player))
        {
            return;
        }

        GameMode mode = GameMode.byIndex(modeId);

        if (mode == null)
        {
            return;
        }

        server.execute(() ->
        {
            if (player.interactionManager.getGameMode() != mode)
            {
                player.changeGameMode(mode);
            }

            if (flying >= 0)
            {
                player.getAbilities().flying = flying == 1 && player.getAbilities().allowFlying;
                player.sendAbilitiesUpdate();
            }
        });
    }

    static void handleApplyFilmPlayerSettings(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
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
}
