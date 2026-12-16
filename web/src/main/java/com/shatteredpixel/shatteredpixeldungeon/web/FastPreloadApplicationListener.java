package com.shatteredpixel.shatteredpixeldungeon.web;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.ScreenUtils;
import com.github.xpenatan.gdx.teavm.backends.shared.config.TeaAssets;
import com.github.xpenatan.gdx.teavm.backends.web.WebApplication;
import com.github.xpenatan.gdx.teavm.backends.web.WebGraphicsAccess;
import com.github.xpenatan.gdx.teavm.backends.web.assetloader.AssetInstance;
import com.github.xpenatan.gdx.teavm.backends.web.assetloader.AssetLoader;
import com.github.xpenatan.gdx.teavm.backends.web.assetloader.AssetLoaderListener;
import com.shatteredpixel.shatteredpixeldungeon.SPDSettings;
import com.shatteredpixel.shatteredpixeldungeon.messages.Languages;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import java.util.ArrayList;
import java.util.Collections;
import org.teavm.jso.JSBody;

public class FastPreloadApplicationListener extends ApplicationAdapter {

	private boolean fallbackActive = false;
	private boolean fallbackPreloadStarted = false;
	private boolean readyTriggered = false;

	@Override
	public void create() {
		WebGraphicsAccess.skipWarmupFrames(Gdx.graphics);
		WebAssetLoader.takePreloadedBootPack(raw -> {
			if (raw != null && WebAssetLoader.unpackBootPack(raw)) {
				loadSavedLocaleExtrasThenReady();
			} else {
				startFallbackPreload();
			}
		});
	}

	@Override
	public void render() {
		ScreenUtils.clear(0, 0, 0, 1, true);
		if (fallbackActive && fallbackPreloadStarted && !readyTriggered) {
			AssetLoader loader = AssetInstance.getLoaderInstance();
			if (!loader.isDownloading()) {
				loadSavedLocaleExtrasThenReady();
			}
		}
	}

	private void startFallbackPreload() {
		fallbackActive = true;
		AssetInstance.getLoaderInstance().preload(TeaAssets.ASSETS_FILE_NAME, new AssetLoaderListener<Void>() {
			@Override
			public void onSuccess(String url, Void result) {
				fallbackPreloadStarted = true;
			}

			@Override
			public void onFailure(String url) {
				loadSavedLocaleExtrasThenReady();
			}
		});
	}

	private void loadSavedLocaleExtrasThenReady() {
		if (readyTriggered) return;
		readyTriggered = true;

		ArrayList<String> extras = new ArrayList<>();
		Languages lang = SPDSettings.language();
		if (lang != Languages.ENGLISH) {
			String suffix = "in".equals(lang.code()) ? "_in" : "_" + lang.code();
			for (String base : new String[] {
					"messages/actors/actors", "messages/items/items", "messages/journal/journal",
					"messages/levels/levels", "messages/misc/misc", "messages/plants/plants",
					"messages/scenes/scenes", "messages/ui/ui", "messages/windows/windows"
			}) {
				extras.add(base + suffix + ".properties");
			}
		}

		boolean needsAsianFont = SPDSettings.systemFont()
				|| lang == Languages.CHI_SMPL
				|| lang == Languages.CHI_TRAD
				|| lang == Languages.KOREAN
				|| lang == Languages.JAPANESE;
		if (needsAsianFont) {
			extras.add("fonts/droid_sans.ttf");
		}

		if (extras.isEmpty()) {
			finishPreload(lang);
		} else {
			WebAssetLoader.fetchFilesParallel(extras.toArray(new String[0]), () -> finishPreload(lang));
		}
	}

	private void finishPreload(Languages lang) {
		if (lang != null && lang != Languages.ENGLISH) {
			// Reload bundles after lazy-loaded locale .properties files reach MemoryFileStorage.
			Messages.setup(lang);
		}
		hideHtmlLoaderJs();
		WebApplication.get().setPreloadReady();
	}

	@JSBody(script =
			"var el = document.getElementById('spd-loader');" +
			"if (el) el.style.display = 'none';")
	private static native void hideHtmlLoaderJs();
}
