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
 * Textures for the protogen mesh.
 *
 * <p>Body faces use the grayscale zone atlas {@code textures/protogen_atlas.png}
 * plus its zone mask {@code protogen_atlas_mask.png}; one tinted atlas is baked
 * per (zone, player color): fur = primary, light fur = secondary, plating =
 * accent, separator indicator = glow.
 *
 * <p>The whole visor uses the single player-painted texture
 * {@code textures/protogen_visor.png} (128x128). Any saturated (non-gray)
 * pixel in it is treated as an LED light: it is removed from the shaded base
 * pass and drawn on a separate full-bright emissive pass tinted with the glow
 * color slot. Everything else in the visor texture is rendered as painted.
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

	/** Chroma threshold (max - min RGB) above which a visor pixel is an LED light. */
	private static final int LIGHT_CHROMA = 28;
	private static final int VISOR_IDLE = 0xFF111111;

	private static final Map<String, RenderType> CACHE = new HashMap<>();
	private static NativeImage baseAtlas;
	private static NativeImage zoneMask;
	private static NativeImage visorSource;
	private static NativeImage visorBase;
	private static boolean loadFailed;

	private ProtogenTextures() {
	}

	/**
	 * @param zone    mesh zone
	 * @param rgb     tint color (for FACE/SIDES it is the glow color used for the LED pixels)
	 * @param overlay false = shaded base pass, true = emissive LED lights pass (visor zones only)
	 */
	public static RenderType renderType(Zone zone, int rgb, boolean overlay) {
		int color = rgb & 0xFFFFFF;
		boolean visor = zone == Zone.FACE || zone == Zone.SIDES;
		String key = visor ? (overlay ? "visor_lights_" + String.format("%06x", color) : "visor_base")
				: zone.name().toLowerCase() + "_" + String.format("%06x", color);
		return CACHE.computeIfAbsent(key, k -> create(zone, color, overlay, key));
	}

	private static RenderType create(Zone zone, int rgb, boolean overlay, String key) {
		ensureLoaded();
		Identifier id = Tailbound.id("dynamic/protogen_" + key);
		if (zone == Zone.FACE || zone == Zone.SIDES) {
			if (visorSource == null) {
				return SpeciesTextures.renderType("fur", rgb);
			}
			if (overlay) {
				register(id, buildVisorLights(rgb), key);
				return RenderTypes.entityTranslucentEmissive(id);
			}
			if (visorBase == null) {
				visorBase = buildVisorBase();
			}
			register(id, copy(visorBase), key);
			return RenderTypes.entityCutout(id);
		}
		if (baseAtlas == null || zoneMask == null) {
			return SpeciesTextures.renderType("fur", rgb);
		}
		register(id, tintZone(zone, rgb), key);
		return RenderTypes.entityCutout(id);
	}

	private static void register(Identifier id, NativeImage image, String key) {
		Minecraft.getInstance().getTextureManager().register(id,
				new DynamicTexture(() -> "tailbound:protogen_" + key, image));
	}

	/** Visor base pass: copy of the painted texture with LED pixels replaced by the idle visor color. */
	private static NativeImage buildVisorBase() {
		int w = visorSource.getWidth();
		int h = visorSource.getHeight();
		NativeImage out = new NativeImage(w, h, false);
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int argb = visorSource.getPixel(x, y);
				int a = (argb >>> 24) & 0xFF;
				if (a == 0) {
					out.setPixel(x, y, 0);
				} else if (isLight(argb)) {
					out.setPixel(x, y, VISOR_IDLE);
				} else {
					out.setPixel(x, y, argb);
				}
			}
		}
		return out;
	}

	/** Emissive lights pass: transparent except LED pixels, recolored to the glow slot color. */
	private static NativeImage buildVisorLights(int rgb) {
		int w = visorSource.getWidth();
		int h = visorSource.getHeight();
		int tr = (rgb >> 16) & 0xFF;
		int tg = (rgb >> 8) & 0xFF;
		int tb = rgb & 0xFF;
		NativeImage out = new NativeImage(w, h, false);
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int argb = visorSource.getPixel(x, y);
				if (((argb >>> 24) & 0xFF) == 0 || !isLight(argb)) {
					out.setPixel(x, y, 0);
					continue;
				}
				int r = (argb >> 16) & 0xFF;
				int g = (argb >> 8) & 0xFF;
				int b = argb & 0xFF;
				int v = Math.max(r, Math.max(g, b));
				int cr = tr * v / 255;
				int cg = tg * v / 255;
				int cb = tb * v / 255;
				out.setPixel(x, y, 0xFF000000 | (cr << 16) | (cg << 8) | cb);
			}
		}
		return out;
	}

	private static boolean isLight(int argb) {
		int r = (argb >> 16) & 0xFF;
		int g = (argb >> 8) & 0xFF;
		int b = argb & 0xFF;
		int max = Math.max(r, Math.max(g, b));
		int min = Math.min(r, Math.min(g, b));
		return max - min > LIGHT_CHROMA;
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

	private static NativeImage copy(NativeImage src) {
		NativeImage out = new NativeImage(src.getWidth(), src.getHeight(), false);
		for (int y = 0; y < src.getHeight(); y++) {
			for (int x = 0; x < src.getWidth(); x++) {
				out.setPixel(x, y, src.getPixel(x, y));
			}
		}
		return out;
	}

	private static void ensureLoaded() {
		if (loadFailed) {
			return;
		}
		if (baseAtlas == null) {
			baseAtlas = loadImage("protogen_atlas.png");
			zoneMask = loadImage("protogen_atlas_mask.png");
		}
		if (visorSource == null) {
			visorSource = loadImage("protogen_visor.png");
		}
		if (baseAtlas == null || zoneMask == null || visorSource == null) {
			loadFailed = true;
			Tailbound.LOGGER.error("Failed to load protogen textures (atlas/mask/visor)");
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
