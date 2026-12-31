package io.github.habanerotactic.skycryptpv.selftest;

import io.github.habanerotactic.skycryptpv.PvBrowser;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// quits while chromium is still starting, which used to hang on mac.
// ./gradlew runSelftest -Ptestmode=quit -Pquitafter=<ms after chromium starts>
public class QuitSelfTest implements ClientModInitializer {

	private static final Logger LOG = LoggerFactory.getLogger("QuitTest");
	private long started;

	@Override
	public void onInitializeClient() {
		if (!"quit".equals(System.getProperty("skycryptpv.selftest.mode"))) {
			return;
		}
		int wait = Integer.getInteger("skycryptpv.selftest.quitafter", 0);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (!PvBrowser.isStarted() || started < 0) {
				return;
			}
			if (started == 0) {
				started = System.currentTimeMillis();
			}
			if (System.currentTimeMillis() - started >= wait) {
				started = -1;
				LOG.info("TEST quitting, browser ready: {}", PvBrowser.isReady());
				mc.stop();
			}
		});
	}

}
