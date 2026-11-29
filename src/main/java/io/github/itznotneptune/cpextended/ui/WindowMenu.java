// SPDX-License-Identifier: LGPL-3.0-only
package io.github.itznotneptune.cpextended.ui;

import io.github.itznotneptune.cpextended.config.ConfigEdit;
import io.github.itznotneptune.cpextended.config.ConfigManager;
import io.github.itznotneptune.cpextended.config.ExtendedConfig;
import io.github.itznotneptune.cpextended.core.Diagnostics;
import io.github.itznotneptune.cpextended.core.SessionMirror;
import io.github.itznotneptune.cpextended.core.TabState;
import io.github.itznotneptune.cpextended.gui.ConfigScreen;
import io.github.itznotneptune.cpextended.gui.TabScreen;
import io.github.itznotneptune.cpextended.gui.WindowScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The right-click menu of an Extended window (chat open). Drawn above everything the chat screen draws; while it's
 * open, a left click on an item runs it, any click inside it is consumed, and a click or scroll anywhere else closes it
 * (and is then handled as usual). It closes when the chat screen closes or its window is no longer drawn.
 */
public final class WindowMenu {
	static final int ITEM_H = 12;
	static final int PAD = 3;

	/** One row. {@code key} is the language key's last part, stable for automation. */
	public record Item(String key, Component label, boolean active, Runnable action) {}

	private static @Nullable String windowId;
	private static List<Item> items = List.of();
	private static int[] rect = new int[4];

	private WindowMenu() {}

	public static boolean isOpen() { return windowId != null; }
	public static @Nullable String windowId() { return windowId; }
	public static List<Item> items() { return items; }

	/** Opens the menu for a window at the pointer, kept on screen. {@code tabId} is the tab right-clicked, if any. */
	public static void open(String window, @Nullable String tabId, double x, double y, int screenW, int screenH) {
		ExtendedConfig cfg = ConfigManager.get().config();
		ExtendedConfig.Window w = cfg.window(window);
		if (w == null || w.suspended()) return;
		List<ExtendedConfig.Window> all = cfg.windows();
		boolean front = !all.isEmpty() && all.get(all.size() - 1) == w;
		boolean back = !all.isEmpty() && all.get(0) == w;
		boolean defaultSize = w.width() == ConfigEdit.DEFAULT_WIDTH && w.height() == ConfigEdit.DEFAULT_HEIGHT;
		boolean unread = false;
		for (ExtendedConfig.Tab t : w.tabs()) {
			TabState st = t.id() == null ? null : SessionMirror.get().tab(t.id());
			unread |= st != null && st.unreadCount() > 0;
		}
		int hiddenCount = 0;
		for (ExtendedConfig.Window o : all) if (!o.suspended() && o.hidden()) hiddenCount++;

		List<Item> list = new ArrayList<>();
		list.add(item("bring_front", !front, () -> edit(new ConfigEdit.BringToFront(window))));
		list.add(item("send_back", !back, () -> edit(new ConfigEdit.SendToBack(window))));
		list.add(item("reset_size", !defaultSize, () -> edit(new ConfigEdit.ResetSize(window))));
		list.add(item("mark_read", unread, () -> markRead(window)));
		list.add(item("hide", true, () -> hide(window)));
		if (hiddenCount > 0) list.add(new Item("show_hidden", Component.translatable("cpextended.menu.show_hidden", hiddenCount), true,
				() -> edit(new ConfigEdit.ShowAllWindows())));
		list.add(item("window_settings", true, () -> show(new WindowScreen(new ConfigScreen(null), window))));
		if (tabId != null && w.tabs().stream().anyMatch(t -> tabId.equals(t.id()) && t.config() != null)) {
			list.add(item("tab_settings", true, () -> show(new TabScreen(new WindowScreen(new ConfigScreen(null), window), tabId))));
		}

		Font font = Minecraft.getInstance().font;
		int width = 0;
		for (Item i : list) width = Math.max(width, font.width(i.label()));
		width += PAD * 2 + 4;
		int height = list.size() * ITEM_H + PAD * 2;
		int mx = (int) Math.round(x), my = (int) Math.round(y);
		int rx = mx + width > screenW ? Math.max(0, mx - width) : mx;
		int ry = my + height > screenH ? Math.max(0, screenH - height) : my;
		rect = new int[]{rx, ry, width, height};
		items = List.copyOf(list);
		windowId = window;
		Diagnostics.event("window_menu", "window", window, "tab", tabId);
	}

	public static void close() {
		windowId = null;
		items = List.of();
	}

	/** The menu's rectangle {x, y, w, h} (GUI pixels). */
	public static int[] rect() { return rect.clone(); }

	/** The rectangle of the item with this key, or null if it isn't in the menu. */
	public static int @Nullable [] itemRect(String key) {
		for (int i = 0; i < items.size(); i++) {
			if (items.get(i).key().equals(key)) return new int[]{rect[0] + PAD, rect[1] + PAD + i * ITEM_H, rect[2] - PAD * 2, ITEM_H};
		}
		return null;
	}

	/**
	 * A mouse press while the menu is open. Returns true if the menu consumed it (inside the menu); otherwise the menu
	 * closes and the press should be handled as usual.
	 */
	static boolean click(double x, double y, int button) {
		if (!isOpen()) return false;
		if (!inside(x, y)) {
			close();
			return false;
		}
		if (button != 0) return true;
		int i = (int) Math.floor((y - rect[1] - PAD) / ITEM_H);
		if (i < 0 || i >= items.size()) return true;
		Item item = items.get(i);
		if (!item.active()) return true;
		close();
		Diagnostics.event("window_menu_action", "item", item.key());
		item.action().run();
		return true;
	}

	static boolean inside(double x, double y) {
		return x >= rect[0] && x < rect[0] + rect[2] && y >= rect[1] && y < rect[1] + rect[3];
	}

	/** Draws the menu (afterExtract, in its own stratum), closing it if its window isn't drawn any more. */
	public static void render(GuiGraphicsExtractor g, Font font, int mx, int my, boolean windowDrawn) {
		if (!isOpen()) return;
		if (!windowDrawn) {
			close();
			return;
		}
		g.nextStratum();
		int[] r = rect;
		g.fill(r[0] - 1, r[1] - 1, r[0] + r[2] + 1, r[1] + r[3] + 1, 0xFF707070);
		g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], 0xF0181818);
		for (int i = 0; i < items.size(); i++) {
			Item item = items.get(i);
			int iy = r[1] + PAD + i * ITEM_H;
			boolean hover = item.active() && mx >= r[0] && mx < r[0] + r[2] && my >= iy && my < iy + ITEM_H;
			if (hover) g.fill(r[0] + 1, iy, r[0] + r[2] - 1, iy + ITEM_H, 0x50FFFFFF);
			g.text(font, item.label(), r[0] + PAD + 2, iy + 2, item.active() ? 0xFFFFFFFF : 0xFF707070, true);
		}
	}

	private static Item item(String key, boolean active, Runnable action) {
		return new Item(key, Component.translatable("cpextended.menu." + key), active, action);
	}

	private static void edit(ConfigEdit e) {
		ConfigManager.get().edit(e);
	}

	private static void markRead(String window) {
		ExtendedConfig.Window w = ConfigManager.get().config().window(window);
		if (w == null) return;
		for (ExtendedConfig.Tab t : w.tabs()) {
			TabState st = t.id() == null ? null : SessionMirror.get().tab(t.id());
			if (st != null) st.markAllRead();
		}
	}

	private static void hide(String window) {
		ConfigManager.EditOutcome o = ConfigManager.get().edit(new ConfigEdit.SetWindowHidden(window, true));
		if (!o.applied()) return;
		Minecraft mc = Minecraft.getInstance();
		SystemToast.add(mc.gui.toastManager(), new SystemToast.SystemToastId(),
				Component.translatable("cpextended.toast.hidden.title"), Component.translatable("cpextended.toast.hidden.body"));
	}

	private static void show(Screen screen) {
		Minecraft.getInstance().gui.setScreen(screen);
	}
}
