/*
 * Pixel Dungeon
 * Copyright (C) 2012-2015 Oleg Dolya
 *
 * Shattered Pixel Dungeon
 * Copyright (C) 2014-2026 Evan Debenham
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.shatteredpixel.shatteredpixeldungeon.web;

import com.badlogic.gdx.Files;
import com.github.xpenatan.gdx.teavm.backends.web.WebApplication;
import com.github.xpenatan.gdx.teavm.backends.web.WebApplicationConfiguration;
import com.watabou.noosa.Game;
import com.watabou.utils.FileUtils;
import com.watabou.utils.DeviceCompat;
import org.teavm.jso.JSBody;

public class WebLauncher {
    public static void main(String[] args) {
        DeviceCompat.setWeb(true);
        Game.version = "4.0.3-WEB";
        Game.versionCode = 932;
        FileUtils.setDefaultFileProperties(Files.FileType.Local, "shattered-pixel-dungeon/");
        WebApplicationConfiguration config = new WebApplicationConfiguration("canvas");
        config.width = 0;
        config.height = 0;
        config.storagePrefix = "shattered-pixel-dungeon";
        config.showDownloadLogs = true;
        config.preloadListener = assetLoader -> assetLoader.loadScript("freetype.js");
        new LifeboatWebApplication(new WebShatteredPixelDungeon(new WebPlatformSupport()), config);
    }

    /** Show exceptions caught by libGDX's frame loop directly on the page. */
    private static class LifeboatWebApplication extends WebApplication {
        LifeboatWebApplication(WebShatteredPixelDungeon game, WebApplicationConfiguration config) {
            super(game, config);
        }
        @Override
        protected void onError(Throwable error) {
            showStartupError(formatError(error));
            super.onError(error);
        }
    }

    private static String formatError(Throwable error) {
        StringBuilder message = new StringBuilder();
        int depth = 0;
        while (error != null && depth++ < 8) {
            if (message.length() > 0) message.append("\\n\\nCaused by: ");
            message.append(error.getClass().getName());
            if (error.getMessage() != null) message.append(": ").append(error.getMessage());
            StackTraceElement[] trace = error.getStackTrace();
            for (int i = 0; i < trace.length && i < 12; i++) {
                message.append("\\n  at ").append(trace[i].toString());
            }
            error = error.getCause();
        }
        return message.toString();
    }

    @JSBody(params = {"message"}, script = """
        (function(message) {
          var panel = document.getElementById('lifeboat-startup-error');
          if (!panel) {
            panel = document.createElement('div');
            panel.id = 'lifeboat-startup-error';
            panel.style.cssText = 'position:fixed;z-index:2147483647;inset:8px;background:#160d0d;color:#fff;border:2px solid #e45b5b;border-radius:8px;padding:14px;font:14px monospace;overflow:auto;white-space:pre-wrap;text-align:left;';
            var heading = document.createElement('div');
            heading.textContent = 'PROJECT LIFEBOAT — GAME STARTUP FAILED';
            heading.style.cssText = 'font:bold 17px sans-serif;color:#ff7777;margin-bottom:12px;';
            var output = document.createElement('pre');
            output.id = 'lifeboat-startup-error-details';
            output.style.cssText = 'white-space:pre-wrap;overflow-wrap:anywhere;user-select:text;font:13px monospace;';
            var hint = document.createElement('div');
            hint.textContent = 'Please send this error text to ChatGPT.';
            hint.style.cssText = 'margin-top:12px;color:#ddd;font:14px sans-serif;';
            panel.appendChild(heading);
            panel.appendChild(output);
            panel.appendChild(hint);
            (document.body || document.documentElement).appendChild(panel);
          }
          document.getElementById('lifeboat-startup-error-details').textContent = message;
        })(message);
    """)
    private static native void showStartupError(String message);
}
