// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Carmenestar (luhaouyu) — https://github.com/luhaouyu/SilentHillCollection
// Notice: Keep this copyright notice intact and provide Corresponding Source for any modified APK (GPL-3.0 §4-6).
package com.shcollection.port;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lightweight, zero-dependency GitHub Releases APK update checker.
 * Queries https://api.github.com/repos/luhaouyu/SilentHillCollection/releases/latest
 * on a background daemon thread and notifies the launcher when a newer APK is published.
 */
public final class UpdateChecker {

    private static final String LATEST_RELEASE_API =
            "https://api.github.com/repos/luhaouyu/SilentHillCollection/releases/latest";
    private static final String RELEASES_FALLBACK_URL =
            "https://github.com/luhaouyu/SilentHillCollection/releases/latest";
    private static final String PREFS_NAME = "shcollection_updater";
    private static final String KEY_SKIPPED_TAG = "skipped_tag";

    public static final class ReleaseInfo {
        public final String currentVersion;
        public final String tagName;
        public final String title;
        public final String notes;
        public final String htmlUrl;
        public final String apkDownloadUrl;
        public final long apkSizeBytes;

        public ReleaseInfo(String currentVersion, String tagName, String title, String notes,
                           String htmlUrl, String apkDownloadUrl, long apkSizeBytes) {
            this.currentVersion = currentVersion;
            this.tagName = tagName;
            this.title = title;
            this.notes = notes;
            this.htmlUrl = htmlUrl;
            this.apkDownloadUrl = apkDownloadUrl;
            this.apkSizeBytes = apkSizeBytes;
        }

        public String formattedSize() {
            if (apkSizeBytes <= 0L) return "";
            double mb = apkSizeBytes / (1024.0 * 1024.0);
            return String.format(Locale.US, "%.1f MB", mb);
        }
    }

    public interface Callback {
        void onUpdateAvailable(ReleaseInfo info);
        void onUpToDate(String currentVersion, String latestTag);
        void onError(String message);
    }

    private UpdateChecker() {}

    public static String getInstalledVersionName(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            if (pi != null && pi.versionName != null && !pi.versionName.trim().isEmpty()) {
                return pi.versionName.trim();
            }
        } catch (Throwable ignored) {
        }
        return "1.0.0";
    }

    public static boolean isVersionSkipped(Context ctx, String tagName) {
        if (tagName == null || tagName.isEmpty()) return false;
        SharedPreferences p = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return tagName.equalsIgnoreCase(p.getString(KEY_SKIPPED_TAG, ""));
    }

    public static void skipVersion(Context ctx, String tagName) {
        if (tagName == null) return;
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_SKIPPED_TAG, tagName).apply();
    }

    public static void checkAsync(Context ctx, Callback callback) {
        final Context appCtx = ctx.getApplicationContext();
        final String currentVer = getInstalledVersionName(appCtx);
        final Handler mainHandler = new Handler(Looper.getMainLooper());

        Thread t = new Thread(() -> {
            // 0. Fast preflight: verify OS granted INTERNET permission & device has active network
            if (appCtx.checkSelfPermission(Manifest.permission.INTERNET) != PackageManager.PERMISSION_GRANTED) {
                mainHandler.post(() -> callback.onError(
                        "Izin INTERNET belum aktif di sistem — uninstall lalu install ulang APK atau aktifkan akses jaringan di Info Aplikasi."));
                return;
            }
            try {
                ConnectivityManager cm = (ConnectivityManager) appCtx.getSystemService(Context.CONNECTIVITY_SERVICE);
                if (cm != null) {
                    Network activeNet = cm.getActiveNetwork();
                    NetworkCapabilities caps = activeNet != null ? cm.getNetworkCapabilities(activeNet) : null;
                    if (caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                        mainHandler.post(() -> callback.onError("Tidak ada koneksi internet aktif (Wi-Fi / Data seluler mati)."));
                        return;
                    }
                }
            } catch (Throwable ignored) {
            }

            String apiErr = null;
            String webErr = null;
            ReleaseInfo info = null;
            String latestTag = null;

            // 1. Primary: GitHub Releases API (gives full changelog + exact APK size/URL)
            HttpURLConnection conn = null;
            try {
                URL url = new URL(LATEST_RELEASE_API);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(10000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "SilentHillCollection-Android/" + currentVer);

                int code = conn.getResponseCode();
                if (code >= 200 && code < 300) {
                    StringBuilder sb = new StringBuilder(4096);
                    try (BufferedReader br = new BufferedReader(
                            new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = br.readLine()) != null) {
                            sb.append(line).append('\n');
                        }
                    }
                    JSONObject json = new JSONObject(sb.toString());
                    latestTag = json.optString("tag_name", "").trim();
                    if (!latestTag.isEmpty()) {
                        String title = json.optString("name", latestTag).trim();
                        String htmlUrl = json.optString("html_url", RELEASES_FALLBACK_URL).trim();
                        String rawBody = json.optString("body", "").trim();
                        String apkUrl = htmlUrl;
                        long apkSize = 0L;

                        JSONArray assets = json.optJSONArray("assets");
                        if (assets != null) {
                            for (int i = 0; i < assets.length(); i++) {
                                JSONObject asset = assets.optJSONObject(i);
                                if (asset == null) continue;
                                String name = asset.optString("name", "");
                                String dl = asset.optString("browser_download_url", "");
                                if (name.toLowerCase(Locale.US).endsWith(".apk") && !dl.isEmpty()) {
                                    apkUrl = dl;
                                    apkSize = asset.optLong("size", 0L);
                                    break;
                                }
                            }
                        }
                        String cleanNotes = formatReleaseNotes(rawBody);
                        info = new ReleaseInfo(currentVer, latestTag, title, cleanNotes, htmlUrl, apkUrl, apkSize);
                    } else {
                        apiErr = "Empty tag_name";
                    }
                } else {
                    apiErr = "API HTTP " + code;
                }
            } catch (Throwable e) {
                apiErr = e.getClass().getSimpleName() + (e.getMessage() != null ? ": " + e.getMessage() : "");
            } finally {
                if (conn != null) conn.disconnect();
            }

            // 2. Zero-rate-limit fallback: github.com/releases/latest 302 redirect (immune to CGNAT 403 API quota!)
            if (info == null) {
                HttpURLConnection redir = null;
                try {
                    URL url = new URL(RELEASES_FALLBACK_URL);
                    redir = (HttpURLConnection) url.openConnection();
                    redir.setRequestMethod("HEAD");
                    redir.setConnectTimeout(8000);
                    redir.setReadTimeout(8000);
                    redir.setInstanceFollowRedirects(false);
                    redir.setRequestProperty("User-Agent", "SilentHillCollection-Android/" + currentVer);

                    int code = redir.getResponseCode();
                    String loc = redir.getHeaderField("Location");
                    if ((code == 301 || code == 302 || code == 303 || code == 307 || code == 308)
                            && loc != null && loc.contains("/releases/tag/")) {
                        int idx = loc.lastIndexOf("/releases/tag/");
                        String tag = loc.substring(idx + "/releases/tag/".length()).trim();
                        int q = tag.indexOf('?');
                        if (q >= 0) tag = tag.substring(0, q);
                        if (!tag.isEmpty()) {
                            latestTag = tag;
                            String ver = stripPrefix(tag);
                            String htmlUrl = "https://github.com/luhaouyu/SilentHillCollection/releases/tag/" + tag;
                            String apkUrl = "https://github.com/luhaouyu/SilentHillCollection/releases/download/"
                                    + tag + "/SilentHillCollection-" + ver + ".apk";
                            String notes = "Versi baru Silent Hill Collection (" + tag
                                    + ") tersedia dengan perbaikan dan optimasi terbaru.";
                            info = new ReleaseInfo(currentVer, tag, "Silent Hill Collection " + tag,
                                    notes, htmlUrl, apkUrl, 0L);
                        }
                    } else {
                        webErr = "Web HTTP " + code;
                    }
                } catch (Throwable e2) {
                    webErr = e2.getClass().getSimpleName()
                            + (e2.getMessage() != null ? ": " + e2.getMessage() : "");
                } finally {
                    if (redir != null) redir.disconnect();
                }
            }

            // 3. Diagnostic probe when DNS fails: test raw IP HTTPS (1.1.1.1) to distinguish
            //    per-app OS firewall/network block vs ISP/Private DNS failure
            if (info == null && apiErr != null && apiErr.contains("UnknownHostException")) {
                HttpURLConnection probe = null;
                try {
                    probe = (HttpURLConnection) new URL("https://1.1.1.1/").openConnection();
                    probe.setRequestMethod("HEAD");
                    probe.setConnectTimeout(4000);
                    probe.setReadTimeout(4000);
                    probe.setInstanceFollowRedirects(false);
                    int pcode = probe.getResponseCode();
                    if (pcode > 0) {
                        apiErr = "DNS gagal resolve github.com (cek Private DNS / AdGuard / ISP).";
                    }
                } catch (Throwable pe) {
                    apiErr = "Akses internet aplikasi diblokir sistem/firewall (Info Aplikasi \u2192 Penggunaan Data / Jaringan Wi-Fi, atau uninstall lalu install ulang APK).";
                } finally {
                    if (probe != null) probe.disconnect();
                }
            } else if (info == null && apiErr != null && webErr != null && !apiErr.equals(webErr)) {
                apiErr = apiErr + " | " + webErr;
            }

            if (info != null && latestTag != null) {
                final ReleaseInfo finalInfo = info;
                final String finalTag = latestTag;
                if (isRemoteNewer(currentVer, finalTag)) {
                    mainHandler.post(() -> callback.onUpdateAvailable(finalInfo));
                } else {
                    mainHandler.post(() -> callback.onUpToDate(currentVer, finalTag));
                }
            } else {
                final String errMsg = apiErr != null ? apiErr : (webErr != null ? webErr : "Network error");
                mainHandler.post(() -> callback.onError(errMsg));
            }
        }, "SHC-UpdateCheck");
        t.setDaemon(true);
        t.start();
    }

    /**
     * Semantic version comparison supporting tags like "v1.3.9-early", "1.3.10", "v2.0.0", "dev-abc1234".
     */
    public static boolean isRemoteNewer(String currentRaw, String remoteRaw) {
        String cur = stripPrefix(currentRaw);
        String rem = stripPrefix(remoteRaw);
        if (rem.isEmpty()) return false;
        if (cur.equalsIgnoreCase(rem)) return false;

        // Dev builds are always older than a tagged release unless identical
        if (cur.toLowerCase(Locale.US).startsWith("dev-")) {
            return true;
        }

        int[] curNums = parseNumericParts(cur);
        int[] remNums = parseNumericParts(rem);
        int len = Math.max(curNums.length, remNums.length);
        for (int i = 0; i < len; i++) {
            int c = i < curNums.length ? curNums[i] : 0;
            int r = i < remNums.length ? remNums[i] : 0;
            if (r != c) return r > c;
        }

        // Same major.minor.patch: stable (no suffix) is newer than pre-release (-early / -beta / -rc)
        boolean curPre = cur.contains("-");
        boolean remPre = rem.contains("-");
        if (curPre && !remPre) return true;
        if (!curPre && remPre) return false;
        return false;
    }

    private static String stripPrefix(String v) {
        if (v == null) return "";
        String s = v.trim();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        return s.trim();
    }

    private static int[] parseNumericParts(String s) {
        String core = s;
        int dash = core.indexOf('-');
        if (dash >= 0) core = core.substring(0, dash);
        String[] tokens = core.split("\\.");
        List<Integer> list = new ArrayList<>(tokens.length);
        for (String tok : tokens) {
            String digits = tok.replaceAll("[^0-9]", "");
            if (digits.isEmpty()) {
                list.add(0);
            } else {
                try {
                    list.add(Integer.parseInt(digits));
                } catch (NumberFormatException e) {
                    list.add(0);
                }
            }
        }
        int[] out = new int[list.size()];
        for (int i = 0; i < list.size(); i++) out[i] = list.get(i);
        return out;
    }

    private static String formatReleaseNotes(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "Versi baru Silent Hill Collection tersedia dengan perbaikan dan optimasi terbaru.";
        }
        StringBuilder out = new StringBuilder();
        String[] lines = raw.replace("\r\n", "\n").split("\n");
        for (String l : lines) {
            String t = l.trim();
            if (t.isEmpty()) continue;
            // Strip basic markdown heading/bold markers for crisp mobile alert readability
            t = t.replaceAll("^#+\\s*", "");
            t = t.replace("**", "");
            t = t.replace("`", "");
            if (t.startsWith("- ")) t = "• " + t.substring(2);
            if (out.length() > 0) out.append('\n');
            out.append(t);
            if (out.length() >= 480) {
                out.append("\n...");
                break;
            }
        }
        return out.toString();
    }
}
