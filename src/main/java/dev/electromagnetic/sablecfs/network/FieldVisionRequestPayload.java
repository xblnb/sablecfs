package dev.electromagnetic.sablecfs.network;

import dev.electromagnetic.sablecfs.sablecfs;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** mode: 0 off, 1 B, 2 E, 3 both. A request also acts as the client's refresh ping. */
public record FieldVisionRequestPayload(int mode) implements CustomPacketPayload {
    public static final Type<FieldVisionRequestPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(sablecfs.MOD_ID, "field_vision_request"));
    public static final StreamCodec<ByteBuf, FieldVisionRequestPayload> CODEC = StreamCodec.of(
            FieldVisionRequestPayload::write, FieldVisionRequestPayload::read);

    public FieldVisionRequestPayload {
        if (mode < 0 || mode > 3) {
            throw new IllegalArgumentException("field vision mode must be 0..3");
        }
    }

    public boolean magnetic() {
        return (mode & 1) != 0;
    }

    public boolean electric() {
        return (mode & 2) != 0;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(final ByteBuf buffer, final FieldVisionRequestPayload payload) {
        buffer.writeByte(payload.mode);
    }

    private static FieldVisionRequestPayload read(final ByteBuf buffer) {
        return new FieldVisionRequestPayload(buffer.readUnsignedByte());
    }
}
