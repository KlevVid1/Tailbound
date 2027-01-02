package dev.tailbound.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.tailbound.PlayerFurData;
import dev.tailbound.Species;
import dev.tailbound.net.FurUpdatePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Skyrim-style species screen: species list + description/perks, live character
 * preview with part toggles, and a paint section with a swatch palette.
 *
 * Hit-testing is computed directly from the same layout math used for drawing,
 * so clicks never depend on render-phase data.
 */
public class FurScreen extends Screen {
	private static final int BG = 0xFF0D0A14;
	private static final int PANEL = 0xF01A1426;
	private static final int PANEL_HOVER = 0xFF261D38;
	private static final int PANEL_SELECTED = 0xFF33253F;
	private static final int BORDER = 0xFF3B2D4F;
	private static final int ACCENT = 0xFFE0A85C;
	private static final int TEXT = 0xFFF2ECF8;
	private static final int MUTED = 0xFF9A90AC;
	private static final int GOOD = 0xFF7FD68A;
	private static final int BAD = 0xFFE06C6C;
	private static final int GAP = 8;
	private static final int MARGIN = 8;
	private static final int MAIN_TOP = 32;

	private PlayerFurData draft;
	private Species pendingSpecies;
	private int activeSlot = 0;

	// preview camera + part dragging
	private static final int TOOL_MOVE = 0;
	private static final int TOOL_SCALE = 1;
	/** Vertical offset of the preview model inside the preview box (shared by renderer and gizmo projection). */
	private static final float PREVIEW_Y_OFFSET = 0.30F;

	private float previewYaw = 24.0F;
	private float previewPitch = 6.0F;
	private float previewZoom = 1.0F;
	private int tool = TOOL_MOVE;
	private int dragMode = 0; // 0 none, 1 rotate, 2 free move, 3 axis move, 4 axis scale
	private int dragAxis = -1;
	private double dragDirX;
	private double dragDirY;
	private double dragModelPerPx;
	private double dragAccum;
	private int dragStartPercent = 100;
	private int dragLastPercent = 100;
	private double lastDragX;
	private double lastDragY;
	private double dragAccumX;
	private double dragAccumY;
	private Species.Part selectedPart;

	public FurScreen(PlayerFurData data) {
		super(Component.translatable("tailbound.screen.title"));
		this.draft = data.sanitized();
	}

	// ------------------------------------------------------------------ layout

	private record Layout(int w, int h, boolean compact, int leftX, int leftW, int centerX, int centerW,
	                      int rightX, int rightW, int mainTop, int mainH, int paintX, int paintW,
	                      int paintTop, int paintH) {
	}

	private Layout layout() {
		int w = this.width;
		int h = this.height;
		boolean compact = h < 360;
		int paintH = compact ? 76 : Math.min(104, Math.max(96, h / 5));
		int mainBottom = h - paintH - MARGIN * 2;
		int mainH = mainBottom - MAIN_TOP;
		int leftW = Math.max(146, (int) (w * 0.25));
		int rightW = Math.max(184, (int) (w * 0.31));
		int centerW = w - MARGIN * 2 - leftW - rightW - GAP * 2;
		int leftX = MARGIN;
		int centerX = leftX + leftW + GAP;
		int rightX = centerX + centerW + GAP;
		int paintTop = mainBottom + MARGIN;
		return new Layout(w, h, compact, leftX, leftW, centerX, centerW, rightX, rightW,
				MAIN_TOP, mainH, MARGIN, w - MARGIN * 2, paintTop, paintH);
	}

	private static int cardTop(Layout l) {
		return l.mainTop + (l.compact ? 18 : 22);
	}

	private static int cardStep(Layout l) {
		// Reserve room for every species card plus the footer (confirm button, hint, coming-soon list).
		int topOffset = l.compact ? 18 : 22;
		int reserved = l.compact ? 40 : 89;
		int avail = l.mainH - topOffset - reserved;
		int max = l.compact ? 36 : 44;
		return Math.max(18, Math.min(max, avail / Species.selectable().length));
	}

	private static int cardHeight(Layout l) {
		int max = l.compact ? 32 : 40;
		return Math.max(14, Math.min(max, cardStep(l) - 4));
	}

	private static int[] speciesCard(Layout l, int index) {
		return new int[]{l.leftX + 6, cardTop(l) + index * cardStep(l), l.leftW - 12, cardHeight(l)};
	}

	private static int[] confirmButton(Layout l) {
		return new int[]{l.leftX + 6, cardTop(l) + Species.selectable().length * cardStep(l) + 4,
				l.leftW - 12, l.compact ? 18 : 20};
	}

	private static int[] partChip(Layout l, int index, int count) {
		int chipGap = 4;
		int chipW = (l.centerW - 8 - chipGap * (count - 1)) / count;
		int chipH = l.compact ? 16 : 18;
		return new int[]{l.centerX + 4 + index * (chipW + chipGap), l.mainTop + l.mainH - 2 - chipH, chipW, chipH};
	}

	private static int paintTabWidth(Layout l) {
		return Math.min(154, Math.max(l.compact ? 104 : 122, (int) (l.paintW * 0.24)));
	}

	private static int paintTabStep(Layout l, int count) {
		if (count <= 3) {
			return l.compact ? 19 : 21;
		}
		// Four slots (protogen) need a tighter column to fit the compact paint panel.
		return l.compact ? 14 : 18;
	}

	private static int paintTabHeight(Layout l, int count) {
		if (count <= 3) {
			return l.compact ? 17 : 19;
		}
		return l.compact ? 13 : 16;
	}

	private static int[] paintTab(Layout l, int index, int count) {
		int top = l.paintTop + (l.compact ? 18 : 20);
		return new int[]{l.paintX + 8, top + index * paintTabStep(l, count), paintTabWidth(l),
				paintTabHeight(l, count)};
	}

	private static int slotColor(PlayerFurData data, Species.ColorSlot slot) {
		return switch (slot) {
			case PRIMARY -> data.primary();
			case SECONDARY -> data.secondary();
			case ACCENT -> data.accent();
			case GLOW -> data.glow();
		};
	}

	private static int cellSize(Layout l) {
		return l.compact ? 16 : 18;
	}

	private static int cellGap(Layout l) {
		return l.compact ? 2 : 3;
	}

	private static int gridX(Layout l) {
		return l.paintX + 8 + paintTabWidth(l) + 14;
	}

	private static int paletteCols(Layout l) {
		int avail = l.paintX + l.paintW - 8 - gridX(l);
		return Math.min(12, Math.max(4, (avail + cellGap(l)) / (cellSize(l) + cellGap(l))));
	}

	private static int[] paletteCell(Layout l, int index) {
		int cell = cellSize(l);
		int gap = cellGap(l);
		int cols = paletteCols(l);
		int rows = (Species.PALETTE.length + cols - 1) / cols;
		int top = l.paintTop + (l.compact ? 18 : 20);
		int gridY = top + Math.max(0, (l.paintH - (l.compact ? 22 : 26) - rows * (cell + gap)) / 2);
		return new int[]{gridX(l) + (index % cols) * (cell + gap), gridY + (index / cols) * (cell + gap), cell, cell};
	}

	private static int[] previewRect(Layout l) {
		int prevH = l.mainH - (l.compact ? 26 : 32);
		return new int[]{l.centerX + 4, l.mainTop + 4, l.centerW - 8, prevH - 8};
	}

	private static int previewBaseScale(Layout l) {
		int[] r = previewRect(l);
		return Math.max(24, (int) (r[3] * 0.34F));
	}

	/** Currently selected (and enabled) part; falls back to the first enabled one. */
	private Species.Part effectiveSelectedPart() {
		if (!chosen()) {
			return null;
		}
		Species sp = actualSpecies();
		if (selectedPart != null && sp.hasPart(selectedPart) && draft.hasPart(selectedPart)) {
			return selectedPart;
		}
		for (Species.Part p : sp.parts()) {
			if (draft.hasPart(p)) {
				selectedPart = p;
				return p;
			}
		}
		return null;
	}

	/** One axis handle in screen space. */
	private record Handle(float ax, float ay, float tx, float ty, float dirX, float dirY, float factor, int color) {
	}

	private static int[] toolButton(Layout l, int index) {
		int[] pr = previewRect(l);
		int bw = l.compact ? 40 : 54;
		int gap = 4;
		int x = pr[0] + pr[2] - 5 - (2 * bw + gap) + index * (bw + gap);
		return new int[]{x, pr[1] + 5, bw, 15};
	}

	/** Anchor of the selected part in vanilla model pixels (root at neck, +y down, +z back). */
	private static float[] anchorModel(Species species, Species.Part part, PlayerFurData data) {
		float ox = data.offsets().x(part);
		float oy = data.offsets().y(part);
		float oz = data.offsets().z(part);
		if (species == Species.FOX) {
			return switch (part) {
				case EARS -> new float[]{ox, -12.5F + oy, 0.5F + oz};
				case SNOUT -> new float[]{ox, -3.6F + oy, -5.4F + oz};
				case TAIL -> new float[]{ox, 15.0F + oy, 11.0F + oz};
				default -> new float[]{ox, 2.0F + oy, 3.0F + oz};
			};
		}
		if (species == Species.PROTOGEN) {
			return switch (part) {
				case VISOR -> new float[]{ox, -4.8F + oy, -5.5F + oz};
				case TAIL -> new float[]{ox, 15.5F + oy, 12.0F + oz};
				default -> new float[]{ox, 2.0F + oy, 3.0F + oz};
			};
		}
		return switch (part) {
			case HORNS -> new float[]{ox, -12.0F + oy, 1.5F + oz};
			case SNOUT -> new float[]{ox, -3.7F + oy, -5.2F + oz};
			case TAIL -> new float[]{ox, 15.0F + oy, 10.0F + oz};
			default -> new float[]{ox, 2.0F + oy, 3.0F + oz};
		};
	}

	/** Projects a model-space point to screen coordinates using the preview camera. */
	private float[] projectModelPoint(Layout l, float modelX, float modelYDown, float modelZ) {
		float bx = modelX / 16.0F;
		float by = (24.0F - modelYDown) / 16.0F;
		float bz = modelZ / 16.0F;
		float centerY = 0.9F + PREVIEW_Y_OFFSET;
		float qx = bx;
		float qy = by - centerY;
		float qz = bz;
		float yaw = (float) Math.toRadians(previewYaw);
		float rx = qx * (float) Math.cos(yaw) - qz * (float) Math.sin(yaw);
		float rz = qx * (float) Math.sin(yaw) + qz * (float) Math.cos(yaw);
		float pitch = (float) Math.toRadians(previewPitch);
		float up = qy * (float) Math.cos(pitch) + rz * (float) Math.sin(pitch);
		int[] rect = previewRect(l);
		float cx = rect[0] + rect[2] / 2.0F;
		float cy = rect[1] + rect[3] / 2.0F;
		float scale = previewBaseScale(l) * previewZoom;
		return new float[]{cx + rx * scale, cy - up * scale};
	}

	private List<Handle> computeHandles(Layout l) {
		Species.Part part = effectiveSelectedPart();
		if (part == null || !chosen() || !actualSpecies().furry()) {
			return List.of();
		}
		float[] a = anchorModel(actualSpecies(), part, draft);
		float[] p0 = projectModelPoint(l, a[0], a[1], a[2]);
		float scale = previewBaseScale(l) * previewZoom;
		float len = tool == TOOL_MOVE ? 34.0F : 30.0F;
		float[][] axes = {{1.0F, 0.0F, 0.0F}, {0.0F, 1.0F, 0.0F}, {0.0F, 0.0F, 1.0F}};
		float[][] fallback = {{1.0F, 0.0F}, {0.0F, 1.0F}, {0.62F, 0.78F}};
		int[] colors = {0xFFE05A5A, 0xFF5AD67A, 0xFF5A8CE0};
		List<Handle> handles = new ArrayList<>();
		for (int i = 0; i < 3; i++) {
			float[] p1 = projectModelPoint(l,
					a[0] + axes[i][0] * 8.0F, a[1] + axes[i][1] * 8.0F, a[2] + axes[i][2] * 8.0F);
			float dx = p1[0] - p0[0];
			float dy = p1[1] - p0[1];
			float lenPx = (float) Math.sqrt(dx * dx + dy * dy);
			float factor = Mth.clamp(lenPx / Math.max(1.0F, 0.5F * scale), 0.25F, 1.0F);
			float dirX;
			float dirY;
			if (lenPx < 6.0F) {
				dirX = fallback[i][0];
				dirY = fallback[i][1];
			} else {
				dirX = dx / lenPx;
				dirY = dy / lenPx;
			}
			handles.add(new Handle(p0[0], p0[1], p0[0] + dirX * len, p0[1] + dirY * len,
					dirX, dirY, factor, colors[i]));
		}
		return handles;
	}

	private static float distToSegment(double px, double py, Handle h) {
		double vx = h.tx - h.ax;
		double vy = h.ty - h.ay;
		double len2 = vx * vx + vy * vy;
		double t = len2 <= 0.0 ? 0.0 : Mth.clamp(((px - h.ax) * vx + (py - h.ay) * vy) / len2, 0.0, 1.0);
		double cx = h.ax + t * vx;
		double cy = h.ay + t * vy;
		return (float) Math.sqrt((px - cx) * (px - cx) + (py - cy) * (py - cy));
	}

	// ------------------------------------------------------------------ state helpers

	private boolean chosen() {
		return Species.isChosen(draft.species());
	}

	private Species actualSpecies() {
		return Species.byId(draft.species());
	}

	private Species infoSpecies() {
		return chosen() ? actualSpecies() : pendingSpecies;
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return chosen();
	}

	@Override
	public void onClose() {
		if (chosen()) {
			super.onClose();
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!chosen()) {
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		// 26.3 input API: left mouse button is id 1, right is 2 (see AbstractWidget#isValidClickButton)
		double mx = event.x();
		double my = event.y();
		int button = event.button();
		Layout l = layout();
		Species actual = actualSpecies();

		// 0) preview: tool tabs, gizmo handles, rotation (LMB) and free move (RMB)
		if (chosen() && in(mx, my, previewRect(l))) {
			if (button == 1) {
				if (actual.furry()) {
					for (int i = 0; i < 2; i++) {
						if (in(mx, my, toolButton(l, i))) {
							tool = i;
							return true;
						}
					}
				}
				Species.Part part = effectiveSelectedPart();
				if (part != null) {
					List<Handle> handles = computeHandles(l);
					for (int i = 0; i < handles.size(); i++) {
						Handle h = handles.get(i);
						if (distToSegment(mx, my, h) <= 8.0F) {
							selectedPart = part;
							dragAxis = i;
							dragDirX = h.dirX;
							dragDirY = h.dirY;
							float scale = Math.max(1.0F, previewBaseScale(l) * previewZoom);
							dragModelPerPx = 16.0 / Math.max(1.0, scale * h.factor);
							dragAccum = 0.0;
							dragStartPercent = draft.scales().percent(part, i);
							dragLastPercent = dragStartPercent;
							dragMode = tool == TOOL_MOVE ? 3 : 4;
							lastDragX = mx;
							lastDragY = my;
							return true;
						}
					}
				}
				dragMode = 1;
				lastDragX = mx;
				lastDragY = my;
				return true;
			}
			if (button == 2) {
				Species.Part target = effectiveSelectedPart();
				if (target != null) {
					selectedPart = target;
					dragMode = 2;
					lastDragX = mx;
					lastDragY = my;
					dragAccumX = 0.0;
					dragAccumY = 0.0;
					return true;
				}
			}
		}

		// 1) species cards (selection mode only)
		if (!chosen()) {
			if (button == 1) {
				Species[] order = Species.selectable();
				for (int i = 0; i < order.length; i++) {
					if (in(mx, my, speciesCard(l, i))) {
						pendingSpecies = order[i];
						return true;
					}
				}
				if (pendingSpecies != null && in(mx, my, confirmButton(l))) {
					confirmSpecies();
					return true;
				}
			}
			return super.mouseClicked(event, doubleClick);
		}

		// 2) part chips: left toggles, right resets the part offset
		List<Species.Part> parts = actual.parts();
		for (int i = 0; i < parts.size(); i++) {
			Species.Part part = parts.get(i);
			if (in(mx, my, partChip(l, i, parts.size()))) {
				if (button == 1) {
					selectedPart = part;
					draft = draft.withPart(part, !draft.hasPart(part));
					send();
					return true;
				}
				if (button == 2) {
					selectedPart = part;
					draft = draft.withOffsets(draft.offsets().reset(part))
							.withScales(draft.scales().reset(part));
					send();
					return true;
				}
			}
		}

		// 3) paint tabs + palette
		if (button == 1 && actual.furry()) {
			List<Species.ColorSlot> slots = actual.colorSlots();
			for (int i = 0; i < slots.size(); i++) {
				if (in(mx, my, paintTab(l, i, slots.size()))) {
					activeSlot = i;
					return true;
				}
			}
			int active = Math.min(activeSlot, slots.size() - 1);
			for (int i = 0; i < Species.PALETTE.length; i++) {
				if (in(mx, my, paletteCell(l, i))) {
					draft = draft.withColor(slots.get(active), Species.PALETTE[i]);
					send();
					return true;
				}
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (dragMode != 0) {
			double mx = event.x();
			double my = event.y();
			double dx = mx - lastDragX;
			double dy = my - lastDragY;
			lastDragX = mx;
			lastDragY = my;
			if (dragMode == 1) {
				previewYaw += (float) dx * 0.9F;
				previewPitch = Mth.clamp(previewPitch - (float) dy * 0.6F, -55.0F, 55.0F);
				return true;
			}
			if (dragMode == 2) {
				Species.Part part = effectiveSelectedPart();
				if (part != null) {
					Layout l = layout();
					float scale = Math.max(1.0F, previewBaseScale(l) * previewZoom);
					dragAccumX += dx * 16.0 / scale;
					dragAccumY += dy * 16.0 / scale;
					int ix = (int) dragAccumX;
					int iy = (int) dragAccumY;
					if (ix != 0 || iy != 0) {
						dragAccumX -= ix;
						dragAccumY -= iy;
						draft = draft.withOffsets(draft.offsets().move(part, ix, iy, 0));
						send();
					}
					return true;
				}
			}
			if (dragMode == 3) {
				Species.Part part = effectiveSelectedPart();
				if (part != null) {
					double along = dx * dragDirX + dy * dragDirY;
					dragAccum += along * dragModelPerPx;
					int step = (int) dragAccum;
					if (step != 0) {
						dragAccum -= step;
						draft = draft.withOffsets(draft.offsets().move(part,
								dragAxis == 0 ? step : 0, dragAxis == 1 ? step : 0, dragAxis == 2 ? step : 0));
						send();
					}
				}
				return true;
			}
			if (dragMode == 4) {
				Species.Part part = effectiveSelectedPart();
				if (part != null) {
					double along = dx * dragDirX + dy * dragDirY;
					dragAccum += along;
					float raw = dragStartPercent + (float) dragAccum * 0.8F;
					int percent = Mth.clamp(Math.round(raw / 5.0F) * 5, 50, 250);
					if (percent != dragLastPercent) {
						dragLastPercent = percent;
						draft = draft.withScales(draft.scales().set(part, dragAxis, percent));
						send();
					}
				}
				return true;
			}
		}
		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (dragMode != 0) {
			dragMode = 0;
			dragAxis = -1;
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (chosen() && scrollY != 0 && in(mouseX, mouseY, previewRect(layout()))) {
			Species.Part part = effectiveSelectedPart();
			if (part != null && InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)) {
				// Ctrl + wheel: move the selected part forward/back
				int dz = scrollY > 0 ? -1 : 1;
				draft = draft.withOffsets(draft.offsets().move(part, 0, 0, dz));
				send();
			} else {
				previewZoom = Mth.clamp(previewZoom + (float) scrollY * 0.08F, 0.5F, 2.2F);
			}
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	private static boolean in(double mx, double my, int[] r) {
		return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
	}

	private void confirmSpecies() {
		if (chosen() || pendingSpecies == null) {
			return;
		}
		draft = draft.withSpecies(pendingSpecies);
		pendingSpecies = null;
		send();
	}

	// ------------------------------------------------------------------ rendering

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		int w = this.width;
		int h = this.height;
		g.fill(0, 0, w, h, BG);
		Layout l = layout();

		g.centeredText(this.font, Component.literal("TAILBOUND"), w / 2, 7, ACCENT);
		g.centeredText(this.font,
				Component.translatable(chosen() ? "tailbound.ui.subtitle" : "tailbound.ui.subtitle.first"),
				w / 2, 19, MUTED);

		drawSpeciesPanel(g, l, mouseX, mouseY);
		drawPreviewPanel(g, l, mouseX, mouseY);
		drawInfoPanel(g, l);
		drawPaintPanel(g, l, mouseX, mouseY);
	}

	// ------------------------------------------------------------------ species list

	private void drawSpeciesPanel(GuiGraphicsExtractor g, Layout l, int mx, int my) {
		int x = l.leftX;
		int y = l.mainTop;
		int w = l.leftW;
		int h = l.mainH;
		panel(g, x, y, x + w, y + h);
		g.text(this.font, Component.translatable("tailbound.ui.species"), x + 8, y + 7, ACCENT);

		boolean chosen = chosen();
		Species actual = actualSpecies();
		Species[] order = Species.selectable();
		for (int i = 0; i < order.length; i++) {
			Species species = order[i];
			int[] r = speciesCard(l, i);
			int rx = r[0];
			int ry = r[1];
			int rw = r[2];
			int rh = r[3];
			boolean selected = chosen ? actual == species : pendingSpecies == species;
			boolean lockedOther = chosen && !selected;
			boolean canClick = !chosen;
			boolean hover = canClick && in(mx, my, r);
			int fill = selected ? PANEL_SELECTED : (hover ? PANEL_HOVER : 0xFF160F22);
			g.fill(rx, ry, rx + rw, ry + rh, fill);
			if (selected) {
				outline(g, rx, ry, rx + rw, ry + rh, ACCENT);
			}
			int bar = species.furry()
					? ((selected && chosen ? draft.primary() : species.defaultPrimary()) | 0xFF000000)
					: 0xFFB8B8B8;
			if (lockedOther) {
				bar = 0xFF4A4357;
			}
			int barInset = l.compact ? 4 : 6;
			g.fill(rx + 4, ry + barInset, rx + 8, ry + rh - barInset, bar);
			int nameColor = !chosen ? (selected ? TEXT : 0xFFCFC6DC) : (selected ? TEXT : 0xFF6F6683);
			int textX = rx + (l.compact ? 12 : 14);
			int textW = rw - (l.compact ? 16 : 18);
			boolean showTagline = rh >= (l.compact ? 26 : 30);
			int nameY = showTagline ? ry + (l.compact ? 5 : 7) : ry + (rh - 8) / 2;
			textClipped(g, Component.translatable("tailbound.species." + species.id()), textX, nameY, textW, nameColor);
			if (showTagline) {
				textClipped(g, Component.translatable("tailbound.tagline." + species.id()), textX, ry + (l.compact ? 17 : 21), textW,
						lockedOther ? 0xFF5A526B : MUTED);
			}
		}

		int ry = cardTop(l) + order.length * cardStep(l);
		int maxHint = l.compact ? 1 : 2;
		if (chosen) {
			textClipped(g, Component.translatable("tailbound.ui.locked", Component.translatable("tailbound.species." + actual.id())),
					x + 8, ry + 4, w - 16, ACCENT);
			ry += 15;
			ry += drawWrappedLimit(g, Component.translatable("tailbound.ui.locked.note"), x + 8, ry, w - 16, MUTED, maxHint) + 3;
		} else {
			int[] r = confirmButton(l);
			boolean canConfirm = pendingSpecies != null;
			boolean hover = canConfirm && in(mx, my, r);
			int fill = !canConfirm ? 0xFF1A1424 : (hover ? 0xFF3E8E5C : 0xFF2C6E47);
			g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], fill);
			outline(g, r[0], r[1], r[0] + r[2], r[1] + r[3], canConfirm ? GOOD : BORDER);
			g.centeredText(this.font, Component.translatable("tailbound.ui.confirm"), x + w / 2, r[1] + (r[3] - 8) / 2,
					canConfirm ? TEXT : 0xFF5E556E);
			ry = r[1] + r[3] + 3;
			ry += drawWrappedLimit(g, Component.translatable("tailbound.ui.confirm.hint"), x + 8, ry, w - 16, 0xFFD9B27A, maxHint) + 2;
		}

		if (!l.compact) {
			g.text(this.font, Component.translatable("tailbound.ui.upcoming"), x + 8, ry, MUTED);
			drawWrappedLimit(g, Component.translatable("tailbound.ui.upcoming.list"), x + 8, ry + 11, w - 16, 0xFF6F6683, 3);
		}
	}

	// ------------------------------------------------------------------ preview + parts

	private void drawPreviewPanel(GuiGraphicsExtractor g, Layout l, int mx, int my) {
		int x = l.centerX;
		int y = l.mainTop;
		int w = l.centerW;
		int h = l.mainH;
		panel(g, x, y, x + w, y + h);
		int[] rect = previewRect(l);
		int px0 = rect[0];
		int py0 = rect[1];
		int px1 = px0 + rect[2];
		int py1 = py0 + rect[3];
		g.fill(px0, py0, px1, py1, 0xFF120D1C);
		outline(g, px0, py0, px1, py1, BORDER);
		renderPreview(g, px0 + 2, py0 + 2, px1 - 2, py1 - 2);

		if (chosen()) {
			boolean furry = actualSpecies().furry();
			Species.Part sel = furry ? effectiveSelectedPart() : null;
			int narrowW = furry ? toolButton(l, 0)[0] - 6 - (px0 + 6) : px1 - px0 - 12;
			int fullW = px1 - px0 - 12;
			if (narrowW >= 30) {
				textClipped(g, Component.translatable("tailbound.ui.preview.rotate"), px0 + 6, py0 + 5, narrowW, MUTED);
			}
			if (furry && fullW >= 40) {
				textClipped(g, Component.translatable(tool == TOOL_MOVE
						? "tailbound.ui.preview.tool.move" : "tailbound.ui.preview.tool.scale"),
						px0 + 6, py0 + 23, fullW, 0xFFD9B27A);
				if (sel != null) {
					Component info = tool == TOOL_MOVE
							? Component.translatable("tailbound.ui.preview.offset",
									Component.translatable("tailbound.part." + sel.id()),
									draft.offsets().x(sel), draft.offsets().y(sel), draft.offsets().z(sel))
							: Component.translatable("tailbound.ui.preview.scaleinfo",
									Component.translatable("tailbound.part." + sel.id()),
									draft.scales().percent(sel, 0), draft.scales().percent(sel, 1),
									draft.scales().percent(sel, 2));
					textClipped(g, info, px0 + 6, py0 + 33, fullW, TEXT);
				}
			}
			if (furry) {
				drawGizmo(g, l, mx, my);
				for (int i = 0; i < 2; i++) {
					int[] tb = toolButton(l, i);
					boolean active = tool == i;
					boolean hov = in(mx, my, tb);
					g.fill(tb[0], tb[1], tb[0] + tb[2], tb[1] + tb[3],
							active ? PANEL_SELECTED : (hov ? PANEL_HOVER : 0xFF1F172B));
					outline(g, tb[0], tb[1], tb[0] + tb[2], tb[1] + tb[3], active ? ACCENT : BORDER);
					g.centeredText(this.font, Component.translatable(i == TOOL_MOVE ? "tailbound.tool.move" : "tailbound.tool.scale"),
							tb[0] + tb[2] / 2, tb[1] + (tb[3] - 8) / 2, active ? TEXT : MUTED);
				}
			}
		}

		Species species = actualSpecies();
		boolean chosen = chosen();
		List<Species.Part> parts = chosen ? species.parts() : List.of();
		if (parts.isEmpty()) {
			if (chosen) {
				int chipH = l.compact ? 16 : 18;
				g.centeredText(this.font, Component.translatable("tailbound.screen.no_parts"),
						l.centerX + l.centerW / 2, l.mainTop + l.mainH - 2 - chipH / 2 - 4, 0xFF5E556E);
			}
			return;
		}
		for (int i = 0; i < parts.size(); i++) {
			Species.Part part = parts.get(i);
			int[] r = partChip(l, i, parts.size());
			boolean on = draft.hasPart(part);
			boolean hover = in(mx, my, r);
			int fill = on ? (hover ? 0xFF2F8A57 : 0xFF256B45) : (hover ? 0xFF2A2138 : 0xFF1F172B);
			g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], fill);
			outline(g, r[0], r[1], r[0] + r[2], r[1] + r[3], on ? (selectedPart == part ? ACCENT : GOOD) : BORDER);
			g.centeredText(this.font, Component.translatable("tailbound.part." + part.id()),
					r[0] + r[2] / 2, r[1] + (r[3] - 8) / 2, on ? TEXT : MUTED);
		}
	}

	private void drawGizmo(GuiGraphicsExtractor g, Layout l, int mx, int my) {
		List<Handle> handles = computeHandles(l);
		if (handles.isEmpty()) {
			return;
		}
		Handle base = handles.get(0);
		g.fill((int) base.ax - 2, (int) base.ay - 2, (int) base.ax + 3, (int) base.ay + 3, 0xFFFFFFFF);
		String[] labels = {"X", "Y", "Z"};
		for (int i = 0; i < handles.size(); i++) {
			Handle h = handles.get(i);
			boolean hot = dragAxis == i && (dragMode == 3 || dragMode == 4);
			boolean hover = distToSegment(mx, my, h) <= 7.0F;
			int color = hot ? 0xFFFFFFFF : h.color;
			int thick = (hover || hot) ? 4 : 3;
			drawLine(g, h.ax, h.ay, h.tx, h.ty, thick, color);
			if (tool == TOOL_MOVE) {
				double ang = Math.atan2(h.dirY, h.dirX) + Math.PI;
				float x1 = (float) (h.tx + Math.cos(ang - 0.45) * 10.0);
				float y1 = (float) (h.ty + Math.sin(ang - 0.45) * 10.0);
				float x2 = (float) (h.tx + Math.cos(ang + 0.45) * 10.0);
				float y2 = (float) (h.ty + Math.sin(ang + 0.45) * 10.0);
				drawLine(g, h.tx, h.ty, x1, y1, thick, color);
				drawLine(g, h.tx, h.ty, x2, y2, thick, color);
			} else {
				int tx = (int) h.tx;
				int ty = (int) h.ty;
				g.fill(tx - 4, ty - 4, tx + 5, ty + 5, color);
				outline(g, tx - 4, ty - 4, tx + 5, ty + 5, 0xFF0D0A14);
			}
			g.text(this.font, labels[i], (int) (h.tx + h.dirX * 4.0F + 4.0F),
					(int) (h.ty + h.dirY * 4.0F - 4.0F), color);
		}
	}

	private static void drawLine(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1,
	                             int thickness, int color) {
		float dx = x1 - x0;
		float dy = y1 - y0;
		int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy))));
		int half = thickness / 2;
		for (int s = 0; s <= steps; s++) {
			float t = s / (float) steps;
			int x = Math.round(x0 + dx * t);
			int y = Math.round(y0 + dy * t);
			g.fill(x - half, y - half, x - half + thickness, y - half + thickness, color);
		}
	}

	/** Renders the player with our own yaw/pitch/zoom so the preview can be dragged freely. */
	@SuppressWarnings({"rawtypes", "unchecked"})
	private void renderPreview(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
		Minecraft mc = Minecraft.getInstance();
		var player = mc.player;
		if (player == null) {
			return;
		}
		EntityRenderer renderer = mc.getEntityRenderDispatcher().getRenderer(player);
		EntityRenderState state = renderer.createRenderState(player, 1.0F);
		state.shadowPieces.clear();
		state.outlineColor = 0;
		if (state instanceof LivingEntityRenderState living) {
			living.bodyRot = 180.0F + previewYaw;
			living.yRot = previewYaw;
			if (living.pose != Pose.FALL_FLYING) {
				living.xRot = -previewPitch;
			}
			living.boundingBoxWidth /= living.scale;
			living.boundingBoxHeight /= living.scale;
			living.scale = 1.0F;
		}
		float scale = previewBaseScale(layout()) * previewZoom;
		Vector3f translation = new Vector3f(0.0F, state.boundingBoxHeight / 2.0F + PREVIEW_Y_OFFSET, 0.0F);
		Quaternionf rotZ = new Quaternionf().rotateZ((float) Math.PI);
		Quaternionf rotX = new Quaternionf().rotateX(previewPitch * 0.017453292F);
		g.entity(state, scale, translation, rotZ, rotX, x0, y0, x1, y1);
	}

	// ------------------------------------------------------------------ description + perks

	private void drawInfoPanel(GuiGraphicsExtractor g, Layout l) {
		int x = l.rightX;
		int y = l.mainTop;
		int w = l.rightW;
		int h = l.mainH;
		panel(g, x, y, x + w, y + h);
		int tx = x + 8;
		int innerW = w - 16;
		int ty = y + 6;
		g.text(this.font, Component.translatable("tailbound.ui.description"), tx, ty, ACCENT);
		ty += 13;

		Species species = infoSpecies();
		int noteLines = Math.min(2, this.font.split(Component.translatable("tailbound.ui.armor_note"), innerW).size());
		int noteH = Math.max(1, noteLines) * 9;
		int noteY = y + h - noteH - 5;
		g.fill(x + 8, noteY - 4, x + w - 8, noteY - 3, BORDER);

		if (species == null) {
			g.text(this.font, Component.translatable("tailbound.ui.unchosen"), tx, ty, TEXT);
			ty += 12;
			drawWrappedLimit(g, Component.translatable("tailbound.desc.none"), tx, ty, innerW, 0xFFCFC6DC, 8);
		} else {
			g.text(this.font, Component.translatable("tailbound.species." + species.id()), tx, ty, TEXT);
			ty += 12;

			// reserve space for features first, give the rest to the description
			int maxPerkLines = l.compact ? 1 : 2;
			java.util.List<int[]> perkHeights = new java.util.ArrayList<>();
			int perksTotal = 0;
			int good = perkCount(species, true);
			int bad = perkCount(species, false);
			for (int i = 1; i <= good; i++) {
				int lines = Math.min(maxPerkLines, this.font.split(Component.translatable("tailbound.perk." + species.id() + ".good." + i), innerW - 9).size());
				perkHeights.add(new int[]{lines, 1, i});
				perksTotal += Math.max(1, lines) * 9 + 1;
			}
			for (int i = 1; i <= bad; i++) {
				int lines = Math.min(maxPerkLines, this.font.split(Component.translatable("tailbound.perk." + species.id() + ".bad." + i), innerW - 9).size());
				perkHeights.add(new int[]{lines, 0, i});
				perksTotal += Math.max(1, lines) * 9 + 1;
			}
			int fixed = 3 + 4 + 13 + 2; // separator + gaps + features header
			int descSpace = noteY - 4 - ty - fixed - perksTotal - 4;
			int descMaxLines = Math.max(2, descSpace / 9);
			ty += drawWrappedLimit(g, Component.translatable("tailbound.desc." + species.id()), tx, ty, innerW, 0xFFCFC6DC, descMaxLines);
			ty += 3;
			g.fill(x + 8, ty, x + w - 8, ty + 1, BORDER);
			ty += 4;
			g.text(this.font, Component.translatable("tailbound.ui.features"), tx, ty, ACCENT);
			ty += 12;

			for (int idx = 0; idx < perkHeights.size(); idx++) {
				int[] info = perkHeights.get(idx);
				boolean isGood = info[1] == 1;
				int n = info[2];
				String key = "tailbound.perk." + species.id() + (isGood ? ".good." : ".bad.") + n;
				g.text(this.font, isGood ? "+" : "−", tx, ty, isGood ? GOOD : BAD);
				int used = drawWrappedLimit(g, Component.translatable(key), tx + 9, ty, innerW - 9, isGood ? GOOD : BAD, maxPerkLines);
				ty += used + 1;
				if (ty > noteY - 6) {
					break;
				}
			}
		}
		drawWrappedLimit(g, Component.translatable("tailbound.ui.armor_note"), tx, noteY, innerW, MUTED, 2);
	}

	private static int perkCount(Species species, boolean good) {
		return switch (species) {
			case DRAGON -> good ? 3 : 3;
			case FOX -> good ? 3 : 2;
			case PROTOGEN -> good ? 4 : 3;
			case HUMAN -> good ? 2 : 2;
			default -> 0;
		};
	}

	// ------------------------------------------------------------------ paint section

	private void drawPaintPanel(GuiGraphicsExtractor g, Layout l, int mx, int my) {
		int x = l.paintX;
		int y = l.paintTop;
		int w = l.paintW;
		int h = l.paintH;
		panel(g, x, y, x + w, y + h);
		g.text(this.font, Component.translatable("tailbound.ui.paint"), x + 8, y + 6, ACCENT);
		if (!chosen()) {
			g.centeredText(this.font, Component.translatable("tailbound.ui.pick_first"), x + w / 2, y + h / 2 - 4, MUTED);
			return;
		}
		Species species = actualSpecies();
		if (!species.furry()) {
			g.centeredText(this.font, Component.translatable("tailbound.ui.no_paint"), x + w / 2, y + h / 2 - 4, MUTED);
			return;
		}

		List<Species.ColorSlot> slots = species.colorSlots();
		int active = Math.min(activeSlot, slots.size() - 1);
		for (int i = 0; i < slots.size(); i++) {
			Species.ColorSlot slot = slots.get(i);
			int[] r = paintTab(l, i, slots.size());
			boolean selectedTab = active == i;
			boolean hover = in(mx, my, r);
			g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], selectedTab ? PANEL_SELECTED : (hover ? PANEL_HOVER : 0xFF160F22));
			outline(g, r[0], r[1], r[0] + r[2], r[1] + r[3], selectedTab ? ACCENT : BORDER);
			int current = slotColor(draft, slot);
			int sw = r[1] + (r[3] - 11) / 2;
			g.fill(r[0] + 5, sw, r[0] + 16, sw + 11, current | 0xFF000000);
			outline(g, r[0] + 5, sw, r[0] + 16, sw + 11, 0xFF000000);
			textClipped(g, Component.translatable("tailbound.color." + species.id() + "." + slot.id()),
					r[0] + 21, r[1] + (r[3] - 8) / 2, r[2] - 26, selectedTab ? TEXT : MUTED);
		}

		int cols = paletteCols(l);
		int selected = slotColor(draft, slots.get(active));
		for (int i = 0; i < Species.PALETTE.length; i++) {
			int[] r = paletteCell(l, i);
			int rgb = Species.PALETTE[i];
			boolean hover = in(mx, my, r);
			g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], rgb | 0xFF000000);
			if (rgb == selected) {
				outline(g, r[0] - 1, r[1] - 1, r[0] + r[2] + 1, r[1] + r[3] + 1, 0xFFFFFFFF);
			} else if (hover) {
				outline(g, r[0], r[1], r[0] + r[2], r[1] + r[3], 0xFFFFE08A);
			}
		}

		int hintX = gridX(l) + cols * (cellSize(l) + cellGap(l)) + 8;
		int hintW = l.paintX + l.paintW - 8 - hintX;
		if (hintW >= 80) {
			int hintY = paletteCell(l, 0)[1];
			drawWrappedLimit(g, Component.translatable("tailbound.ui.paint.hint"), hintX, hintY, hintW, MUTED, l.compact ? 2 : 3);
		}
	}

	// ------------------------------------------------------------------ helpers

	private void panel(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
		g.fill(x0, y0, x1, y1, PANEL);
		outline(g, x0, y0, x1, y1, BORDER);
	}

	private static void outline(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
		g.fill(x0, y0, x1, y0 + 1, color);
		g.fill(x0, y1 - 1, x1, y1, color);
		g.fill(x0, y0, x0 + 1, y1, color);
		g.fill(x1 - 1, y0, x1, y1, color);
	}

	/** Single-line text truncated with an ellipsis so it never spills out of its box. */
	private void textClipped(GuiGraphicsExtractor g, Component text, int x, int y, int maxWidth, int color) {
		String s = text.getString();
		if (this.font.width(s) > maxWidth) {
			String ellipsis = "…";
			while (s.length() > 1 && this.font.width(s + ellipsis) > maxWidth) {
				s = s.substring(0, s.length() - 1);
			}
			s = s.stripTrailing() + ellipsis;
		}
		g.text(this.font, s, x, y, color);
	}

	private int drawWrappedLimit(GuiGraphicsExtractor g, Component text, int x, int y, int width, int color, int maxLines) {
		List<net.minecraft.util.FormattedCharSequence> lines = this.font.split(text, Math.max(20, width));
		int shown = Math.min(lines.size(), maxLines);
		for (int i = 0; i < shown; i++) {
			g.text(this.font, lines.get(i), x, y + i * 9, color);
		}
		return Math.max(1, shown) * 9;
	}

	private void send() {
		if (ClientPlayNetworking.canSend(FurUpdatePayload.TYPE)) {
			ClientPlayNetworking.send(new FurUpdatePayload(draft));
		}
	}
}
