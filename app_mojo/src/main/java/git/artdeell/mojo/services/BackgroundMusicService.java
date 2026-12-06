package git.artdeell.mojo.services;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import git.artdeell.mojo.R;
import git.artdeell.mojo.prefs.LauncherPreferences;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Plays looping background music continuously across launcher and game activities.
 */
public class BackgroundMusicService extends Service {
    private static final String TAG = "BackgroundMusicService";

    public static final String ACTION_ACTIVITY_STARTED = "git.artdeell.mojo.music.ACTIVITY_STARTED";
    public static final String ACTION_RELOAD = "git.artdeell.mojo.music.RELOAD";
    public static final String ACTION_DISABLE = "git.artdeell.mojo.music.DISABLE";
    public static final String EXTRA_TOKEN = "token";

    public static final int MSG_ACTIVITY_STARTED = 1;
    public static final int MSG_ACTIVITY_STOPPED = 2;
    public static final int MSG_RELOAD_MUSIC = 3;
    public static final int MSG_DISABLE_MUSIC = 4;

    public static final int TOKEN_LAUNCHER = 1;
    public static final int TOKEN_GAME = 2;
    public static final int TOKEN_CONTROLS = 3;

    private static final long PAUSE_DELAY_MS = 1500L;
    private static final String CUSTOM_MUSIC_FILENAME = "custom_bg_music";

    private MediaPlayer mMediaPlayer;
    private boolean mPrepared = false;
    private boolean mUsingCustomFile = false;
    private int mCurrentTrackIndex = 0;

    private final Handler mHandler = new Handler(Looper.getMainLooper()) {
        @Override
        public void handleMessage(@NonNull Message msg) {
            switch (msg.what) {
                case MSG_ACTIVITY_STARTED:
                    handleActivityStarted(msg.arg1);
                    break;
                case MSG_ACTIVITY_STOPPED:
                    handleActivityStopped(msg.arg1);
                    break;
                case MSG_RELOAD_MUSIC:
                    handleReloadMusic(msg.arg1 != 0 ? msg.arg1 : TOKEN_LAUNCHER);
                    break;
                case MSG_DISABLE_MUSIC:
                    handleDisableMusic();
                    break;
                default:
                    super.handleMessage(msg);
            }
        }
    };

    private final Messenger mMessenger = new Messenger(mHandler);
    private final Set<Integer> mActiveTokens = new HashSet<>();
    private final Runnable mPauseRunnable = () -> {
        if (mActiveTokens.isEmpty() && mMediaPlayer != null) {
            try {
                if (mMediaPlayer.isPlaying()) {
                    mMediaPlayer.pause();
                }
            } catch (IllegalStateException ignored) {
            }
        }
    };

    public static File getCustomMusicFile(Context context) {
        return new File(context.getFilesDir(), CUSTOM_MUSIC_FILENAME);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getAction() != null) {
            switch (intent.getAction()) {
                case ACTION_ACTIVITY_STARTED:
                    handleActivityStarted(intent.getIntExtra(EXTRA_TOKEN, TOKEN_LAUNCHER));
                    break;
                case ACTION_RELOAD:
                    handleReloadMusic(intent.getIntExtra(EXTRA_TOKEN, TOKEN_LAUNCHER));
                    break;
                case ACTION_DISABLE:
                    handleDisableMusic();
                    break;
            }
        }
        return START_NOT_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return mMessenger.getBinder();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        releasePlayer();
        stopSelf();
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        mHandler.removeCallbacksAndMessages(null);
        releasePlayer();
        super.onDestroy();
    }

    private boolean isMusicEnabled() {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        return prefs.getBoolean(LauncherPreferences.PREF_KEY_BG_MUSIC_ENABLED, true);
    }

    private void handleActivityStarted(int token) {
        mHandler.removeCallbacks(mPauseRunnable);
        if (token != 0) {
            mActiveTokens.add(token);
        }
        if (isMusicEnabled()) {
            ensurePlaying();
        } else {
            releasePlayer();
        }
    }

    private void handleActivityStopped(int token) {
        if (token != 0) {
            mActiveTokens.remove(token);
        }
        if (mActiveTokens.isEmpty()) {
            mHandler.removeCallbacks(mPauseRunnable);
            mHandler.postDelayed(mPauseRunnable, PAUSE_DELAY_MS);
        }
    }

    private void handleReloadMusic(int token) {
        mHandler.removeCallbacks(mPauseRunnable);
        if (token != 0) {
            mActiveTokens.add(token);
        }
        mCurrentTrackIndex = 0;
        releasePlayer();
        if (isMusicEnabled()) {
            ensurePlaying();
        }
    }

    private void handleDisableMusic() {
        mHandler.removeCallbacks(mPauseRunnable);
        releasePlayer();
    }

    private void ensurePlaying() {
        if (mMediaPlayer != null && mPrepared) {
            try {
                if (!mMediaPlayer.isPlaying()) {
                    mMediaPlayer.start();
                }
            } catch (IllegalStateException e) {
                Log.w(TAG, "Failed to resume MediaPlayer, recreating", e);
                releasePlayer();
                prepareAndPlay();
            }
            return;
        }
        if (mMediaPlayer == null) {
            prepareAndPlay();
        }
    }

    private void prepareAndPlay() {
        releasePlayer();
        MediaPlayer player = new MediaPlayer();
        mMediaPlayer = player;
        mPrepared = false;

        player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build());
        player.setVolume(1.0f, 1.0f);

        List<MusicPlaylist.Track> playlist = MusicPlaylist.load(this);
        boolean hasPlaylist = !playlist.isEmpty();
        if (hasPlaylist && mCurrentTrackIndex >= playlist.size()) {
            mCurrentTrackIndex = 0;
        }
        player.setLooping(!hasPlaylist);

        player.setOnCompletionListener(mp -> {
            if (mp != mMediaPlayer) return;
            mCurrentTrackIndex++;
            if (isMusicEnabled() && !mActiveTokens.isEmpty()) {
                prepareAndPlay();
            }
        });

        player.setOnPreparedListener(mp -> {
            if (mp != mMediaPlayer) return;
            mPrepared = true;
            if (isMusicEnabled() && !mActiveTokens.isEmpty()) {
                try {
                    mp.start();
                } catch (IllegalStateException e) {
                    Log.w(TAG, "Failed to start prepared MediaPlayer", e);
                }
            }
        });

        player.setOnErrorListener((mp, what, extra) -> {
            Log.e(TAG, "MediaPlayer error: what=" + what + ", extra=" + extra);
            boolean wasCustom = mUsingCustomFile;
            releasePlayer();
            if (wasCustom) {
                if (hasPlaylist) {
                    MusicPlaylist.removeTrack(this, mCurrentTrackIndex);
                } else {
                    File customFile = getCustomMusicFile(this);
                    if (customFile.exists() && customFile.delete()) {
                        Log.w(TAG, "Deleted broken custom music file, falling back to default");
                    }
                    PreferenceManager.getDefaultSharedPreferences(this)
                            .edit()
                            .remove(LauncherPreferences.PREF_KEY_BG_MUSIC_CUSTOM_NAME)
                            .apply();
                }
                if (isMusicEnabled() && !mActiveTokens.isEmpty()) {
                    prepareAndPlay();
                }
            }
            return true;
        });

        try {
            if (hasPlaylist) {
                mUsingCustomFile = true;
                File trackFile = MusicPlaylist.getTrackFile(this, playlist.get(mCurrentTrackIndex).id);
                player.setDataSource(trackFile.getAbsolutePath());
            } else {
                File customFile = getCustomMusicFile(this);
                if (customFile.isFile() && customFile.length() > 0) {
                    mUsingCustomFile = true;
                    player.setDataSource(customFile.getAbsolutePath());
                } else {
                    mUsingCustomFile = false;
                    try (AssetFileDescriptor afd = getResources().openRawResourceFd(R.raw.muzyka_w_tle)) {
                        if (afd == null) {
                            releasePlayer();
                            return;
                        }
                        player.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                    }
                }
            }
            player.prepareAsync();
        } catch (Exception e) {
            Log.e(TAG, "Failed to initialize background music", e);
            boolean wasCustom = mUsingCustomFile;
            releasePlayer();
            if (wasCustom) {
                File customFile = getCustomMusicFile(this);
                //noinspection ResultOfMethodCallIgnored
                customFile.delete();
                PreferenceManager.getDefaultSharedPreferences(this)
                        .edit()
                        .remove(LauncherPreferences.PREF_KEY_BG_MUSIC_CUSTOM_NAME)
                        .apply();
                prepareAndPlay();
            }
        }
    }

    private void releasePlayer() {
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
}
