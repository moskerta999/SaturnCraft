package git.artdeell.mojo;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.util.AttributeSet;
import android.util.Log;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Muted looping video background rendered with center-crop scaling on a TextureView
 * so it never steals audio focus or interferes with fragment/dialog z-order.
 */
public class LoopingVideoBackgroundView extends TextureView implements TextureView.SurfaceTextureListener {
    private static final String TAG = "LoopingVideoBg";

    private MediaPlayer mMediaPlayer;
    private Surface mSurface;
    private boolean mShouldPlay = false;
    private boolean mPrepared = false;
    private int mVideoWidth = 0;
    private int mVideoHeight = 0;

    public LoopingVideoBackgroundView(@NonNull Context context) {
        super(context);
        init();
    }

    public LoopingVideoBackgroundView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public LoopingVideoBackgroundView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setSurfaceTextureListener(this);
    }

    public void setActive(boolean active) {
        mShouldPlay = active;
        if (active) {
            if (getVisibility() != View.VISIBLE) {
                setVisibility(View.VISIBLE);
            }
            if (mSurface != null) {
                if (mMediaPlayer == null) {
                    preparePlayer();
                } else if (mPrepared) {
                    try {
                        if (!mMediaPlayer.isPlaying()) {
                            mMediaPlayer.start();
                        }
                    } catch (IllegalStateException e) {
                        preparePlayer();
                    }
                }
            }
        } else {
            pausePlayback();
            if (getVisibility() != View.GONE) {
                setVisibility(View.GONE);
            }
        }
    }

    public void pausePlayback() {
        if (mMediaPlayer != null && mPrepared) {
            try {
                if (mMediaPlayer.isPlaying()) {
                    mMediaPlayer.pause();
                }
            } catch (IllegalStateException ignored) {
            }
        }
    }

    public void releasePlayer() {
        mPrepared = false;
        if (mMediaPlayer != null) {
            try {
                if (mMediaPlayer.isPlaying()) {
                    mMediaPlayer.stop();
                }
            } catch (IllegalStateException ignored) {
            }
            try {
                mMediaPlayer.release();
            } catch (Exception ignored) {
            }
            mMediaPlayer = null;
        }
    }

    private void preparePlayer() {
        if (mSurface == null) return;
        releasePlayer();

        MediaPlayer player = new MediaPlayer();
        mMediaPlayer = player;
        mPrepared = false;

        player.setSurface(mSurface);
        player.setLooping(true);
        player.setVolume(0f, 0f);

        player.setOnVideoSizeChangedListener((mp, width, height) -> {
            mVideoWidth = width;
            mVideoHeight = height;
            updateTextureMatrix();
        });

        player.setOnPreparedListener(mp -> {
            if (mp != mMediaPlayer) return;
            mPrepared = true;
            mVideoWidth = mp.getVideoWidth();
            mVideoHeight = mp.getVideoHeight();
            updateTextureMatrix();
            if (mShouldPlay) {
                try {
                    mp.start();
                } catch (IllegalStateException e) {
                    Log.w(TAG, "Failed to start background video", e);
                }
            }
        });

        player.setOnErrorListener((mp, what, extra) -> {
            Log.e(TAG, "Video MediaPlayer error: what=" + what + ", extra=" + extra);
            releasePlayer();
            return true;
        });

        try (AssetFileDescriptor afd = getResources().openRawResourceFd(R.raw.tlo_video)) {
            if (afd == null) {
                releasePlayer();
                return;
            }
            player.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            player.prepareAsync();
        } catch (Exception e) {
            Log.e(TAG, "Failed to prepare background video", e);
            releasePlayer();
        }
    }

    private void updateTextureMatrix() {
        int viewWidth = getWidth();
        int viewHeight = getHeight();
        if (viewWidth <= 0 || viewHeight <= 0 || mVideoWidth <= 0 || mVideoHeight <= 0) {
            return;
        }
        float viewAspect = (float) viewWidth / viewHeight;
        float videoAspect = (float) mVideoWidth / mVideoHeight;
        float scaleX = 1f;
        float scaleY = 1f;
        if (videoAspect > viewAspect) {
            scaleX = videoAspect / viewAspect;
        } else {
            scaleY = viewAspect / videoAspect;
        }
        Matrix matrix = new Matrix();
        matrix.setScale(scaleX, scaleY, viewWidth / 2f, viewHeight / 2f);
        setTransform(matrix);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateTextureMatrix();
    }

    @Override
    public void onSurfaceTextureAvailable(@NonNull SurfaceTexture surface, int width, int height) {
        if (mSurface != null) {
            mSurface.release();
        }
        mSurface = new Surface(surface);
        updateTextureMatrix();
        if (mShouldPlay) {
            preparePlayer();
        }
    }

    @Override
    public void onSurfaceTextureSizeChanged(@NonNull SurfaceTexture surface, int width, int height) {
        updateTextureMatrix();
    }

    @Override
    public boolean onSurfaceTextureDestroyed(@NonNull SurfaceTexture surface) {
        releasePlayer();
        if (mSurface != null) {
            mSurface.release();
            mSurface = null;
        }
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(@NonNull SurfaceTexture surface) {
    }
}
