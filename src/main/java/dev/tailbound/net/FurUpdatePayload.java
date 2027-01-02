package dev.tailbound.net;

import dev.tailbound.PartOffsets;
import dev.tailbound.PartScales;
import dev.tailbound.PlayerFurData;
import dev.tailbound.Tailbound;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: request a new appearance/parts/colors/transforms for yourself. */
public record FurUpdatePayload(PlayerFurData data) implements CustomPacketPayload {
	public static final Type<FurUpdatePayload> TYPE = new Type<>(Tailbound.id("fur_update"));

	public static final StreamCodec<ByteBuf, FurUpdatePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, p -> p.data().species(),
			ByteBufCodecs.VAR_INT, p -> p.data().parts(),
			ByteBufCodecs.VAR_INT, p -> p.data().primary(),
			ByteBufCodecs.VAR_INT, p -> p.data().secondary(),
			ByteBufCodecs.VAR_INT, p -> p.data().accent(),
			ByteBufCodecs.VAR_INT, p -> p.data().glow(),
			PartOffsets.STREAM_CODEC, p -> p.data().offsets(),
			PartScales.STREAM_CODEC, p -> p.data().scales(),
			(species, parts, primary, secondary, accent, glow, offsets, scales) ->
					new FurUpdatePayload(new PlayerFurData(species, parts, primary, secondary, accent, glow, offsets, scales))
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
