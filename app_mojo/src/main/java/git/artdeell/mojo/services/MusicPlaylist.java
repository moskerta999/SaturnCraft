package git.artdeell.mojo.services;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import git.artdeell.mojo.prefs.LauncherPreferences;

/**
 * Manages the ordered list of custom background music tracks.
 */
public class MusicPlaylist {
    private static final String MUSIC_DIR_NAME = "bg_music";
    private static final String KEY_ID = "id";
    private static final String KEY_NAME = "name";

    public static class Track {
        public final String id;
        public final String name;

        public Track(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    public static File getMusicDir(Context context) {
        File dir = new File(context.getFilesDir(), MUSIC_DIR_NAME);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public static File getTrackFile(Context context, String id) {
        return new File(getMusicDir(context), id);
    }

    public static List<Track> load(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String json = prefs.getString(LauncherPreferences.PREF_KEY_BG_MUSIC_PLAYLIST, null);
        List<Track> tracks = new ArrayList<>();
        if (json != null && !json.isEmpty()) {
            try {
                JSONArray array = new JSONArray(json);
                for (int i = 0; i < array.length(); i++) {
                    JSONObject obj = array.optJSONObject(i);
                    if (obj == null) continue;
                    String id = obj.optString(KEY_ID, "");
                    String name = obj.optString(KEY_NAME, "");
                    if (!id.isEmpty() && getTrackFile(context, id).isFile()) {
                        tracks.add(new Track(id, name));
                    }
                }
            } catch (JSONException ignored) {
            }
        }
        return tracks;
    }

    public static void save(Context context, List<Track> tracks) {
        JSONArray array = new JSONArray();
        for (Track track : tracks) {
            try {
                JSONObject obj = new JSONObject();
                obj.put(KEY_ID, track.id);
                obj.put(KEY_NAME, track.name);
                array.put(obj);
            } catch (JSONException ignored) {
            }
        }
        PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .putString(LauncherPreferences.PREF_KEY_BG_MUSIC_PLAYLIST, array.toString())
                .apply();
    }

    public static void addTrack(Context context, String id, String name) {
        List<Track> tracks = load(context);
        tracks.add(new Track(id, name));
        save(context, tracks);
    }

    public static void removeTrack(Context context, int index) {
        List<Track> tracks = load(context);
        if (index < 0 || index >= tracks.size()) return;
        Track removed = tracks.remove(index);
        File file = getTrackFile(context, removed.id);
        if (file.exists()) {
            file.delete();
        }
        save(context, tracks);
    }

    public static void moveTrack(Context context, int fromIndex, int toIndex) {
        List<Track> tracks = load(context);
        if (fromIndex < 0 || fromIndex >= tracks.size() || toIndex < 0 || toIndex >= tracks.size()) {
            return;
        }
        if (fromIndex < toIndex) {
            for (int i = fromIndex; i < toIndex; i++) {
                Collections.swap(tracks, i, i + 1);
            }
        } else {
            for (int i = fromIndex; i > toIndex; i--) {
                Collections.swap(tracks, i, i - 1);
            }
        }
        save(context, tracks);
    }

    public static void clear(Context context) {
        List<Track> tracks = load(context);
        for (Track track : tracks) {
            File file = getTrackFile(context, track.id);
            if (file.exists()) {
                file.delete();
            }
        }
        PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .remove(LauncherPreferences.PREF_KEY_BG_MUSIC_PLAYLIST)
                .apply();
    }
}
