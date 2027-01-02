package dev.tailbound;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Per-player Tailbound appearance data. {@code parts} is a bit mask of enabled
 * accessory groups (see {@link Species.Part}); colors are 0xRRGGBB; offsets and
 * scales store the per-part transforms chosen in the preview editor.
 * {@code glow} is an optional legacy fourth color kept for save compatibility
 * (older saves default to white; no current species renders it).
 */
public record PlayerFurData(String species, int parts, int primary, int secondary, int accent, int glow,
                            PartOffsets offsets, PartScales scales) {
	public static final int COLOR_MASK = 0xFFFFFF;
	public static final int DEFAULT_GLOW = 0xFFFFFF;
	public static final PlayerFurData DEFAULT = new PlayerFurData("none", 0, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF,
			DEFAULT_GLOW, PartOffsets.ZERO, PartScales.ONE);

	public static final Codec<PlayerFurData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("species").forGetter(PlayerFurData::species),
			Codec.INT.fieldOf("parts").forGetter(PlayerFurData::parts),
			Codec.INT.fieldOf("primary").forGetter(PlayerFurData::primary),
			Codec.INT.fieldOf("secondary").forGetter(PlayerFurData::secondary),
			Codec.INT.fieldOf("accent").forGetter(PlayerFurData::accent),
			Codec.INT.optionalFieldOf("glow", DEFAULT_GLOW).forGetter(PlayerFurData::glow),
			PartOffsets.CODEC.optionalFieldOf("offsets", PartOffsets.ZERO).forGetter(PlayerFurData::offsets),
			PartScales.CODEC.optionalFieldOf("scales", PartScales.ONE).forGetter(PlayerFurData::scales)
	).apply(instance, PlayerFurData::new));

	public static final StreamCodec<ByteBuf, PlayerFurData> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, PlayerFurData::species,
			ByteBufCodecs.VAR_INT, PlayerFurData::parts,
			ByteBufCodecs.VAR_INT, PlayerFurData::primary,
			ByteBufCodecs.VAR_INT, PlayerFurData::secondary,
			ByteBufCodecs.VAR_INT, PlayerFurData::accent,
			ByteBufCodecs.VAR_INT, PlayerFurData::glow,
			PartOffsets.STREAM_CODEC, PlayerFurData::offsets,
			PartScales.STREAM_CODEC, PlayerFurData::scales,
			PlayerFurData::new
	);

	public boolean hasPart(Species.Part part) {
		return (parts & part.bit()) != 0;
	}

	public boolean isFurry() {
		Species s = Species.byIdOrNull(species);
		return s != null && s.furry();
	}

	/** Clamps arbitrary input (network/commands) to something legal. */
	public PlayerFurData sanitized() {
		Species s = Species.byIdOrNull(species);
		if (s == null) {
			return DEFAULT;
		}
		int cleanParts = parts & s.allowedParts();
		return new PlayerFurData(s.id(), cleanParts,
				primary & COLOR_MASK, secondary & COLOR_MASK, accent & COLOR_MASK, glow & COLOR_MASK,
				offsets == null ? PartOffsets.ZERO : offsets.sanitized(),
				scales == null ? PartScales.ONE : scales.sanitized());
	}

	public PlayerFurData withSpecies(Species s) {
		return new PlayerFurData(s.id(), s.defaultParts(), s.defaultPrimary(), s.defaultSecondary(),
				s.defaultAccent(), s.defaultGlow(), PartOffsets.ZERO, PartScales.ONE);
	}

	public PlayerFurData withPart(Species.Part part, boolean on) {
		int mask = on ? (parts | part.bit()) : (parts & ~part.bit());
		return new PlayerFurData(species, mask, primary, secondary, accent, glow, offsets, scales);
	}

	public PlayerFurData withColor(Species.ColorSlot slot, int rgb) {
		int c = rgb & COLOR_MASK;
		return switch (slot) {
			case PRIMARY -> new PlayerFurData(species, parts, c, secondary, accent, glow, offsets, scales);
			case SECONDARY -> new PlayerFurData(species, parts, primary, c, accent, glow, offsets, scales);
			case ACCENT -> new PlayerFurData(species, parts, primary, secondary, c, glow, offsets, scales);
			case GLOW -> new PlayerFurData(species, parts, primary, secondary, accent, c, offsets, scales);
		};
	}

	public PlayerFurData withOffsets(PartOffsets newOffsets) {
		return new PlayerFurData(species, parts, primary, secondary, accent, glow, newOffsets, scales);
	}

	public PlayerFurData withScales(PartScales newScales) {
		return new PlayerFurData(species, parts, primary, secondary, accent, glow, offsets, newScales);
	}
}
