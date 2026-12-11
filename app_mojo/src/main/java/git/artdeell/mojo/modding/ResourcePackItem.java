package git.artdeell.mojo.modding;

import android.graphics.Bitmap;

import java.io.File;

public class ResourcePackItem {
    public final File file;
    public final String name;
    public final String description;
    public final Bitmap icon;

    public ResourcePackItem(File file, String name, String description, Bitmap icon) {
        this.file = file;
        this.name = name;
        this.description = description;
        this.icon = icon;
    }
}
