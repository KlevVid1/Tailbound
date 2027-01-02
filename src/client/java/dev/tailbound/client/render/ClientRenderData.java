package dev.tailbound.client.render;

import dev.tailbound.PlayerFurData;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

public final class ClientRenderData {
	public static final RenderStateDataKey<FurExtras> KEY = RenderStateDataKey.create(() -> "tailbound:fur");

	private ClientRenderData() {
	}

	public record FurExtras(PlayerFurData data, boolean airborne, boolean wet,
	                        double vx, double vy, double vz) {
		public static final FurExtras EMPTY = new FurExtras(PlayerFurData.DEFAULT, false, false, 0.0, 0.0, 0.0);
	}
}
