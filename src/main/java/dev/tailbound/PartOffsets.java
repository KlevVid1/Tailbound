package dev.tailbound;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Per-part translation offsets in model pixels (1/16 block), stored packed:
 * 6 bits per axis (x, y, z) for each part
 * (horns, snout, tail, wings, ears, visor). Vanilla ModelPart axes: +x left, +y down, +z back.
 * The {@code ears} and {@code visor} fields are optional in saved data so older worlds load with a zero offset.
 */
public record PartOffsets(int horns, int snout, int tail, int wings, int ears, int visor) {
	public static final int LIMIT = 20;
	/** Each axis is packed as (value + 32), so zero offset is NOT the raw integer 0. */
	private static final int ZERO_PACKED = pack(0, 0, 0);
	public static final PartOffsets ZERO = new PartOffsets(ZERO_PACKED, ZERO_PACKED, ZERO_PACKED, ZERO_PACKED, ZERO_PACKED, ZERO_PACKED);

	public static final Codec<PartOffsets> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.fieldOf("horns").forGetter(PartOffsets::horns),
			Codec.INT.fieldOf("snout").forGetter(PartOffsets::snout),
			Codec.INT.fieldOf("tail").forGetter(PartOffsets::tail),
			Codec.INT.fieldOf("wings").forGetter(PartOffsets::wings),
			Codec.INT.optionalFieldOf("ears", ZERO_PACKED).forGetter(PartOffsets::ears),
			Codec.INT.optionalFieldOf("visor", ZERO_PACKED).forGetter(PartOffsets::visor)
	).apply(instance, PartOffsets::new));

	public static final StreamCodec<ByteBuf, PartOffsets> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, PartOffsets::horns,
			ByteBufCodecs.VAR_INT, PartOffsets::snout,
			ByteBufCodecs.VAR_INT, PartOffsets::tail,
			ByteBufCodecs.VAR_INT, PartOffsets::wings,
			ByteBufCodecs.VAR_INT, PartOffsets::ears,
			ByteBufCodecs.VAR_INT, PartOffsets::visor,
			PartOffsets::new
	);

	private static int pack(int x, int y, int z) {
		return ((x + 32) & 0x3F) | (((y + 32) & 0x3F) << 6) | (((z + 32) & 0x3F) << 12);
	}

	private static int axis(int packed, int axis) {
		int v = ((packed >> (axis * 6)) & 0x3F) - 32;
		// values outside the legal range are corrupt/legacy zero-packed data -> treat as 0
		return (v < -LIMIT || v > LIMIT) ? 0 : v;
	}

	private int packed(int partIndex) {
		return switch (partIndex) {
			case 0 -> horns;
			case 1 -> snout;
			case 2 -> tail;
			case 3 -> wings;
			case 4 -> ears;
			default -> visor;
		};
	}

	public int x(Species.Part part) {
		return axis(packed(part.ordinal()), 0);
	}

	public int y(Species.Part part) {
		return axis(packed(part.ordinal()), 1);
	}

	public int z(Species.Part part) {
		return axis(packed(part.ordinal()), 2);
	}

	private static int clamp(int v) {
		return Math.max(-LIMIT, Math.min(LIMIT, v));
	}

	public PartOffsets move(Species.Part part, int dx, int dy, int dz) {
		int x = clamp(x(part) + dx);
		int y = clamp(y(part) + dy);
		int z = clamp(z(part) + dz);
		return withPacked(part.ordinal(), pack(x, y, z));
	}

	public PartOffsets reset(Species.Part part) {
		return withPacked(part.ordinal(), ZERO_PACKED);
	}

	public PartOffsets resetAll() {
		return ZERO;
	}

	private PartOffsets withPacked(int partIndex, int packed) {
		return switch (partIndex) {
			case 0 -> new PartOffsets(packed, snout, tail, wings, ears, visor);
			case 1 -> new PartOffsets(horns, packed, tail, wings, ears, visor);
			case 2 -> new PartOffsets(horns, snout, packed, wings, ears, visor);
			case 3 -> new PartOffsets(horns, snout, tail, packed, ears, visor);
			case 4 -> new PartOffsets(horns, snout, tail, wings, packed, visor);
			default -> new PartOffsets(horns, snout, tail, wings, ears, packed);
		};
	}

	/** Clamps all axes to +/-LIMIT (protects against arbitrary network input). */
	public PartOffsets sanitized() {
		int h = pack(clamp(axis(horns, 0)), clamp(axis(horns, 1)), clamp(axis(horns, 2)));
		int s = pack(clamp(axis(snout, 0)), clamp(axis(snout, 1)), clamp(axis(snout, 2)));
		int t = pack(clamp(axis(tail, 0)), clamp(axis(tail, 1)), clamp(axis(tail, 2)));
		int w = pack(clamp(axis(wings, 0)), clamp(axis(wings, 1)), clamp(axis(wings, 2)));
		int e = pack(clamp(axis(ears, 0)), clamp(axis(ears, 1)), clamp(axis(ears, 2)));
		int v = pack(clamp(axis(visor, 0)), clamp(axis(visor, 1)), clamp(axis(visor, 2)));
		return new PartOffsets(h, s, t, w, e, v);
	}
}
