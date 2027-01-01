package mchorse.bbs_mod.platform;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** The bytes of a packet of the mod, as the game wants them since 1.20.5. */
public record BufPayload(byte[] data, CustomPacketPayload.Type<BufPayload> id) implements CustomPacketPayload
{
    public static CustomPacketPayload.Type<BufPayload> idOf(ResourceLocation identifier)
    {
        return new CustomPacketPayload.Type<>(identifier);
    }

    public static BufPayload from(FriendlyByteBuf buf, CustomPacketPayload.Type<BufPayload> id)
    {
        byte[] bytes = new byte[buf.readableBytes()];

        /* The buffer is copied and not consumed, as the same one is sent to several players */
        buf.getBytes(buf.readerIndex(), bytes);

        return new BufPayload(bytes, id);
    }

    public static StreamCodec<RegistryFriendlyByteBuf, BufPayload> codecOf(CustomPacketPayload.Type<BufPayload> id)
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

    public FriendlyByteBuf asPacketByteBuf()
    {
        FriendlyByteBuf out = PacketByteBufs.create();

        out.writeBytes(this.data);

        return out;
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type()
    {
        return this.id;
    }
}
