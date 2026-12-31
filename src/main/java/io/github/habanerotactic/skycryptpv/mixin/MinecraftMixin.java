package io.github.habanerotactic.skycryptpv.mixin;

import io.github.habanerotactic.skycryptpv.PvBrowser;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MinecraftMixin {

	// rinku starts closing chromium at the very start of close(), so this runs right after that
	@Inject(method = "close", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Util;shutdownTimeSource()V", shift = At.Shift.AFTER))
	private void skycryptpv$waitForChromium(CallbackInfo ci) {
		PvBrowser.waitForChromiumToClose();
	}

}
