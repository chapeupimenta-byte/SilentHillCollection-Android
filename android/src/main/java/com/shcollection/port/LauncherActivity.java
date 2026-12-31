// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Carmenestar (luhaouyu) — https://github.com/luhaouyu/SilentHillCollection
// Notice: Keep this copyright notice intact and provide Corresponding Source for any modified APK (GPL-3.0 §4-6).
package com.shcollection.port;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Silent Hill Collection — Ultra-Minimalist Launcher (Silent Hill 2 · 3 · 4).
 * Pure poster showcase, crisp title only, single small (?) Help button in top-right corner.
 */
public final class LauncherActivity extends Activity {

    private static final class GameEntry {
        final String id;
        final String title;
        final String posterAsset;
        final int accentColor;
        final int mistColor;
        final Class<? extends Activity> activityClass;
        Bitmap posterBitmap;

        GameEntry(String id, String title, String posterAsset, int accentColor, int mistColor,
                  Class<? extends Activity> activityClass) {
            this.id = id;
            this.title = title;
            this.posterAsset = posterAsset;
            this.accentColor = accentColor;
            this.mistColor = mistColor;
            this.activityClass = activityClass;
        }
    }

    private final GameEntry[] games = new GameEntry[] {
            new GameEntry(ProjectStorage.GAME_SH2, "SILENT HILL 2",
                    "posters/poster_sh2.jpg", 0xFFDC2626, 0xFF214246, Sh2GameActivity.class),
            new GameEntry(ProjectStorage.GAME_SH3, "SILENT HILL 3",
                    "posters/poster_sh3.jpg", 0xFFB91C1C, 0xFF5A161E, Sh3GameActivity.class),
            new GameEntry(ProjectStorage.GAME_SH4, "SILENT HILL 4",
                    "posters/poster_sh4.jpg", 0xFFDC2626, 0xFF542218, Sh4GameActivity.class),
            new GameEntry(ProjectStorage.GAME_CHAOS, "CHAOS LEGION  \u00B7  BONUS",
                    "posters/poster_chaos.jpg", 0xFF9333EA, 0xFF2E1045, ChaosGameActivity.class),
    };

    private static final int REQ_PICK_BG_IMAGE = 7711;
    private static final int REQ_PICK_BG_VIDEO = 7712;
    private static final int REQ_PICK_SH3_MOD = 7713;
    private static final String LAUNCHER_PREFS = "shcollection_launcher_bg";
    private static final String KEY_LAYOUT_VERTICAL = "layout_vertical";

    private int selectedIndex = 0;
    private boolean verticalMode = false;

    private FrameLayout rootLayout;
    private CollectionBackdropView backdropView;
    private TextureView videoBgView;
    private MediaPlayer bgPlayer;
    private Surface bgVideoSurface;
    private Bitmap customBgBitmap;
    private String activeVideoPath;

    // Mode 0: Default 3D Carousel
    private FrameLayout carouselHost;
    private LinearLayout carouselDock;
    private final ReflectedPosterCard[] cards = new ReflectedPosterCard[games.length];
    private TextView dockTitleView;
    private TextView dockPlayButton;

    // Mode 1: Vertical List (Left Title + Play, Right Vertical Posters)
    private LinearLayout verticalHost;
    private TextView heroTitleView;
    private TextView heroPlayButton;
    private final LinearLayout[] vRowCards = new LinearLayout[games.length];
    private final View[] vRowAccentBars = new View[games.length];
    private final ImageView[] vRowThumbs = new ImageView[games.length];
    private final TextView[] vRowTitles = new TextView[games.length];

    private AlertDialog permissionDialog;
    private AlertDialog helpDialog;
    private AlertDialog aboutDialog;
    private AlertDialog updateDialog;
    private Dialog modsDialog;
    private boolean importingSh3Mod;
    private TextView gameToolsButton;
    private Dialog isoDialog;
    private TextView updateBadgeBtn;
    private UpdateChecker.ReleaseInfo availableUpdate;
    private long lastUpdateCheckMs = 0L;
    private boolean waitingForStorage = false;

    private float touchDownX = 0f;
    private float touchDownY = 0f;
    private boolean swipeConsumed = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // If a game activity is already running in this task and the user re-entered via Home/Recents/app icon,
        // close this duplicate launcher instance immediately so the active game stays in the foreground.
        if (!isTaskRoot()) {
            Intent launchIntent = getIntent();
            if (launchIntent != null
                    && launchIntent.hasCategory(Intent.CATEGORY_LAUNCHER)
                    && Intent.ACTION_MAIN.equals(launchIntent.getAction())) {
                finish();
                return;
            }
        }
        verticalMode = getSharedPreferences(LAUNCHER_PREFS, MODE_PRIVATE).getBoolean(KEY_LAYOUT_VERTICAL, false);
        loadPosterAssets();
        buildUi();
        hideSystemBars();
        applySavedCustomBackground();
        applyLayoutMode();
        selectGame(selectedIndex, false);

        if (!ProjectStorage.hasAllFilesAccess(this)) {
            showStoragePermissionDialog();
        } else {
            ProjectStorage.collectionRootDir(this);
        }

        // Silent non-blocking check for newer APK release on GitHub
        checkForUpdates(false);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == ProjectStorage.REQ_STORAGE_PERM && ProjectStorage.hasAllFilesAccess(this)) {
            onStoragePermissionReady();
        }
    }

    private void onStoragePermissionReady() {
        waitingForStorage = false;
        if (permissionDialog != null && permissionDialog.isShowing()) {
            permissionDialog.dismiss();
        }
        ProjectStorage.collectionRootDir(this);
        loadPosterAssets();
        for (int i = 0; i < games.length; i++) {
            cards[i].configure(games[i].posterBitmap, "", games[i].accentColor, ReflectedPosterCard.STATUS_READY);
            if (vRowThumbs[i] != null && games[i].posterBitmap != null) {
                vRowThumbs[i].setImageBitmap(games[i].posterBitmap);
            }
        }
        backdropView.setTheme(games[selectedIndex].posterBitmap, games[selectedIndex].mistColor);
        applySavedCustomBackground();
        updateSelectedViews();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemBars();
        if (backdropView != null) backdropView.startAnimation();
        if (bgPlayer != null) {
            try { bgPlayer.start(); } catch (Throwable ignored) {}
        }
        if (waitingForStorage && ProjectStorage.hasAllFilesAccess(this)) {
            onStoragePermissionReady();
        }
        // Re-check for newer APK release on resume (throttled to 60s) so reopening from recents catches updates realtime
        long nowMs = System.currentTimeMillis();
        if (availableUpdate == null && (nowMs - lastUpdateCheckMs) >= 60_000L) {
            checkForUpdates(false);
        }
    }

    @Override
    protected void onPause() {
        if (backdropView != null) backdropView.stopAnimation();
        if (bgPlayer != null) {
            try { if (bgPlayer.isPlaying()) bgPlayer.pause(); } catch (Throwable ignored) {}
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (isoDialog != null) isoDialog.dismiss();
        if (modsDialog != null) modsDialog.dismiss();
        releaseVideoBackground();
        super.onDestroy();
    }

    private void hideSystemBars() {
        try {
            if (getWindow() == null) return;
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
                getWindow().setAttributes(lp);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                getWindow().setAttributes(lp);
            }
            View decor = getWindow().getDecorView();
            if (decor == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                getWindow().setDecorFitsSystemWindows(false);
                WindowInsetsController ctrl = getWindow().getInsetsController();
                if (ctrl != null) {
                    ctrl.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                    ctrl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            } else {
                decor.setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }
        } catch (Throwable ignored) {
        }
    }

    private void loadPosterAssets() {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        for (GameEntry g : games) {
            Bitmap external = tryLoadUserBanner(g.id, opts);
            if (external != null) {
                g.posterBitmap = external;
                continue;
            }
            try (InputStream is = getAssets().open(g.posterAsset)) {
                g.posterBitmap = BitmapFactory.decodeStream(is, null, opts);
            } catch (Exception ignored) {
            }
        }
    }

    private Bitmap tryLoadUserBanner(String gameId, BitmapFactory.Options opts) {
        if (!ProjectStorage.hasAllFilesAccess(this)) return null;
        String[] dirs = new String[] {
                ProjectStorage.LEGACY_COLLECTION_DIR,
                ProjectStorage.COLLECTION_ROOT_DIR,
                ProjectStorage.COLLECTION_ROOT_DIR + "/banners"
        };
        String[] exts = new String[] {".jpeg", ".jpg", ".png", ".webp"};
        for (String dir : dirs) {
            for (String ext : exts) {
                File f = new File(dir, gameId + ext);
                if (f.isFile() && f.canRead()) {
                    try {
                        Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
                        if (bmp != null) return bmp;
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        return null;
    }

    // =========================================================================
    // Minimalist UI Construction
    // =========================================================================

    private void buildUi() {
        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(0xFF06070A);

        videoBgView = new TextureView(this);
        videoBgView.setVisibility(View.GONE);
        videoBgView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
                bgVideoSurface = new Surface(surface);
                if (activeVideoPath != null) startVideoPlayback(activeVideoPath);
            }
            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
                updateVideoCenterCrop();
            }
            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
                releaseVideoBackground();
                return true;
            }
            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture surface) {}
        });
        rootLayout.addView(videoBgView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        backdropView = new CollectionBackdropView(this);
        rootLayout.addView(backdropView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 1. Default 3D Carousel Mode
        buildCarouselMode();

        // 2. Minimal Vertical List Mode
        buildVerticalMode();

        // 3. Minimal top-right corner controls: small BG + (i) About + (?) Help circles (zero bar clutter)
        LinearLayout cornerRow = new LinearLayout(this);
        cornerRow.setOrientation(LinearLayout.HORIZONTAL);
        cornerRow.setGravity(Gravity.CENTER_VERTICAL);

        gameToolsButton = toolAction("", v -> {
            GameEntry game = games[selectedIndex];
            if (ProjectStorage.GAME_SH3.equals(game.id)) showSh3Mods();
            else showIsoCheck(game);
        });
        gameToolsButton.setMinHeight(0);
        gameToolsButton.setPadding(dp(12), 0, dp(12), 0);
        LinearLayout.LayoutParams toolsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
        toolsLp.rightMargin = dp(8);
        cornerRow.addView(gameToolsButton, toolsLp);

        TextView bgBtn = new TextView(this);
        bgBtn.setText("BG");
        bgBtn.setTextSize(10.5f);
        bgBtn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        bgBtn.setTextColor(0xD8F8FAFC);
        bgBtn.setGravity(Gravity.CENTER);
        GradientDrawable bgCircle = new GradientDrawable();
        bgCircle.setShape(GradientDrawable.OVAL);
        bgCircle.setColor(0x800B0E14);
        bgCircle.setStroke(dp(1), 0x40FFFFFF);
        bgBtn.setBackground(bgCircle);
        bgBtn.setOnClickListener(v -> showBackgroundPickerMenu());
        LinearLayout.LayoutParams bgLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        bgLp.rightMargin = dp(8);
        cornerRow.addView(bgBtn, bgLp);

        TextView aboutBtn = new TextView(this);
        aboutBtn.setText("i");
        aboutBtn.setTextSize(14f);
        aboutBtn.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        aboutBtn.setTextColor(0xD8F8FAFC);
        aboutBtn.setGravity(Gravity.CENTER);
        GradientDrawable aboutCircle = new GradientDrawable();
        aboutCircle.setShape(GradientDrawable.OVAL);
        aboutCircle.setColor(0x800B0E14);
        aboutCircle.setStroke(dp(1), 0x40FFFFFF);
        aboutBtn.setBackground(aboutCircle);
        aboutBtn.setOnClickListener(v -> showAboutDialog());
        LinearLayout.LayoutParams aboutLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        aboutLp.rightMargin = dp(8);
        cornerRow.addView(aboutBtn, aboutLp);

        TextView helpBtn = new TextView(this);
        helpBtn.setText("?");
        helpBtn.setTextSize(14f);
        helpBtn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        helpBtn.setTextColor(0xD8F8FAFC);
        helpBtn.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0x800B0E14);
        circle.setStroke(dp(1), 0x40FFFFFF);
        helpBtn.setBackground(circle);
        helpBtn.setOnClickListener(v -> showHelpDialog());
        cornerRow.addView(helpBtn, new LinearLayout.LayoutParams(dp(34), dp(34)));

        FrameLayout.LayoutParams helpLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        helpLp.topMargin = dp(14);
        helpLp.rightMargin = dp(16);
        rootLayout.addView(cornerRow, helpLp);

        // 4. Subtle top-left APK Update notification pill (hidden until a newer GitHub Release is detected)
        updateBadgeBtn = new TextView(this);
        updateBadgeBtn.setText("UPDATE");
        updateBadgeBtn.setTextSize(10.5f);
        updateBadgeBtn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        updateBadgeBtn.setTextColor(0xFFFEE2E2);
        updateBadgeBtn.setLetterSpacing(0.08f);
        updateBadgeBtn.setGravity(Gravity.CENTER);
        updateBadgeBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
        GradientDrawable badgeBg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] {0xD87F1D1D, 0xD8B91C1C});
        badgeBg.setCornerRadius(dp(16));
        badgeBg.setStroke(dp(1), 0x70FCA5A5);
        updateBadgeBtn.setBackground(badgeBg);
        updateBadgeBtn.setVisibility(View.GONE);
        updateBadgeBtn.setOnClickListener(v -> {
            if (availableUpdate != null) showUpdateDialog(availableUpdate);
        });
        FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        badgeLp.topMargin = dp(14);
        badgeLp.leftMargin = dp(16);
        rootLayout.addView(updateBadgeBtn, badgeLp);

        setContentView(rootLayout);
    }

    private void buildCarouselMode() {
        carouselHost = new FrameLayout(this);
        FrameLayout.LayoutParams hostLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        hostLp.topMargin = dp(16);
        hostLp.bottomMargin = dp(78);
        rootLayout.addView(carouselHost, hostLp);

        int cardW = dp(146);
        int cardH = dp(246);
        for (int i = 0; i < games.length; i++) {
            final int idx = i;
            ReflectedPosterCard card = new ReflectedPosterCard(this);
            card.configure(games[i].posterBitmap, "", games[i].accentColor, ReflectedPosterCard.STATUS_READY);
            card.setOnClickListener(v -> {
                if (selectedIndex == idx) launchSelectedGame();
                else selectGame(idx, true);
            });
            FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(cardW, cardH, Gravity.CENTER);
            carouselHost.addView(card, clp);
            cards[i] = card;
        }

        carouselHost.setOnTouchListener((v, ev) -> {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    touchDownX = ev.getX();
                    touchDownY = ev.getY();
                    swipeConsumed = false;
                    return false;
                case MotionEvent.ACTION_MOVE:
                    float dx = ev.getX() - touchDownX;
                    float dy = ev.getY() - touchDownY;
                    if (!swipeConsumed && Math.abs(dx) > dp(42) && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                        swipeConsumed = true;
                        int next = selectedIndex + (dx < 0 ? 1 : -1);
                        if (next >= 0 && next < games.length) selectGame(next, true);
                        return true;
                    }
                    return false;
                default:
                    return false;
            }
        });

        // Ultra-clean bottom dock: ONLY "SILENT HILL X" + PLAY button
        carouselDock = new LinearLayout(this);
        carouselDock.setOrientation(LinearLayout.VERTICAL);
        carouselDock.setGravity(Gravity.CENTER_HORIZONTAL);

        dockTitleView = new TextView(this);
        dockTitleView.setTextSize(17f);
        dockTitleView.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        dockTitleView.setTextColor(0xFFF8FAFC);
        dockTitleView.setLetterSpacing(0.16f);
        dockTitleView.setSingleLine(true);
        dockTitleView.setMaxLines(1);
        dockTitleView.setGravity(Gravity.CENTER);
        dockTitleView.setShadowLayer(8f, 0f, 2f, 0xCC000000);
        carouselDock.addView(dockTitleView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dockPlayButton = makePlayButton();
        dockPlayButton.setOnClickListener(v -> launchSelectedGame(false));
        dockPlayButton.setOnLongClickListener(v -> {
            launchSelectedGame(true);
            return true;
        });
        LinearLayout.LayoutParams playLp = new LinearLayout.LayoutParams(dp(140), dp(36));
        playLp.topMargin = dp(8);
        carouselDock.addView(dockPlayButton, playLp);

        FrameLayout.LayoutParams dockLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        dockLp.bottomMargin = dp(18);
        rootLayout.addView(carouselDock, dockLp);
    }

    private void buildVerticalMode() {
        verticalHost = new LinearLayout(this);
        verticalHost.setOrientation(LinearLayout.HORIZONTAL);
        verticalHost.setGravity(Gravity.CENTER_VERTICAL);
        verticalHost.setPadding(dp(28), dp(28), dp(58), dp(22));
        rootLayout.addView(verticalHost, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Left: Minimal title + PLAY button
        LinearLayout leftHero = new LinearLayout(this);
        leftHero.setOrientation(LinearLayout.VERTICAL);
        leftHero.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        leftHero.setPadding(dp(8), 0, dp(24), 0);
        verticalHost.addView(leftHero, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.15f));

        heroTitleView = new TextView(this);
        heroTitleView.setTextSize(28f);
        heroTitleView.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        heroTitleView.setTextColor(0xFFF8FAFC);
        heroTitleView.setLetterSpacing(0.12f);
        heroTitleView.setShadowLayer(10f, 0f, 3f, 0xCC000000);
        leftHero.addView(heroTitleView);

        heroPlayButton = makePlayButton();
        heroPlayButton.setOnClickListener(v -> launchSelectedGame(false));
        heroPlayButton.setOnLongClickListener(v -> {
            launchSelectedGame(true);
            return true;
        });
        LinearLayout.LayoutParams hPlayLp = new LinearLayout.LayoutParams(dp(148), dp(38));
        hPlayLp.topMargin = dp(16);
        leftHero.addView(heroPlayButton, hPlayLp);

        // Right: Clean vertical game list (thumbnail + "SILENT HILL X" only)
        LinearLayout rightList = new LinearLayout(this);
        rightList.setOrientation(LinearLayout.VERTICAL);
        rightList.setGravity(Gravity.CENTER_VERTICAL);
        verticalHost.addView(rightList, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.95f));

        for (int i = 0; i < games.length; i++) {
            final int idx = i;
            GameEntry g = games[i];

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(8), dp(14), dp(8));
            row.setOnClickListener(v -> {
                if (selectedIndex == idx) launchSelectedGame();
                else selectGame(idx, true);
            });

            View accentBar = new View(this);
            GradientDrawable barBg = new GradientDrawable();
            barBg.setCornerRadius(dp(2));
            barBg.setColor(g.accentColor);
            accentBar.setBackground(barBg);
            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(dp(3), dp(52));
            barLp.rightMargin = dp(10);
            row.addView(accentBar, barLp);
            vRowAccentBars[i] = accentBar;

            ImageView thumb = new ImageView(this);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (g.posterBitmap != null) thumb.setImageBitmap(g.posterBitmap);
            thumb.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(7));
                }
            });
            thumb.setClipToOutline(true);
            LinearLayout.LayoutParams thumbLp = new LinearLayout.LayoutParams(dp(44), dp(62));
            thumbLp.rightMargin = dp(14);
            row.addView(thumb, thumbLp);
            vRowThumbs[i] = thumb;

            TextView title = new TextView(this);
            title.setText(g.title);
            title.setTextSize(14f);
            title.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
            title.setTextColor(0xFFF8FAFC);
            title.setLetterSpacing(0.10f);
            row.addView(title, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            vRowTitles[i] = title;

            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = dp(5);
            rowLp.bottomMargin = dp(5);
            rightList.addView(row, rowLp);
            vRowCards[i] = row;
        }
    }

    private TextView makePlayButton() {
        TextView btn = new TextView(this);
        btn.setText("PLAY");
        btn.setTextSize(12.5f);
        btn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        btn.setTextColor(0xFFF8FAFC);
        btn.setLetterSpacing(0.18f);
        btn.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] {0xE0991B1B, 0xE0DC2626});
        bg.setCornerRadius(dp(19));
        bg.setStroke(dp(1), 0x55FCA5A5);
        btn.setBackground(bg);
        return btn;
    }

    private void applyLayoutMode() {
        carouselHost.setVisibility(verticalMode ? View.GONE : View.VISIBLE);
        carouselDock.setVisibility(verticalMode ? View.GONE : View.VISIBLE);
        verticalHost.setVisibility(verticalMode ? View.VISIBLE : View.GONE);
        updateSelectedViews();
    }

    private void selectGame(int index, boolean animate) {
        selectedIndex = Math.max(0, Math.min(games.length - 1, index));
        GameEntry g = games[selectedIndex];
        backdropView.setTheme(g.posterBitmap, g.mistColor);
        updateCarouselPositions(animate);
        updateSelectedViews();
    }

    private void updateCarouselPositions(boolean animate) {
        float spacing = dp(172);
        DecelerateInterpolator interp = new DecelerateInterpolator(1.7f);
        for (int i = 0; i < cards.length; i++) {
            int rel = i - selectedIndex;
            boolean focused = (rel == 0);
            ReflectedPosterCard c = cards[i];
            c.setFocusedCard(focused);

            float tx = rel * spacing;
            float ty = focused ? -dp(4) : (Math.abs(rel) == 1 ? dp(10) : dp(18));
            float scale = focused ? 1.06f : (Math.abs(rel) == 1 ? 0.84f : 0.70f);
            float alpha = focused ? 1.0f : (Math.abs(rel) == 1 ? 0.62f : 0.30f);
            float rotY = Math.max(-28f, Math.min(28f, -rel * 16f));
            c.setElevation(focused ? dp(12) : (Math.abs(rel) == 1 ? dp(4) : dp(1)));

            if (animate) {
                c.animate().translationX(tx).translationY(ty).scaleX(scale).scaleY(scale)
                        .alpha(alpha).rotationY(rotY).setDuration(240).setInterpolator(interp).start();
            } else {
                c.setTranslationX(tx);
                c.setTranslationY(ty);
                c.setScaleX(scale);
                c.setScaleY(scale);
                c.setAlpha(alpha);
                c.setRotationY(rotY);
            }
        }
    }

    private void stylePlayButton(TextView btn, boolean disabled) {
        if (btn == null) return;
        if (disabled) {
            btn.setText("PLAY");
            btn.setTextColor(0x99CBD5E1);
            btn.setAlpha(0.65f);
            GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[] {0xC0334155, 0xC0475569});
            bg.setCornerRadius(dp(19));
            bg.setStroke(dp(1), 0x4494A3B8);
            btn.setBackground(bg);
        } else {
            btn.setText("PLAY");
            btn.setTextColor(0xFFF8FAFC);
            btn.setAlpha(1.0f);
            GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[] {0xE0991B1B, 0xE0DC2626});
            bg.setCornerRadius(dp(19));
            bg.setStroke(dp(1), 0x55FCA5A5);
            btn.setBackground(bg);
        }
    }

    private void updateSelectedViews() {
        GameEntry g = games[selectedIndex];
        boolean mods = ProjectStorage.GAME_SH3.equals(g.id);
        boolean iso = ProjectStorage.GAME_SH2.equals(g.id) || ProjectStorage.GAME_SH4.equals(g.id);
        gameToolsButton.setVisibility(mods || iso ? View.VISIBLE : View.GONE);
        gameToolsButton.setText(mods ? "MODS" : "CEK ISO");
        gameToolsButton.setContentDescription((mods ? "Mod " : "Cek ISO ") + g.title);
        dockTitleView.setText(g.title);
        heroTitleView.setText(g.title);
        stylePlayButton(dockPlayButton, false);
        stylePlayButton(heroPlayButton, false);

        for (int i = 0; i < games.length; i++) {
            boolean active = (i == selectedIndex);
            GradientDrawable rowBg = new GradientDrawable();
            rowBg.setCornerRadius(dp(11));
            rowBg.setColor(active ? 0xB812161E : 0x58090B10);
            rowBg.setStroke(dp(1), active ? ((games[i].accentColor & 0x00FFFFFF) | 0xB0000000) : 0x22FFFFFF);
            vRowCards[i].setBackground(rowBg);
            vRowCards[i].setAlpha(active ? 1.0f : 0.72f);
            vRowAccentBars[i].setVisibility(active ? View.VISIBLE : View.INVISIBLE);
            vRowTitles[i].setTextColor(active ? 0xFFF8FAFC : 0xB0CBD5E1);
        }
    }

    // =========================================================================
    // Styled Modal Helpers (Dark Obsidian Glass + Crimson Accent Cards)
    // =========================================================================

    private ScrollView makeModalShell(LinearLayout outBox) {
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        GradientDrawable shellBg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xF70B0E16, 0xF7131722});
        shellBg.setCornerRadius(dp(16));
        shellBg.setStroke(dp(1), 0x48E11D48);
        scroll.setBackground(shellBg);

        outBox.setOrientation(LinearLayout.VERTICAL);
        outBox.setPadding(dp(18), dp(16), dp(18), dp(14));
        scroll.addView(outBox, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private LinearLayout makeModalCard(int topMarginDp) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xB8161C29);
        bg.setCornerRadius(dp(10));
        bg.setStroke(dp(1), 0x22FFFFFF);
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topMarginDp);
        card.setLayoutParams(lp);
        return card;
    }

    private TextView makeSectionLabel(String title) {
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextSize(9.5f);
        tv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        tv.setTextColor(0xFFF87171);
        tv.setLetterSpacing(0.14f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView makePillBadge(String text, int bgColor, int strokeColor, int textColor) {
        TextView pill = new TextView(this);
        pill.setText(text);
        pill.setTextSize(9.5f);
        pill.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        pill.setTextColor(textColor);
        pill.setSingleLine(true);
        pill.setPadding(dp(8), dp(3), dp(8), dp(3));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(99));
        bg.setStroke(dp(1), strokeColor);
        pill.setBackground(bg);
        return pill;
    }

    private TextView makePathChip(String path) {
        TextView chip = new TextView(this);
        chip.setText(path);
        chip.setTextSize(10.5f);
        chip.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
        chip.setTextColor(0xFFE2E8F0);
        chip.setPadding(dp(10), dp(7), dp(10), dp(7));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xCC090C12);
        bg.setCornerRadius(dp(7));
        bg.setStroke(dp(1), 0x26FFFFFF);
        chip.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        chip.setLayoutParams(lp);
        return chip;
    }

    private LinearLayout makeKeyDetailRow(int dotColor, String title, String detail, boolean addTopGap) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (addTopGap) rlp.topMargin = dp(6);
        row.setLayoutParams(rlp);

        View dot = new View(this);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(dotColor);
        dot.setBackground(dotBg);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(6), dp(6));
        dlp.topMargin = dp(5);
        dlp.rightMargin = dp(8);
        row.addView(dot, dlp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(11.5f);
        t.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        t.setTextColor(0xFFF1F5F9);
        col.addView(t);

        if (detail != null && !detail.isEmpty()) {
            TextView d = new TextView(this);
            d.setText(detail);
            d.setTextSize(10.5f);
            d.setTextColor(0xFF94A3B8);
            d.setLineSpacing(dp(1), 1.05f);
            col.addView(d);
        }
        return row;
    }

    // =========================================================================
    // Ultra-Minimalist Modal Helpers (Clean Obsidian Surface + Hairline Layout)
    // =========================================================================

    private ScrollView makeMinimalModalShell(LinearLayout outBox) {
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF20B0D12);
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), 0x24FFFFFF);
        scroll.setBackground(bg);

        outBox.setOrientation(LinearLayout.VERTICAL);
        outBox.setPadding(dp(20), dp(18), dp(20), dp(16));
        scroll.addView(outBox, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private View makeMinimalDivider(int topMarginDp, int bottomMarginDp) {
        View line = new View(this);
        line.setBackgroundColor(0x1EFFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.topMargin = dp(topMarginDp);
        lp.bottomMargin = dp(bottomMarginDp);
        line.setLayoutParams(lp);
        return line;
    }

    private LinearLayout makeMinimalRow(String label, String value, boolean monoValue, int topMarginDp) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (topMarginDp > 0) lp.topMargin = dp(topMarginDp);
        col.setLayoutParams(lp);

        TextView lbl = new TextView(this);
        lbl.setText(label);
        lbl.setTextSize(9.5f);
        lbl.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        lbl.setTextColor(0xFF64748B);
        lbl.setLetterSpacing(0.12f);
        col.addView(lbl);

        TextView val = new TextView(this);
        val.setText(value);
        val.setTextSize(monoValue ? 11f : 12f);
        val.setTypeface(Typeface.create(monoValue ? Typeface.MONOSPACE : Typeface.SANS_SERIF, Typeface.NORMAL));
        val.setTextColor(monoValue ? 0xFFCBD5E1 : 0xFFE2E8F0);
        val.setLineSpacing(dp(2), 1.05f);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = dp(2);
        col.addView(val, vlp);
        return col;
    }

    private TextView makeMinimalActionBtn(String label, boolean primary, View.OnClickListener listener) {
        TextView btn = new TextView(this);
        btn.setText(label);
        btn.setTextSize(11f);
        btn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        btn.setTextColor(primary ? 0xFFF8FAFC : 0xFFCBD5E1);
        btn.setGravity(Gravity.CENTER);
        btn.setSingleLine(true);
        btn.setPadding(dp(12), dp(7), dp(12), dp(7));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(primary ? 0xCC881337 : 0x16FFFFFF);
        bg.setCornerRadius(dp(8));
        bg.setStroke(dp(1), primary ? 0x55FB7185 : 0x22FFFFFF);
        btn.setBackground(bg);
        btn.setOnClickListener(listener);
        return btn;
    }

    // =========================================================================
    // Minimalist (?) Help Dialog
    // =========================================================================

    private void showHelpDialog() {
        if (helpDialog != null && helpDialog.isShowing()) return;

        LinearLayout box = new LinearLayout(this);
        ScrollView scroll = makeMinimalModalShell(box);

        String curVer = UpdateChecker.getInstalledVersionName(this);
        LinearLayout headRow = new LinearLayout(this);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(headRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView head = new TextView(this);
        head.setText("PANDUAN");
        head.setTextSize(14f);
        head.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        head.setTextColor(0xFFF8FAFC);
        head.setLetterSpacing(0.10f);
        headRow.addView(head, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView ver = new TextView(this);
        ver.setText("v" + curVer);
        ver.setTextSize(10.5f);
        ver.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
        ver.setTextColor(0xFF64748B);
        headRow.addView(ver);

        box.addView(makeMinimalDivider(10, 12));

        box.addView(makeMinimalRow("SH2 & SH4  \u00B7  XBOX ISO",
                "/storage/emulated/0/SilentHillCollection/", true, 0));
        box.addView(makeMinimalRow("SH3  \u00B7  PC (sh3.exe + data/)",
                "/storage/emulated/0/SilentHillCollection/sh3_pc/", true, 12));
        box.addView(makeMinimalRow("CHAOS LEGION  \u00B7  BONUS PC (ChaosLegion.exe)",
                "/storage/emulated/0/SilentHillCollection/chaos_legion/", true, 12));
        box.addView(makeMinimalRow("TAMPILAN",
                (verticalMode ? "Vertical List" : "Horizontal Carousel") + "  \u00B7  Custom Background PNG / MP4", false, 12));

        box.addView(makeMinimalDivider(14, 12));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        box.addView(actions, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        actions.addView(makeMinimalActionBtn("Update", false, v -> {
            if (helpDialog != null) helpDialog.dismiss();
            checkForUpdates(true);
        }));

        View sp0 = new View(this);
        actions.addView(sp0, new LinearLayout.LayoutParams(dp(6), 1));

        actions.addView(makeMinimalActionBtn(verticalMode ? "Carousel" : "List", false, v -> {
            verticalMode = !verticalMode;
            getSharedPreferences(LAUNCHER_PREFS, MODE_PRIVATE).edit()
                    .putBoolean(KEY_LAYOUT_VERTICAL, verticalMode).apply();
            applyLayoutMode();
            if (helpDialog != null) helpDialog.dismiss();
        }));

        View sp1 = new View(this);
        actions.addView(sp1, new LinearLayout.LayoutParams(dp(6), 1));

        actions.addView(makeMinimalActionBtn("Background", false, v -> {
            if (helpDialog != null) helpDialog.dismiss();
            showBackgroundPickerMenu();
        }));

        View sp2 = new View(this);
        actions.addView(sp2, new LinearLayout.LayoutParams(dp(6), 1));

        actions.addView(makeMinimalActionBtn("Tutup", true, v -> {
            if (helpDialog != null) helpDialog.dismiss();
        }));

        AlertDialog dlg = new AlertDialog.Builder(this).setView(scroll).create();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        dlg.show();
        if (dlg.getWindow() != null) {
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int w = (int) Math.min(dm.widthPixels * 0.78f, dp(520));
            dlg.getWindow().setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        helpDialog = dlg;
    }

    // =========================================================================
    // Minimalist (i) About Dialog
    // =========================================================================

    private void showAboutDialog() {
        if (aboutDialog != null && aboutDialog.isShowing()) return;

        LinearLayout box = new LinearLayout(this);
        ScrollView scroll = makeMinimalModalShell(box);

        String curVer = UpdateChecker.getInstalledVersionName(this);
        LinearLayout headRow = new LinearLayout(this);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(headRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView head = new TextView(this);
        head.setText("SILENT HILL COLLECTION");
        head.setTextSize(14f);
        head.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        head.setTextColor(0xFFF8FAFC);
        head.setLetterSpacing(0.10f);
        headRow.addView(head, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView ver = new TextView(this);
        ver.setText("v" + curVer);
        ver.setTextSize(10.5f);
        ver.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
        ver.setTextColor(0xFF64748B);
        headRow.addView(ver);

        TextView sub = new TextView(this);
        sub.setText("Native ARM64 Static Recompilation  \u00B7  Vulkan 1.1+");
        sub.setTextSize(10.5f);
        sub.setTextColor(0xFF64748B);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(2);
        box.addView(sub, subLp);

        box.addView(makeMinimalDivider(10, 12));

        box.addView(makeMinimalRow("MAINTAINER", "Carmenestar (luhaouyu)  \u00B7  GPL-3.0", false, 0));
        box.addView(makeMinimalRow("GAMES",
                "SH2 (Xbox)  \u00B7  SH3 (PC)  \u00B7  SH4 (Xbox)  \u00B7  Chaos Legion (Bonus PC)", false, 10));
        box.addView(makeMinimalRow("STACK",
                "xbe_recomp (Zydis)  \u00B7  Vulkan 1.1+  \u00B7  glslang  \u00B7  SDL3  \u00B7  NDK r28", false, 10));
        box.addView(makeMinimalRow("CREDITS",
                "Konami / Team Silent  \u00B7  Capcom (Chaos Legion Bonus)", false, 10));

        box.addView(makeMinimalDivider(14, 12));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        box.addView(actions, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        actions.addView(makeMinimalActionBtn("GitHub", false, v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/luhaouyu/SilentHillCollection")));
            } catch (Throwable ignored) {}
        }));

        View sp1 = new View(this);
        actions.addView(sp1, new LinearLayout.LayoutParams(dp(6), 1));

        actions.addView(makeMinimalActionBtn("Update", false, v -> {
            if (aboutDialog != null) aboutDialog.dismiss();
            checkForUpdates(true);
        }));

        View sp2 = new View(this);
        actions.addView(sp2, new LinearLayout.LayoutParams(dp(6), 1));

        actions.addView(makeMinimalActionBtn("Tutup", true, v -> {
            if (aboutDialog != null) aboutDialog.dismiss();
        }));

        AlertDialog dlg = new AlertDialog.Builder(this).setView(scroll).create();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        dlg.show();
        if (dlg.getWindow() != null) {
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int w = (int) Math.min(dm.widthPixels * 0.78f, dp(520));
            dlg.getWindow().setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        aboutDialog = dlg;
    }

    // =========================================================================
    // In-App GitHub Releases APK Update Checker & Notification Dialog
    // =========================================================================

    private void checkForUpdates(boolean manual) {
        lastUpdateCheckMs = System.currentTimeMillis();
        if (manual) {
            Toast.makeText(this, "Mengecek update terbaru...", Toast.LENGTH_SHORT).show();
        }
        UpdateChecker.checkAsync(this, new UpdateChecker.Callback() {
            @Override
            public void onUpdateAvailable(UpdateChecker.ReleaseInfo info) {
                if (isFinishing() || isDestroyed()) return;
                availableUpdate = info;
                if (updateBadgeBtn != null) {
                    updateBadgeBtn.setText("\u25CF UPDATE " + info.tagName);
                    if (updateBadgeBtn.getVisibility() != View.VISIBLE) {
                        updateBadgeBtn.setAlpha(0f);
                        updateBadgeBtn.setVisibility(View.VISIBLE);
                        updateBadgeBtn.animate().alpha(1f).setDuration(300).start();
                    }
                }
                if (manual || !UpdateChecker.isVersionSkipped(LauncherActivity.this, info.tagName)) {
                    showUpdateDialog(info);
                }
            }

            @Override
            public void onUpToDate(String currentVersion, String latestTag) {
                if (isFinishing() || isDestroyed()) return;
                if (manual) {
                    Toast.makeText(LauncherActivity.this,
                            "Aplikasi sudah versi terbaru (v" + currentVersion + ")",
                            Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                if (manual) {
                    showUpdateErrorDialog(message);
                }
            }
        });
    }

    private void showUpdateErrorDialog(String message) {
        if (isFinishing() || isDestroyed()) return;
        LinearLayout box = new LinearLayout(this);
        ScrollView scroll = makeModalShell(box);

        TextView head = new TextView(this);
        head.setText("GAGAL CEK UPDATE");
        head.setTextSize(13.5f);
        head.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        head.setTextColor(0xFFFCA5A5);
        head.setLetterSpacing(0.08f);
        box.addView(head);

        LinearLayout errCard = makeModalCard(10);
        errCard.addView(makeSectionLabel("DIAGNOSA"));
        errCard.addView(makeKeyDetailRow(
                0xFFEF4444,
                "Tidak bisa menghubungi GitHub",
                (message != null && !message.isEmpty()) ? message : "Periksa koneksi internet perangkat.",
                false));
        box.addView(errCard);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = dp(12);
        box.addView(actions, actLp);

        AlertDialog dlg = new AlertDialog.Builder(this).setView(scroll).create();
        actions.addView(makeSmallActionBtn("Buka GitHub", 0xFF1F2937, v -> {
            dlg.dismiss();
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/luhaouyu/SilentHillCollection/releases/latest")));
            } catch (Throwable ignored) {}
        }));
        View sp = new View(this);
        actions.addView(sp, new LinearLayout.LayoutParams(dp(8), 1));
        actions.addView(makeSmallActionBtn("Tutup", 0xFF991B1B, v -> dlg.dismiss()));

        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        dlg.show();
        if (dlg.getWindow() != null) {
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int w = (int) Math.min(dm.widthPixels * 0.78f, dp(520));
            dlg.getWindow().setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void showUpdateDialog(UpdateChecker.ReleaseInfo info) {
        if (isFinishing() || isDestroyed()) return;
        if (updateDialog != null && updateDialog.isShowing()) return;

        final android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        // Header + buttons stay pinned; only the release notes scroll (capped) so the button row is never squeezed
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(14), dp(18), dp(14));
        GradientDrawable boxBg = new GradientDrawable();
        boxBg.setColor(0xF50D1017);
        boxBg.setCornerRadius(dp(14));
        boxBg.setStroke(dp(1), 0x55EF4444);
        box.setBackground(boxBg);

        TextView head = new TextView(this);
        head.setText("Update APK Tersedia");
        head.setTextSize(15f);
        head.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        head.setTextColor(0xFFF8FAFC);
        box.addView(head);

        String sizeStr = info.formattedSize();
        String verLine = "v" + info.currentVersion + "  \u2192  " + info.tagName
                + (sizeStr.isEmpty() ? "" : "  \u00B7  " + sizeStr);
        TextView verTv = new TextView(this);
        verTv.setText(verLine);
        verTv.setTextSize(12f);
        verTv.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        verTv.setTextColor(0xFFFCA5A5);
        LinearLayout.LayoutParams verLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        verLp.topMargin = dp(4);
        box.addView(verTv, verLp);

        TextView notesTv = new TextView(this);
        notesTv.setText(info.notes);
        notesTv.setTextSize(11.5f);
        notesTv.setTextColor(0xFFD1D5DB);
        notesTv.setLineSpacing(dp(2), 1.0f);
        notesTv.setPadding(0, 0, dp(4), 0);
        final int notesMaxH = (int) (dm.heightPixels * 0.40f);
        ScrollView notesScroll = new ScrollView(this) {
            @Override
            protected void onMeasure(int wSpec, int hSpec) {
                super.onMeasure(wSpec, View.MeasureSpec.makeMeasureSpec(notesMaxH, View.MeasureSpec.AT_MOST));
            }
        };
        notesScroll.setVerticalScrollBarEnabled(false);
        notesScroll.addView(notesTv);
        LinearLayout.LayoutParams notesLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        notesLp.topMargin = dp(8);
        box.addView(notesScroll, notesLp);

        // one horizontal row: equal-weight buttons, text never wraps
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = dp(12);
        box.addView(actions, actLp);

        TextView btnSkip = makeSmallActionBtn("Abaikan", 0xFF1F2937, v -> {
            UpdateChecker.skipVersion(this, info.tagName);
            if (updateDialog != null) updateDialog.dismiss();
        });
        TextView btnLater = makeSmallActionBtn("Nanti", 0xFF1F2937, v -> {
            if (updateDialog != null) updateDialog.dismiss();
        });
        TextView btnRelease = makeSmallActionBtn("Release", 0xFF374151, v -> {
            if (updateDialog != null) updateDialog.dismiss();
            openUrlExternal(info.htmlUrl);
        });
        TextView btnApk = makeSmallActionBtn("Download APK", 0xFFB91C1C, v -> {
            if (updateDialog != null) updateDialog.dismiss();
            openUrlExternal(info.apkDownloadUrl);
        });
        TextView[] btns = {btnSkip, btnLater, btnRelease, btnApk};
        for (int i = 0; i < btns.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, i == btns.length - 1 ? 1.5f : 1f);
            if (i > 0) lp.leftMargin = dp(8);
            actions.addView(btns[i], lp);
        }

        AlertDialog dlg = new AlertDialog.Builder(this).setView(box).create();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        dlg.show();
        if (dlg.getWindow() != null) {
            int w = (int) Math.min(dm.widthPixels * 0.82f, dp(560));
            dlg.getWindow().setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        updateDialog = dlg;
    }

    private void openUrlExternal(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(i);
        } catch (Throwable e) {
            Toast.makeText(this, "Tidak bisa membuka browser", Toast.LENGTH_SHORT).show();
        }
    }

    // A compact black surface shared by the launcher tools. Only the body
    // scrolls, so the action stays reachable in landscape and with large text.
    private Dialog toolDialog(LinearLayout header, LinearLayout body) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(8), dp(18), dp(12));
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(0xFF090909);
        surface.setCornerRadius(dp(16));
        surface.setStroke(dp(1), 0xFF292929);
        panel.setBackground(surface);
        header.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(header);
        panel.addView(makeMinimalDivider(6, 4));
        ScrollView scroll = new ScrollView(this);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        panel.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        dialog.setContentView(panel);
        dialog.setCanceledOnTouchOutside(true);
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        dialog.getWindow().setDimAmount(0.68f);
        int width = Math.min(dp(400), (int) (getResources().getDisplayMetrics().widthPixels * 0.90f));
        dialog.setOnShowListener(d -> dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT));
        return dialog;
    }

    private TextView toolText(String label, float size, int color) {
        TextView text = new TextView(this);
        text.setText(label);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setGravity(Gravity.CENTER_VERTICAL);
        return text;
    }

    private TextView toolAction(String label, View.OnClickListener listener) {
        TextView action = toolText(label, 12f, 0xFFF5F5F5);
        action.setTypeface(Typeface.DEFAULT_BOLD);
        action.setGravity(Gravity.CENTER);
        action.setPadding(dp(12), dp(8), dp(12), dp(8));
        action.setMinHeight(dp(44));
        action.setSingleLine(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(9));
        bg.setColor(new ColorStateList(new int[][] {{android.R.attr.state_focused}, {}},
                new int[] {0xFF454545, 0xF21C1C1C}));
        bg.setStroke(dp(1), 0x25FFFFFF);
        action.setBackground(new RippleDrawable(ColorStateList.valueOf(0x35FFFFFF), bg, null));
        action.setFocusable(true);
        action.setOnClickListener(listener);
        return action;
    }

    private LinearLayout toolHeader(String title, String game) {
        LinearLayout header = new LinearLayout(this);
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(0, dp(6), dp(8), dp(6));
        TextView caption = toolText(game, 10f, 0xFFA3A3A3);
        caption.setLetterSpacing(0.10f);
        labels.addView(caption);
        TextView heading = toolText(title, 18f, 0xFFFFFFFF);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        labels.addView(heading);
        header.addView(labels, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return header;
    }

    private void showIsoCheck(GameEntry game) {
        if (isoDialog != null && isoDialog.isShowing()) return;
        if (!ProjectStorage.hasAllFilesAccess(this)) {
            showStoragePermissionDialog();
            return;
        }
        File file = ProjectStorage.findIsoForGame(this, game.id);
        if (file == null) {
            Toast.makeText(this, "ISO " + game.title + " belum ditemukan", Toast.LENGTH_LONG).show();
            return;
        }
        LinearLayout box = new LinearLayout(this);
        LinearLayout header = toolHeader("Cek ISO", game.title);
        Dialog dialog = toolDialog(header, box);
        TextView close = toolAction("Batal", v -> dialog.dismiss());
        header.addView(close);
        TextView name = toolText(file.getName(), 14f, 0xFFF5F5F5);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        name.setTooltipText(file.getAbsolutePath());
        name.setPadding(0, dp(10), 0, dp(8));
        box.addView(name);
        LinearLayout details = new LinearLayout(this);
        details.setGravity(Gravity.CENTER_VERTICAL);
        TextView status = toolText("Membaca daftar file…", 13f, 0xFFBDBDBD);
        status.setTextIsSelectable(true);
        details.addView(status, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView percentLabel = toolText("0%", 13f, 0xFFFFFFFF);
        percentLabel.setTypeface(Typeface.MONOSPACE);
        details.addView(percentLabel);
        box.addView(details);
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setProgressTintList(ColorStateList.valueOf(0xFFF5F5F5));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(0xFF333333));
        bar.setPadding(0, 0, 0, 0);
        bar.setMax(100);
        LinearLayout.LayoutParams track = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(4));
        track.setMargins(0, dp(12), 0, dp(8));
        box.addView(bar, track);
        Thread worker = new Thread(() -> {
            String message;
            try (InputStream manifest = getAssets().open(game.id + ".sha256")) {
                message = IsoVerifier.check(file, manifest, percent -> runOnUiThread(() -> {
                    if (!dialog.isShowing()) return;
                    if (bar.getProgress() == 0) status.setText("Memeriksa isi ISO…");
                    percentLabel.setText(percent + "%");
                    bar.setProgress(percent, true);
                }));
            } catch (IOException | SecurityException e) {
                message = "Pemeriksaan gagal. " + e.getMessage();
            }
            final String result = message;
            runOnUiThread(() -> {
                if (!dialog.isShowing() || isFinishing() || isDestroyed()) return;
                status.setText(result);
                percentLabel.setVisibility(View.GONE);
                bar.setVisibility(View.GONE);
                close.setText("Tutup");
            });
        }, "iso-check");
        dialog.setOnDismissListener(d -> {
            worker.interrupt();
            if (isoDialog == dialog) isoDialog = null;
        });
        isoDialog = dialog;
        dialog.show();
        worker.start();
    }

    private Sh3Mods sh3Mods() {
        if (!ProjectStorage.hasAllFilesAccess(this)) {
            showStoragePermissionDialog();
            return null;
        }
        File exe = ProjectStorage.findSh3PcExe(this);
        if (exe == null) {
            Toast.makeText(this, "sh3.exe belum ditemukan", Toast.LENGTH_SHORT).show();
            return null;
        }
        return new Sh3Mods(exe.getParentFile());
    }


    private void showSh3Mods() {
        Sh3Mods mods = sh3Mods();
        if (mods == null) return;
        List<Sh3Mods.Pack> packs;
        String selected;
        try {
            packs = mods.list();
            selected = mods.active();
        } catch (IOException e) {
            Toast.makeText(this, "Gagal membaca mod: " + e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }
        String active = Sh3Mods.OFF;
        for (Sh3Mods.Pack p : packs) if (p.id.equals(selected)) active = selected;

        LinearLayout box = new LinearLayout(this);
        box.setPadding(0, dp(8), 0, dp(2));
        LinearLayout header = toolHeader("Mods", "SILENT HILL 3");
        Dialog dialog = toolDialog(header, box);
        TextView add = toolAction(importingSh3Mod ? "Mengimpor…" : "+ Impor ZIP", v -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[] {
                            "application/zip", "application/x-zip-compressed", "application/octet-stream"});
            try {
                startActivityForResult(pick, REQ_PICK_SH3_MOD);
                dialog.dismiss();
            } catch (android.content.ActivityNotFoundException e) {
                Toast.makeText(this, "Pemilih file tidak ditemukan", Toast.LENGTH_SHORT).show();
            }
        });
        add.setEnabled(!importingSh3Mod);
        header.addView(add);
        if (importingSh3Mod) {
            ProgressBar loading = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            loading.setIndeterminate(true);
            loading.setIndeterminateTintList(ColorStateList.valueOf(0xFFFFFFFF));
            LinearLayout.LayoutParams lpLoad = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(4));
            lpLoad.bottomMargin = dp(8);
            box.addView(loading, lpLoad);
        }
        for (int i = 0; i < packs.size(); i++) {
            Sh3Mods.Pack pack = packs.get(i);
            boolean checked = pack.id.equals(active);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setMinimumHeight(dp(48));
            card.setPadding(dp(14), dp(11), dp(12), dp(11));
            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setCornerRadius(dp(11));
            cardBg.setColor(checked ? 0xFF1A1E24 : 0xFF121212);
            cardBg.setStroke(dp(1), checked ? 0x90FFFFFF : 0x1EFFFFFF);
            card.setBackground(new RippleDrawable(ColorStateList.valueOf(0x28FFFFFF), cardBg, null));
            card.setFocusable(true);
            card.setClickable(true);
            card.setOnClickListener(v -> {
                try {
                    if (!checked) mods.select(pack.id);
                    dialog.dismiss();
                } catch (IOException e) {
                    Toast.makeText(this, "Gagal memilih mod: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });

            TextView title = toolText(pack.title, 14f, checked ? 0xFFFFFFFF : 0xFFD0D0D0);
            title.setTypeface(checked ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            title.setMaxLines(2);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            card.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (checked) {
                TextView badge = toolText("Aktif", 10.5f, 0xFFFFFFFF);
                badge.setTypeface(Typeface.DEFAULT_BOLD);
                badge.setGravity(Gravity.CENTER);
                badge.setPadding(dp(9), dp(3), dp(9), dp(3));
                GradientDrawable badgeBg = new GradientDrawable();
                badgeBg.setCornerRadius(dp(8));
                badgeBg.setColor(0x2AFFFFFF);
                badge.setBackground(badgeBg);
                LinearLayout.LayoutParams lpBadge = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lpBadge.leftMargin = dp(10);
                card.addView(badge, lpBadge);
            } else if (!pack.id.equals(Sh3Mods.OFF) && !pack.id.equals(Sh3Mods.MANUAL)) {
                TextView remove = toolText("Hapus", 11.5f, 0xFFE59898);
                remove.setTypeface(Typeface.DEFAULT_BOLD);
                remove.setGravity(Gravity.CENTER);
                remove.setPadding(dp(10), dp(5), dp(10), dp(5));
                remove.setMinHeight(dp(32));
                GradientDrawable rmBg = new GradientDrawable();
                rmBg.setCornerRadius(dp(8));
                rmBg.setColor(0xFF1D1515);
                rmBg.setStroke(dp(1), 0x30FF8A8A);
                remove.setBackground(new RippleDrawable(ColorStateList.valueOf(0x30FF8A8A), rmBg, null));
                remove.setContentDescription("Hapus " + pack.title);
                remove.setOnClickListener(v -> confirmRemoveMod(mods, pack));
                LinearLayout.LayoutParams lpRm = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lpRm.leftMargin = dp(10);
                card.addView(remove, lpRm);
            }

            LinearLayout.LayoutParams lpCard = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i + 1 < packs.size()) lpCard.bottomMargin = dp(8);
            box.addView(card, lpCard);
        }
        if (modsDialog != null) modsDialog.dismiss();
        modsDialog = dialog;
        dialog.show();
    }

    private void confirmRemoveMod(Sh3Mods mods, Sh3Mods.Pack pack) {
        LinearLayout header = toolHeader("Hapus mod?", "SILENT HILL 3");
        LinearLayout body = new LinearLayout(this);
        body.setPadding(0, dp(8), 0, dp(4));
        Dialog confirm = toolDialog(header, body);
        TextView name = toolText(pack.title, 14f, 0xFFF5F5F5);
        name.setPadding(0, dp(4), 0, dp(16));
        body.addView(name);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        TextView cancel = toolAction("Batal", v -> confirm.dismiss());
        LinearLayout.LayoutParams lpCancel = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpCancel.rightMargin = dp(8);
        actions.addView(cancel, lpCancel);
        TextView delete = toolAction("Hapus", v -> {
            confirm.dismiss();
            try {
                mods.remove(pack.id);
                showSh3Mods();
            } catch (IOException e) {
                Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
        delete.setTextColor(0xFFFF9999);
        actions.addView(delete);
        body.addView(actions);
        Dialog parent = modsDialog;
        if (parent != null) parent.setOnDismissListener(d -> confirm.dismiss());
        confirm.setOnDismissListener(d -> {
            if (parent != null) parent.setOnDismissListener(null);
        });
        confirm.show();
    }

    private void importSh3Mod(Uri uri) {
        if (importingSh3Mod) return;
        Sh3Mods mods = sh3Mods();
        if (mods == null) return;
        importingSh3Mod = true;
        showSh3Mods();
        new Thread(() -> {
            String result;
            try {
                String name = "Mod SH3";
                try (Cursor c = getContentResolver().query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                    if (c != null && c.moveToFirst() && !c.isNull(0)) name = c.getString(0);
                }
                try (InputStream input = getContentResolver().openInputStream(uri)) {
                    if (input == null) throw new IOException("ZIP tidak bisa dibuka");
                    mods.importZip(input, name, getCacheDir());
                    result = null;
                }
            } catch (java.util.zip.ZipException e) {
                result = "ZIP rusak atau tidak didukung";
            } catch (IOException | RuntimeException e) {
                result = "Gagal impor: " + e.getMessage();
            }
            String message = result;
            runOnUiThread(() -> {
                importingSh3Mod = false;
                if (isFinishing() || isDestroyed()) return;
                if (modsDialog != null && modsDialog.isShowing()) showSh3Mods();
                if (message != null) Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            });
        }, "sh3-mod-import").start();
    }

    private void showBackgroundPickerMenu() {
        String[] items = new String[] {"Pilih Gambar (JPG/PNG)", "Pilih Video (MP4)", "Reset Default"};
        new AlertDialog.Builder(this)
                .setTitle("Background Launcher")
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType("image/*");
                        startActivityForResult(i, REQ_PICK_BG_IMAGE);
                    } else if (which == 1) {
                        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType("video/*");
                        startActivityForResult(i, REQ_PICK_BG_VIDEO);
                    } else {
                        clearCustomBackground();
                    }
                })
                .show();
    }

    private TextView makeSmallActionBtn(String label, int fillColor, View.OnClickListener onClick) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(11.5f);
        tv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        tv.setTextColor(0xFFF8FAFC);
        tv.setPadding(dp(12), dp(7), dp(12), dp(7));
        tv.setSingleLine(true);
        tv.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(8));
        bg.setColor(fillColor);
        bg.setStroke(dp(1), 0x33FFFFFF);
        tv.setBackground(bg);
        tv.setOnClickListener(onClick);
        return tv;
    }

    // =========================================================================
    // Game Launch & Gamepad / Key Navigation
    // =========================================================================

    private void launchSelectedGame() {
        launchSelectedGame(false);
    }

    private void launchSelectedGame(boolean forceWip) {
        GameEntry g = games[selectedIndex];
        if (!ProjectStorage.hasAllFilesAccess(this)) {
            showStoragePermissionDialog();
            return;
        }
        ProjectStorage.setActiveGame(g.id);
        if (!ProjectStorage.hasUsableIso(this)) {
            Toast.makeText(this, "File " + g.title + " belum ditemukan", Toast.LENGTH_SHORT).show();
            showHelpDialog();
            return;
        }
        Intent intent = new Intent(this, g.activityClass);
        startActivity(intent);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || (!verticalMode && keyCode == KeyEvent.KEYCODE_DPAD_UP)) {
            if (selectedIndex > 0) selectGame(selectedIndex - 1, true);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || (!verticalMode && keyCode == KeyEvent.KEYCODE_DPAD_DOWN)) {
            if (selectedIndex < games.length - 1) selectGame(selectedIndex + 1, true);
            return true;
        }
        if (verticalMode && keyCode == KeyEvent.KEYCODE_DPAD_UP) {
            if (selectedIndex > 0) selectGame(selectedIndex - 1, true);
            return true;
        }
        if (verticalMode && keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (selectedIndex < games.length - 1) selectGame(selectedIndex + 1, true);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_BUTTON_A || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_DPAD_CENTER) {
            launchSelectedGame();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    // =========================================================================
    // Storage Permission & Custom Background Support
    // =========================================================================

    private void showStoragePermissionDialog() {
        if (permissionDialog != null && permissionDialog.isShowing()) return;
        waitingForStorage = true;
        permissionDialog = new AlertDialog.Builder(this)
                .setTitle("Izin Akses Penyimpanan")
                .setMessage("Izinkan akses semua file untuk membaca game di /storage/emulated/0/SilentHillCollection/.")
                .setCancelable(false)
                .setPositiveButton("Izinkan", (d, w) -> ProjectStorage.requestAllFilesAccess(this))
                .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_SH3_MOD) {
            for (int i = 0; i < games.length; i++) {
                if (ProjectStorage.GAME_SH3.equals(games[i].id)) selectGame(i, false);
            }
            if (resultCode == RESULT_OK && data != null && data.getData() != null) importSh3Mod(data.getData());
            else showSh3Mods();
            return;
        }
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQ_PICK_BG_IMAGE) {
            copyCustomBackground(uri, "custom_bg.img", false);
        } else if (requestCode == REQ_PICK_BG_VIDEO) {
            copyCustomBackground(uri, "custom_bg.mp4", true);
        }
    }

    private void copyCustomBackground(Uri uri, String filename, boolean isVideo) {
        try {
            File out = new File(getFilesDir(), filename);
            try (InputStream is = getContentResolver().openInputStream(uri);
                 FileOutputStream os = new FileOutputStream(out)) {
                if (is == null) return;
                byte[] buf = new byte[65536];
                int n;
                while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
            }
            SharedPreferences.Editor ed = getSharedPreferences(LAUNCHER_PREFS, MODE_PRIVATE).edit();
            ed.putString("bg_type", isVideo ? "video" : "image");
            ed.putString("bg_path", out.getAbsolutePath());
            ed.apply();
            applySavedCustomBackground();
        } catch (Throwable e) {
            Toast.makeText(this, "Gagal memuat background", Toast.LENGTH_SHORT).show();
        }
    }

    private void clearCustomBackground() {
        getSharedPreferences(LAUNCHER_PREFS, MODE_PRIVATE).edit()
                .remove("bg_type").remove("bg_path").apply();
        releaseVideoBackground();
        activeVideoPath = null;
        customBgBitmap = null;
        videoBgView.setVisibility(View.GONE);
        backdropView.setCustomBackground(null);
        backdropView.setVideoBackgroundActive(false);
    }

    private void applySavedCustomBackground() {
        SharedPreferences prefs = getSharedPreferences(LAUNCHER_PREFS, MODE_PRIVATE);
        String type = prefs.getString("bg_type", null);
        String path = prefs.getString("bg_path", null);
        if ("video".equals(type) && path != null && new File(path).isFile()) {
            activeVideoPath = path;
            videoBgView.setVisibility(View.VISIBLE);
            backdropView.setCustomBackground(null);
            backdropView.setVideoBackgroundActive(true);
            if (bgVideoSurface != null) startVideoPlayback(path);
            return;
        }
        if ("image".equals(type) && path != null && new File(path).isFile()) {
            loadCustomImageBg(path);
            return;
        }
        // Auto-detect optional background.{jpg,jpeg,png,webp} in SilentHillCollection
        if (ProjectStorage.hasAllFilesAccess(this)) {
            String[] dirs = new String[] {ProjectStorage.COLLECTION_ROOT_DIR, ProjectStorage.LEGACY_COLLECTION_DIR};
            String[] names = new String[] {"background.jpg", "background.jpeg", "background.png", "background.webp"};
            for (String d : dirs) {
                for (String n : names) {
                    File f = new File(d, n);
                    if (f.isFile() && f.canRead()) {
                        loadCustomImageBg(f.getAbsolutePath());
                        return;
                    }
                }
            }
        }
    }

    private void loadCustomImageBg(String path) {
        releaseVideoBackground();
        activeVideoPath = null;
        videoBgView.setVisibility(View.GONE);
        backdropView.setVideoBackgroundActive(false);
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            customBgBitmap = BitmapFactory.decodeFile(path, opts);
            backdropView.setCustomBackground(customBgBitmap);
        } catch (Throwable ignored) {
        }
    }

    private void startVideoPlayback(String path) {
        releaseVideoBackground();
        if (bgVideoSurface == null) return;
        try {
            bgPlayer = new MediaPlayer();
            bgPlayer.setDataSource(path);
            bgPlayer.setSurface(bgVideoSurface);
            bgPlayer.setLooping(true);
            bgPlayer.setVolume(0f, 0f);
            bgPlayer.setOnPreparedListener(mp -> {
                updateVideoCenterCrop();
                mp.start();
            });
            bgPlayer.prepareAsync();
        } catch (Throwable ignored) {
        }
    }

    private void updateVideoCenterCrop() {
        if (bgPlayer == null || videoBgView == null) return;
        int vw = bgPlayer.getVideoWidth();
        int vh = bgPlayer.getVideoHeight();
        int tw = videoBgView.getWidth();
        int th = videoBgView.getHeight();
        if (vw <= 0 || vh <= 0 || tw <= 0 || th <= 0) return;
        float sx = (float) tw / vw;
        float sy = (float) th / vh;
        float s = Math.max(sx, sy);
        Matrix m = new Matrix();
        m.setScale((vw * s) / tw, (vh * s) / th, tw * 0.5f, th * 0.5f);
        videoBgView.setTransform(m);
    }

    private void releaseVideoBackground() {
        if (bgPlayer != null) {
            try { bgPlayer.stop(); } catch (Throwable ignored) {}
            try { bgPlayer.release(); } catch (Throwable ignored) {}
            bgPlayer = null;
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
