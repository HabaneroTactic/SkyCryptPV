package io.github.habanerotactic.skycryptpv.mixin;

import io.github.habanerotactic.skycryptpv.PvBrowser;
import net.dimaskama.mcef.impl.MCEFApiImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

// has to be set when chromium starts. changing it later with devtools misses iframes, so cloudflare's
// check saw two different user agents and kept looping
@Mixin(value = MCEFApiImpl.class, remap = false)
public class MCEFApiImplMixin {

	@ModifyConstant(method = "<init>", constant = @Constant(stringValue = "MCEF-Modern/0"), require = 0)
	private String skycryptpv$userAgent(String original) {
		return PvBrowser.USER_AGENT_PRODUCT;
	}

}
