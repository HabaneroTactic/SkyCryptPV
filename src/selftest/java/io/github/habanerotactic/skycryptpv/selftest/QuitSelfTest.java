package io.github.habanerotactic.skycryptpv.selftest;

import io.github.habanerotactic.skycryptpv.PvBrowser;
import io.github.habanerotactic.skycryptpv.SkyCryptPV;
import io.github.habanerotactic.skycryptpv.SkyCryptScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// quits while chromium is still starting, which used to hang on mac.
// ./gradlew runSelftest -Ptestmode=quit -Pquitafter=<ms after chromium starts>
// or -Ptestmode=quitpv to open /pv first and quit <ms> after that
public class QuitSelfTest implements ClientModInitializer {

	private static final Logger LOG = LoggerFactory.getLogger("QuitTest");
	private long started;

	@Override
	public void onInitializeClient() {
		String mode = System.getProperty("skycryptpv.selftest.mode");
		if (!"quit".equals(mode) && !"quitpv".equals(mode)) {
			return;
		}
		int wait = Integer.getInteger("skycryptpv.selftest.quitafter", 0);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (!PvBrowser.isReady() || started < 0 || "quitpv".equals(mode) && mc.gui.overlay() != null) {
				return;
			}
			if (started == 0) {
				if ("quitpv".equals(mode)) {
					mc.gui.setScreen(new SkyCryptScreen(SkyCryptPV.statsUrl("HabaneroTactic", null)));
				}
				started = System.currentTimeMillis();
			}
			if (System.currentTimeMillis() - started >= wait) {
				started = -1;
				LOG.info("TEST quitting, browser ready: {}", PvBrowser.isReady());
				Runtime.getRuntime().addShutdownHook(new Thread(() -> System.out.println("TEST window threads at exit: "
						+ Thread.getAllStackTraces().keySet().stream().map(Thread::getName).filter(n -> n.startsWith("AWT")).toList())));
				mc.stop();
			}
		});
	}

}
