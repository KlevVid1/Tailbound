package dev.tailbound;

import java.util.List;

/** Species registry. Dragon, fox and protogen are playable furry species; human is the default. */
public enum Species {
	UNCHOSEN("none", false, false, 0, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF),
	HUMAN("human", false, false, 0x000000, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF),
	DRAGON("dragon", true, true, 0b1111, 0x8A3B5C, 0xD9C08B, 0xE0662B, 0xFFFFFF),
	FOX("fox", true, true, Part.EARS.bit() | Part.SNOUT.bit() | Part.TAIL.bit(),
			0xD96A2B, 0xF2E3C6, 0x3A2418, 0xFFFFFF),
	PROTOGEN("protogen", true, false, Part.VISOR.bit() | Part.TAIL.bit(),
			0x3F6FB5, 0xDCE9F7, 0x2A2E3A, 0x38D6FF);

	public enum Part {
		HORNS("horns", 1),
		SNOUT("snout", 2),
		TAIL("tail", 4),
		WINGS("wings", 8),
		EARS("ears", 16),
		VISOR("visor", 32);

		private final String id;
		private final int bit;

		Part(String id, int bit) {
			this.id = id;
			this.bit = bit;
		}

		public String id() {
			return id;
		}

		public int bit() {
			return bit;
		}

		public static Part byId(String id) {
			for (Part p : values()) {
				if (p.id.equals(id)) {
					return p;
				}
			}
			return null;
		}
	}

	public enum ColorSlot {
		PRIMARY("primary"),
		SECONDARY("secondary"),
		ACCENT("accent"),
		GLOW("glow");

		private final String id;

		ColorSlot(String id) {
			this.id = id;
		}

		public String id() {
			return id;
		}

		public static ColorSlot byId(String id) {
			for (ColorSlot s : values()) {
				if (s.id.equals(id)) {
					return s;
				}
			}
			return null;
		}
	}

	/** Color slots used by a species: three for the old species, four for the protogen. */
	public List<ColorSlot> colorSlots() {
		return this == PROTOGEN ? List.of(ColorSlot.PRIMARY, ColorSlot.SECONDARY, ColorSlot.ACCENT, ColorSlot.GLOW)
				: List.of(ColorSlot.PRIMARY, ColorSlot.SECONDARY, ColorSlot.ACCENT);
	}

	/** Preset palettes cycled by the GUI (primary, secondary, accent). */
	public static final int[][] DRAGON_PALETTES = {
			{0x8A3B5C, 0xD9C08B, 0xE0662B}, // crimson
			{0x2F6B4F, 0xE3D6A8, 0x9BD14A}, // emerald
			{0x2E5E8C, 0xE8F1F8, 0x6FD3E8}, // frost
			{0x2B2730, 0x8E7CC3, 0xD14A4A}, // obsidian
			{0x6B5A2E, 0xC9B37A, 0x7FA34B}  // swamp
	};

	/** Master swatch palette for the paint section of the menu (24 colors). */
	public static final int[] PALETTE = {
			0x2B1B17, 0x5A3825, 0x8B5A2B, 0xD9A066, 0xF2D0A4, 0xFFFFFF,
			0x9AA0A6, 0x4D4D4D, 0x1B1B1F, 0xFF4D4D, 0xE0662B, 0xFFB347,
			0xFFE066, 0x9BD14A, 0x2F6B4F, 0x2DD4BF, 0x6FD3E8, 0x2E5E8C,
			0x3B3B98, 0x8E7CC3, 0xB05CC9, 0xFF7EB6, 0x8A3B5C, 0x6B5A2E
	};

	private final String id;
	private final boolean furry;
	private final boolean predator;
	private final int defaultParts;
	private final int defaultPrimary;
	private final int defaultSecondary;
	private final int defaultAccent;
	private final int defaultGlow;

	Species(String id, boolean furry, boolean predator, int defaultParts, int defaultPrimary, int defaultSecondary, int defaultAccent, int defaultGlow) {
		this.id = id;
		this.furry = furry;
		this.predator = predator;
		this.defaultParts = defaultParts;
		this.defaultPrimary = defaultPrimary;
		this.defaultSecondary = defaultSecondary;
		this.defaultAccent = defaultAccent;
		this.defaultGlow = defaultGlow;
	}

	public String id() {
		return id;
	}

	public boolean furry() {
		return furry;
	}

	/** Predators can bite animals for food and get a small hunger bonus when biting humans. */
	public boolean predator() {
		return predator;
	}

	public int defaultParts() {
		return defaultParts;
	}

	public int defaultPrimary() {
		return defaultPrimary;
	}

	public int defaultSecondary() {
		return defaultSecondary;
	}

	public int defaultAccent() {
		return defaultAccent;
	}

	public int defaultGlow() {
		return defaultGlow;
	}

	/** Bit mask of parts this species is allowed to wear. */
	public int allowedParts() {
		return defaultParts;
	}

	public boolean hasPart(Part part) {
		return (defaultParts & part.bit()) != 0;
	}

	/** Parts available to this species, in the order shown in the editor. */
	public List<Part> parts() {
		return switch (this) {
			case DRAGON -> List.of(Part.HORNS, Part.SNOUT, Part.TAIL, Part.WINGS);
			case FOX -> List.of(Part.EARS, Part.SNOUT, Part.TAIL);
			case PROTOGEN -> List.of(Part.VISOR, Part.TAIL);
			default -> List.of();
		};
	}

	/** Species shown as cards on the selection screen, in display order. */
	public static Species[] selectable() {
		return new Species[]{DRAGON, FOX, PROTOGEN, HUMAN};
	}

	public static Species byIdOrNull(String id) {
		if (id == null) {
			return null;
		}
		for (Species s : values()) {
			if (s.id.equals(id)) {
				return s;
			}
		}
		return null;
	}

	public static Species byId(String id) {
		Species s = byIdOrNull(id);
		return s == null ? UNCHOSEN : s;
	}

	public static boolean isChosen(String id) {
		return !UNCHOSEN.id.equals(id);
	}
}
