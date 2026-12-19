package com.schematicmod;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class SchematicModClient implements ClientModInitializer {
	public static KeyBinding openKey;

	@Override
	public void onInitializeClient() {
		SchematicManager.init();

		openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.schematicmod.open",
				InputUtil.Type.KEYSYM,
				GLFW.GLFW_KEY_K,
				KeyBinding.Category.create(Identifier.of("schematicmod", "main"))
		));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			SchematicManager.tick(client);
			while (openKey.wasPressed()) {
				if (client.world != null && client.currentScreen == null) {
					client.setScreen(new SchematicScreen(null));
				}
			}
		});

		WorldRenderEvents.AFTER_ENTITIES.register(SchematicRenderer::render);
	}
}
