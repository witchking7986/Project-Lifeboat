package com.shatteredpixel.shatteredpixeldungeon.web;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.github.xpenatan.gdx.teavm.backends.web.WebApplication;
import com.github.xpenatan.gdx.teavm.backends.web.WebApplicationConfiguration;
import com.github.xpenatan.gdx.teavm.backends.web.assetloader.AssetInstance;
import com.github.xpenatan.gdx.teavm.backends.web.assetloader.AssetLoaderListener;

public class FastWebApplication extends WebApplication {

	public FastWebApplication(ApplicationListener appListener, WebApplicationConfiguration config) {
		super(appListener, new FastPreloadApplicationListener(), config);
	}

	@Override
	protected void initGdxLibrary() {
		super.initGdxLibrary();
		addInitQueue();
		AssetInstance.getLoaderInstance().loadScript("freetype.js", new AssetLoaderListener<String>() {
			@Override
			public void onSuccess(String url, String result) {
				subtractInitQueue();
			}

			@Override
			public void onFailure(String url) {
				throw new RuntimeException("FreeType script failed to load");
			}
		});
	}

	@Override
	protected void initAudio() {
		addInitQueue();
		AssetInstance.getLoaderInstance().loadScript("howler.js", new AssetLoaderListener<String>() {
			@Override
			public void onSuccess(String url, String result) {
				Gdx.audio = new StreamingWebAudio();
				subtractInitQueue();
			}

			@Override
			public void onFailure(String url) {
				throw new RuntimeException("Howler script failed to load");
			}
		});
	}
}
