package git.artdeell.mojo.prefs.screens;


import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import git.artdeell.mojo.BaseActivity;
import git.artdeell.mojo.LauncherActivity;
import git.artdeell.mojo.MojoApplication;
import git.artdeell.mojo.R;
import git.artdeell.mojo.Tools;
import git.artdeell.mojo.prefs.LauncherPreferences;
import git.artdeell.mojo.services.BackgroundMusicController;
import git.artdeell.mojo.services.BackgroundMusicService;
import git.artdeell.mojo.services.MusicPlaylist;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.UUID;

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
                showMusicPlaylistDialog();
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
        MusicPlaylist.clear(context);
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

    private Runnable mPlaylistDialogRefresher;

    private void showMusicPlaylistDialog() {
        Context context = requireContext();
        int pad = (int) (16 * context.getResources().getDisplayMetrics().density);

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, pad / 2);

        TextView emptyView = new TextView(context);
        emptyView.setText(R.string.preference_bg_music_playlist_empty);
        emptyView.setPadding(0, pad / 2, 0, pad / 2);

        RecyclerView recyclerView = new RecyclerView(context);
        recyclerView.setLayoutManager(new LinearLayoutManager(context));
        recyclerView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (int) (260 * context.getResources().getDisplayMetrics().density)
        ));

        container.addView(emptyView);
        container.addView(recyclerView);

        List<MusicPlaylist.Track> tracks = MusicPlaylist.load(context);
        RecyclerView.Adapter<RecyclerView.ViewHolder> adapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                LinearLayout row = new LinearLayout(parent.getContext());
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setLayoutParams(new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                ));
                int rowPad = (int) (6 * parent.getContext().getResources().getDisplayMetrics().density);
                row.setPadding(0, rowPad, 0, rowPad);

                TextView title = new TextView(parent.getContext());
                title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                title.setSingleLine(true);
                title.setTextSize(15f);

                ImageButton upBtn = new ImageButton(parent.getContext());
                upBtn.setImageResource(android.R.drawable.arrow_up_float);
                upBtn.setBackgroundResource(android.R.color.transparent);

                ImageButton downBtn = new ImageButton(parent.getContext());
                downBtn.setImageResource(android.R.drawable.arrow_down_float);
                downBtn.setBackgroundResource(android.R.color.transparent);

                ImageButton delBtn = new ImageButton(parent.getContext());
                delBtn.setImageResource(android.R.drawable.ic_menu_delete);
                delBtn.setBackgroundResource(android.R.color.transparent);

                row.addView(title);
                row.addView(upBtn);
                row.addView(downBtn);
                row.addView(delBtn);

                return new RecyclerView.ViewHolder(row) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                LinearLayout row = (LinearLayout) holder.itemView;
                TextView title = (TextView) row.getChildAt(0);
                ImageButton upBtn = (ImageButton) row.getChildAt(1);
                ImageButton downBtn = (ImageButton) row.getChildAt(2);
                ImageButton delBtn = (ImageButton) row.getChildAt(3);

                MusicPlaylist.Track track = tracks.get(position);
                title.setText((position + 1) + ". " + track.name);

                upBtn.setEnabled(position > 0);
                upBtn.setAlpha(position > 0 ? 1f : 0.3f);
                upBtn.setOnClickListener(v -> {
                    int pos = holder.getBindingAdapterPosition();
                    if (pos > 0) {
                        MusicPlaylist.moveTrack(context, pos, pos - 1);
                        tracks.clear();
                        tracks.addAll(MusicPlaylist.load(context));
                        notifyDataSetChanged();
                        BackgroundMusicController.reloadMusic(context);
                    }
                });

                downBtn.setEnabled(position < tracks.size() - 1);
                downBtn.setAlpha(position < tracks.size() - 1 ? 1f : 0.3f);
                downBtn.setOnClickListener(v -> {
                    int pos = holder.getBindingAdapterPosition();
                    if (pos >= 0 && pos < tracks.size() - 1) {
                        MusicPlaylist.moveTrack(context, pos, pos + 1);
                        tracks.clear();
                        tracks.addAll(MusicPlaylist.load(context));
                        notifyDataSetChanged();
                        BackgroundMusicController.reloadMusic(context);
                    }
                });

                delBtn.setOnClickListener(v -> {
                    int pos = holder.getBindingAdapterPosition();
                    if (pos >= 0 && pos < tracks.size()) {
                        MusicPlaylist.removeTrack(context, pos);
                        tracks.clear();
                        tracks.addAll(MusicPlaylist.load(context));
                        notifyDataSetChanged();
                        emptyView.setVisibility(tracks.isEmpty() ? View.VISIBLE : View.GONE);
                        recyclerView.setVisibility(tracks.isEmpty() ? View.GONE : View.VISIBLE);
                        updateMusicPreferencesUi();
                        BackgroundMusicController.reloadMusic(context);
                    }
                });
            }

            @Override
            public int getItemCount() {
                return tracks.size();
            }
        };

        recyclerView.setAdapter(adapter);
        emptyView.setVisibility(tracks.isEmpty() ? View.VISIBLE : View.GONE);
        recyclerView.setVisibility(tracks.isEmpty() ? View.GONE : View.VISIBLE);

        mPlaylistDialogRefresher = () -> {
            tracks.clear();
            tracks.addAll(MusicPlaylist.load(context));
            adapter.notifyDataSetChanged();
            emptyView.setVisibility(tracks.isEmpty() ? View.VISIBLE : View.GONE);
            recyclerView.setVisibility(tracks.isEmpty() ? View.GONE : View.VISIBLE);
        };

        new AlertDialog.Builder(context)
                .setTitle(R.string.preference_bg_music_add_dialog_title)
                .setView(container)
                .setPositiveButton(R.string.preference_bg_music_add_choose, (d, w) ->
                        mAudioPickerLauncher.launch(new String[]{"audio/*"}))
                .setNeutralButton(R.string.preference_bg_music_add_restore, (d, w) ->
                        restoreDefaultMusic())
                .setNegativeButton(android.R.string.ok, null)
                .setOnDismissListener(d -> mPlaylistDialogRefresher = null)
                .show();
    }

    private void importCustomMusic(Uri uri) {
        Context context = getContext();
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        MojoApplication.sExecutorService.submit(() -> {
            String trackId = UUID.randomUUID().toString();
            File tempFile = new File(appContext.getFilesDir(), "custom_bg_music_" + trackId + ".tmp");
            File targetFile = MusicPlaylist.getTrackFile(appContext, trackId);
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
                MusicPlaylist.addTrack(appContext, trackId, displayName);
                PreferenceManager.getDefaultSharedPreferences(appContext).edit()
                        .putBoolean(LauncherPreferences.PREF_KEY_BG_MUSIC_ENABLED, true)
                        .apply();
                Tools.runOnUiThread(() -> {
                    LauncherPreferences.loadPreferences(appContext);
                    BackgroundMusicController.reloadMusic(appContext);
                    if (isAdded()) {
                        updateMusicPreferencesUi();
                        if (mPlaylistDialogRefresher != null) {
                            mPlaylistDialogRefresher.run();
                        }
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
            List<MusicPlaylist.Track> playlist = MusicPlaylist.load(requireContext());
            String trackName;
            if (!playlist.isEmpty()) {
                trackName = getString(R.string.preference_bg_music_playlist_count, playlist.size());
            } else {
                File customFile = BackgroundMusicService.getCustomMusicFile(requireContext());
                trackName = (customFile.isFile() && LauncherPreferences.PREF_BG_MUSIC_CUSTOM_NAME != null)
                        ? LauncherPreferences.PREF_BG_MUSIC_CUSTOM_NAME
                        : getString(R.string.preference_bg_music_default_name);
            }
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
