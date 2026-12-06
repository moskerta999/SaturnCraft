package git.artdeell.mojo.prefs.screens;


import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceManager;

import git.artdeell.mojo.BaseActivity;
import git.artdeell.mojo.LauncherActivity;
import git.artdeell.mojo.MojoApplication;
import git.artdeell.mojo.R;
import git.artdeell.mojo.Tools;
import git.artdeell.mojo.prefs.LauncherPreferences;
import git.artdeell.mojo.services.BackgroundMusicController;
import git.artdeell.mojo.services.BackgroundMusicService;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/**
 * Preference for the main screen, any sub-screen should inherit this class for consistent behavior,
 * overriding only onCreatePreferences
 */
public class LauncherPreferenceFragment extends PreferenceFragmentCompat implements SharedPreferences.OnSharedPreferenceChangeListener {
    protected Runnable mVisibilityUpdater = () -> {};

    private final ActivityResultLauncher<String[]> mAudioPickerLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(),
            uri -> {
                if (uri != null) {
                    importCustomMusic(uri);
                }
            }
    );

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        view.setBackgroundColor(getResources().getColor(R.color.background_app));
        super.onViewCreated(view, savedInstanceState);
    }

    @Override
    public void onCreatePreferences(Bundle b, String str) {
        mVisibilityUpdater = this::updateVisibility;
        addPreferencesFromResource(R.xml.pref_main);
        setupNotificationRequestPreference();
        setupAudioAndUiPreferences();
    }

    private void updateVisibility(){
        requirePreference("notification_permission_request").setVisible(!getLauncherActivity().checkForPermission(33, Manifest.permission.POST_NOTIFICATIONS));
        updateMusicPreferencesUi();
    }

    private void setupNotificationRequestPreference() {
        Preference mRequestNotificationPermissionPreference = requirePreference("notification_permission_request");
        Activity activity = getActivity();
        if(activity instanceof LauncherActivity) {
            mRequestNotificationPermissionPreference.setOnPreferenceClickListener(preference -> {
                ((LauncherActivity) activity).askForPermission(33, Manifest.permission.POST_NOTIFICATIONS);
                return true;
            });
        }else{
            mRequestNotificationPermissionPreference.setVisible(false);
        }
        updateVisibility();
    }

    private void setupAudioAndUiPreferences() {
        Preference enableMusicPref = findPreference("bg_music_enable");
        if (enableMusicPref != null) {
            enableMusicPref.setOnPreferenceClickListener(preference -> {
                setMusicEnabled(true);
                Toast.makeText(requireContext(), R.string.preference_bg_music_enabled_toast, Toast.LENGTH_SHORT).show();
                return true;
            });
        }

        Preference addMusicPref = findPreference("bg_music_add");
        if (addMusicPref != null) {
            addMusicPref.setOnPreferenceClickListener(preference -> {
                Context context = requireContext();
                File customFile = BackgroundMusicService.getCustomMusicFile(context);
                if (customFile.isFile()) {
                    new AlertDialog.Builder(context)
                            .setTitle(R.string.preference_bg_music_add_dialog_title)
                            .setItems(new CharSequence[]{
                                    getString(R.string.preference_bg_music_add_choose),
                                    getString(R.string.preference_bg_music_add_restore)
                            }, (dialog, which) -> {
                                if (which == 0) {
                                    mAudioPickerLauncher.launch(new String[]{"audio/*"});
                                } else {
                                    restoreDefaultMusic();
                                }
                            })
                            .setNegativeButton(android.R.string.cancel, null)
                            .show();
                } else {
                    mAudioPickerLauncher.launch(new String[]{"audio/*"});
                }
                return true;
            });
        }

        Preference disableMusicPref = findPreference("bg_music_disable");
        if (disableMusicPref != null) {
            disableMusicPref.setOnPreferenceClickListener(preference -> {
                setMusicEnabled(false);
                Toast.makeText(requireContext(), R.string.preference_bg_music_disabled_toast, Toast.LENGTH_SHORT).show();
                return true;
            });
        }

        updateMusicPreferencesUi();
    }

    private void setMusicEnabled(boolean enabled) {
        Context context = requireContext();
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefs.edit().putBoolean(LauncherPreferences.PREF_KEY_BG_MUSIC_ENABLED, enabled).apply();
        LauncherPreferences.loadPreferences(context);
        if (enabled) {
            BackgroundMusicController.reloadMusic(context);
        } else {
            BackgroundMusicController.disableMusic(context);
        }
        updateMusicPreferencesUi();
    }

    private void restoreDefaultMusic() {
        Context context = requireContext();
        File customFile = BackgroundMusicService.getCustomMusicFile(context);
        if (customFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            customFile.delete();
        }
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .remove(LauncherPreferences.PREF_KEY_BG_MUSIC_CUSTOM_NAME)
                .putBoolean(LauncherPreferences.PREF_KEY_BG_MUSIC_ENABLED, true)
                .apply();
        LauncherPreferences.loadPreferences(context);
        BackgroundMusicController.reloadMusic(context);
        updateMusicPreferencesUi();
        Toast.makeText(context, R.string.preference_bg_music_restored_toast, Toast.LENGTH_SHORT).show();
    }

    private void importCustomMusic(Uri uri) {
        Context context = getContext();
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        MojoApplication.sExecutorService.submit(() -> {
            File tempFile = new File(appContext.getFilesDir(), "custom_bg_music.tmp");
            File targetFile = BackgroundMusicService.getCustomMusicFile(appContext);
            try (InputStream in = appContext.getContentResolver().openInputStream(uri)) {
                if (in == null) {
                    throw new IOException("Cannot open selected audio file");
                }
                Tools.write(in, tempFile);
                MediaPlayer validator = new MediaPlayer();
                try {
                    validator.setDataSource(tempFile.getAbsolutePath());
                    validator.prepare();
                } finally {
                    validator.release();
                }
                if (targetFile.exists() && !targetFile.delete()) {
                    throw new IOException("Failed to replace custom music file");
                }
                if (!tempFile.renameTo(targetFile)) {
                    throw new IOException("Failed to save custom music file");
                }
                String displayName = Tools.getFileName(appContext, uri);
                PreferenceManager.getDefaultSharedPreferences(appContext).edit()
                        .putBoolean(LauncherPreferences.PREF_KEY_BG_MUSIC_ENABLED, true)
                        .putString(LauncherPreferences.PREF_KEY_BG_MUSIC_CUSTOM_NAME, displayName)
                        .apply();
                Tools.runOnUiThread(() -> {
                    LauncherPreferences.loadPreferences(appContext);
                    BackgroundMusicController.reloadMusic(appContext);
                    if (isAdded()) {
                        updateMusicPreferencesUi();
                    }
                    Toast.makeText(appContext, R.string.preference_bg_music_added_toast, Toast.LENGTH_SHORT).show();
                });
            } catch (Exception e) {
                //noinspection ResultOfMethodCallIgnored
                tempFile.delete();
                Tools.runOnUiThread(() ->
                        Toast.makeText(appContext, R.string.preference_bg_music_add_failed, Toast.LENGTH_LONG).show());
            }
        });
    }

    private void updateMusicPreferencesUi() {
        if (!isAdded()) return;
        Preference enableMusicPref = findPreference("bg_music_enable");
        if (enableMusicPref == null) return;
        if (LauncherPreferences.PREF_BG_MUSIC_ENABLED) {
            File customFile = BackgroundMusicService.getCustomMusicFile(requireContext());
            String trackName = (customFile.isFile() && LauncherPreferences.PREF_BG_MUSIC_CUSTOM_NAME != null)
                    ? LauncherPreferences.PREF_BG_MUSIC_CUSTOM_NAME
                    : getString(R.string.preference_bg_music_default_name);
            enableMusicPref.setSummary(getString(R.string.preference_bg_music_enable_summary_on, trackName));
        } else {
            enableMusicPref.setSummary(R.string.preference_bg_music_enable_summary_off);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        SharedPreferences sharedPreferences = getPreferenceManager().getSharedPreferences();
        if(sharedPreferences != null) sharedPreferences.registerOnSharedPreferenceChangeListener(this);
        mVisibilityUpdater.run();
    }

    @Override
    public void onPause() {
        SharedPreferences sharedPreferences = getPreferenceManager().getSharedPreferences();
        if(sharedPreferences != null) sharedPreferences.unregisterOnSharedPreferenceChangeListener(this);
        super.onPause();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String s) {
        LauncherPreferences.loadPreferences(getContext());
        if (LauncherPreferences.PREF_KEY_SHOW_NAVIGATION_BAR.equals(s)) {
            Activity activity = getActivity();
            if (activity instanceof BaseActivity) {
                ((BaseActivity) activity).refreshInsetsMode();
            }
        }
    }

    protected Preference requirePreference(CharSequence key) {
        Preference preference = findPreference(key);
        if(preference != null) return preference;
        throw new IllegalStateException("Preference "+key+" is null");
    }
    @SuppressWarnings("unchecked")
    protected <T extends Preference> T requirePreference(CharSequence key, Class<T> preferenceClass) {
        Preference preference = requirePreference(key);
        if(preferenceClass.isInstance(preference)) return (T)preference;
        throw new IllegalStateException("Preference "+key+" is not an instance of "+preferenceClass.getSimpleName());
    }
    protected LauncherActivity getLauncherActivity(){
        return ((LauncherActivity) getActivity());
    }
}
