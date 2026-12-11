package git.artdeell.mojo.fragments;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.SwitchCompat;
import androidx.fragment.app.Fragment;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import git.artdeell.mojo.LauncherActivity;
import git.artdeell.mojo.MojoApplication;
import git.artdeell.mojo.R;
import git.artdeell.mojo.Tools;
import git.artdeell.mojo.authenticator.accounts.Account;
import git.artdeell.mojo.authenticator.accounts.Accounts;
import git.artdeell.mojo.authenticator.accounts.SkinHeadRenderer;
import git.artdeell.mojo.prefs.LauncherPreferences;
import git.artdeell.mojo.utils.FileUtils;

public class SkinsFragment extends Fragment {
    public static final String TAG = "SkinsFragment";
    private static final String CUSTOM_SKIN_FILENAME = "custom_skin.png";

    private View mRootView;
    private EditText mNickInput;
    private ProgressBar mLoadingBar;
    private TextView mStatusText;
    private SwitchCompat mEnableSwitch;
    private ImageView mHeadPreview;
    private ImageView mBodyPreview;
    private boolean mUpdatingSwitchProgrammatically = false;

    public SkinsFragment() {
        super(R.layout.fragment_skins);
    }

    public static File getCustomSkinFile() {
        return new File(Tools.DIR_DATA, CUSTOM_SKIN_FILENAME);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mRootView = view;
        LauncherActivity.applyFragmentBackground(mRootView, null);

        mNickInput = view.findViewById(R.id.skins_nick_input);
        Button fetchButton = view.findViewById(R.id.skins_fetch_button);
        mLoadingBar = view.findViewById(R.id.skins_loading);
        mStatusText = view.findViewById(R.id.skins_status_text);
        mEnableSwitch = view.findViewById(R.id.skins_enable_switch);
        Button resetButton = view.findViewById(R.id.skins_reset_button);
        mHeadPreview = view.findViewById(R.id.skins_head_preview);
        mBodyPreview = view.findViewById(R.id.skins_body_preview);

        if (!LauncherPreferences.PREF_CUSTOM_SKIN_NICK.isEmpty()) {
            mNickInput.setText(LauncherPreferences.PREF_CUSTOM_SKIN_NICK);
        }

        mNickInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                startSkinDownload();
                return true;
            }
            return false;
        });

        fetchButton.setOnClickListener(v -> startSkinDownload());
        resetButton.setOnClickListener(v -> resetCustomSkin());

        mEnableSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (mUpdatingSwitchProgrammatically) return;
            if (isChecked && !getCustomSkinFile().isFile()) {
                mUpdatingSwitchProgrammatically = true;
                mEnableSwitch.setChecked(false);
                mUpdatingSwitchProgrammatically = false;
                Toast.makeText(requireContext(), R.string.skins_need_download_first, Toast.LENGTH_SHORT).show();
                return;
            }
            setSkinEnabled(isChecked);
            updateStatusAndPreviews();
        });

        updateStatusAndPreviews();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mRootView != null) {
            LauncherActivity.applyFragmentBackground(mRootView, null);
        }
        updateStatusAndPreviews();
    }

    private void startSkinDownload() {
        String nick = mNickInput.getText().toString().trim();
        if (nick.isEmpty()) {
            Toast.makeText(requireContext(), R.string.global_error_field_empty, Toast.LENGTH_SHORT).show();
            return;
        }

        mLoadingBar.setVisibility(View.VISIBLE);
        MojoApplication.sExecutorService.execute(() -> {
            SkinDownloadResult result = fetchSkinByNick(nick);
            if (!isAdded()) return;

            requireActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                mLoadingBar.setVisibility(View.GONE);
                if (result == null || result.skinBitmap == null) {
                    Toast.makeText(requireContext(), R.string.skins_fetch_failed, Toast.LENGTH_SHORT).show();
                    return;
                }

                try {
                    File skinFile = getCustomSkinFile();
                    FileUtils.ensureParentDirectory(skinFile);
                    try (FileOutputStream fos = new FileOutputStream(skinFile)) {
                        fos.write(result.pngBytes);
                    }
                    LauncherPreferences.PREF_CUSTOM_SKIN_NICK = nick;
                    LauncherPreferences.PREF_CUSTOM_SKIN_SLIM = result.slim;
                    LauncherPreferences.PREF_CUSTOM_SKIN_ENABLED = true;
                    LauncherPreferences.DEFAULT_PREF.edit()
                            .putString("customSkinNick", nick)
                            .putBoolean("customSkinSlim", result.slim)
                            .putBoolean("customSkinEnabled", true)
                            .apply();

                    Toast.makeText(requireContext(), getString(R.string.skins_fetch_success, nick), Toast.LENGTH_SHORT).show();
                    updateStatusAndPreviews(result.skinBitmap);
                } catch (IOException e) {
                    Toast.makeText(requireContext(), R.string.skins_fetch_failed, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void resetCustomSkin() {
        File skinFile = getCustomSkinFile();
        if (skinFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            skinFile.delete();
        }
        LauncherPreferences.PREF_CUSTOM_SKIN_NICK = "";
        LauncherPreferences.PREF_CUSTOM_SKIN_SLIM = false;
        LauncherPreferences.PREF_CUSTOM_SKIN_ENABLED = false;
        LauncherPreferences.DEFAULT_PREF.edit()
                .remove("customSkinNick")
                .remove("customSkinSlim")
                .putBoolean("customSkinEnabled", false)
                .apply();
        mNickInput.setText("");
        updateStatusAndPreviews();
        Toast.makeText(requireContext(), R.string.skins_reset_done, Toast.LENGTH_SHORT).show();
    }

    private void setSkinEnabled(boolean enabled) {
        LauncherPreferences.PREF_CUSTOM_SKIN_ENABLED = enabled;
        LauncherPreferences.DEFAULT_PREF.edit()
                .putBoolean("customSkinEnabled", enabled)
                .apply();
    }

    private void updateStatusAndPreviews() {
        File skinFile = getCustomSkinFile();
        Bitmap skinBitmap = skinFile.isFile() ? BitmapFactory.decodeFile(skinFile.getAbsolutePath()) : null;
        updateStatusAndPreviews(skinBitmap);
    }

    private void updateStatusAndPreviews(@Nullable Bitmap skinBitmap) {
        mUpdatingSwitchProgrammatically = true;
        mEnableSwitch.setChecked(LauncherPreferences.PREF_CUSTOM_SKIN_ENABLED && getCustomSkinFile().isFile());
        mUpdatingSwitchProgrammatically = false;

        Account current = Accounts.getCurrent();
        String playerNick = current != null ? current.username : "Steve";

        if (skinBitmap != null) {
            String sourceNick = LauncherPreferences.PREF_CUSTOM_SKIN_NICK.isEmpty()
                    ? "?" : LauncherPreferences.PREF_CUSTOM_SKIN_NICK;
            if (LauncherPreferences.PREF_CUSTOM_SKIN_ENABLED) {
                mStatusText.setText(getString(R.string.skins_status_active, sourceNick, playerNick));
            } else {
                mStatusText.setText(getString(R.string.skins_status_inactive, sourceNick));
            }
            Bitmap head3d = new SkinHeadRenderer().render(160, skinBitmap);
            if (head3d != null) {
                mHeadPreview.setImageBitmap(head3d);
            }
            mBodyPreview.setImageBitmap(renderFullBody2D(skinBitmap, LauncherPreferences.PREF_CUSTOM_SKIN_SLIM));
        } else {
            mStatusText.setText(getString(R.string.skins_status_none, playerNick));
            mHeadPreview.setImageResource(R.drawable.ic_px_user);
            mBodyPreview.setImageResource(R.drawable.ic_px_user);
        }
    }

    private SkinDownloadResult fetchSkinByNick(String nick) {
        String encodedNick;
        try {
            encodedNick = URLEncoder.encode(nick, "UTF-8");
        } catch (Exception e) {
            encodedNick = nick;
        }

        // 1. Try Ashcon API
        try {
            String apiUrl = "https://api.ashcon.app/mojang/v2/user/" + encodedNick;
            byte[] jsonBytes = downloadBytes(apiUrl);
            if (jsonBytes != null) {
                JsonObject root = JsonParser.parseReader(
                        new InputStreamReader(new java.io.ByteArrayInputStream(jsonBytes), StandardCharsets.UTF_8)
                ).getAsJsonObject();
                if (root.has("textures") && root.get("textures").isJsonObject()) {
                    JsonObject textures = root.getAsJsonObject("textures");
                    boolean slim = textures.has("slim") && textures.get("slim").getAsBoolean();
                    if (textures.has("skin") && textures.getAsJsonObject("skin").has("url")) {
                        String skinUrl = textures.getAsJsonObject("skin").get("url").getAsString();
                        byte[] pngBytes = downloadBytes(skinUrl);
                        if (pngBytes != null) {
                            Bitmap bmp = BitmapFactory.decodeByteArray(pngBytes, 0, pngBytes.length);
                            if (bmp != null) {
                                return new SkinDownloadResult(pngBytes, bmp, slim);
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }

        // 2. Fallback to Minotar
        try {
            byte[] pngBytes = downloadBytes("https://minotar.net/skin/" + encodedNick);
            if (pngBytes != null) {
                Bitmap bmp = BitmapFactory.decodeByteArray(pngBytes, 0, pngBytes.length);
                if (bmp != null) {
                    return new SkinDownloadResult(pngBytes, bmp, false);
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    @Nullable
    private static byte[] downloadBytes(String urlStr) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", "SaturnCraft-Launcher/1.0");
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return null;
            }
            try (InputStream is = conn.getInputStream();
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int read;
                while ((read = is.read(buf)) != -1) {
                    bos.write(buf, 0, read);
                }
                return bos.toByteArray();
            }
        } catch (IOException e) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    /**
     * Renders crisp 2D front + back preview of a Minecraft skin (64x64 or 64x32).
     */
    private static Bitmap renderFullBody2D(Bitmap skin, boolean slim) {
        int scale = Math.max(1, skin.getWidth() / 64);
        int pixelScale = 5;
        int charWidth = 16;
        int charHeight = 32;
        int gap = 6;
        int outWidth = (charWidth * 2 + gap) * pixelScale;
        int outHeight = charHeight * pixelScale;

        Bitmap out = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint();
        paint.setFilterBitmap(false);
        paint.setAntiAlias(false);

        boolean modern64 = skin.getHeight() >= 64 * scale;
        int armWidth = slim ? 3 : 4;

        // --- FRONT VIEW (x offset 0) ---
        int fx = 0;
        // Head (8x8) at x=4, y=0
        drawPart(canvas, skin, paint, scale, pixelScale, 8, 8, 8, 8, fx + 4, 0);
        // Body (8x12) at x=4, y=8
        drawPart(canvas, skin, paint, scale, pixelScale, 20, 20, 8, 12, fx + 4, 8);
        // Right Arm
        drawPart(canvas, skin, paint, scale, pixelScale, 44, 20, armWidth, 12, fx + (4 - armWidth), 8);
        // Left Arm
        if (modern64) {
            drawPart(canvas, skin, paint, scale, pixelScale, 36, 52, armWidth, 12, fx + 12, 8);
        } else {
            drawPart(canvas, skin, paint, scale, pixelScale, 44, 20, armWidth, 12, fx + 12, 8);
        }
        // Right Leg
        drawPart(canvas, skin, paint, scale, pixelScale, 4, 20, 4, 12, fx + 4, 20);
        // Left Leg
        if (modern64) {
            drawPart(canvas, skin, paint, scale, pixelScale, 20, 52, 4, 12, fx + 8, 20);
        } else {
            drawPart(canvas, skin, paint, scale, pixelScale, 4, 20, 4, 12, fx + 8, 20);
        }
        // Overlay layers (Head hat + Jacket)
        drawPart(canvas, skin, paint, scale, pixelScale, 40, 8, 8, 8, fx + 4, 0);
        if (modern64) {
            drawPart(canvas, skin, paint, scale, pixelScale, 20, 36, 8, 12, fx + 4, 8);
        }

        // --- BACK VIEW (x offset charWidth + gap) ---
        int bx = charWidth + gap;
        // Head back
        drawPart(canvas, skin, paint, scale, pixelScale, 24, 8, 8, 8, bx + 4, 0);
        // Body back
        drawPart(canvas, skin, paint, scale, pixelScale, 32, 20, 8, 12, bx + 4, 8);
        // Arms back
        if (modern64) {
            drawPart(canvas, skin, paint, scale, pixelScale, 44 + armWidth + 4, 52, armWidth, 12, bx + (4 - armWidth), 8);
        } else {
            drawPart(canvas, skin, paint, scale, pixelScale, 52, 20, armWidth, 12, bx + (4 - armWidth), 8);
        }
        drawPart(canvas, skin, paint, scale, pixelScale, 52, 20, armWidth, 12, bx + 12, 8);
        // Legs back
        if (modern64) {
            drawPart(canvas, skin, paint, scale, pixelScale, 28, 52, 4, 12, bx + 4, 20);
        } else {
            drawPart(canvas, skin, paint, scale, pixelScale, 12, 20, 4, 12, bx + 4, 20);
        }
        drawPart(canvas, skin, paint, scale, pixelScale, 12, 20, 4, 12, bx + 8, 20);
        // Head hat back
        drawPart(canvas, skin, paint, scale, pixelScale, 56, 8, 8, 8, bx + 4, 0);

        return out;
    }

    private static void drawPart(Canvas canvas, Bitmap skin, Paint paint, int skinScale, int pxScale,
                                 int sx, int sy, int sw, int sh, int dx, int dy) {
        Rect src = new Rect(sx * skinScale, sy * skinScale, (sx + sw) * skinScale, (sy + sh) * skinScale);
        Rect dst = new Rect(dx * pxScale, dy * pxScale, (dx + sw) * pxScale, (dy + sh) * pxScale);
        canvas.drawBitmap(skin, src, dst, paint);
    }

    private static class SkinDownloadResult {
        final byte[] pngBytes;
        final Bitmap skinBitmap;
        final boolean slim;

        SkinDownloadResult(byte[] pngBytes, Bitmap skinBitmap, boolean slim) {
            this.pngBytes = pngBytes;
            this.skinBitmap = skinBitmap;
            this.slim = slim;
        }
    }
}
