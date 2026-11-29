// SPDX-License-Identifier: LGPL-3.0-only
package io.github.itznotneptune.cpextended.gui;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.itznotneptune.cpextended.CpExtended;
import io.github.itznotneptune.cpextended.config.ConfigEdit;
import io.github.itznotneptune.cpextended.config.ConfigManager;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * P15 keybinds: {@code key.cpextended.open_config} and {@code key.cpextended.show_hidden}, unbound by default, in a custom "Chat Patches Extended" Controls
 * category (K-A); if that category can't be registered, vanilla Misc (K-B). Polled on the client tick, so it only acts
 * with no screen open (never while typing in chat, A-3). There is no edit-mode keybind.
 */
public final class Keybinds {
	public static final Identifier CATEGORY_ID = Identifier.fromNamespaceAndPath("cpextended", "main");
	private static KeyMapping openConfig;
	private static KeyMapping showHidden;
	private static boolean customCategory;

	private Keybinds() {}

	public static void register() {
		KeyMapping.Category category;
		try {
			category = KeyMapping.Category.register(CATEGORY_ID);
			customCategory = true;
		} catch (RuntimeException | LinkageError e) {
			CpExtended.LOGGER.warn("Custom Controls category unavailable; using Misc for the Chat Patches Extended keybind", e);
			category = KeyMapping.Category.MISC;
			customCategory = false;
		}
		openConfig = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.cpextended.open_config", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), category));
		showHidden = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.cpextended.show_hidden", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), category));
	}

	/** Client tick. */
	public static void tick(Minecraft mc) {
		while (openConfig.consumeClick()) {
			if (mc.gui.screen() == null && mc.level != null) mc.gui.setScreen(new ConfigScreen(null));
		}
		while (showHidden.consumeClick()) {
			if (mc.gui.screen() == null) ConfigManager.get().edit(new ConfigEdit.ShowAllWindows());
		}
	}

	public static KeyMapping openConfig() { return openConfig; }
	public static KeyMapping showHidden() { return showHidden; }
	public static boolean customCategory() { return customCategory; }
}
