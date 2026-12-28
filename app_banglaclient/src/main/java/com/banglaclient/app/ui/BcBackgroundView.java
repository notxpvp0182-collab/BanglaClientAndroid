package com.banglaclient.app.ui;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.os.Build;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.io.File;
import java.io.InputStream;
import java.util.zip.ZipFile;

/**
 * Draws the chosen background: built-in picture, photo, GIF, muted looping video, or a
 * panorama taken from a Minecraft version the player has installed ("jar:path").
 */
public class BcBackgroundView extends FrameLayout {
    private MediaPlayer mPlayer;
    private String mShown = "";

    public BcBackgroundView(Context context) {
        super(context);
        setBackgroundColor(0xFF090A0E);
    }

    public static boolean isVideo(String path) {
        String p = path.toLowerCase();
        return p.endsWith(".mp4") || p.endsWith(".webm") || p.endsWith(".mkv") || p.endsWith(".3gp");
    }

    public void reload() {
        String key = BcStyle.background() + BcStyle.dim() + BcStyle.light() + BcStyle.prefs().getString("bc_mcver", "1.21.11") + "/" + BcStyle.blur();
        if (key.equals(mShown)) return;
        mShown = key;
        release();
        removeAllViews();
        String source = BcStyle.background();
        try {
            View content = isVideo(source) ? video(new File(source)) : picture(source);
            addView(content, new LayoutParams(-1, -1));
            if (Build.VERSION.SDK_INT >= 31 && BcStyle.blur() > 0)
                content.setRenderEffect(RenderEffect.createBlurEffect(BcStyle.blur(), BcStyle.blur(), Shader.TileMode.CLAMP));
        } catch (Exception e) {
            // A broken or deleted file leaves the dark base colour
        }
        View shade = new View(getContext());
        shade.setBackgroundColor((BcStyle.dim() * 255 / 100) << 24 | (BcStyle.light() ? 0xFFFFFF : 0));
        addView(shade, new LayoutParams(-1, -1));
    }

    private View picture(String source) throws Exception {
        ImageView view = new ImageView(getContext());
        view.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (source.startsWith("mc:")) {
            String version = BcStyle.prefs().getString("bc_mcver", "1.21.11");
            File cached = BcMojang.file(version);
            if (cached.isFile()) {
                view.setImageBitmap(BitmapFactory.decodeFile(cached.getPath()));
            } else {
                try (InputStream in = getContext().getAssets().open("backgrounds/overworld.webp")) {
                    view.setImageBitmap(BitmapFactory.decodeStream(in));
                }
                BcMojang.fetch(version, () -> post(() -> { mShown = ""; reload(); }));
            }
        } else if (source.startsWith("asset:")) {
            try (InputStream in = getContext().getAssets().open("backgrounds/" + source.substring(6) + ".webp")) {
                view.setImageBitmap(BitmapFactory.decodeStream(in));
            }
        } else if (source.startsWith("jar:")) {
            view.setImageBitmap(panorama(new File(source.substring(4))));
        } else if (Build.VERSION.SDK_INT >= 28) {
            Drawable drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(new File(source)), (decoder, info, src) -> {
                int width = info.getSize().getWidth();
                int sample = Math.max(1, width / 2560);
                decoder.setTargetSampleSize(sample);
            });
            view.setImageDrawable(drawable);
            if (drawable instanceof AnimatedImageDrawable) ((AnimatedImageDrawable) drawable).start();
        } else {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(source, bounds);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = Math.max(1, bounds.outWidth / 1920);
            view.setImageBitmap(BitmapFactory.decodeFile(source, options));
        }
        return view;
    }

    public static Bitmap panorama(File jar) throws Exception {
        try (ZipFile zip = new ZipFile(jar);
             InputStream in = zip.getInputStream(zip.getEntry("assets/minecraft/textures/gui/title/background/panorama_0.png"))) {
            return BitmapFactory.decodeStream(in);
        }
    }

    private View video(File file) {
        TextureView view = new TextureView(getContext());
        view.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture texture, int w, int h) {
                try {
                    release();
                    mPlayer = new MediaPlayer();
                    mPlayer.setDataSource(file.getAbsolutePath());
                    mPlayer.setSurface(new Surface(texture));
                    mPlayer.setLooping(true);
                    mPlayer.setVolume(0, 0);
                    mPlayer.setOnPreparedListener(MediaPlayer::start);
                    mPlayer.setOnVideoSizeChangedListener((p, vw, vh) -> {
                        if (vw == 0 || vh == 0) return;
                        float scale = Math.max(view.getWidth() / (float) vw, view.getHeight() / (float) vh);
                        view.setScaleX(vw * scale / view.getWidth());
                        view.setScaleY(vh * scale / view.getHeight());
                    });
                    mPlayer.prepareAsync();
                } catch (Exception e) {
                    release();
                }
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {}

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture s) {
                release();
                mShown = "";
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture s) {}
        });
        return view;
    }

    public void release() {
        if (mPlayer != null) mPlayer.release();
        mPlayer = null;
    }

    public void pause() {
        if (mPlayer != null) try { mPlayer.pause(); } catch (IllegalStateException ignored) {}
    }

    public void resume() {
        if (mPlayer != null) try { mPlayer.start(); } catch (IllegalStateException ignored) {}
        reload();
    }

    /** Plain-language estimate of whether this phone can play the video smoothly. */
    public static String videoReport(Context context, File file) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(file.getAbsolutePath());
            int w = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int h = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
            ((ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(memory);
            double gb = memory.totalMem / 1073741824.0;
            long pixels = (long) w * h;
            String verdict = pixels > 1920L * 1080 || (gb < 3 && pixels > 1280L * 720)
                    ? "This video may lag on your phone. A 720p or 1080p video will run better."
                    : "This video should run smoothly.";
            return w + "×" + h + " · " + (file.length() / 1048576) + " MB\n" + verdict;
        } catch (Exception e) {
            return "Your phone may not be able to play this video.";
        } finally {
            try { r.release(); } catch (Exception ignored) {}
        }
    }
}
