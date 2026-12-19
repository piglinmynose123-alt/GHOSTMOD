package com.schematicmod;

import net.minecraft.block.BlockState;
import net.minecraft.util.BlockRotation;

/** A schematic baked down to just the blocks that need drawing (fully buried blocks are dropped). */
public final class LoadedSchematic {
	public final String name;
	public final int count;
	public final int[] xs, ys, zs;
	public final BlockState[] states;
	/** Packed lightmap coordinates from the simulated lighting, or null if the schematic was too big to light. */
	public final int[] light;
	public final int sx, sy, sz;
	public final int unknownTypes;
	public final int skippedSpecial;

	/** Light sampled from the real world (filled in gradually by SchematicManager when that mode is on). */
	public int[] worldLight;
	public int worldCursor;

	public LoadedSchematic(String name, int[] xs, int[] ys, int[] zs, BlockState[] states, int[] light,
	                       int sx, int sy, int sz, int unknownTypes, int skippedSpecial) {
		this.name = name;
		this.count = states.length;
		this.xs = xs; this.ys = ys; this.zs = zs; this.states = states; this.light = light;
		this.sx = sx; this.sy = sy; this.sz = sz;
		this.unknownTypes = unknownTypes;
		this.skippedSpecial = skippedSpecial;
	}

	/** Rotate 90 degrees clockwise (seen from above) around the schematic's own corner, keeping min corner at 0. */
	public LoadedSchematic rotate90() {
		int[] nx = new int[count];
		int[] nz = new int[count];
		BlockState[] ns = new BlockState[count];
		for (int i = 0; i < count; i++) {
			nx[i] = (sz - 1) - zs[i];
			nz[i] = xs[i];
			ns[i] = states[i].rotate(BlockRotation.CLOCKWISE_90);
		}
		return new LoadedSchematic(name, nx, ys, nz, ns, light, sz, sy, sx, unknownTypes, skippedSpecial);
	}
}
