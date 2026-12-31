package io.github.habanerotactic.skycryptpv.mixin;

import io.github.habanerotactic.skycryptpv.PvBrowser;
import org.cef.CefApp;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// mcef loads chromium on a background thread. on mac that crashes the game sometimes: jcef starts listening to
// the mouse before it's finished loading, so moving the mouse at the wrong moment is a segfault, and chromium
// swaps out malloc while the game's still drawing. so load both on the main thread, nothing else runs there then
@Mixin(targets = "me.friwi.jcefmaven.impl.step.init.CefInitializer", remap = false)
public class CefInitializerMixin {

	@Redirect(method = "initialize", at = @At(value = "INVOKE", target = "Ljava/lang/System;load(Ljava/lang/String;)V"), require = 0)
	private static void skycryptpv$loadJcef(String path) {
		if (path.endsWith(".dylib")) {
			PvBrowser.onMainThread("jcef", () -> {
				System.load(path);
				return null;
			});
		} else {
			System.load(path);
		}
	}

	@Redirect(method = "initialize", at = @At(value = "INVOKE", target = "Lorg/cef/CefApp;startup([Ljava/lang/String;)Z"), require = 0)
	private static boolean skycryptpv$loadChromium(String[] args) {
		if (PvBrowser.IS_MAC) {
			return PvBrowser.onMainThread("chromium", () -> CefApp.startup(args));
		}
		return CefApp.startup(args);
	}

}
