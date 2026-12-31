package io.github.habanerotactic.skycryptpv;

import com.mojang.blaze3d.platform.Window;
import de.keksuccino.rinku.Rinku;
import de.keksuccino.rinku.binarydownload.RinkuDownloadListener;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.cef.CefApp;
import org.cef.browser.CefDevToolsClient;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// one browser for the whole session so /pv doesn't have to start chromium every time
public final class PvBrowser {

	// all chromium calls go through this thread. on mac, calling from the main thread runs stuff
	// synchronously deep in the game's stack and overflows it, which froze the page
	private static final ExecutorService CHROMIUM = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "SkyCrypt PV browser");
		thread.setDaemon(true);
		return thread;
	});

	@Nullable
	private static PvPage browser;
	@Nullable
	private static String error;
	private static final String MOD_VERSION = FabricLoader.getInstance().getModContainer("skycrypt-pv")
			.map(mod -> mod.getMetadata().getVersion().getFriendlyString().replaceAll("\\+.*", ""))
			.orElse("1.0.0");

	private static final Pattern CHROMIUM_VERSION = Pattern.compile("chromium-(\\d+)\\.");
	// only for logging failed requests
	@Nullable
	private static CefDevToolsClient devTools;
	private static volatile int autoRetries;
	private static final long FREEZE_AFTER_MS = 15_000;
	// sometimes an ad never finishes, so the page says it's loading forever
	private static final long FREEZE_LOADING_AFTER_MS = 45_000;
	private static boolean active = true;
	private static long lastUsed;
	@Nullable
	private static String pendingUrl;
	private static int retries;
	private static int idleTicks;

	private PvBrowser() {
	}

	// close the page before rinku shuts chromium down
	public static void registerShutdown() {
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			if (browser != null) {
				browser.close();
				browser = null;
			}
			exitWhenOnlySwingIsLeft(Thread.currentThread());
		});
	}

	// on mac chromium needs the main thread to close, and rinku doesn't wait for it. so keep pumping events until it's
	// done, otherwise both wait on each other and the watchdog crashes the game
	public static void waitForChromiumToClose() {
		if (Util.getPlatform() != Util.OS.OSX) {
			return;
		}
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
		while (CefApp.getState() == CefApp.CefAppState.SHUTTING_DOWN && System.nanoTime() < deadline) {
			GLFW.glfwPollEvents();
			try {
				Thread.sleep(5);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return;
			}
		}
	}

	// chromium's java part starts swing's threads, and on mac they sometimes kept running after the game had closed
	// until minecraft's watchdog counted it as a crash. so once nothing else is left, exit like normal
	private static void exitWhenOnlySwingIsLeft(Thread game) {
		Thread thread = new Thread(() -> {
			try {
				game.join();
				while (Thread.getAllStackTraces().keySet().stream().anyMatch(t -> !t.isDaemon()
						&& !t.getName().startsWith("AWT-") && !t.getName().equals("DestroyJavaVM"))) {
					Thread.sleep(50);
				}
				System.exit(0);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}, "SkyCrypt PV exit");
		thread.setDaemon(true);
		thread.start();
	}

	// skycrypt's cloudflare blocks unusual user agents (500s on profile data), so use chromium's normal one with
	// SkyCryptPV/<version> added so skycrypt can tell it's the mod (they ok'd this). set in CefUtilMixin.
	// the version has to match the real one or the bot check loops, and rinku updates on its own
	public static String userAgentProduct() {
		String chromium = "151";
		try {
			Matcher version = CHROMIUM_VERSION.matcher(
					Files.readString(Path.of(System.getProperty("jcef.path"), "DISTRIBUTION-MANIFEST.json")));
			if (version.find()) {
				chromium = version.group(1);
			}
		} catch (IOException | RuntimeException e) {
			SkyCryptPV.LOGGER.warn("Couldn't read the Chromium version, using {}", chromium, e);
		}
		return "Chrome/" + chromium + ".0.0.0 SkyCryptPV/" + MOD_VERSION;
	}

	// rinku downloads and starts chromium by itself while the game's loading
	public static boolean isReady() {
		return Rinku.isInitialized();
	}

	@Nullable
	public static PvPage get() {
		return browser;
	}

	@Nullable
	public static String error() {
		if (error == null && !isReady()) {
			if (RinkuDownloadListener.INSTANCE.isFailed()) {
				return "Rinku couldn't download Chromium. Check your internet and restart the game";
			}
			if (!Rinku.isInitializationAllowed()) {
				return "Rinku couldn't start Chromium. Restarting the game might fix it";
			}
		}
		return error;
	}

	public static long millisSinceLastPaint() {
		return browser == null ? 0 : Util.getMillis() - browser.lastPaint();
	}

	// doesn't reload if it's already on that page, so reopening is instant
	@Nullable
	public static PvPage open(String url) {
		setActive(true);
		if (browser == null) {
			create(url);
			pendingUrl = browser != null ? url : null;
		} else if (sameUrl(url, browser.getURL())) {
			pendingUrl = null;
		} else if (!sameUrl(url, pendingUrl)) {
			pendingUrl = url;
			retries = 0;
			call(b -> b.loadURL(url));
		}
		return browser;
	}

	@Nullable
	public static String pendingUrl() {
		return pendingUrl;
	}

	// chromium sometimes drops a load if another one is still starting (like the warm-up),
	// so keep retrying until it shows
	public static void tick() {
		if (browser == null) {
			return;
		}
		// freeze the page when nobody's looking at it
		boolean viewing = Minecraft.getInstance().gui.screen() instanceof SkyCryptScreen;
		if (viewing) {
			lastUsed = Util.getMillis();
		} else if (active && pendingUrl == null
				&& Util.getMillis() - lastUsed > (browser.isLoading() ? FREEZE_LOADING_AFTER_MS : FREEZE_AFTER_MS)) {
			if (PvConfig.keepWarm) {
				setActive(false);
			} else {
				closeBrowser();
				return;
			}
		}
		if (pendingUrl == null) {
			return;
		}
		if (sameUrl(pendingUrl, browser.getURL())) {
			pendingUrl = null;
		} else if (!browser.isLoading() && ++idleTicks >= 20 && retries < 5) {
			idleTicks = 0;
			retries++;
			String url = pendingUrl;
			call(b -> b.loadURL(url));
		}
	}

	// load a page in the background so it's ready when the viewer opens
	public static void prefetch(String url) {
		if (error != null || !isReady()) {
			return;
		}
		open(url);
		int[] size = viewerSize();
		resize(size[0], size[1]);
		applyZoom();
	}

	private static void create(String url) {
		if (error != null || !isReady()) {
			return;
		}
		try {
			// start blank so devtools is watching before skycrypt's first request
			browser = PvPage.create("about:blank");
		} catch (RuntimeException e) {
			error = e.getMessage() != null ? e.getMessage() : e.toString();
			SkyCryptPV.LOGGER.error("Could not start the embedded browser", e);
			return;
		}
		int[] size = viewerSize();
		resize(size[0], size[1]);
		applyZoom();
		call(b -> {
			setUpDevTools(b);
			b.loadURL(url);
		});
	}

	// devtools only works once the browser is fully created, so retry for a bit
	private static void setUpDevTools(PvPage b) {
		for (int attempt = 0; attempt < 25; attempt++) {
			try {
				CefDevToolsClient client = b.getDevToolsClient();
				if (client != null && !client.isClosed()) {
					client.addEventListener((method, params) -> logFailedRequest(client, method, params));
					client.executeDevToolsMethod("Network.enable").get(3, TimeUnit.SECONDS);
					devTools = client;
					return;
				}
			} catch (Exception e) {
				if (attempt == 24) {
					SkyCryptPV.LOGGER.warn("Couldn't watch for failed SkyCrypt requests", e);
				}
			}
			try {
				Thread.sleep(200);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return;
			}
		}
	}

	// log failed skycrypt requests and reload (max 2 times) on 500s, those are usually temporary
	private static void logFailedRequest(CefDevToolsClient client, String method, String params) {
		if (!"Network.responseReceived".equals(method) || !params.contains("shiiyu.moe")) {
			return;
		}
		JsonObject event = JsonParser.parseString(params).getAsJsonObject();
		JsonObject response = event.getAsJsonObject("response");
		int status = response.get("status").getAsInt();
		String url = response.get("url").getAsString();
		boolean document = event.has("type") && "Document".equals(event.get("type").getAsString());
		if (document && status < 400) {
			autoRetries = 0;
		}
		if (status < 400 || !(document || url.contains("/_app/remote/"))) {
			return;
		}
		String endpoint = url.replaceAll("\\?.*", "");
		client.executeDevToolsMethod("Network.getResponseBody", "{\"requestId\": \"" + event.get("requestId").getAsString() + "\"}")
				.whenComplete((body, error) -> SkyCryptPV.LOGGER.warn("SkyCrypt request failed: {} {} {}", status, endpoint,
						body == null ? "" : body.replaceAll("\\s+", " ").substring(0, Math.min(300, body.length()))));
		if (status >= 500 && autoRetries < 2) {
			autoRetries++;
			SkyCryptPV.LOGGER.info("SkyCrypt server error, reloading (attempt {})", autoRetries);
			CompletableFuture.delayedExecutor(2, TimeUnit.SECONDS).execute(() -> call(b -> b.reload()));
		}
	}

	// hidden page runs at 1 fps so it basically costs nothing (freezing it with devtools broke reopening)
	public static void setActive(boolean on) {
		lastUsed = Util.getMillis();
		if (active == on || browser == null) {
			return;
		}
		active = on;
		call(b -> b.setActive(on));
	}

	// keep browser warm off: close the page fully
	private static void closeBrowser() {
		PvPage closing = browser;
		browser = null;
		devTools = null;
		pendingUrl = null;
		active = true;
		if (closing != null) {
			CHROMIUM.execute(() -> Minecraft.getInstance().schedule(closing::close));
		}
	}

	public static boolean isActive() {
		return active;
	}

	public static void call(Consumer<PvPage> action) {
		PvPage target = browser;
		if (target == null) {
			return;
		}
		CHROMIUM.execute(() -> {
			try {
				action.accept(target);
			} catch (RuntimeException e) {
				SkyCryptPV.LOGGER.warn("Browser call failed", e);
			}
		});
	}

	public static void resize(int pixelWidth, int pixelHeight) {
		int width = Math.max(1, pixelWidth);
		int height = Math.max(1, pixelHeight);
		call(b -> b.resize(width, height));
	}

	public static int[] viewerSize() {
		Window window = Minecraft.getInstance().getWindow();
		int scale = window.getGuiScale();
		int[] rect = SkyCryptScreen.pageRect(window.getGuiScaledWidth(), window.getGuiScaledHeight());
		return new int[]{rect[2] * scale, rect[3] * scale};
	}

	// display density (2 on retina) * zoom
	public static double zoomFactor() {
		Window window = Minecraft.getInstance().getWindow();
		double density = window.getScreenWidth() > 0 ? (double) window.getWidth() / window.getScreenWidth() : 1.0;
		return Math.max(0.25, density * PvConfig.zoom);
	}

	// chromium zoom: factor = 1.2 ^ level
	public static double targetZoomLevel() {
		return Math.log(zoomFactor()) / Math.log(1.2);
	}

	public static void applyZoom() {
		double level = targetZoomLevel();
		call(b -> b.setZoomLevel(level));
	}

	private static boolean sameUrl(String a, @Nullable String b) {
		return b != null && normalize(a).equals(normalize(b));
	}

	private static String normalize(String url) {
		int hash = url.indexOf('#');
		String s = (hash >= 0 ? url.substring(0, hash) : url).toLowerCase(Locale.ROOT);
		return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
	}

}
