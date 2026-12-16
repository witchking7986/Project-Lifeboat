package com.github.xpenatan.gdx.teavm.backends.web;

import com.badlogic.gdx.Graphics;

public final class WebGraphicsAccess {

	private WebGraphicsAccess() {
	}

	public static void skipWarmupFrames(Graphics graphics) {
		if (graphics instanceof WebGraphics) {
			WebGraphics webGraphics = (WebGraphics) graphics;
			if (webGraphics.frameId < 60L) {
				webGraphics.frameId = 60L;
			}
		}
	}
}
