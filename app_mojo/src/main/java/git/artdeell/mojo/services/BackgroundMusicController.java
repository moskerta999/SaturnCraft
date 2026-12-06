package git.artdeell.mojo.services;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;

import git.artdeell.mojo.prefs.LauncherPreferences;

/**
 * Binds an activity lifecycle to {@link BackgroundMusicService} across processes.
 */
public class BackgroundMusicController {
    private final Context mContext;
    private final int mToken;
    private Messenger mServiceMessenger;
    private boolean mBound = false;
    private boolean mStarted = false;

    private final ServiceConnection mConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            mServiceMessenger = new Messenger(service);
            if (mStarted) {
                sendMessage(BackgroundMusicService.MSG_ACTIVITY_STARTED, mToken);
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            mServiceMessenger = null;
        }
    };

    public BackgroundMusicController(Context context, int token) {
        mContext = context.getApplicationContext();
        mToken = token;
    }

    public void onStart() {
        mStarted = true;
        if (LauncherPreferences.PREF_BG_MUSIC_ENABLED) {
            Intent startIntent = new Intent(mContext, BackgroundMusicService.class);
            startIntent.setAction(BackgroundMusicService.ACTION_ACTIVITY_STARTED);
            startIntent.putExtra(BackgroundMusicService.EXTRA_TOKEN, mToken);
            try {
                mContext.startService(startIntent);
            } catch (IllegalStateException ignored) {
            }
        }
        if (!mBound) {
            Intent bindIntent = new Intent(mContext, BackgroundMusicService.class);
            mBound = mContext.bindService(bindIntent, mConnection, Context.BIND_AUTO_CREATE);
        }
        sendMessage(BackgroundMusicService.MSG_ACTIVITY_STARTED, mToken);
    }

    public void onStop() {
        mStarted = false;
        sendMessage(BackgroundMusicService.MSG_ACTIVITY_STOPPED, mToken);
        if (mBound) {
            try {
                mContext.unbindService(mConnection);
            } catch (IllegalArgumentException ignored) {
            }
            mBound = false;
        }
        mServiceMessenger = null;
    }

    public static void reloadMusic(Context context) {
        Intent intent = new Intent(context, BackgroundMusicService.class);
        intent.setAction(BackgroundMusicService.ACTION_RELOAD);
        intent.putExtra(BackgroundMusicService.EXTRA_TOKEN, BackgroundMusicService.TOKEN_LAUNCHER);
        try {
            context.startService(intent);
        } catch (IllegalStateException ignored) {
        }
    }

    public static void disableMusic(Context context) {
        Intent intent = new Intent(context, BackgroundMusicService.class);
        intent.setAction(BackgroundMusicService.ACTION_DISABLE);
        try {
            context.startService(intent);
        } catch (IllegalStateException ignored) {
        }
    }

    private void sendMessage(int what, int arg1) {
        if (mServiceMessenger == null) return;
        try {
            Message msg = Message.obtain(null, what, arg1, 0);
            mServiceMessenger.send(msg);
        } catch (RemoteException ignored) {
        }
    }
}
