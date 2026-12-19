package com.schematicmod;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

public class SchematicScreen extends Screen {
	private static final int PER_PAGE = 7;
	private static int page = 0;
	private static String selected = null;

	private final Screen parent;
	private List<String> files;

	public SchematicScreen(Screen parent) {
		super(Text.literal("Schematics"));
		this.parent = parent;
	}

	private void reopen() {
		this.client.setScreen(new SchematicScreen(parent));
	}

	private static String shorten(String s) {
		return s.length() > 30 ? s.substring(0, 27) + "..." : s;
	}

	private void button(String label, int x, int y, int w, ButtonWidget.PressAction action) {
		addDrawableChild(ButtonWidget.builder(Text.literal(label), action).dimensions(x, y, w, 20).build());
	}

	@Override
	protected void init() {
		files = SchematicManager.listFiles();
		int pages = Math.max(1, (files.size() + PER_PAGE - 1) / PER_PAGE);
		if (page >= pages) page = pages - 1;

		int top = 28;
		int left = this.width / 2 - 210;
		int right = this.width / 2 + 10;

		// --- file list ---
		for (int i = 0; i < PER_PAGE; i++) {
			int idx = page * PER_PAGE + i;
			if (idx >= files.size()) break;
			String f = files.get(idx);
			String label = (f.equals(selected) ? "> " : "") + shorten(f);
			button(label, left, top + i * 22, 200, b -> { selected = f; reopen(); });
		}
		button("<", left, top + PER_PAGE * 22 + 2, 40, b -> { if (page > 0) { page--; reopen(); } });
		button(">", left + 160, top + PER_PAGE * 22 + 2, 40, b -> { if (page < pages - 1) { page++; reopen(); } });

		// --- actions ---
		button("Upload file(s)...", right, top, 200, b -> {
			for (String p : SchematicManager.browse()) importOne(Paths.get(p));
			reopen();
		});
		button("Load selected at my position", right, top + 24, 200, b -> {
			if (selected == null) { SchematicManager.status = "Pick a schematic from the list first."; }
			else SchematicManager.loadAtPlayer(selected);
			reopen();
		});
		button("Unload", right, top + 48, 98, b -> { SchematicManager.unload(); reopen(); });
		button(SchematicManager.visible ? "Hide" : "Show", right + 102, top + 48, 98, b -> { SchematicManager.toggleVisible(); reopen(); });

		// --- nudge (hold Shift for 10 blocks) ---
		button("X -", right, top + 78, 98, b -> { SchematicManager.move(-step(), 0, 0); reopen(); });
		button("X +", right + 102, top + 78, 98, b -> { SchematicManager.move(step(), 0, 0); reopen(); });
		button("Y -", right, top + 100, 98, b -> { SchematicManager.move(0, -step(), 0); reopen(); });
		button("Y +", right + 102, top + 100, 98, b -> { SchematicManager.move(0, step(), 0); reopen(); });
		button("Z -", right, top + 122, 98, b -> { SchematicManager.move(0, 0, -step()); reopen(); });
		button("Z +", right + 102, top + 122, 98, b -> { SchematicManager.move(0, 0, step()); reopen(); });

		button("Move to me", right, top + 148, 98, b -> { SchematicManager.moveToPlayer(); reopen(); });
		button("Rotate 90\u00b0", right + 102, top + 148, 98, b -> { SchematicManager.rotate(); reopen(); });
		button("Dist: " + SchematicManager.renderDistance, right, top + 172, 98, b -> { SchematicManager.cycleDistance(); reopen(); });
		button("Light: " + SchematicManager.lightLabel(), right + 102, top + 172, 98, b -> { SchematicManager.cycleLight(); reopen(); });

		button("Done", this.width / 2 - 100, this.height - 26, 200, b -> close());
	}

	private static int step() {
		return Screen.hasShiftDown() ? 10 : 1;
	}

	private void importOne(Path p) {
		try {
			String n = SchematicManager.importFile(p);
			if (n == null) SchematicManager.status = "Unsupported file type: " + p.getFileName();
			else { selected = n; SchematicManager.status = "Added " + n + " - press Load to place it."; }
		} catch (Exception e) {
			SchematicManager.status = "Couldn't add " + p.getFileName() + ": " + e.getMessage();
		}
	}

	@Override
	public void onFilesDropped(List<Path> paths) {
		for (Path p : paths) importOne(p);
		reopen();
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 10, 0xFFFFFFFF);

		int left = this.width / 2 - 210;
		int y = 28 + PER_PAGE * 22 + 28;
		int pages = Math.max(1, (files.size() + PER_PAGE - 1) / PER_PAGE);
		context.drawCenteredTextWithShadow(this.textRenderer, Text.literal((page + 1) + " / " + pages), left + 100, 28 + PER_PAGE * 22 + 8, 0xFFAAAAAA);
		if (files.isEmpty()) {
			context.drawTextWithShadow(this.textRenderer, Text.literal("No schematics yet - drag files here or press Upload."), left, 36, 0xFFAAAAAA);
		}

		String active = SchematicManager.activeFile == null
				? "Nothing loaded"
				: "Active: " + SchematicManager.activeFile + " at " + SchematicManager.ox + ", " + SchematicManager.oy + ", " + SchematicManager.oz
				+ (SchematicManager.rotation != 0 ? "  (rot " + SchematicManager.rotation * 90 + "\u00b0)" : "");
		context.drawTextWithShadow(this.textRenderer, Text.literal(active), left, y, 0xFFFFFFFF);
		String st = SchematicManager.status;
		if (st != null && !st.isEmpty()) {
			context.drawTextWithShadow(this.textRenderer, Text.literal(st), left, y + 12, 0xFFFFDD66);
		}
		context.drawTextWithShadow(this.textRenderer, Text.literal("Shift = move 10 blocks"), this.width / 2 + 10, 28 + 198, 0xFF888888);
	}

	@Override
	public void close() {
		this.client.setScreen(parent);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}
}
