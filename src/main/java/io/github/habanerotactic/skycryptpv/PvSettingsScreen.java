package io.github.habanerotactic.skycryptpv;

import io.github.habanerotactic.skycryptpv.ui.Ui;
import io.github.habanerotactic.skycryptpv.ui.UiEase;
import io.github.habanerotactic.skycryptpv.ui.UiTips;
import io.github.habanerotactic.skycryptpv.ui.UiWidgets;
import io.github.habanerotactic.skycryptpv.ui.UiWindow;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

public class PvSettingsScreen extends Screen {

	private static final int WIDTH = 724;
	private static final int HEIGHT = 446;
	private static final int TOP = 48;
	// right edge of each column
	private static final int LEFT_END = 338;
	private static final int RIGHT_END = WIDTH - 26;
	private static final int RIGHT = 376;
	private static final int ROW = 40;
	private static final int LEFT_ROWS = TOP + 184;
	private static final int RIGHT_ROWS = TOP + 66;
	private static final int HINT_ROWS = TOP + 314;

	@Nullable
	private final Screen parent;
	private final UiWindow window = new UiWindow(WIDTH, HEIGHT);
	private final UiTips tooltips = new UiTips();
	private final UiEase opening = new UiEase(60, 1);
	private final UiEase previewSize = new UiEase(50);
	private final UiEase previewBar = new UiEase(50);
	private final UiEase previewZoom = new UiEase(50);
	private UiWidgets.TextField itemBox;
	private UiWidgets.TextField defaultBox;

	public PvSettingsScreen(@Nullable Screen parent) {
		super(Component.literal("SkyCrypt PV Settings"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		// keep what was typed if the window gets resized
		String item = itemBox == null ? PvConfig.buttonItem : itemBox.getValue();
		String player = defaultBox == null ? PvConfig.defaultPlayer : defaultBox.getValue();
		tooltips.clear();
		Ui.forgetText();
		window.centre(width, height);

		// left: how the viewer looks
		int y = LEFT_ROWS;
		add(new UiWidgets.Choice(window, LEFT_END, y, "Style", "Simple", "Toolbar", PvConfig.simpleMode, simple -> PvConfig.simpleMode = simple),
				"Simple: just the page and a small ✕, like Lunar's /pv.\nToolbar: back/forward, player search box, zoom.");
		add(new UiWidgets.Slider(window, 166, y += ROW, 98, "Size", 60, 100, 10, PvConfig.panelSize,
						v -> v == 100 ? "Full screen" : v + "%", v -> PvConfig.panelSize = v),
				"Below full screen, the page is a centered panel and your game stays visible around it.");
		add(new UiWidgets.Slider(window, 166, y += ROW, 98, "Page zoom", 50, 200, 10, (int) Math.round(PvConfig.zoom * 100),
				v -> v + "%", v -> PvConfig.zoom = v / 100.0), null);
		toggle(LEFT_END, y += ROW, "Rounded corners", PvConfig.roundedCorners, on -> PvConfig.roundedCorners = on,
				"Only applies when Size is below full screen.");
		toggle(LEFT_END, y + ROW, "Keep browser warm", PvConfig.keepWarm, on -> PvConfig.keepWarm = on,
				"ON: the page stays loaded but frozen while closed, so /pv reopens instantly and profiles preload "
						+ "from the right-click menu.\nOFF: the page is shut down 15 s after you close it, so it uses "
						+ "nothing in the background, but /pv takes a few seconds longer.");

		// right: ways to open a profile
		y = RIGHT_ROWS;
		add(new UiWidgets.Choice(window, RIGHT_END, y, "/pv opens", "SkyCrypt", "Other mods", PvConfig.overridePv, on -> PvConfig.overridePv = on),
				"SkyCrypt: typing /pv opens this viewer.\nOther mods: /pv goes back to e.g. Skyblocker's own profile viewer "
						+ "(use /skycrypt for this one).\nApplies after you rejoin a server.");
		defaultBox = add(new UiWidgets.TextField(window, RIGHT_END, y += ROW, 170, "Default /pv", player, "yourself", 16),
				"Whose profile /pv opens when you don't type a name. Empty = yours.");
		itemBox = add(new UiWidgets.TextField(window, RIGHT_END, y += ROW, 170, "Button item", item, "minecraft:ender_eye", 100),
				"Item shown as the button in Hypixel's profile menu, e.g. minecraft:ender_eye or minecraft:player_head");
		toggle(RIGHT_END, y += ROW, "Click names in chat", PvConfig.chatPlainClick, on -> PvConfig.chatPlainClick = on,
				"ON: clicking the name of whoever sent a chat message opens their SkyCrypt.\n"
						+ "Turn OFF if another mod uses clicks in chat (e.g. copying messages). Holding your "
						+ "\"click any name\" key (see Keybinds) + click always works.");
		add(new UiWidgets.TextButton(window, RIGHT_END - 80, y + ROW - 13, 80, 26, "Change", Ui.Face.BODY, false, () -> {
			save();
			minecraft.gui.setScreen(new KeyBindsScreen(this, minecraft.options));
		}), "Opens Minecraft's Key Binds. Under \"SkyCrypt PV\": the look-at-player key and the \"click any name in chat\" key.");

		y = HINT_ROWS;
		toggle(RIGHT_END, y, "Chat hint", PvConfig.chatHint, on -> PvConfig.chatHint = on,
				"Shows \"Click to /pv Name\" when you hover a name in chat.");
		toggle(RIGHT_END, y + ROW, "Look hint", PvConfig.lookHint, on -> PvConfig.lookHint = on,
				"Shows \"Press J to /pv Name\" under the crosshair when you look at a player. The key still works with this off.");

		add(new UiWidgets.TextButton(window, WIDTH - 112, 9, 100, 28, "Done", Ui.Face.HEAD, true, this::onClose), null);
	}

	private <T extends AbstractWidget> T add(T widget, @Nullable String tooltip) {
		if (tooltip != null) {
			tooltips.put(widget, tooltip);
		}
		return addRenderableWidget(widget);
	}

	private void toggle(int right, int middle, String name, boolean on, Consumer<Boolean> set, String tooltip) {
		add(new UiWidgets.Toggle(window, right, middle, name, on, set), tooltip);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		Ui.pushScreen(graphics, opening.to(0));
		window.begin(graphics);
		Ui.box(0, 0, WIDTH, HEIGHT, 8, 0xFF12161B);
		Ui.round(2, 2, WIDTH - 4, TOP - 4, 6, 0xFF191F26);
		Ui.fill(2, TOP - 2, WIDTH - 4, 2, Ui.EDGE);
		Ui.icon("eye", 10, 5, 36);
		Ui.text(Ui.Face.TITLE, "SkyCrypt PV", 54, 32, Ui.TEXT);
		Ui.text(version(), 64 + Ui.width(Ui.Face.TITLE, "SkyCrypt PV"), 30, Ui.DIM);

		card(12, TOP + 10, 340, HEIGHT - TOP - 22, "Viewer");
		preview(26, TOP + 44, 312, 114);
		rows(26, LEFT_END, LEFT_ROWS, "Style", "Size", "Page zoom", "Rounded corners", "Keep browser warm");

		card(362, TOP + 10, 350, 236, "Opening profiles");
		rows(RIGHT, RIGHT_END, RIGHT_ROWS, "/pv opens", "Default /pv", "Button item", "Click names in chat", "Keybinds");
		itemStatus(graphics);

		card(362, TOP + 256, 350, HEIGHT - 12 - TOP - 256, "Hints");
		rows(RIGHT, RIGHT_END, HINT_ROWS, "Over names in chat", "Under the crosshair");
		Ui.end();
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		tooltips.draw(graphics, window, WIDTH, HEIGHT, mouseX, mouseY);
		graphics.pose().popMatrix();
	}

	private static void card(int x, int y, int w, int h, String title) {
		Ui.box(x, y, w, h, 8, Ui.CARD);
		Ui.text(Ui.Face.HEAD, title, x + 14, y + 25, Ui.ACCENT);
	}

	private static void rows(int left, int right, int middle, String... names) {
		for (String name : names) {
			Ui.fill(left, middle - ROW / 2, right - left, 2, Ui.LINE);
			Ui.text(name, left, middle + 4, Ui.TEXT);
			middle += ROW;
		}
	}

	private void itemStatus(GuiGraphicsExtractor graphics) {
		int middle = RIGHT_ROWS + ROW * 2;
		int x = RIGHT + 8 + Ui.even(Ui.width(Ui.Face.BODY, "Button item"));
		if (validItem(itemBox.getValue())) {
			ItemStack item = item(itemBox.getValue());
			if (item != null) {
				graphics.item(item, x, middle - 8);
			}
		} else {
			Ui.text("unknown", x, middle + 4, Ui.RED);
		}
	}

	// small picture of the viewer that follows the settings
	private void preview(int x, int y, int w, int h) {
		Ui.box(x, y, w, h, 6, 0xFF7FA9D6);
		x += 2;
		y += 2;
		w -= 4;
		h -= 4;
		Ui.fill(x, y + 70, w, h - 70, 0xFF5E9A45);
		Ui.fill(x, y + 70, w, 6, 0xFF79B85B);
		float size = previewSize.to(PvConfig.panelSize);
		int pageW = (int) (w * size / 200) * 2;
		int pageH = (int) (h * size / 200) * 2;
		int px = x + (w - pageW) / 4 * 2;
		int py = y + (h - pageH) / 4 * 2;
		boolean rounded = PvConfig.roundedCorners && PvConfig.panelSize < 100;
		if (rounded) {
			Ui.round(px, py, pageW, pageH, 8, 0xFF20262E);
		} else {
			Ui.fill(px, py, pageW, pageH, 0xFF20262E);
		}
		int bar = Math.round(previewBar.to(PvConfig.simpleMode ? 0 : 1) * 14);
		if (bar > 0) {
			if (rounded) {
				Ui.round(px, py, pageW, bar + 8, 8, Ui.FIELD);
				Ui.fill(px, py + bar, pageW, 8, 0xFF20262E);
			} else {
				Ui.fill(px, py, pageW, bar, Ui.FIELD);
			}
			// the buttons are at the bottom of the bar, so they come down with it
			if (bar >= 11) {
				Ui.fill(px + 8, py + bar - 9, 4, 4, Ui.ACCENT);
				Ui.fill(px + 16, py + bar - 9, 4, 4, Ui.ACCENT);
				Ui.fill(px + 26, py + bar - 10, pageW - 40, 6, 0xFF39434E);
			}
		} else {
			Ui.fill(px + pageW - 12, py + 6, 6, 6, 0xFF8B97A3);
		}
		// a player and some stats, cut off at the edge like the real page
		float zoom = previewZoom.to((float) PvConfig.zoom);
		int right = px + pageW - 8;
		int bottom = py + pageH - 6;
		int left = px + 8;
		int top = py + bar + 8;
		block(left, top, 22 * zoom, 44 * zoom, right, bottom, Ui.ACCENT_BG);
		block(left + 5 * zoom, top + 4 * zoom, 12 * zoom, 12 * zoom, right, bottom, Ui.ACCENT);
		float[] lengths = {110, 76, 94, 60, 102, 84, 70, 98};
		for (int i = 0; i < lengths.length; i++) {
			block(left + 30 * zoom, top + i * 10 * zoom, lengths[i] * zoom, 5 * zoom, right - (PvConfig.simpleMode ? 8 : 0), bottom, 0xFF4A5663);
			block(left + 150 * zoom, top + i * 10 * zoom, lengths[7 - i] * zoom, 5 * zoom, right - (PvConfig.simpleMode ? 8 : 0), bottom, 0xFF39434E);
		}
	}

	private static void block(float x, float y, float w, float h, int right, int bottom, int colour) {
		int x1 = Math.round(x);
		int y1 = Math.round(y);
		int x2 = Math.min(right, Math.round(x + w));
		int y2 = Math.min(bottom, Math.round(y + h));
		if (x2 > x1 && y2 > y1) {
			Ui.fill(x1, y1, x2 - x1, y2 - y1, colour);
		}
	}

	private static String version() {
		return FabricLoader.getInstance().getModContainer(SkyCryptPV.MOD_ID)
				.map(mod -> mod.getMetadata().getVersion().getFriendlyString().replaceFirst("\\+.*", "")).orElse("");
	}

	@Override
	public void onClose() {
		save();
		minecraft.gui.setScreen(parent);
	}

	private void save() {
		String item = itemBox.getValue().trim();
		PvConfig.buttonItem = validItem(item) ? item : "minecraft:ender_eye";
		ProfileMenuButton.reloadIcon();
		PvConfig.defaultPlayer = defaultBox.getValue().trim();
		PvConfig.save();
	}

	// null on the title screen, items only load once you join a world
	@Nullable
	private static ItemStack item(String id) {
		Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id.trim()));
		return BuiltInRegistries.ITEM.wrapAsHolder(item).areComponentsBound() ? new ItemStack(item) : null;
	}

	private static boolean validItem(String id) {
		Identifier parsed = Identifier.tryParse(id.trim());
		return parsed != null && BuiltInRegistries.ITEM.containsKey(parsed);
	}

}
