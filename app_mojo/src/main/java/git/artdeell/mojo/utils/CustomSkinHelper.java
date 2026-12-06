package git.artdeell.mojo.utils;

import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import git.artdeell.mojo.authenticator.accounts.Account;

/**
 * Packages a user's custom skin PNG as a Minecraft resource pack and enables it in options.txt.
 */
public class CustomSkinHelper {
    private static final String TAG = "CustomSkinHelper";
    private static final String PACK_NAME = "custom_skin.zip";
    private static final String PACK_OPTION = "\"file/" + PACK_NAME + "\"";
    private static final String PACK_MCMETA = "{\"pack\":{\"pack_format\":15,\"description\":\"Custom Skin\"}}";
    private static final String[] SKIN_PATHS = {
            "assets/minecraft/textures/entity/steve.png",
            "assets/minecraft/textures/entity/alex.png",
            "assets/minecraft/textures/entity/player/wide/steve.png",
            "assets/minecraft/textures/entity/player/slim/alex.png"
    };

    public static void applyCustomSkin(Account account, File gameDirectory) {
        if (gameDirectory == null) return;
        File resourcePacksDir = new File(gameDirectory, "resourcepacks");
        File packFile = new File(resourcePacksDir, PACK_NAME);

        if (account == null || !account.getCustomSkinFile().exists()) {
            if (packFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                packFile.delete();
            }
            return;
        }

        if (!FileUtils.ensureDirectorySilently(resourcePacksDir)) {
            Log.w(TAG, "Failed to create resourcepacks directory");
            return;
        }

        try {
            byte[] skinBytes = readFileBytes(account.getCustomSkinFile());
            try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(packFile))) {
                zos.putNextEntry(new ZipEntry("pack.mcmeta"));
                zos.write(PACK_MCMETA.getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();

                for (String path : SKIN_PATHS) {
                    zos.putNextEntry(new ZipEntry(path));
                    zos.write(skinBytes);
                    zos.closeEntry();
                }
            }
            enablePackInOptions(new File(gameDirectory, "options.txt"));
        } catch (IOException e) {
            Log.w(TAG, "Failed to apply custom skin resource pack", e);
        }
    }

    private static byte[] readFileBytes(File file) throws IOException {
        byte[] data = new byte[(int) file.length()];
        try (FileInputStream fis = new FileInputStream(file)) {
            int offset = 0;
            while (offset < data.length) {
                int read = fis.read(data, offset, data.length - offset);
                if (read < 0) break;
                offset += read;
            }
        }
        return data;
    }

    private static void enablePackInOptions(File optionsFile) throws IOException {
        List<String> lines = new ArrayList<>();
        boolean foundResourcePacks = false;

        if (optionsFile.exists()) {
            try (BufferedReader reader = new BufferedReader(new FileReader(optionsFile))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("resourcePacks:")) {
                        foundResourcePacks = true;
                        if (!line.contains(PACK_OPTION)) {
                            int closeBracket = line.lastIndexOf(']');
                            if (closeBracket > 0) {
                                String inside = line.substring(line.indexOf('[') + 1, closeBracket).trim();
                                String prefix = inside.isEmpty() ? "" : ",";
                                line = line.substring(0, closeBracket) + prefix + PACK_OPTION + "]";
                            } else {
                                line = "resourcePacks:[" + PACK_OPTION + "]";
                            }
                        }
                    }
                    lines.add(line);
                }
            }
        }

        if (!foundResourcePacks) {
            lines.add("resourcePacks:[\"vanilla\"," + PACK_OPTION + "]");
        }

        try (FileWriter writer = new FileWriter(optionsFile, false)) {
            for (String line : lines) {
                writer.write(line);
                writer.write('\n');
            }
        }
    }
}
