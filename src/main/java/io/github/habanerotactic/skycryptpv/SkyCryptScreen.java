package io.github.habanerotactic.skycryptpv;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import io.github.habanerotactic.skycryptpv.ui.Ui;
import io.github.habanerotactic.skycryptpv.ui.UiEase;
import io.github.habanerotactic.skycryptpv.ui.UiTips;
import io.github.habanerotactic.skycryptpv.ui.UiWidgets;
import io.github.habanerotactic.skycryptpv.ui.UiWindow;
import net.dimaskama.mcef.api.MCEFApi;
import net.dimaskama.mcef.api.MCEFBrowser;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.cef.browser.CefBrowser;
import org.cef.browser.SkyCryptPvCef;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

// the viewer. page renders at the real window resolution so text stays sharp
public class SkyCryptScreen extends Screen {

	// in toolbar units
	private static final int BAR = 36;
	private static final int CORNER_RADIUS = 6;
	private static final int BAR_BORDER = 0xFF34343A;
	private static final int BACKGROUND = 0xFF141416;
	// wheel notch = 1, trackpads send small fractions
	private static final double WHEEL_PX = 100.0;
	private static final double TRACKPAD_PX = 10.0;
	// if chromium hasn't painted for this long, poke it (see tick())
	private static final long PAINT_WATCHDOG_MS = 2000;

	@Nullable
	private MCEFBrowser browser;
	@Nullable
	private String error;
	private String url;
	private String currentUrl;
	private final UiTips tips = new UiTips();
	private final UiEase opening = new UiEase(60, 1);
	private UiWindow bar;
	private EditBox nameBox;
	private UiWidgets.IconButton backButton;
	private UiWidgets.IconButton forwardButton;
	private UiWidgets.IconButton favouriteButton;
	private UiWidgets.IconButton closeButton;
	private EditBox findBox;
	private boolean finding;
	private int zoomLabelX;
	private int brandLeft, brandRight;
	private int pageLeft, pageTop, pageWidth, pageHeight;
	private int barTop;
	private boolean browserFocused = true;
	private long zoomChangedAt = -1;
	private int zoomCheckTicks;
	private double scrollRemainder;
	private long lastPreciseScroll;
	private String shownPlayer = "";
	private long lastNudge;
	private int nudges;

	public SkyCryptScreen(String url) {
		super(Component.literal("SkyCrypt"));
		this.url = url;
		this.currentUrl = url;
	}

	public void load(String url) {
		this.url = url;
		this.currentUrl = url;
		browser = PvBrowser.open(url);
		focusBrowser();
	}

	@Nullable
	public MCEFBrowser browser() {
		return browser;
	}

	public String currentUrl() {
		return currentUrl;
	}

	public long millisSinceLastPaint() {
		return PvBrowser.millisSinceLastPaint();
	}

	@Override
	protected void init() {
		int[] rect = pageRect(width, height);
		pageLeft = rect[0];
		pageTop = rect[1];
		pageWidth = rect[2];
		pageHeight = rect[3];

		Ui.forgetText();
		tips.clear();
		int barWidth = PvConfig.simpleMode ? width : pageWidth;
		float scale = barScale(barWidth);
		bar = new UiWindow((int) (barWidth * Ui.guiScale() / scale), BAR);
		bar.scale = scale;
		if (!PvConfig.simpleMode) {
			barTop = pageTop - barHeight(barWidth);
			bar.x = pageLeft;
			bar.y = barTop;
		}
		Ui.measureAt(scale);

		// simple mode: toolbar widgets still exist for shortcuts, just hidden
		backButton = toolbar(icon(4, "back", "Back", this::goBack));
		forwardButton = toolbar(icon(36, "forward", "Forward", this::goForward));
		toolbar(icon(68, "reload", "Reload", this::reload));
		int x = 104;

		int right = bar.width - 32;
		if (PvConfig.simpleMode) {
			// just a small x on the corner
			UiWindow corner = new UiWindow(22, 22);
			corner.scale = scale;
			float size = 22 * corner.perUnit();
			corner.x = pageLeft + pageWidth - size;
			corner.y = pageTop >= size + 2 ? pageTop - size - 2 : pageTop + 1;
			closeButton = new UiWidgets.IconButton(corner, 0, 0, 22, "close", "Close", this::onClose);
		} else {
			closeButton = icon(right, "close", "Close", this::onClose);
		}
		addRenderableWidget(closeButton);
		tips.put(closeButton, "Close (Esc)");
		int browserWidth = Ui.even(Ui.width(Ui.Face.BODY, "Browser")) + 22;
		right -= browserWidth + 6;
		var openButton = toolbar(new UiWidgets.TextButton(bar, right, 3, browserWidth, 28, "Browser", Ui.Face.BODY, false,
				() -> Util.getPlatform().openUri(currentUrl)));
		tips.put(openButton, "Open this page in your normal web browser");
		right -= 34;
		tips.put(toolbar(icon(right, "plus", "Zoom in", () -> changeZoom(0.1))), "Zoom in (Ctrl/Cmd +)");
		right -= 48;
		zoomLabelX = right + 24;
		right -= 28;
		tips.put(toolbar(icon(right, "minus", "Zoom out", () -> changeZoom(-0.1))), "Zoom out (Ctrl/Cmd -)");
		right -= 34;
		favouriteButton = toolbar(icon(right, "star_empty", "Favourite", this::toggleFavourite));
		updateFavouriteButton();

		int goWidth = 38;
		int boxWidth = Math.clamp((right - 8 - goWidth - 4 - x) / 2 * 2, 60, 190);
		String previous = nameBox != null ? nameBox.getValue() : playerFromUrl(currentUrl);
		nameBox = toolbar(new UiWidgets.TextField(bar, x + boxWidth, 17, boxWidth, "Player", previous, "Player [profile]", 48));
		toolbar(new UiWidgets.TextButton(bar, x + boxWidth + 4, 3, goWidth, 28, "Go", Ui.Face.BODY, true, this::submitName));
		brandLeft = x + boxWidth + 4 + goWidth + 8;
		brandRight = right - 8;

		UiWindow find = new UiWindow(240, 40);
		find.scale = scale;
		find.x = pageLeft + pageWidth - 240 * find.perUnit() - 6;
		find.y = pageTop + 2;
		String previousFind = findBox != null ? findBox.getValue() : "";
		findBox = new UiWidgets.TextField(find, 236, 18, 232, "Find", previousFind, "Find on page (Enter = next)", 100);
		findBox.setResponder(text -> runFind(text, true, false));
		findBox.setVisible(finding);
		addRenderableWidget(findBox);

		createBrowserIfReady();
		resizeBrowser();
	}

	private <T extends AbstractWidget> T toolbar(T widget) {
		return PvConfig.simpleMode ? widget : addRenderableWidget(widget);
	}

	// the toolbar sits on top of the page and they shrink together
	public static int[] pageRect(int screenWidth, int screenHeight) {
		double size = PvConfig.panelSize / 100.0;
		int w = Math.max(1, (int) Math.round(screenWidth * size));
		int h = Math.max(1, (int) Math.round(screenHeight * size));
		int bar = barHeight(w);
		return new int[]{(screenWidth - w) / 2, (screenHeight - h) / 2 + bar, w, Math.max(1, h - bar)};
	}

	private UiWidgets.IconButton icon(int x, String icon, String name, Runnable press) {
		UiWidgets.IconButton button = new UiWidgets.IconButton(bar, x, 3, 28, icon, name, press);
		tips.put(button, name);
		return button;
	}

	// real pixels per toolbar unit. shrinks if it's too narrow to fit everything
	private static float barScale(int barWidth) {
		float gui = Ui.guiScale();
		float room = barWidth * gui / 480;
		float scale = Ui.snap(gui * 0.75F);
		while (scale > room && scale > 1) {
			scale = Ui.step(scale, -1);
		}
		return Math.min(scale, room);
	}

	// in gui pixels
	private static int barHeight(int barWidth) {
		return PvConfig.simpleMode ? 0 : (int) Math.ceil(BAR * barScale(barWidth) / Ui.guiScale());
	}

	@Override
	protected void setInitialFocus() {
		// keep focus on the page, not the first button
	}

	private void createBrowserIfReady() {
		if (browser != null || error != null || !PvBrowser.isReady()) {
			return;
		}
		browser = PvBrowser.open(url);
		error = PvBrowser.error();
		if (browser != null) {
			resizeBrowser();
			boolean focused = browserFocused;
			withBrowser(b -> b.setFocus(focused));
		}
	}

	private void resizeBrowser() {
		if (browser != null) {
			int scale = scale();
			PvBrowser.resize(pageWidth * scale, pageHeight * scale);
		}
	}

	private void withBrowser(Consumer<MCEFBrowser> action) {
		if (browser != null) {
			PvBrowser.call(action);
		}
	}

	@Override
	public void tick() {
		createBrowserIfReady();
		if (browser == null) {
			backButton.active = false;
			forwardButton.active = false;
			return;
		}
		CefBrowser cef = browser.getCefBrowser();

		// re-zooming re-lays out the whole page, so only do it once the user stops clicking +/-
		// or if chromium reset it (new pages start at 100%)
		long now = Util.getMillis();
		if (zoomChangedAt >= 0) {
			if (now - zoomChangedAt > 250) {
				zoomChangedAt = -1;
				PvBrowser.applyZoom();
			}
		} else if (++zoomCheckTicks >= 10) {
			zoomCheckTicks = 0;
			if (Math.abs(cef.getZoomLevel() - PvBrowser.targetZoomLevel()) > 0.01) {
				PvBrowser.applyZoom();
			}
		}

		backButton.active = cef.canGoBack();
		forwardButton.active = cef.canGoForward();
		String pageUrl = cef.getURL();
		if (pageUrl != null && !pageUrl.isEmpty()) {
			currentUrl = pageUrl;
		}
		String player = playerFromUrl(currentUrl);
		if (!nameBox.isFocused() && !player.equals(shownPlayer)) {
			shownPlayer = player;
			nameBox.setValue(player);
			updateFavouriteButton();
		}

		// a static page stops painting normally, so just resend the size and ask for a repaint
		// (also fixes the page if chromium lost its size)
		if (PvBrowser.millisSinceLastPaint() > PAINT_WATCHDOG_MS && now - lastNudge > PAINT_WATCHDOG_MS) {
			lastNudge = now;
			if (nudges++ == 3) {
				SkyCryptPV.LOGGER.info("Browser hasn't painted for a while; still nudging it");
			}
			resizeBrowser();
			withBrowser(b -> SkyCryptPvCef.invalidate(b.getCefBrowser()));
		}
	}

	@Override
	public void removed() {
		// browser stays alive so the next /pv is instant
		withBrowser(b -> b.setFocus(false));
		browser = null;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private void goBack() {
		if (browser != null && browser.getCefBrowser().canGoBack()) {
			withBrowser(b -> b.getCefBrowser().goBack());
		}
	}

	private void goForward() {
		if (browser != null && browser.getCefBrowser().canGoForward()) {
			withBrowser(b -> b.getCefBrowser().goForward());
		}
	}

	private void reload() {
		withBrowser(b -> b.getCefBrowser().reload());
	}

	// chromium's built-in find
	private void runFind(String text, boolean forward, boolean findNext) {
		if (text.isBlank()) {
			withBrowser(b -> b.getCefBrowser().stopFinding(true));
		} else {
			withBrowser(b -> b.getCefBrowser().find(text, forward, false, findNext));
		}
	}

	private void openFind() {
		finding = true;
		findBox.setVisible(true);
		unfocusBrowser();
		setFocused(findBox);
		findBox.setFocused(true);
		if (!findBox.getValue().isBlank()) {
			runFind(findBox.getValue(), true, false);
		}
	}

	private void closeFind() {
		finding = false;
		findBox.setVisible(false);
		withBrowser(b -> b.getCefBrowser().stopFinding(true));
		focusBrowser();
	}

	private void toggleFavourite() {
		String player = playerFromUrl(currentUrl);
		if (!player.isEmpty()) {
			PvConfig.toggleFavourite(player);
			updateFavouriteButton();
		}
	}

	private void updateFavouriteButton() {
		if (favouriteButton == null) {
			return;
		}
		String player = playerFromUrl(currentUrl);
		boolean starred = !player.isEmpty() && PvConfig.isFavourite(player);
		favouriteButton.setIcon(starred ? "star" : "star_empty", starred ? Ui.YELLOW : Ui.TEXT);
		tips.put(favouriteButton, starred
				? "Remove " + player + " from favourites"
				: "Add " + player + " to favourites (suggested first by /pv)");
	}

	private void submitName() {
		String[] parts = nameBox.getValue().trim().split("\\s+");
		if (parts[0].isEmpty()) {
			return;
		}
		shownPlayer = parts[0];
		load(SkyCryptPV.statsUrl(parts[0], parts.length > 1 ? parts[1] : null));
	}

	private void changeZoom(double delta) {
		PvConfig.zoom = PvConfig.clampZoom(PvConfig.zoom + delta);
		PvConfig.save();
		zoomChangedAt = Util.getMillis();
	}

	private void resetZoom() {
		PvConfig.zoom = 1.0;
		PvConfig.save();
		zoomChangedAt = Util.getMillis();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		if (PvConfig.panelSize >= 100 || minecraft.level == null) {
			graphics.fill(0, 0, width, height, BACKGROUND);
		} else {
			// panel mode: dim the game instead of hiding it
			graphics.fill(0, 0, width, height, 0x70000000);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		Ui.pushScreen(graphics, opening.to(0));
		if (PvConfig.panelSize < 100 && minecraft.level != null && !roundedCorners()) {
			int top = PvConfig.simpleMode ? pageTop : barTop;
			graphics.fill(pageLeft - 1, top - 1, pageLeft + pageWidth + 1, pageTop + pageHeight + 1, BAR_BORDER);
		}
		// until chromium switches page, the texture still shows the old one
		boolean switching = PvBrowser.pendingUrl() != null;
		GpuTextureView page = browser != null && !switching ? browser.getTextureView() : null;
		if (page != null) {
			if (roundedCorners()) {
				blitRounded(graphics, page);
			} else {
				graphics.blit(page, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR),
						pageLeft, pageTop, pageLeft + pageWidth, pageTop + pageHeight, 0.0F, 1.0F, 0.0F, 1.0F);
			}
		} else {
			if (!PvConfig.simpleMode) {
				fillRounded(graphics, pageTop, pageTop + pageHeight, false, BACKGROUND);
			}
			drawStatus(graphics);
		}

		if (!PvConfig.simpleMode) {
			fillRounded(graphics, barTop, pageTop, true, Ui.PANEL);
			bar.begin(graphics);
			Ui.fill(0, BAR - 2, bar.width, 2, Ui.EDGE);
			Ui.textCentre(Ui.Face.BODY, Math.round(PvConfig.zoom * 100) + "%", zoomLabelX, 21, Ui.DIM);
			Ui.end();
		}
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		drawPoweredBy(graphics);
		tips.draw(graphics, bar, bar.width, (int) bar.unitY(height), mouseX, mouseY);
		graphics.pose().popMatrix();

		if (browser != null && isOverPage(mouseX, mouseY) && !isOverOurs(mouseX, mouseY)) {
			graphics.requestCursor(browser.getCursorType());
		}
	}

	// "Powered by SkyCrypt" (skycrypt asked for this). in the toolbar if there's room, otherwise under the panel
	private void drawPoweredBy(GuiGraphicsExtractor graphics) {
		bar.begin(graphics);
		int by = Ui.width(Ui.Face.BODY, "Powered by ");
		int w = Ui.even(by + Ui.width(Ui.Face.BODY, "SkyCrypt"));
		int x;
		int y;
		if (!PvConfig.simpleMode && brandRight - brandLeft >= w) {
			x = (brandLeft + brandRight - w) / 2;
			y = 21;
		} else {
			int bottom = (int) bar.unitY(pageTop + pageHeight);
			x = (int) bar.unitX(pageLeft + pageWidth) - w - 8;
			y = bottom + 17;
			if (y + 6 > bar.unitY(height)) {
				y = bottom - 10;
				Ui.round(x - 8, y - 15, w + 16, 22, 6, 0xD0101418);
			}
		}
		Ui.text("Powered by ", x, y, Ui.DIM);
		Ui.text("SkyCrypt", x + by, y, 0xFF22C55E);
		Ui.end();
	}

	private static boolean roundedCorners() {
		return PvConfig.roundedCorners && PvConfig.panelSize < 100;
	}

	// same corners as the page, for the toolbar (top ones) and the empty page (bottom ones)
	private void fillRounded(GuiGraphicsExtractor graphics, int top, int bottom, boolean roundTop, int colour) {
		int s = scale();
		int x0 = pageLeft * s;
		int x1 = (pageLeft + pageWidth) * s;
		int y0 = top * s;
		int y1 = bottom * s;
		int r = roundedCorners() ? Math.min(CORNER_RADIUS * s, y1 - y0) : 0;
		graphics.pose().pushMatrix();
		graphics.pose().scale(1.0F / s, 1.0F / s);
		graphics.fill(x0, roundTop ? y0 + r : y0, x1, roundTop ? y1 : y1 - r, colour);
		for (int i = 0; i < r; i++) {
			int inset = inset(r, i);
			int y = roundTop ? y0 + i : y1 - 1 - i;
			graphics.fill(x0 + inset, y, x1 - inset, y + 1, colour);
		}
		graphics.pose().popMatrix();
	}

	// how far in a rounded corner starts, i rows from the edge
	private static int inset(int r, int i) {
		double dy = r - i - 0.5;
		return (int) Math.round(r - Math.sqrt(r * r - dy * dy));
	}

	// rounded corners: middle in one go, edge rows as 1px strips, in real pixels so the curve is smooth
	private void blitRounded(GuiGraphicsExtractor graphics, GpuTextureView page) {
		var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		int s = scale();
		int x0 = pageLeft * s;
		int y0 = pageTop * s;
		int w = pageWidth * s;
		int h = pageHeight * s;
		int r = Math.min(CORNER_RADIUS * s, Math.min(w, h) / 2);
		// the top is square when the toolbar's on it
		int rt = PvConfig.simpleMode ? r : 0;
		graphics.pose().pushMatrix();
		graphics.pose().scale(1.0F / s, 1.0F / s);
		graphics.blit(page, sampler, x0, y0 + rt, x0 + w, y0 + h - r, 0.0F, 1.0F, (float) rt / h, (float) (h - r) / h);
		for (int i = 0; i < r; i++) {
			int inset = inset(r, i);
			float u0 = (float) inset / w;
			float u1 = (float) (w - inset) / w;
			if (i < rt) {
				graphics.blit(page, sampler, x0 + inset, y0 + i, x0 + w - inset, y0 + i + 1,
						u0, u1, (float) i / h, (float) (i + 1) / h);
			}
			int bottom = h - 1 - i;
			graphics.blit(page, sampler, x0 + inset, y0 + bottom, x0 + w - inset, y0 + bottom + 1,
					u0, u1, (float) bottom / h, (float) (bottom + 1) / h);
		}
		graphics.pose().popMatrix();
	}

	private void drawStatus(GuiGraphicsExtractor graphics) {
		if (error != null) {
			drawStatus(graphics, "The browser didn't start", Ui.RED, error, "The profile still opens in your normal browser");
			return;
		}
		MCEFApi.Initialization init = MCEFApi.initialize();
		String message;
		String detail = null;
		if (browser != null) {
			String player = playerFromUrl(PvBrowser.pendingUrl() != null ? PvBrowser.pendingUrl() : currentUrl);
			message = player.isEmpty() ? "Loading SkyCrypt..." : "Loading " + player + "...";
		} else {
			float percent = init.getPercentage();
			String progress = percent >= 0 ? String.format(" %.0f%%", percent) : "";
			message = switch (init.getStage()) {
				case DOWNLOADING -> "Downloading Chromium" + progress;
				case EXTRACTING -> "Extracting Chromium" + progress;
				case INSTALL, INITIALIZING, NOT_STARTED, DONE -> "Starting Chromium...";
			};
			if (init.getStage() == MCEFApi.Initialization.Stage.DOWNLOADING
					|| init.getStage() == MCEFApi.Initialization.Stage.EXTRACTING) {
				detail = "One-time setup (about 150 MB), only on the first launch.";
			}
		}
		drawStatus(graphics, message, Ui.TEXT, detail);
	}

	// box in the middle of the page
	private void drawStatus(GuiGraphicsExtractor graphics, String title, int colour, String... lines) {
		int w = Ui.width(Ui.Face.HEAD, title);
		int h = 88;
		for (String line : lines) {
			if (line != null) {
				w = Math.max(w, Ui.width(Ui.Face.BODY, line));
				h += 20;
			}
		}
		w = w / 2 * 2 + 48;
		float unit = bar.perUnit();
		Ui.begin(graphics, pageLeft + (pageWidth - w * unit) / 2, pageTop + (pageHeight - h * unit) / 2, bar.scale);
		Ui.box(0, 0, w, h, 8, Ui.PANEL);
		Ui.icon("eye", w / 2 - 18, 12, 36);
		Ui.textCentre(Ui.Face.HEAD, title, w / 2, 70, colour);
		int y = 92;
		for (String line : lines) {
			if (line != null) {
				Ui.textCentre(Ui.Face.BODY, line, w / 2, y, Ui.DIM);
				y += 20;
			}
		}
		Ui.end();
	}

	private int scale() {
		return minecraft.getWindow().getGuiScale();
	}

	private boolean isOverPage(double x, double y) {
		return x >= pageLeft && x < pageLeft + pageWidth && y >= pageTop && y < pageTop + pageHeight;
	}

	private boolean isOverBar(double x, double y) {
		return !PvConfig.simpleMode && x >= pageLeft && x < pageLeft + pageWidth && y >= barTop && y < pageTop;
	}

	// the find box and simple mode's x sit on top of the page
	private boolean isOverOurs(double x, double y) {
		return closeButton.isMouseOver(x, y) || findBox.isMouseOver(x, y);
	}

	private int pageX(double x) {
		return (int) ((x - pageLeft) * scale());
	}

	private int pageY(double y) {
		return (int) ((y - pageTop) * scale());
	}

	private MouseButtonEvent toPage(MouseButtonEvent event) {
		return new MouseButtonEvent(pageX(event.x()), pageY(event.y()), event.buttonInfo());
	}

	private void focusBrowser() {
		browserFocused = true;
		setFocused(null);
		if (nameBox != null) {
			nameBox.setFocused(false);
		}
		if (findBox != null) {
			findBox.setFocused(false);
		}
		withBrowser(b -> b.setFocus(true));
	}

	private void unfocusBrowser() {
		browserFocused = false;
		withBrowser(b -> b.setFocus(false));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (browser != null && isOverPage(event.x(), event.y()) && !isOverOurs(event.x(), event.y())) {
			focusBrowser();
			switch (event.button()) {
				case GLFW.GLFW_MOUSE_BUTTON_4 -> goBack();
				case GLFW.GLFW_MOUSE_BUTTON_5 -> goForward();
				default -> {
					MouseButtonEvent pageEvent = toPage(event);
					withBrowser(b -> b.onMouseClicked(pageEvent, doubled));
				}
			}
			return true;
		}
		unfocusBrowser();
		if (super.mouseClicked(event, doubled)) {
			return true;
		}
		// click outside the panel to close
		if (PvConfig.panelSize < 100 && !isOverBar(event.x(), event.y())) {
			onClose();
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		MouseButtonEvent pageEvent = toPage(event);
		withBrowser(b -> b.onMouseReleased(pageEvent));
		return super.mouseReleased(event);
	}

	@Override
	public void mouseMoved(double x, double y) {
		int pageX = pageX(x);
		int pageY = pageY(y);
		withBrowser(b -> b.onMouseMoved(pageX, pageY));
		super.mouseMoved(x, y);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
		if (browser == null || !isOverPage(x, y)) {
			return super.mouseScrolled(x, y, horizontal, vertical);
		}
		long now = Util.getMillis();
		if (vertical != Math.rint(vertical)) {
			lastPreciseScroll = now;
		}
		double cssPixels = now - lastPreciseScroll < 500 ? TRACKPAD_PX : WHEEL_PX;
		scrollRemainder += vertical * cssPixels * PvBrowser.zoomFactor();
		int pixels = (int) scrollRemainder;
		scrollRemainder -= pixels;
		int pageX = pageX(x);
		int pageY = pageY(y);
		withBrowser(b -> SkyCryptPvCef.scroll(b.getCefBrowser(), pageX, pageY, pixels));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (findBox.isFocused()) {
			switch (key) {
				case GLFW.GLFW_KEY_ESCAPE -> closeFind();
				case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER ->
						runFind(findBox.getValue(), (event.modifiers() & GLFW.GLFW_MOD_SHIFT) == 0, true);
				default -> {
					return super.keyPressed(event);
				}
			}
			return true;
		}
		if (key == GLFW.GLFW_KEY_ESCAPE) {
			onClose();
			return true;
		}
		if (nameBox.isFocused()) {
			if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
				submitName();
				return true;
			}
			return super.keyPressed(event);
		}
		if ((event.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0) {
			switch (key) {
				case GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_KP_ADD -> changeZoom(0.1);
				case GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_KP_SUBTRACT -> changeZoom(-0.1);
				case GLFW.GLFW_KEY_0, GLFW.GLFW_KEY_KP_0 -> resetZoom();
				case GLFW.GLFW_KEY_R -> reload();
				case GLFW.GLFW_KEY_LEFT_BRACKET -> goBack();
				case GLFW.GLFW_KEY_RIGHT_BRACKET -> goForward();
				case GLFW.GLFW_KEY_F -> openFind();
				case GLFW.GLFW_KEY_L -> {
					if (PvConfig.simpleMode) {
						break;
					}
					unfocusBrowser();
					setFocused(nameBox);
					nameBox.setFocused(true);
				}
				default -> {
					if (browserFocused) {
						withBrowser(b -> b.onKeyPressed(event));
					}
				}
			}
			return true;
		}
		if (browserFocused && browser != null) {
			withBrowser(b -> b.onKeyPressed(event));
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		if (browserFocused && browser != null) {
			withBrowser(b -> b.onKeyReleased(event));
			return true;
		}
		return super.keyReleased(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (browserFocused && browser != null && !nameBox.isFocused()) {
			withBrowser(b -> b.onCharTyped(event));
			return true;
		}
		return super.charTyped(event);
	}

	/** "https://sky.shiiyu.moe/stats/Name/Profile#Inventory" -> "Name" */
	private static String playerFromUrl(String url) {
		int start = url.indexOf("/stats/");
		if (start < 0) {
			return "";
		}
		String rest = url.substring(start + "/stats/".length());
		int end = rest.length();
		for (char c : new char[]{'/', '?', '#'}) {
			int i = rest.indexOf(c);
			if (i >= 0) {
				end = Math.min(end, i);
			}
		}
		return URLDecoder.decode(rest.substring(0, end), StandardCharsets.UTF_8);
	}

}
