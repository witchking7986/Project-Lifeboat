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

import com.github.xpenatan.gdx.teavm.backends.shared.config.AssetFileHandle;
import com.github.xpenatan.gdx.teavm.backends.shared.config.compiler.TeaCompiler;
import com.github.xpenatan.gdx.teavm.backends.shared.config.reflection.DefaultReflectionListener;
import com.github.xpenatan.gdx.teavm.backends.web.config.backend.WebBackend;
import org.teavm.vm.TeaVMOptimizationLevel;
import java.io.File;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Base64;
import java.util.zip.GZIPOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

public class BuildWeb {
    private static final File OUTPUT_DIR = new File("web/build/dist");
    public static void main(String[] args) {
        boolean runAfterBuild = args.length > 0 && "run".equals(args[0]);
        WebBackend backend = new WebBackend()
                .setHtmlTitle("Shattered Pixel Dungeon")
                .setHtmlWidth(720).setHtmlHeight(1280)
                .setJettyPort(8080).setStartJettyAfterBuild(runAfterBuild);
        new TeaCompiler(backend)
                .addAssets(new AssetFileHandle("core/src/main/assets"))
                .addAssets(new AssetFileHandle("desktop/src/main/assets"))
                .setMainClass(WebLauncher.class.getName())
                .setOutputName("app")
                .setOptimizationLevel(TeaVMOptimizationLevel.ADVANCED)
                .setObfuscated(false)
                .setMinHeapSize(64 * 1024 * 1024)
                .setMaxHeapSize(512 * 1024 * 1024)
                .setMinDirectBuffersSize(64 * 1024 * 1024)
                .setReflectionListener(buildReflectionList())
                .build(OUTPUT_DIR);
        patchTeaVmOutput();
        disableMissingFaviconRequest();
        embedBootPack();
    }
    private static DefaultReflectionListener buildReflectionList() {
        DefaultReflectionListener listener = new DefaultReflectionListener();
        for (String className : collectGameClassNames()) {
            if (hasReflectableNoArgConstructor(className)) listener.addClassOrPackage(className);
        }
        return listener;
    }
    private static List<String> collectGameClassNames() {
        ArrayList<String> result = new ArrayList<>();
        String[] entries = System.getProperty("java.class.path", "").split(File.pathSeparator);
        for (String entry : entries) {
            File file = new File(entry);
            if (file.isDirectory()) collectFromDirectory(file.toPath(), result);
            else if (file.isFile() && file.getName().endsWith(".jar")) collectFromJar(file, result);
        }
        return result;
    }
    private static void collectFromDirectory(Path root, List<String> result) {
        try {
            Files.walk(root).filter(path -> path.toString().endsWith(".class"))
                    .map(root::relativize).map(Path::toString).map(BuildWeb::classFileToName)
                    .filter(BuildWeb::isGameClass).forEach(result::add);
        } catch (IOException e) { throw new RuntimeException(e); }
    }
    private static void collectFromJar(File file, List<String> result) {
        try (JarFile jar = new JarFile(file)) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!entry.isDirectory() && name.endsWith(".class")) {
                    String className = classFileToName(name);
                    if (isGameClass(className)) result.add(className);
                }
            }
        } catch (IOException e) { throw new RuntimeException(e); }
    }
    private static String classFileToName(String classFile) {
        return classFile.replace(File.separatorChar, '.').replace('/', '.')
                .substring(0, classFile.length() - ".class".length());
    }
    private static boolean isGameClass(String className) {
        return className.startsWith("com.shatteredpixel.shatteredpixeldungeon.")
                || className.startsWith("com.watabou.");
    }
    private static boolean hasReflectableNoArgConstructor(String className) {
        try {
            Class<?> type = Class.forName(className, false, BuildWeb.class.getClassLoader());
            int modifiers = type.getModifiers();
            if (type.isInterface() || type.isEnum() || type.isAnnotation() || Modifier.isAbstract(modifiers)) return false;
            Constructor<?> constructor = type.getDeclaredConstructor();
            int constructorModifiers = constructor.getModifiers();
            return Modifier.isPublic(constructorModifiers) || Modifier.isProtected(constructorModifiers)
                    || !Modifier.isPrivate(constructorModifiers);
        } catch (ClassNotFoundException | NoClassDefFoundError | NoSuchMethodException e) { return false; }
    }
    /**
     * Embed every game asset into the page as a compressed boot pack. This avoids
     * file:// network restrictions on ChromeOS when the game is launched offline.
     */
    private static void embedBootPack() {
        Path assetsDir = new File(OUTPUT_DIR, "webapp/assets").toPath();
        Path indexPath = new File(OUTPUT_DIR, "webapp/index.html").toPath();
        try {
            List<Path> files;
            try (var stream = Files.walk(assetsDir)) {
                files = stream.filter(Files::isRegularFile).sorted().toList();
            }
            ByteArrayOutputStream packedBytes = new ByteArrayOutputStream();
            try (DataOutputStream out = new DataOutputStream(packedBytes)) {
                out.write(new byte[] { 'S', 'P', 'D', 'B' });
                out.writeInt(files.size());
                for (Path file : files) {
                    String relPath = assetsDir.relativize(file).toString().replace(File.separatorChar, '/');
                    byte[] pathBytes = relPath.getBytes(StandardCharsets.UTF_8);
                    if (pathBytes.length == 0 || pathBytes.length > 65535) {
                        throw new IllegalStateException("Invalid boot-pack asset path: " + relPath);
                    }
                    long length = Files.size(file);
                    if (length > Integer.MAX_VALUE) {
                        throw new IllegalStateException("Boot-pack asset is too large: " + relPath);
                    }
                    out.writeShort(pathBytes.length);
                    out.write(pathBytes);
                    out.writeInt((int) length);
                    Files.copy(file, out);
                }
            }

            ByteArrayOutputStream compressedBytes = new ByteArrayOutputStream();
            try (GZIPOutputStream gzip = new GZIPOutputStream(compressedBytes)) {
                packedBytes.writeTo(gzip);
            }
            String encoded = Base64.getEncoder().encodeToString(compressedBytes.toByteArray());
            String bootstrap = "<script>window.__spdBootPackPromise=(async function(){"
                    + "var b=atob('" + encoded + "');"
                    + "var a=new Uint8Array(b.length);"
                    + "for(var i=0;i<b.length;i++)a[i]=b.charCodeAt(i);"
                    + "var ds=new DecompressionStream('gzip');"
                    + "return await new Response(new Blob([a]).stream().pipeThrough(ds)).arrayBuffer();"
                    + "})();</script>\\n";
            String html = Files.readString(indexPath, StandardCharsets.UTF_8);
            if (!html.contains("window.__spdBootPackPromise")) {
                if (!html.contains("</head>")) {
                    throw new IllegalStateException("Unable to find index.html head for boot-pack bootstrap");
                }
                html = html.replace("</head>", bootstrap + "</head>");
                Files.writeString(indexPath, html, StandardCharsets.UTF_8);
            }
            System.out.println("Embedded " + files.size() + " assets in offline boot pack ("
                    + packedBytes.size() + " bytes raw, " + compressedBytes.size() + " bytes gzip)");
        } catch (IOException e) {
            throw new RuntimeException("Unable to create offline boot pack", e);
        }
    }

    private static void patchTeaVmOutput() {
        File appJs = new File(OUTPUT_DIR, "webapp/app.js");
        try {
            String source = Files.readString(appJs.toPath(), StandardCharsets.UTF_8);
            String original = source;
            Map<String, String> simpleConstructors = readSimpleConstructors(source);
            HashMap<String, String> resolvedConstructors = new HashMap<>();
            LinkedHashMap<String, String> aliases = new LinkedHashMap<>();
            for (Map.Entry<String, String> entry : simpleConstructors.entrySet()) {
                String classSymbol = entry.getKey(), constructorSymbol = entry.getValue();
                if (!isConstructorDefined(source, constructorSymbol)) {
                    aliases.put(constructorSymbol, resolveConstructorTarget(classSymbol, source,
                            simpleConstructors, resolvedConstructors, new HashSet<>()));
                }
            }
            if (!aliases.isEmpty()) {
                String marker = "$rt_simpleConstructors([";
                int markerIndex = source.indexOf(marker);
                if (markerIndex < 0) throw new IllegalStateException("Unable to find TeaVM simple constructor table");
                source = source.substring(0, markerIndex) + buildConstructorAliases(aliases) + source.substring(markerIndex);
            }
            source = source.replaceAll("(var\\$1 = var\\$1\\.\\$this\\$\\d+\\.\\$curListener;\\n\\s+)(\\$ptr = 7;)",
                    "$1if (var\\$1 === null) return;\n        $2");
            // Chrome treats file:// XHR responses as status 0 even when the local asset
            // was read successfully. The TeaVM asset loader accepts only HTTP 200 by
            // default, so permit a non-null local-file response in offline Chromebook builds.
            String httpStatusCheck = "if ($status == 200) {";
            String localFileStatusCheck = "if ($status == 200 || ($status == 0 && window.location.protocol === \"file:\" && $request.response != null)) {";
            if (source.contains(httpStatusCheck)) {
                source = source.replace(httpStatusCheck, localFileStatusCheck);
            } else if (!source.contains(localFileStatusCheck)) {
                throw new IllegalStateException("Unable to find TeaVM asset-loader HTTP status check");
            }
            if (!source.equals(original)) Files.writeString(appJs.toPath(), source, StandardCharsets.UTF_8);
        } catch (IOException e) { throw new RuntimeException("Unable to patch TeaVM output", e); }
    }
    private static Map<String, String> readSimpleConstructors(String source) {
        String marker = "$rt_simpleConstructors([";
        int start = source.indexOf(marker);
        if (start < 0) throw new IllegalStateException("Unable to find TeaVM simple constructor table");
        start += marker.length();
        int end = source.indexOf("]);", start);
        if (end < 0) throw new IllegalStateException("Unable to find end of TeaVM simple constructor table");
        LinkedHashMap<String, String> constructors = new LinkedHashMap<>();
        String[] tokens = source.substring(start, end).split(",");
        for (int i = 0; i + 1 < tokens.length; i += 2) constructors.put(tokens[i].trim(), tokens[i + 1].trim());
        return constructors;
    }
    private static boolean isConstructorDefined(String source, String constructorSymbol) {
        return source.contains(constructorSymbol + " =");
    }
    private static String resolveConstructorTarget(String classSymbol, String source,
            Map<String, String> simpleConstructors, Map<String, String> resolvedConstructors, Set<String> visiting) {
        if (classSymbol == null || classSymbol.isEmpty() || "jl_Object".equals(classSymbol)) return "jl_Object__init_0";
        String memoized = resolvedConstructors.get(classSymbol);
        if (memoized != null) return memoized;
        String listedConstructor = simpleConstructors.get(classSymbol);
        if (listedConstructor != null && isConstructorDefined(source, listedConstructor)) {
            resolvedConstructors.put(classSymbol, listedConstructor);
            return listedConstructor;
        }
        String conventionalConstructor = classSymbol + "__init_";
        if (isConstructorDefined(source, conventionalConstructor)) {
            resolvedConstructors.put(classSymbol, conventionalConstructor);
            return conventionalConstructor;
        }
        if (!visiting.add(classSymbol)) return "jl_Object__init_0";
        String parentSymbol = findParentSymbol(source, classSymbol);
        String target = resolveConstructorTarget(parentSymbol, source, simpleConstructors, resolvedConstructors, visiting);
        visiting.remove(classSymbol);
        resolvedConstructors.put(classSymbol, target);
        return target;
    }
    private static String findParentSymbol(String source, String classSymbol) {
        int start = source.indexOf(classSymbol + ", \"");
        if (start < 0) return "jl_Object";
        int end = source.indexOf('\n', start);
        if (end < 0) end = source.length();
        String[] fields = source.substring(start, end).split(",", 5);
        if (fields.length < 4) return "jl_Object";
        return fields[3].trim();
    }
    private static String buildConstructorAliases(Map<String, String> aliases) {
        StringBuilder builder = new StringBuilder("let ");
        boolean first = true;
        for (Map.Entry<String, String> alias : aliases.entrySet()) {
            if (!first) builder.append(",\n");
            builder.append(alias.getKey()).append(" = ").append(alias.getValue());
            first = false;
        }
        return builder.append(";\n").toString();
    }
    private static void disableMissingFaviconRequest() {
        File index = new File(OUTPUT_DIR, "webapp/index.html");
        try {
            String source = Files.readString(index.toPath(), StandardCharsets.UTF_8);
            String mobileViewport = "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no, viewport-fit=cover\">\n" +
                    "<style>@media (max-width: 767px), (pointer: coarse){html,body{margin:0!important;padding:0!important;width:100%;height:100%;overflow:hidden;background:#000;overscroll-behavior:none}#canvas{position:fixed;inset:0;width:100vw!important;height:100vh!important;height:100dvh!important;display:block;touch-action:none}}</style>\n";
            if (!source.contains("name=\"viewport\"")) source = source.replace("</head>", mobileViewport + "</head>");
            if (!source.contains("rel=\\\"icon\\\"")) {
                source = source.replace("</head>", "<link rel=\\\"icon\\\" href=\\\"data:,\\\">\n</head>");
            }
            String diagnostic = "<script>\n" +
                    "(function () {\n" +
                    "  var panel, output;\n" +
                    "  function show(title, detail) {\n" +
                    "    if (!panel) {\n" +
                    "      panel = document.createElement('div');\n" +
                    "      panel.style.cssText = 'position:fixed;z-index:2147483647;inset:8px;background:#160d0d;color:#fff;border:2px solid #e45b5b;border-radius:8px;padding:14px;font:14px monospace;overflow:auto;white-space:pre-wrap;';\n" +
                    "      var heading = document.createElement('div');\n" +
                    "      heading.textContent = 'PROJECT LIFEBOAT — STARTUP ERROR';\n" +
                    "      heading.style.cssText = 'font:bold 17px sans-serif;color:#ff7777;margin-bottom:10px;';\n" +
                    "      output = document.createElement('pre');\n" +
                    "      output.style.cssText = 'white-space:pre-wrap;overflow-wrap:anywhere;user-select:text;';\n" +
                    "      var hint = document.createElement('div');\n" +
                    "      hint.textContent = 'Please copy or tell ChatGPT the error text below.';\n" +
                    "      hint.style.cssText = 'margin-top:12px;color:#ddd;font:14px sans-serif;';\n" +
                    "      panel.appendChild(heading); panel.appendChild(output); panel.appendChild(hint);\n" +
                    "      document.body.appendChild(panel);\n" +
                    "    }\n" +
                    "    output.textContent += (output.textContent ? '\\\\n\\\\n' : '') + title + '\\\\n' + String(detail || '');\n" +
                    "  }\n" +
                    "  var oldGroup = console.groupCollapsed;\n" +
                    "  console.groupCollapsed = function () {\n" +
                    "    var title = Array.prototype.join.call(arguments, ' ');\n" +
                    "    if (/Fatal Error/i.test(title)) show(title, 'The game failed while starting. More details may follow.');\n" +
                    "    if (oldGroup) oldGroup.apply(console, arguments);\n" +
                    "  };\n" +
                    "  var oldLog = console.log;\n" +
                    "  console.log = function () {\n" +
                    "    if (panel) {\n" +
                    "      var parts = Array.prototype.map.call(arguments, function (v) {\n" +
                    "        if (v && v.stack) return v.stack;\n" +
                    "        try { return typeof v === 'string' ? v : JSON.stringify(v); }\n" +
                    "        catch (e) { return String(v); }\n" +
                    "      });\n" +
                    "      show('Error details', parts.join(' '));\n" +
                    "    }\n" +
                    "    if (oldLog) oldLog.apply(console, arguments);\n" +
                    "  };\n" +
                    "  window.addEventListener('error', function (e) {\n" +
                    "    if (e.target && e.target.tagName === 'SCRIPT') {\n" +
                    "      show('Script failed to load', e.target.src || '(unknown script)');\n" +
                    "      return;\n" +
                    "    }\n" +
                    "    show('Browser error', (e.message || 'Unknown error') + '\\\\n' + (e.filename || '') + ':' + (e.lineno || ''));\n" +
                    "  }, true);\n" +
                    "  window.addEventListener('unhandledrejection', function (e) {\n" +
                    "    var r = e.reason;\n" +
                    "    show('Unhandled promise rejection', r && r.stack ? r.stack : String(r));\n" +
                    "  });\n" +
                    "})();\n" +
                    "</script>\n";
            if (!source.contains("PROJECT LIFEBOAT — STARTUP ERROR")) {
                source = source.replace("</head>", diagnostic + "\n</head>");
            }
            if (!source.contains("The game script did not expose its main entry point")) {
                String startup = "async function start() {\n                main()\n            }";
                if (!source.contains(startup)) {
                    throw new IllegalStateException("Unable to find generated browser startup function");
                }
                String guardedStartup = "async function start() {\n" +
                        "                if (typeof main !== \"function\") {\n" +
                        "                    throw new Error(\"The game script did not expose its main entry point. Check whether app.js loaded and executed.\");\n" +
                        "                }\n                main();\n            }";
                source = source.replace(startup, guardedStartup);
            }
            Files.writeString(index.toPath(), source, StandardCharsets.UTF_8);
        } catch (IOException e) { throw new RuntimeException("Unable to patch Web diagnostics", e); }
    }
}
