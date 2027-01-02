package dev.tailbound;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Per-part scale in percent (50..250, step 5) for the player parts
 * (horns, snout, tail, wings, ears, visor).
 * Packed as 6 bits per axis, where the stored unit is 5 percent (10..50).
 * The {@code ears} and {@code visor} fields are optional in saved data so older worlds load at 100%.
 */
public record PartScales(int horns, int snout, int tail, int wings, int ears, int visor) {
	public static final int MIN_PERCENT = 50;
	public static final int MAX_PERCENT = 250;
	public static final int STEP_PERCENT = 5;
	private static final int DEFAULT_UNITS = 20; // 20 * 5% = 100%
	private static final int DEFAULT_PACKED = pack(DEFAULT_UNITS, DEFAULT_UNITS, DEFAULT_UNITS);

	public static final PartScales ONE = new PartScales(
			DEFAULT_PACKED, DEFAULT_PACKED, DEFAULT_PACKED, DEFAULT_PACKED, DEFAULT_PACKED, DEFAULT_PACKED);

	public static final Codec<PartScales> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.fieldOf("horns").forGetter(PartScales::horns),
			Codec.INT.fieldOf("snout").forGetter(PartScales::snout),
			Codec.INT.fieldOf("tail").forGetter(PartScales::tail),
			Codec.INT.fieldOf("wings").forGetter(PartScales::wings),
			Codec.INT.optionalFieldOf("ears", DEFAULT_PACKED).forGetter(PartScales::ears),
			Codec.INT.optionalFieldOf("visor", DEFAULT_PACKED).forGetter(PartScales::visor)
	).apply(instance, PartScales::new));

	public static final StreamCodec<ByteBuf, PartScales> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, PartScales::horns,
			ByteBufCodecs.VAR_INT, PartScales::snout,
			ByteBufCodecs.VAR_INT, PartScales::tail,
			ByteBufCodecs.VAR_INT, PartScales::wings,
			ByteBufCodecs.VAR_INT, PartScales::ears,
			ByteBufCodecs.VAR_INT, PartScales::visor,
			PartScales::new
	);

	private static int pack(int x, int y, int z) {
		return (x & 0x3F) | ((y & 0x3F) << 6) | ((z & 0x3F) << 12);
	}

	private static int units(int packed, int axis) {
		return (packed >> (axis * 6)) & 0x3F;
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

	private static int clampPercent(int percent) {
		int stepped = Math.round(percent / (float) STEP_PERCENT) * STEP_PERCENT;
		return Math.max(MIN_PERCENT, Math.min(MAX_PERCENT, stepped));
	}

	private static int unitsForPercent(int percent) {
		return clampPercent(percent) / STEP_PERCENT;
	}

	/** Scale percent for the given part (0=horns, 1=snout, 2=tail, 3=wings, 4=ears, 5=visor) and axis (0=x, 1=y, 2=z). */
	public int percent(Species.Part part, int axis) {
		int u = units(packed(part.ordinal()), axis);
		int p = u * STEP_PERCENT;
		return Math.max(MIN_PERCENT, Math.min(MAX_PERCENT, p));
	}

	public float factor(Species.Part part, int axis) {
		return percent(part, axis) / 100.0F;
	}

	public PartScales set(Species.Part part, int axis, int percent) {
		int packedPart = packed(part.ordinal());
		int u0 = units(packedPart, 0);
		int u1 = units(packedPart, 1);
		int u2 = units(packedPart, 2);
		int u = unitsForPercent(percent);
		switch (axis) {
			case 0 -> u0 = u;
			case 1 -> u1 = u;
			default -> u2 = u;
		}
		return withPacked(part.ordinal(), pack(u0, u1, u2));
	}

	public PartScales reset(Species.Part part) {
		return withPacked(part.ordinal(), DEFAULT_PACKED);
	}

	public PartScales resetAll() {
		return ONE;
	}

	private PartScales withPacked(int partIndex, int packed) {
		return switch (partIndex) {
			case 0 -> new PartScales(packed, snout, tail, wings, ears, visor);
			case 1 -> new PartScales(horns, packed, tail, wings, ears, visor);
			case 2 -> new PartScales(horns, snout, packed, wings, ears, visor);
			case 3 -> new PartScales(horns, snout, tail, packed, ears, visor);
			case 4 -> new PartScales(horns, snout, tail, wings, packed, visor);
			default -> new PartScales(horns, snout, tail, wings, ears, packed);
		};
	}

	public PartScales sanitized() {
		PartScales result = this;
		for (Species.Part part : Species.Part.values()) {
			for (int axis = 0; axis < 3; axis++) {
				result = result.set(part, axis, result.percent(part, axis));
			}
		}
		return result;
	}
}
