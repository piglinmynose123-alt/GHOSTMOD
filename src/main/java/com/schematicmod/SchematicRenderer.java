package com.schematicmod;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;

public final class SchematicRenderer {
	private SchematicRenderer() {}

	private static final int FULL_BRIGHT = 0xF000F0;

	public static void render(WorldRenderContext ctx) {
		LoadedSchematic s = SchematicManager.current;
		if (s == null || !SchematicManager.visible) return;

		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world == null || mc.gameRenderer == null) return;
		if (!SchematicManager.dimensionMatches(mc.world)) return;

		MatrixStack m = ctx.matrices();
		VertexConsumerProvider vc = ctx.consumers();
		if (m == null || vc == null) return;

		Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
		double rd = SchematicManager.renderDistance;
		double rd2 = rd * rd;
		int ox = SchematicManager.ox, oy = SchematicManager.oy, oz = SchematicManager.oz;

		// Skip everything if the whole schematic's bounding box is out of range
		double bx = Math.max(Math.max(ox - cam.x, cam.x - (ox + s.sx)), 0);
		double by = Math.max(Math.max(oy - cam.y, cam.y - (oy + s.sy)), 0);
		double bz = Math.max(Math.max(oz - cam.z, cam.z - (oz + s.sz)), 0);
		if (bx * bx + by * by + bz * bz > rd2) return;

		int[] lights = null;
		if (SchematicManager.lightMode == 0) lights = s.light;
		else if (SchematicManager.lightMode == 1) lights = s.worldLight != null ? s.worldLight : s.light;

		BlockRenderManager brm = mc.getBlockRenderManager();
		for (int i = 0; i < s.count; i++) {
			double dx = ox + s.xs[i] - cam.x;
			double dy = oy + s.ys[i] - cam.y;
			double dz = oz + s.zs[i] - cam.z;
			double cx = dx + 0.5, cy = dy + 0.5, cz = dz + 0.5;
			if (cx * cx + cy * cy + cz * cz > rd2) continue;
			m.push();
			m.translate(dx, dy, dz);
			brm.renderBlockAsEntity(s.states[i], m, vc, lights == null ? FULL_BRIGHT : lights[i], OverlayTexture.DEFAULT_UV);
			m.pop();
		}
	}
}
