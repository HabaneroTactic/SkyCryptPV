package io.github.habanerotactic.skycryptpv.mixin;

import de.keksuccino.rinku.util.CefUtil;
import io.github.habanerotactic.skycryptpv.PvBrowser;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

// has to be set when chromium starts. changing it later with devtools misses iframes, so cloudflare's
// check saw two different user agents and kept looping
@Mixin(value = CefUtil.class, remap = false)
public class CefUtilMixin {

	@ModifyConstant(method = "init", constant = @Constant(stringValue = "Rinku/2"), require = 0)
	private static String skycryptpv$userAgent(String original) {
		return PvBrowser.userAgentProduct();
	}

}
