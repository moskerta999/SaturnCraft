package git.artdeell.mojo.fragments;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import git.artdeell.mojo.LauncherActivity;
import git.artdeell.mojo.MojoApplication;
import git.artdeell.mojo.R;
import git.artdeell.mojo.Tools;
import git.artdeell.mojo.contracts.OpenDocumentWithExtension;
import git.artdeell.mojo.instances.Instance;
import git.artdeell.mojo.instances.Instances;
import git.artdeell.mojo.modding.ResourcePackAdapter;
import git.artdeell.mojo.modding.ResourcePackItem;
import git.artdeell.mojo.utils.FileUtils;

public class ResourcePacksFragment extends Fragment {
    public static final String TAG = "ResourcePacksFragment";
    private static final Pattern MC_FORMATTING_PATTERN = Pattern.compile("§[0-9a-fk-orA-FK-OR]");

    private ResourcePackAdapter mAdapter;
    private RecyclerView mRecyclerView;
    private TextView mEmptyText;
    private ProgressBar mLoadingBar;
    private View mRootView;

    private final ActivityResultLauncher<Object> mPickZipLauncher =
            registerForActivityResult(new OpenDocumentWithExtension("zip"), uri -> {
                if (uri != null) {
                    importResourcePack(uri);
                }
            });

    public ResourcePacksFragment() {
        super(R.layout.fragment_resource_packs);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mRootView = view;
        LauncherActivity.applyFragmentBackground(mRootView, null);

        mRecyclerView = view.findViewById(R.id.resourcepacks_recycler);
        mEmptyText = view.findViewById(R.id.resourcepacks_empty_text);
        mLoadingBar = view.findViewById(R.id.resourcepacks_loading);

        Button addButton = view.findViewById(R.id.resourcepacks_add_button);
        Button openFolderButton = view.findViewById(R.id.resourcepacks_open_folder_button);

        mAdapter = new ResourcePackAdapter(this::confirmDeletePack);
        mRecyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        mRecyclerView.setAdapter(mAdapter);

        addButton.setOnClickListener(v -> mPickZipLauncher.launch(null));
        openFolderButton.setOnClickListener(v -> openResourcePacksFolder());

        loadResourcePacks();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mRootView != null) {
            LauncherActivity.applyFragmentBackground(mRootView, null);
        }
        loadResourcePacks();
    }

    @Nullable
    private File getResourcePacksDirectory() {
        Instance instance = Instances.loadSelectedInstance();
        if (instance == null) return null;
        File dir = new File(instance.getGameDirectory(), "resourcepacks");
        FileUtils.ensureDirectorySilently(dir);
        return dir;
    }

    private void openResourcePacksFolder() {
        File dir = getResourcePacksDirectory();
        if (dir == null) {
            Toast.makeText(requireContext(), R.string.no_instance, Toast.LENGTH_SHORT).show();
            return;
        }
        Tools.openPath(requireContext(), dir, false);
    }

    private void loadResourcePacks() {
        File dir = getResourcePacksDirectory();
        if (dir == null) {
            mEmptyText.setText(R.string.no_instance);
            mEmptyText.setVisibility(View.VISIBLE);
            mRecyclerView.setVisibility(View.GONE);
            return;
        }

        mLoadingBar.setVisibility(View.VISIBLE);
        mEmptyText.setVisibility(View.GONE);

        MojoApplication.sExecutorService.execute(() -> {
            List<ResourcePackItem> loaded = new ArrayList<>();
            File[] files = dir.listFiles();
            if (files != null) {
                Arrays.sort(files, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
                for (File f : files) {
                    if (f.isFile() && f.getName().toLowerCase().endsWith(".zip")) {
                        loaded.add(readZipPack(f));
                    } else if (f.isDirectory() && new File(f, "pack.mcmeta").isFile()) {
                        loaded.add(readFolderPack(f));
                    }
                }
            }

            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                mLoadingBar.setVisibility(View.GONE);
                mAdapter.setItems(loaded);
                if (loaded.isEmpty()) {
                    mEmptyText.setText(R.string.resourcepacks_empty);
                    mEmptyText.setVisibility(View.VISIBLE);
                    mRecyclerView.setVisibility(View.GONE);
                } else {
                    mEmptyText.setVisibility(View.GONE);
                    mRecyclerView.setVisibility(View.VISIBLE);
                }
            });
        });
    }

    private ResourcePackItem readZipPack(File zipFile) {
        String name = stripZipExtension(zipFile.getName());
        String description = "";
        Bitmap icon = null;

        try (ZipFile zip = new ZipFile(zipFile)) {
            ZipEntry mcmetaEntry = zip.getEntry("pack.mcmeta");
            if (mcmetaEntry != null) {
                try (InputStream is = zip.getInputStream(mcmetaEntry)) {
                    description = parsePackDescription(is);
                }
            }
            ZipEntry iconEntry = zip.getEntry("pack.png");
            if (iconEntry != null) {
                try (InputStream is = zip.getInputStream(iconEntry)) {
                    icon = decodeScaledBitmap(is);
                }
            }
        } catch (Exception ignored) {
        }

        return new ResourcePackItem(zipFile, name, description, icon);
    }

    private ResourcePackItem readFolderPack(File folder) {
        String name = folder.getName();
        String description = "";
        Bitmap icon = null;

        File mcmeta = new File(folder, "pack.mcmeta");
        if (mcmeta.isFile()) {
            try (InputStream is = new FileInputStream(mcmeta)) {
                description = parsePackDescription(is);
            } catch (Exception ignored) {
            }
        }

        File iconFile = new File(folder, "pack.png");
        if (iconFile.isFile()) {
            try (InputStream is = new FileInputStream(iconFile)) {
                icon = decodeScaledBitmap(is);
            } catch (Exception ignored) {
            }
        }

        return new ResourcePackItem(folder, name, description, icon);
    }

    private static Bitmap decodeScaledBitmap(InputStream is) {
        Bitmap decoded = BitmapFactory.decodeStream(is);
        if (decoded == null) return null;
        if (decoded.getWidth() > 128 || decoded.getHeight() > 128) {
            Bitmap scaled = Bitmap.createScaledBitmap(decoded, 128, 128, false);
            decoded.recycle();
            return scaled;
        }
        return decoded;
    }

    private static String parsePackDescription(InputStream is) {
        try (InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) return "";
            JsonObject rootObj = root.getAsJsonObject();
            JsonObject packObj = rootObj.getAsJsonObject("pack");
            if (packObj == null || !packObj.has("description")) return "";
            String raw = extractText(packObj.get("description"));
            return MC_FORMATTING_PATTERN.matcher(raw).replaceAll("").trim();
        } catch (Exception e) {
            return "";
        }
    }

    private static String extractText(JsonElement element) {
        if (element == null || element.isJsonNull()) return "";
        if (element.isJsonPrimitive()) {
            return element.getAsString();
        }
        StringBuilder sb = new StringBuilder();
        if (element.isJsonObject()) {
            JsonObject obj = element.getAsJsonObject();
            if (obj.has("text") && obj.get("text").isJsonPrimitive()) {
                sb.append(obj.get("text").getAsString());
            }
            if (obj.has("extra") && obj.get("extra").isJsonArray()) {
                sb.append(extractText(obj.get("extra")));
            }
        } else if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            for (JsonElement child : array) {
                sb.append(extractText(child));
            }
        }
        return sb.toString();
    }

    private static String stripZipExtension(String fileName) {
        if (fileName.toLowerCase().endsWith(".zip")) {
            return fileName.substring(0, fileName.length() - 4);
        }
        return fileName;
    }

    private void importResourcePack(Uri uri) {
        File dir = getResourcePacksDirectory();
        if (dir == null) {
            Toast.makeText(requireContext(), R.string.no_instance, Toast.LENGTH_SHORT).show();
            return;
        }

        Context appContext = requireContext().getApplicationContext();
        mLoadingBar.setVisibility(View.VISIBLE);

        MojoApplication.sExecutorService.execute(() -> {
            String displayName = resolveFileName(appContext.getContentResolver(), uri);
            if (!displayName.toLowerCase().endsWith(".zip")) {
                displayName = displayName + ".zip";
            }

            File targetFile = new File(dir, displayName);
            if (targetFile.exists()) {
                String baseName = stripZipExtension(displayName);
                int index = 1;
                while (targetFile.exists()) {
                    targetFile = new File(dir, baseName + "_" + index + ".zip");
                    index++;
                }
            }

            boolean success = false;
            try (InputStream in = appContext.getContentResolver().openInputStream(uri);
                 FileOutputStream out = new FileOutputStream(targetFile)) {
                if (in != null) {
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                    }
                    success = true;
                }
            } catch (IOException e) {
                if (targetFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    targetFile.delete();
                }
            }

            final boolean imported = success;
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                if (imported) {
                    Toast.makeText(requireContext(), R.string.resourcepack_import_success, Toast.LENGTH_SHORT).show();
                    loadResourcePacks();
                } else {
                    mLoadingBar.setVisibility(View.GONE);
                    Toast.makeText(requireContext(), R.string.resourcepack_import_failed, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private static String resolveFileName(ContentResolver resolver, Uri uri) {
        String result = null;
        if ("content".equals(uri.getScheme())) {
            try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) {
                        result = cursor.getString(idx);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        if (result == null || result.trim().isEmpty()) {
            String path = uri.getLastPathSegment();
            if (path != null) {
                int slash = path.lastIndexOf('/');
                result = slash >= 0 ? path.substring(slash + 1) : path;
            }
        }
        if (result == null || result.trim().isEmpty()) {
            result = "resourcepack_" + System.currentTimeMillis() + ".zip";
        }
        return result.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    private void confirmDeletePack(ResourcePackItem item) {
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.resourcepack_delete_title)
                .setMessage(getString(R.string.resourcepack_delete_message, item.name))
                .setPositiveButton(R.string.global_remove, (dialog, which) -> deletePack(item))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void deletePack(ResourcePackItem item) {
        MojoApplication.sExecutorService.execute(() -> {
            boolean deleted = deleteRecursively(item.file);
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                if (deleted) {
                    Toast.makeText(requireContext(), R.string.resourcepack_delete_success, Toast.LENGTH_SHORT).show();
                    loadResourcePacks();
                } else {
                    Toast.makeText(requireContext(), R.string.resourcepack_delete_failed, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private static boolean deleteRecursively(File target) {
        if (target == null || !target.exists()) return false;
        if (target.isDirectory()) {
            File[] children = target.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        return target.delete();
    }
}
