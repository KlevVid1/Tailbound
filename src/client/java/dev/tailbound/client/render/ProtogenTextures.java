package dev.tailbound.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import dev.tailbound.Tailbound;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Textures for the protogen glTF mesh. The base atlas
 * ({@code textures/protogen_atlas.png}) is painted in grayscale zone shades;
 * a mask atlas ({@code protogen_atlas_mask.png}, R = zone id * 40) says which
 * zone each pixel belongs to. At runtime we bake one tinted atlas per
 * (zone, player color): fur uses the primary color, light fur the secondary,
 * plating the accent, indicator glow the glow color. The LED face is separate:
 * {@code protogen_face.png} / {@code protogen_face_angry.png} are used untinted
 * (user paintable).
 */
public final class ProtogenTextures {

	public enum Zone {
		FUR(0), LIGHT(1), PLATE(2), GLOW(3), FACE(4), SIDES(5);

		public final int id;

		Zone(int id) {
			this.id = id;
		}

		public static Zone byName(String name) {
			return switch (name) {
				case "light" -> LIGHT;
				case "plate" -> PLATE;
				case "glow" -> GLOW;
				case "face" -> FACE;
				case "sides" -> SIDES;
				default -> FUR;
			};
		}
	}

	private static final Map<String, RenderType> CACHE = new HashMap<>();
	private static NativeImage baseAtlas;
	private static NativeImage zoneMask;
	private static boolean loadFailed;

	private ProtogenTextures() {
	}

	public static RenderType renderType(Zone zone, int rgb, boolean angry) {
		String key = zone.name() + "_" + String.format("%06x", rgb & 0xFFFFFF)
				+ (zone == Zone.FACE && angry ? "_angry" : "");
		return CACHE.computeIfAbsent(key, k -> create(zone, rgb & 0xFFFFFF, angry));
	}

	private static RenderType create(Zone zone, int rgb, boolean angry) {
		ensureLoaded();
		if (baseAtlas == null || zoneMask == null) {
			return SpeciesTextures.renderType("fur", rgb);
		}
		String key = zone.name().toLowerCase() + "_" + String.format("%06x", rgb)
				+ (zone == Zone.FACE && angry ? "_angry" : "");
		Identifier id = Tailbound.id("dynamic/protogen_" + key);
		NativeImage image;
		RenderType type;
		if (zone == Zone.FACE) {
			NativeImage src = loadImage(angry ? "protogen_visor_angry.png" : "protogen_visor.png");
			image = src != null ? src : copyGray(baseAtlas);
			type = RenderTypes.entityTranslucentEmissive(id);
		} else if (zone == Zone.SIDES) {
			// Sides share the single 128x128 visor texture (own cells), untinted.
			NativeImage src = loadImage("protogen_visor.png");
			image = src != null ? src : copyGray(baseAtlas);
			type = RenderTypes.entityCutout(id);
		} else {
			image = tintZone(zone, rgb);
			type = RenderTypes.entityCutout(id);
		}
		Minecraft.getInstance().getTextureManager().register(id,
				new DynamicTexture(() -> "tailbound:protogen_" + key, image));
		return type;
	}

	private static NativeImage tintZone(Zone zone, int rgb) {
		int w = baseAtlas.getWidth();
		int h = baseAtlas.getHeight();
		int tr = (rgb >> 16) & 0xFF;
		int tg = (rgb >> 8) & 0xFF;
		int tb = rgb & 0xFF;
		NativeImage out = new NativeImage(w, h, false);
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int zoneId = Math.round(((zoneMask.getPixel(x, y) >> 16) & 0xFF) / 40.0F);
				if (zoneId != zone.id) {
					out.setPixel(x, y, 0);
					continue;
				}
				int gray = (baseAtlas.getPixel(x, y) >> 16) & 0xFF;
				int cr = gray * tr / 255;
				int cg = gray * tg / 255;
				int cb = gray * tb / 255;
				out.setPixel(x, y, 0xFF000000 | (cr << 16) | (cg << 8) | cb);
			}
		}
		return out;
	}

	private static NativeImage copyGray(NativeImage src) {
		NativeImage out = new NativeImage(src.getWidth(), src.getHeight(), false);
		for (int y = 0; y < src.getHeight(); y++) {
			for (int x = 0; x < src.getWidth(); x++) {
				int argb = src.getPixel(x, y);
				out.setPixel(x, y, argb);
			}
		}
		return out;
	}

	private static void ensureLoaded() {
		if (baseAtlas != null || loadFailed) {
			return;
		}
		baseAtlas = loadImage("protogen_atlas.png");
		zoneMask = loadImage("protogen_atlas_mask.png");
		if (baseAtlas == null || zoneMask == null) {
			loadFailed = true;
			Tailbound.LOGGER.error("Failed to load protogen atlas/mask textures");
		}
	}

	private static NativeImage loadImage(String name) {
		try (InputStream in = ProtogenTextures.class.getResourceAsStream("/assets/tailbound/textures/" + name)) {
			if (in == null) {
				Tailbound.LOGGER.error("Missing protogen texture {}", name);
				return null;
			}
			return NativeImage.read(in);
		} catch (Exception e) {
			Tailbound.LOGGER.error("Failed to load protogen texture {}", name, e);
			return null;
		}
	}
}
