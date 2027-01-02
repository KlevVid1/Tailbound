package dev.tailbound.client.render;

import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;

/**
 * Client-side pseudo-physics for a 4-segment tail (dragon, fox and protogen).
 *
 * Each joint is a damped spring driven by the player's local velocity (forward /
 * sideways / vertical), body rotation speed and a travelling wave. Stiffness
 * decreases towards the tip, so the tail lags behind the body and whips around
 * when moving, turning, jumping, falling or swimming.
 */
public final class TailPhysics {
	public static final int SEGMENTS = 4;

	private record Params(double[] omega, double zeta, double[] gain, double maxAngle) {
	}

	private static final Params DRAGON = new Params(
			new double[]{32.0, 25.0, 19.0, 14.0}, // natural frequency per joint (rad/s)
			0.17,                                  // damping ratio (springy, noticeable overshoot)
			new double[]{1.0, 0.78, 0.78, 0.78},   // child joint follows parent target
			0.75);                                 // max angle per joint (rad)

	private static final Params FOX = new Params(
			new double[]{30.0, 24.0, 18.0, 13.0},
			0.21,
			new double[]{1.0, 0.75, 0.75, 0.80},
			0.85);

	// Heavier, fluffier tail: slower springs, well damped, small joint angles so
	// the imported segments stay joined at the pivots.
	private static final Params PROTOGEN = new Params(
			new double[]{22.0, 17.0, 13.0, 9.0},
			0.34,
			new double[]{1.0, 0.72, 0.72, 0.78},
			0.38);

	private static final Map<String, State> STATES = new HashMap<>();

	private TailPhysics() {
	}

	private static final class State {
		final double[] yaw = new double[SEGMENTS];
		final double[] yawVel = new double[SEGMENTS];
		final double[] pitch = new double[SEGMENTS];
		final double[] pitchVel = new double[SEGMENTS];
		double lastAge = Double.NaN;
		float lastBodyRot;
		boolean initialised;
		double fwdSm;
		double sideSm;
	}

	private static Params params(String speciesId) {
		if ("fox".equals(speciesId)) {
			return FOX;
		}
		return "protogen".equals(speciesId) ? PROTOGEN : DRAGON;
	}

	/** Returns {yaw[4], pitch[4]} in radians for the joints tail_1..tail_4. */
	public static double[][] angles(int entityId, String speciesId, AvatarRenderState state, ClientRenderData.FurExtras extras) {
		if (STATES.size() > 512) {
			STATES.clear();
		}
		String key = entityId + ":" + speciesId;
		State st = STATES.computeIfAbsent(key, k -> new State());
		double age = state.ageInTicks;
		double dt = Double.isNaN(st.lastAge) ? 0.0 : (age - st.lastAge) / 20.0;
		st.lastAge = age;

		if (dt > 0.0005) {
			dt = Math.min(dt, 0.1);
			integrate(st, params(speciesId), state, extras, age, dt);
		}
		return new double[][]{
				{st.yaw[0], st.yaw[1], st.yaw[2], st.yaw[3]},
				{st.pitch[0], st.pitch[1], st.pitch[2], st.pitch[3]}
		};
	}

	private static void integrate(State st, Params p, AvatarRenderState state, ClientRenderData.FurExtras extras,
	                              double age, double dt) {
		float bodyRot = state.bodyRot;
		float dYaw = st.initialised ? Mth.wrapDegrees(bodyRot - st.lastBodyRot) : 0.0F;
		st.lastBodyRot = bodyRot;
		st.initialised = true;

		// velocity in body-local coordinates (facing = +Z local, right = -X local)
		double yawRad = Math.toRadians(bodyRot);
		double fx = -Math.sin(yawRad);
		double fz = Math.cos(yawRad);
		double rx = -Math.cos(yawRad);
		double rz = -Math.sin(yawRad);
		double fwd = extras.vx() * fx + extras.vz() * fz;
		double side = extras.vx() * rx + extras.vz() * rz;
		double smooth = Math.min(1.0, dt * 12.0);
		st.fwdSm += (fwd - st.fwdSm) * smooth;
		st.sideSm += (side - st.sideSm) * smooth;

		double speed = Math.hypot(extras.vx(), extras.vz());
		double speedN = Mth.clamp(speed / 0.22, 0.0, 1.0);
		boolean water = state.isInWater;
		double waterMul = water ? 1.6 : 1.0;
		double waveAmp = (0.045 + 0.075 * speedN) * waterMul;
		double waveSpeed = (0.18 + 0.44 * speedN) * (water ? 1.5 : 1.0);
		double phase = age * waveSpeed;

		// base joint targets
		double baseYaw = Mth.clamp(-st.sideSm * 1.9 - dYaw * 0.022, -0.38, 0.38);
		double basePitch = Mth.clamp(-extras.vy() * 1.8, -0.48, 0.48)
				+ (state.isCrouching ? 0.16 : 0.0);
		if (extras.airborne() && !state.isFallFlying) {
			basePitch += Math.sin(age * 0.35) * 0.04;
		}
		baseYaw += Math.sin(age * 0.09) * 0.035 * waterMul;
		basePitch += Math.sin(age * 0.07 + 0.8) * 0.025 * waterMul;

		double[] targetYaw = new double[SEGMENTS];
		double[] targetPitch = new double[SEGMENTS];
		targetYaw[0] = baseYaw;
		targetPitch[0] = basePitch;
		for (int i = 1; i < SEGMENTS; i++) {
			double growth = (0.6 + 0.4 * i);
			targetYaw[i] = targetYaw[i - 1] * p.gain()[i]
					+ Math.sin(phase - i * 0.85) * waveAmp * growth;
			targetPitch[i] = targetPitch[i - 1] * p.gain()[i]
					+ Math.sin(phase * 0.8 - i * 0.7 + 1.1) * waveAmp * 0.55 * growth;
		}

		// sub-stepped semi-implicit Euler for stable springs
		int steps = Math.max(1, (int) Math.ceil(dt / (1.0 / 120.0)));
		double h = dt / steps;
		for (int s = 0; s < steps; s++) {
			for (int i = 0; i < SEGMENTS; i++) {
				double w = p.omega()[i];
				double accY = (targetYaw[i] - st.yaw[i]) * w * w - st.yawVel[i] * 2.0 * p.zeta() * w;
				st.yawVel[i] += accY * h;
				st.yaw[i] += st.yawVel[i] * h;

				double accP = (targetPitch[i] - st.pitch[i]) * w * w - st.pitchVel[i] * 2.0 * p.zeta() * w;
				st.pitchVel[i] += accP * h;
				st.pitch[i] += st.pitchVel[i] * h;
			}
		}
		for (int i = 0; i < SEGMENTS; i++) {
			st.yaw[i] = Mth.clamp(st.yaw[i], -p.maxAngle(), p.maxAngle());
			st.pitch[i] = Mth.clamp(st.pitch[i], -p.maxAngle(), p.maxAngle());
		}
	}
}
