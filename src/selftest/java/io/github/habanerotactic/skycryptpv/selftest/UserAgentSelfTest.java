package io.github.habanerotactic.skycryptpv.selftest;

import com.sun.net.httpserver.HttpServer;
import io.github.habanerotactic.skycryptpv.PvBrowser;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

// loads a local page with an iframe from another site and workers in both, and checks they all
// send the same user agent. run with -Ptestmode=ua, doesn't touch skycrypt
public class UserAgentSelfTest implements ClientModInitializer {

	private static final Logger LOG = LoggerFactory.getLogger("SkyCrypt PV SelfTest");
	private static final Set<String> EXPECTED = Set.of("/page", "/page-worker", "/page-js", "/page-worker-js",
			"/frame", "/frame-worker", "/frame-js", "/frame-worker-js");

	private final Map<String, String> seen = new ConcurrentHashMap<>();
	private HttpServer server;
	private long openedAt;

	@Override
	public void onInitializeClient() {
		if (!"ua".equals(System.getProperty("skycryptpv.selftest.mode"))) {
			return;
		}
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			try {
				tick(mc);
			} catch (Exception e) {
				LOG.error("SELFTEST FAIL: exception", e);
				mc.stop();
			}
		});
	}

	private void tick(Minecraft mc) throws Exception {
		if (openedAt < 0 || !PvBrowser.isReady()) {
			return;
		}
		if (server == null) {
			startServer();
			PvBrowser.open("http://127.0.0.1:" + server.getAddress().getPort() + "/page");
			openedAt = Util.getMillis();
			return;
		}
		if (!seen.keySet().containsAll(EXPECTED) && Util.getMillis() - openedAt < 60_000) {
			return;
		}
		openedAt = -1;
		new TreeMap<>(seen).forEach((where, ua) -> LOG.info("SELFTEST ua {} = {}", where, ua));
		Set<String> missing = new TreeSet<>(EXPECTED);
		missing.removeAll(seen.keySet());
		Set<String> agents = new TreeSet<>();
		seen.values().forEach(v -> agents.add(v.replaceAll(" \\|\\| .*", "")));
		if (!missing.isEmpty()) {
			LOG.error("SELFTEST FAIL: never heard from {}", missing);
		} else if (agents.size() != 1) {
			LOG.error("SELFTEST FAIL: {} different user agents", agents.size());
		} else {
			LOG.info("SELFTEST OK: same user agent everywhere");
		}
		LOG.info("SELFTEST DONE");
		server.stop(0);
		mc.stop();
	}

	private void startServer() throws Exception {
		server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
		server.setExecutor(Executors.newCachedThreadPool(r -> {
			Thread thread = new Thread(r, "ua-selftest");
			thread.setDaemon(true);
			return thread;
		}));
		int port = server.getAddress().getPort();
		server.createContext("/", exchange -> {
			String path = exchange.getRequestURI().getPath();
			if (path.endsWith("-js")) {
				seen.put(path, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			} else {
				seen.put(path, exchange.getRequestHeaders().getFirst("User-Agent")
						+ " || " + exchange.getRequestHeaders().getFirst("Sec-Ch-Ua"));
			}
			String report = "fetch('%s-js', {method: 'POST', body: navigator.userAgent + ' || '"
					+ " + JSON.stringify(navigator.userAgentData && navigator.userAgentData.brands)});";
			boolean js = path.endsWith("-worker");
			String body = js ? report.formatted(path)
					: "<script>" + report.formatted(path) + "new Worker('" + path + "-worker');</script>"
					// localhost and 127.0.0.1 count as different sites
					+ (path.equals("/page") ? "<iframe src='http://localhost:" + port + "/frame'></iframe>" : "");
			byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().set("Content-Type", js ? "text/javascript" : "text/html");
			exchange.sendResponseHeaders(200, bytes.length);
			exchange.getResponseBody().write(bytes);
			exchange.close();
		});
		server.start();
	}

}
