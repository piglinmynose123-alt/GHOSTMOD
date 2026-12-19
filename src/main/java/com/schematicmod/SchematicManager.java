package com.schematicmod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.LightType;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

public final class SchematicManager {
	private SchematicManager() {}

	public static final Path DIR = FabricLoader.getInstance().getGameDir().resolve("schematics");
	private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("schematicmod.json");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String[] EXT = {".schem", ".litematic", ".nbt", ".schematic"};
	public static final int[] DISTANCES = {64, 128, 256, 512};

	static final class Config {
		String file;
		int x, y, z;
		int rotation;
		String dimension;
		boolean visible = true;
		int renderDistance = 128;
		int lightMode = 0;
	}

	private static Config cfg = new Config();

	/** What the renderer draws. Only touched on the main thread (loader thread hands over via execute()). */
	public static volatile LoadedSchematic base;
	public static volatile LoadedSchematic current;
	public static String activeFile;
	public static int ox, oy, oz;
	public static int rotation;
	public static String dimension;
	public static boolean visible = true;
	public static int renderDistance = 128;
	/** 0 = simulated lighting, 1 = real world light, 2 = full bright */
	public static int lightMode = 0;
	public static volatile String status = "";
	public static volatile boolean loading;
	private static boolean restoreTried;

	public static void init() {
		try { Files.createDirectories(DIR); } catch (IOException ignored) {}
		try {
			if (Files.exists(CONFIG)) {
				Config c = GSON.fromJson(Files.readString(CONFIG), Config.class);
				if (c != null) cfg = c;
			}
		} catch (Exception ignored) {}
		visible = cfg.visible;
		renderDistance = cfg.renderDistance > 0 ? cfg.renderDistance : 128;
		lightMode = cfg.lightMode >= 0 && cfg.lightMode <= 2 ? cfg.lightMode : 0;
	}

	public static void tick(MinecraftClient mc) {
		if (mc.world == null) { restoreTried = false; return; }
		tickWorldLight(mc);
		if (!restoreTried) {
			restoreTried = true;
			if (current == null && !loading && cfg.file != null && Files.exists(DIR.resolve(cfg.file))) {
				startLoad(cfg.file, cfg.x, cfg.y, cfg.z, cfg.rotation, cfg.dimension);
			}
		}
	}

	public static void save() {
		cfg.file = activeFile;
		cfg.x = ox; cfg.y = oy; cfg.z = oz;
		cfg.rotation = rotation;
		cfg.dimension = dimension;
		cfg.visible = visible;
		cfg.renderDistance = renderDistance;
		cfg.lightMode = lightMode;
		try { Files.writeString(CONFIG, GSON.toJson(cfg)); } catch (IOException ignored) {}
	}

	public static List<String> listFiles() {
		List<String> out = new ArrayList<>();
		try {
			Files.createDirectories(DIR);
			try (Stream<Path> s = Files.list(DIR)) {
				s.filter(Files::isRegularFile).forEach(p -> {
					String n = p.getFileName().toString();
					String l = n.toLowerCase(Locale.ROOT);
					for (String e : EXT) if (l.endsWith(e)) { out.add(n); break; }
				});
			}
		} catch (IOException ignored) {}
		out.sort(String.CASE_INSENSITIVE_ORDER);
		return out;
	}

	/** Copies a file into the schematics folder. Returns the stored name, or null if the type is not supported. */
	public static String importFile(Path src) throws IOException {
		String n = src.getFileName().toString();
		String l = n.toLowerCase(Locale.ROOT);
		boolean ok = false;
		for (String e : EXT) if (l.endsWith(e)) ok = true;
		if (!ok) return null;
		Files.createDirectories(DIR);
		Path dst = DIR.resolve(n);
		if (!src.toAbsolutePath().normalize().equals(dst.toAbsolutePath().normalize())) {
			Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING);
		}
		return n;
	}

	/** Opens the system file picker. Returns the chosen paths (possibly empty). */
	public static List<String> browse() {
		List<String> out = new ArrayList<>();
		try (MemoryStack stack = MemoryStack.stackPush()) {
			PointerBuffer filters = stack.mallocPointer(4);
			filters.put(stack.UTF8("*.schem")).put(stack.UTF8("*.litematic")).put(stack.UTF8("*.nbt")).put(stack.UTF8("*.schematic"));
			filters.flip();
			String r = TinyFileDialogs.tinyfd_openFileDialog("Choose schematic file(s)", "", filters, "Schematic files", true);
			if (r != null && !r.isEmpty()) out.addAll(Arrays.asList(r.split("\\|")));
		} catch (Throwable t) {
			status = "Couldn't open the file picker - drag files onto this menu instead.";
		}
		return out;
	}

	public static String currentDimension(ClientWorld w) {
		return w.getRegistryKey().getValue().toString();
	}

	public static boolean dimensionMatches(ClientWorld w) {
		return dimension == null || dimension.equals(currentDimension(w));
	}

	/** Load a file and put its corner at the player's feet. */
	public static void loadAtPlayer(String file) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || mc.world == null) return;
		BlockPos p = mc.player.getBlockPos();
		startLoad(file, p.getX(), p.getY(), p.getZ(), 0, currentDimension(mc.world));
	}

	private static void startLoad(String file, int x, int y, int z, int rot, String dim) {
		if (loading) return;
		loading = true;
		status = "Loading " + file + " ...";
		Thread t = new Thread(() -> {
			try {
				LoadedSchematic s = SchematicLoader.load(DIR.resolve(file));
				MinecraftClient.getInstance().execute(() -> {
					base = s;
					rotation = ((rot % 4) + 4) % 4;
					rebuildCurrent();
					activeFile = file;
					ox = x; oy = y; oz = z;
					dimension = dim;
					String msg = "Loaded " + file + " (" + s.sx + "x" + s.sy + "x" + s.sz + ", " + s.count + " blocks drawn)";
					if (s.unknownTypes > 0) msg += " - " + s.unknownTypes + " unknown block types skipped";
					if (s.skippedSpecial > 0) msg += " - " + s.skippedSpecial + " special block types (chests, water...) not drawn";
					status = msg;
					loading = false;
					save();
				});
			} catch (Throwable e) {
				String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
				MinecraftClient.getInstance().execute(() -> { status = "Failed to load " + file + ": " + m; loading = false; });
			}
		}, "schematic-loader");
		t.setDaemon(true);
		t.start();
	}

	private static void rebuildCurrent() {
		LoadedSchematic s = base;
		if (s == null) { current = null; return; }
		for (int i = 0; i < rotation; i++) s = s.rotate90();
		current = s;
	}

	public static void unload() {
		base = null; current = null; activeFile = null; dimension = null; rotation = 0;
		status = "Unloaded.";
		save();
	}

	public static void move(int dx, int dy, int dz) {
		ox += dx; oy += dy; oz += dz;
		save();
	}

	public static void moveToPlayer() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || mc.world == null) return;
		BlockPos p = mc.player.getBlockPos();
		ox = p.getX(); oy = p.getY(); oz = p.getZ();
		dimension = currentDimension(mc.world);
		save();
	}

	public static void rotate() {
		if (base == null) return;
		rotation = (rotation + 1) % 4;
		rebuildCurrent();
		save();
	}

	public static void cycleLight() {
		lightMode = (lightMode + 1) % 3;
		save();
	}

	public static String lightLabel() {
		return lightMode == 0 ? "Sim" : lightMode == 1 ? "World" : "Bright";
	}

	/** In "World" lighting mode: sample the real world's light a slice of blocks at a time (about once a second overall). */
	private static void tickWorldLight(MinecraftClient mc) {
		LoadedSchematic s = current;
		if (s == null || lightMode != 1 || s.count == 0 || !dimensionMatches(mc.world)) return;
		if (s.worldLight == null) {
			s.worldLight = new int[s.count];
			for (int i = 0; i < s.count; i++) s.worldLight[i] = s.light != null ? s.light[i] : 0xF000F0;
		}
		ClientWorld w = mc.world;
		BlockPos.Mutable pos = new BlockPos.Mutable();
		int chunk = Math.min(s.count, Math.max(256, s.count / 20));
		for (int k = 0; k < chunk; k++) {
			int i = s.worldCursor;
			s.worldCursor = (i + 1) % s.count;
			int x = ox + s.xs[i], y = oy + s.ys[i], z = oz + s.zs[i];
			pos.set(x, y, z);
			int sky = w.getLightLevel(LightType.SKY, pos);
			int blk = w.getLightLevel(LightType.BLOCK, pos);
			pos.set(x, y + 1, z);
			sky = Math.max(sky, w.getLightLevel(LightType.SKY, pos));
			blk = Math.max(blk, w.getLightLevel(LightType.BLOCK, pos));
			s.worldLight[i] = (sky << 20) | (blk << 4);
		}
	}

	public static void toggleVisible() { visible = !visible; save(); }

	public static void cycleDistance() {
		int idx = 0;
		for (int i = 0; i < DISTANCES.length; i++) if (DISTANCES[i] == renderDistance) idx = i;
		renderDistance = DISTANCES[(idx + 1) % DISTANCES.length];
		save();
	}
}
