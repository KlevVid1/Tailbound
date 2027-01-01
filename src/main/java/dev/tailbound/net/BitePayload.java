package dev.tailbound.net;

import dev.tailbound.Tailbound;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: "I want to bite the human in front of me". */
public record BitePayload() implements CustomPacketPayload {
	public static final BitePayload INSTANCE = new BitePayload();
	public static final Type<BitePayload> TYPE = new Type<>(Tailbound.id("bite"));
	public static final StreamCodec<io.netty.buffer.ByteBuf, BitePayload> CODEC = StreamCodec.unit(INSTANCE);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
