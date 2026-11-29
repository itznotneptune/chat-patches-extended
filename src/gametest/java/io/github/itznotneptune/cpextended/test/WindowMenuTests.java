// SPDX-License-Identifier: LGPL-3.0-only
package io.github.itznotneptune.cpextended.test;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.itznotneptune.cpextended.config.ConfigEdit;
import io.github.itznotneptune.cpextended.config.ConfigManager;
import io.github.itznotneptune.cpextended.config.ExtendedConfig;
import io.github.itznotneptune.cpextended.config.LayoutTransfer;
import io.github.itznotneptune.cpextended.core.SessionMirror;
import io.github.itznotneptune.cpextended.core.TabState;
import io.github.itznotneptune.cpextended.gui.ConfigScreen;
import io.github.itznotneptune.cpextended.gui.Keybinds;
import io.github.itznotneptune.cpextended.gui.TabScreen;
import io.github.itznotneptune.cpextended.gui.WindowScreen;
import io.github.itznotneptune.cpextended.render.ChatOpenRenderer;
import io.github.itznotneptune.cpextended.render.WindowRenderer;
import io.github.itznotneptune.cpextended.ui.WindowMenu;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.player.ChatVisiblity;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static io.github.itznotneptune.cpextended.test.Phase2Tests.cfg;
import static io.github.itznotneptune.cpextended.test.Phase2Tests.doc;
import static io.github.itznotneptune.cpextended.test.Phase2Tests.write;

/** Hiding windows (not drawn, still routing and hiding) and the windows' right-click menu. Mode {@code winmenu}. */
final class WindowMenuTests {
	private final AcceptanceTest t;
	private final ClientGameTestContext ctx;
	private final Evidence ev;
	private final Phase3Tests p3;
	private final Phase4Tests p4;

	WindowMenuTests(AcceptanceTest t) {
		this.t = t;
		this.ctx = t.ctx;
		this.ev = t.ev;
		this.p3 = new Phase3Tests(t);
		this.p4 = new Phase4Tests(t);
	}

	<T> T onClient(java.util.function.Supplier<T> s) { return ctx.computeOnClient(c -> s.get()); }

	ConfigManager mgr() { return ConfigManager.get(); }

	ExtendedConfig config() { return onClient(() -> mgr().config()); }

	Screen screen() { return onClient(() -> Minecraft.getInstance().gui.screen()); }

	/** w-a: a hiding tab and a second tab, top-left, not the default size. w-b: one catch-all tab, right side. */
	static final String CONFIG = doc(
			"{\"id\": \"w-a\", \"anchor\": \"TOP_LEFT\", \"x\": 0.02, \"y\": 0.08, \"width\": 0.36, \"height\": 0.32, \"selectedTab\": \"ha\", \"tabs\": ["
			+ "{\"id\": \"ha\", \"name\": \"Hush\", \"hideFromMainChat\": true, \"include\": [{\"mode\": \"literal\", \"pattern\": \"cpx#WH\"}]},"
			+ "{\"id\": \"hb\", \"name\": \"Other\", \"include\": [{\"mode\": \"literal\", \"pattern\": \"cpx#WO\"}]}]},"
			+ "{\"id\": \"w-b\", \"anchor\": \"TOP_RIGHT\", \"x\": 0.02, \"y\": 0.08, \"width\": 0.3, \"height\": 0.3, \"tabs\": ["
			+ "{\"id\": \"hc\", \"name\": \"All\", \"matchAll\": true}]}");

	void winmenu() {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			t.waitT(40);
			ctx.runOnClient(c -> {
				HudState.setHidden(c, false);
				c.options.chatVisibility().set(ChatVisiblity.FULL);
			});
			hiddenKeepsRouting(sp);
			menuActions(sp);
			settingsAndKey();
			fileAndImport();
		}
		t.waitT(20);
	}

	void reset() {
		write(cfg(), CONFIG);
		ctx.runOnClient(c -> mgr().devSimulateRestart());
		t.waitT(2);
	}

	boolean inMainChat(String token) {
		return onClient(() -> AcceptanceTest.allMessagesReflective(Minecraft.getInstance().gui.hud.getChat()).stream()
				.anyMatch(g -> g.content().getString().contains(token)));
	}

	long inTab(String tab, String token) {
		return t.tabEntries(tab).stream().filter(r -> r.original() != null && r.original().getString().contains(token)).count();
	}

	int unread(String tab) {
		return onClient(() -> {
			TabState st = SessionMirror.get().tab(tab);
			return st == null ? -1 : st.unreadCount();
		});
	}

	boolean drawnWithChatOpen(String windowId) {
		return onClient(() -> ChatOpenRenderer.lastLayouts().stream().anyMatch(l -> l.windowId().equals(windowId)));
	}

	/** A hidden window isn't drawn, but its tabs still receive, hide from the main chat and count unread. */
	void hiddenKeepsRouting(TestSingleplayerContext sp) {
		reset();
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("hideApplied", onClient(() -> mgr().edit(new ConfigEdit.SetWindowHidden("w-a", true)).applied()));
		t.sys(sp, "secret cpx#WH-1");
		t.waitT(6);
		m.put("stillInTab", inTab("ha", "cpx#WH-1") == 1);
		m.put("stillHiddenFromMainChat", !inMainChat("cpx#WH-1"));
		m.put("countsUnread", unread("ha") == 1);
		long draws = onClient(() -> WindowRenderer.totalDraws("w-a"));
		t.waitT(5);
		m.put("notDrawnInGameplay", onClient(() -> WindowRenderer.totalDraws("w-a")) == draws);
		p3.openChat("");
		m.put("notDrawnWithChatOpen", !drawnWithChatOpen("w-a") && drawnWithChatOpen("w-b"));
		p3.closeChat();
		// For contrast: a disabled window doesn't hide new messages.
		ctx.runOnClient(c -> mgr().edit(new ConfigEdit.SetWindowEnabled("w-a", false)));
		t.sys(sp, "secret cpx#WH-2");
		t.waitT(6);
		m.put("disabledShowsInMainChat", inMainChat("cpx#WH-2"));
		ctx.runOnClient(c -> mgr().edit(new ConfigEdit.SetWindowEnabled("w-a", true)));
		ctx.runOnClient(c -> mgr().edit(new ConfigEdit.SetWindowHidden("w-a", false)));
		p3.openChat("");
		m.put("shownAgain", drawnWithChatOpen("w-a"));
		m.put("unreadKeptUntilSeen", unread("ha") == 0 || unread("ha") == 1);
		p3.closeChat();
		ev.result("WM.hiddenKeepsRouting", allTrue(m), "observed", m);
	}

	/** Right-click a window and use the menu with real clicks. */
	void menuActions(TestSingleplayerContext sp) {
		reset();
		Map<String, Object> m = new LinkedHashMap<>();
		t.sys(sp, "other cpx#WO-1");
		t.waitT(6);
		p3.openChat("draft");
		List<Object> inputBefore = p3.inputState();
		double[] fp = p3.freePoint("w-a");
		p3.click(fp[0], fp[1], 1);
		m.put("opens", "w-a".equals(onClient(WindowMenu::windowId)));
		m.put("items", onClient(() -> WindowMenu.items().stream().map(i -> i.key() + (i.active() ? "" : "(off)")).toList()));
		ctx.takeScreenshot("wm-menu");
		// a left click outside closes it, and the click is handled as usual
		p3.click(fp[0] - 40, fp[1] + 30 > 200 ? fp[1] - 30 : fp[1] + 30, 0);
		m.put("closesOnOutsideClick", !onClient(WindowMenu::isOpen));

		m.put("resetSize", item("w-a", fp, "reset_size")
				&& config().window("w-a").width() == ConfigEdit.DEFAULT_WIDTH && config().window("w-a").height() == ConfigEdit.DEFAULT_HEIGHT);
		fp = p3.freePoint("w-a");
		m.put("markRead", unread("hb") == 1 && item("w-a", fp, "mark_read") && unread("hb") == 0);
		fp = p3.freePoint("w-a");
		m.put("sendToBack", item("w-a", fp, "send_back") && "w-a".equals(config().windows().get(0).id()));
		fp = p3.freePoint("w-a");
		m.put("bringToFront", item("w-a", fp, "bring_front") && "w-a".equals(config().windows().get(config().windows().size() - 1).id()));
		fp = p3.freePoint("w-a");
		m.put("hide", item("w-a", fp, "hide") && config().window("w-a").hidden());
		t.waitT(2);
		m.put("hiddenNotDrawn", !drawnWithChatOpen("w-a"));
		double[] fb = p3.freePoint("w-b");
		p3.click(fb[0], fb[1], 1);
		m.put("showHiddenOffered", onClient(() -> WindowMenu.itemRect("show_hidden") != null && WindowMenu.items().stream()
				.anyMatch(i -> i.key().equals("show_hidden") && i.label().getString().equals("Show hidden windows (1)"))));
		ctx.runOnClient(c -> WindowMenu.close());
		m.put("showHidden", item("w-b", fb, "show_hidden") && !config().window("w-a").hidden());
		t.waitT(2);
		m.put("inputKept", inputBefore.equals(p3.inputState())); // text, cursor and focus untouched by the menu

		// right-click on a tab adds its settings; the settings items open the screens
		ChatOpenRenderer.Layout la = p3.layout("w-a");
		ChatOpenRenderer.TabSlot slot = la.tabs().get(1);
		p3.click(slot.x() + 3, slot.y() + 5, 1);
		m.put("tabItemOnTab", onClient(() -> WindowMenu.itemRect("tab_settings") != null));
		int[] r = onClient(() -> WindowMenu.itemRect("tab_settings"));
		if (r != null) p3.click(r[0] + 4, r[1] + r[3] / 2.0, 0);
		t.waitT(3);
		m.put("tabSettingsOpens", screen() instanceof TabScreen);
		ctx.setScreen(() -> null);
		p3.openChat("");
		m.put("noTabItemOnBody", rightClickHas("w-a", "tab_settings") == Boolean.FALSE);
		ctx.runOnClient(c -> WindowMenu.close());
		m.put("windowSettingsOpens", item("w-a", p3.freePoint("w-a"), "window_settings") && screen() instanceof WindowScreen ws && ws.windowId().equals("w-a"));
		ctx.setScreen(() -> null);
		t.waitT(3);
		// it closes with the chat screen
		p3.openChat("");
		double[] f2 = p3.freePoint("w-a");
		p3.click(f2[0], f2[1], 1);
		p3.closeChat();
		m.put("closesWithChat", !onClient(WindowMenu::isOpen));
		ev.result("WM.menu", allTrue(m), "observed", m);
	}

	/** Right-clicks the window at {@code at}, clicks the item; returns whether the item was there and active. */
	boolean item(String windowId, double[] at, String key) {
		if (at == null) return false;
		if (!(screen() instanceof net.minecraft.client.gui.screens.ChatScreen)) p3.openChat("");
		p3.click(at[0], at[1], 1);
		boolean ok = onClient(() -> windowId.equals(WindowMenu.windowId()) && WindowMenu.items().stream().anyMatch(i -> i.key().equals(key) && i.active()));
		int[] r = onClient(() -> WindowMenu.itemRect(key));
		if (!ok || r == null) {
			ctx.runOnClient(c -> WindowMenu.close());
			return false;
		}
		p3.cursor(r[0] + 4, r[1] + r[3] / 2.0);
		p3.click(r[0] + 4, r[1] + r[3] / 2.0, 0);
		t.waitT(2);
		return !onClient(WindowMenu::isOpen);
	}

	Boolean rightClickHas(String windowId, String key) {
		double[] at = p3.freePoint(windowId);
		if (at == null) return null;
		p3.click(at[0], at[1], 1);
		return onClient(() -> WindowMenu.itemRect(key) != null);
	}

	/** The settings list's Hide/Show button, the window screen's Visible button and the "show hidden" key. */
	void settingsAndKey() {
		reset();
		Map<String, Object> m = new LinkedHashMap<>();
		p4.open(() -> new ConfigScreen(null));
		m.put("hidePressed", p4.press("Hide") && config().window("w-a").hidden());
		m.put("labelSaysHidden", p4.widget("Window \"w-a\": Hush, Other (hidden)") != null || onClient(() -> screen().children().stream()
				.anyMatch(w -> w instanceof net.minecraft.client.gui.components.AbstractWidget a && a.getMessage().getString().contains("(hidden)"))));
		m.put("showPressed", p4.press("Show") && !config().window("w-a").hidden());
		ctx.setScreen(() -> null);
		p4.open(() -> new WindowScreen(new ConfigScreen(null), "w-b"));
		m.put("visibleNo", p4.press("Visible: Yes") && config().window("w-b").hidden() && p4.widget("Visible: No") != null);
		ctx.setScreen(() -> null);
		t.waitT(2);
		KeyMapping k = Keybinds.showHidden();
		m.put("keyUnboundByDefault", k.getDefaultKey().equals(InputConstants.UNKNOWN));
		ctx.runOnClient(c -> { k.setKey(InputConstants.Type.KEYSYM.getOrCreate(InputConstants.KEY_J)); KeyMapping.resetMapping(); });
		ctx.getInput().pressKey(InputConstants.KEY_J);
		t.waitT(3);
		m.put("keyShowsAll", !config().window("w-b").hidden());
		ctx.runOnClient(c -> { k.setKey(InputConstants.UNKNOWN); KeyMapping.resetMapping(); });
		ev.result("WM.settingsAndKey", allTrue(m), "observed", m);
	}

	/** Hiding writes {@code "hidden": true}; showing removes the key; an imported window is always shown. */
	void fileAndImport() {
		reset();
		Map<String, Object> m = new LinkedHashMap<>();
		ctx.runOnClient(c -> mgr().edit(new ConfigEdit.SetWindowHidden("w-a", true)));
		var wa = Phase2Tests.json(cfg()).getAsJsonArray("windows").get(0).getAsJsonObject();
		m.put("savedHidden", wa.has("hidden") && wa.get("hidden").getAsBoolean());
		LayoutTransfer.Export e = onClient(() -> LayoutTransfer.exportWindow(mgr().config(), "w-a"));
		LayoutTransfer.Parsed p = onClient(() -> LayoutTransfer.parse(e.text(), mgr().config()));
		boolean imported = p.plan() != null && onClient(() -> mgr().editAll(List.of(p.plan().edit())).applied());
		ExtendedConfig c = config();
		m.put("importedShown", imported && c.windows().size() == 3 && !c.windows().get(2).hidden());
		ctx.runOnClient(x -> mgr().edit(new ConfigEdit.SetWindowHidden("w-a", false)));
		wa = Phase2Tests.json(cfg()).getAsJsonArray("windows").get(0).getAsJsonObject();
		m.put("showRemovesKey", !wa.has("hidden"));
		write(cfg(), CONFIG.replace("\"id\": \"w-b\",", "\"id\": \"w-b\", \"hidden\": \"yes\","));
		ctx.runOnClient(x -> mgr().devSimulateRestart());
		m.put("badValueReported", config().issues().stream().anyMatch(i -> i.contains(".hidden")) && !config().window("w-b").hidden());
		ev.result("WM.fileAndImport", allTrue(m), "observed", m);
	}

	static boolean allTrue(Map<String, Object> m) {
		return m.values().stream().allMatch(v -> !(v instanceof Boolean b) || b);
	}
}
