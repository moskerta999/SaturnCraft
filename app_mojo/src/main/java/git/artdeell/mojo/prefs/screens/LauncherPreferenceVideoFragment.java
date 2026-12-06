package git.artdeell.mojo.prefs.screens;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;

import androidx.activity.result.ActivityResultLauncher;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.SwitchPreferenceCompat;

import git.artdeell.mojo.BuildConfig;
import git.artdeell.mojo.R;

import git.artdeell.mojo.contracts.OpenDocumentWithExtension;
import git.artdeell.mojo.game.renderer.RendererCache;
import git.artdeell.mojo.game.renderer.extra.GLESProvider;
import git.artdeell.mojo.prefs.CustomSeekBarPreference;
import git.artdeell.mojo.prefs.LauncherPreferences;
import git.artdeell.mojo.utils.GpuUtils;
import git.artdeell.mojo.vulkan.DriverInstaller;
import git.artdeell.mojo.vulkan.DriverManager;
import git.artdeell.mojo.vulkan.driver.BuiltinDriver;
import git.artdeell.mojo.vulkan.driver.Driver;
import git.artdeell.mojo.vulkan.ui.DriverConfigDialog;

/**
 * Fragment for any settings video related
 */
public class LauncherPreferenceVideoFragment extends LauncherPreferenceFragment {
    private Boolean hasAngle = null;

    private DriverConfigDialog mDialogScreen;
    private final ActivityResultLauncher<Object> mInstallDriver =
            registerForActivityResult(new OpenDocumentWithExtension("zip"), data -> {
                if(data != null) DriverInstaller.installDriverFromUri(getContext(), data, this::openDriverDialog);
            });
    @Override
    public void onCreatePreferences(Bundle b, String str) {
        addPreferencesFromResource(R.xml.pref_video);
        int resolution = (int) (LauncherPreferences.PREF_SCALE_FACTOR * 100);

        CustomSeekBarPreference resolutionSeekbar = requirePreference("resolutionRatio",
                CustomSeekBarPreference.class);
        resolutionSeekbar.setSuffix(" %");

        // #724 bug fix
        if (resolution < 25) {
            resolutionSeekbar.setValue(100);
        } else {
            resolutionSeekbar.setValue(resolution);
        }

        ListPreference resolutionPreset = requirePreference("resolutionPreset", ListPreference.class);
        resolutionPreset.setOnPreferenceChangeListener((pref, newValue) -> {
            String preset = String.valueOf(newValue);
            LauncherPreferences.PREF_RESOLUTION_PRESET = preset;
            int targetPercent = -1;
            if ("1080p".equals(preset)) targetPercent = 100;
            else if ("720p".equals(preset)) targetPercent = 67;
            else if ("480p".equals(preset)) targetPercent = 45;
            if (targetPercent > 0) {
                resolutionSeekbar.setValue(targetPercent);
                LauncherPreferences.PREF_SCALE_FACTOR = targetPercent / 100f;
            }
            return true;
        });

        ListPreference aspectRatio = requirePreference("aspectRatio", ListPreference.class);
        aspectRatio.setOnPreferenceChangeListener((pref, newValue) -> {
            LauncherPreferences.PREF_ASPECT_RATIO = String.valueOf(newValue);
            return true;
        });

        ListPreference launcherTheme = requirePreference("launcherTheme", ListPreference.class);
        launcherTheme.setOnPreferenceChangeListener((pref, newValue) -> {
            LauncherPreferences.PREF_LAUNCHER_THEME = String.valueOf(newValue);
            return true;
        });

        Preference customThemeCreator = requirePreference("customThemeCreator");
        customThemeCreator.setOnPreferenceClickListener(pref -> {
            showCustomThemeCreatorDialog();
            return true;
        });

        // Sustained performance is only available since Nougat
        SwitchPreferenceCompat sustainedPerfSwitch = requirePreference("sustainedPerformance",
                SwitchPreferenceCompat.class);
        sustainedPerfSwitch.setVisible(Build.VERSION.SDK_INT >= Build.VERSION_CODES.N);
        sustainedPerfSwitch.setChecked(LauncherPreferences.PREF_SUSTAINED_PERFORMANCE);

        requirePreference("alternate_surface", SwitchPreferenceCompat.class).setChecked(LauncherPreferences.PREF_USE_ALTERNATE_SURFACE);
        requirePreference("force_vsync", SwitchPreferenceCompat.class).setChecked(LauncherPreferences.PREF_FORCE_VSYNC);

        // Show ANGLE switch only if AnglePlugin is available
        if(hasAngle == null) {
            GLESProvider provider = GLESProvider.getGlesProvider(getContext(), true);
            hasAngle = provider instanceof GLESProvider.ExternalAngleProvider || provider instanceof GLESProvider.SystemAngleProvider;
        }

        SwitchPreferenceCompat angleSwitch = requirePreference("use_angle", SwitchPreferenceCompat.class);
        angleSwitch.setVisible(hasAngle);
        angleSwitch.setChecked(LauncherPreferences.PREF_USE_ANGLE);

        ListPreference rendererListPreference = requirePreference("renderer",
                ListPreference.class);
        RendererCache list = RendererCache.getCompatibleRenderers(getContext());
        rendererListPreference.setEntries(list.rendererDisplayNames);
        rendererListPreference.setEntryValues(list.rendererIds.toArray(new String[0]));


        Preference drivers = requirePreference("manageDrivers");
        drivers.setOnPreferenceClickListener(pref -> {
            openDriverDialog();
            return true;
        });
        SwitchPreferenceCompat customVk = requirePreference("zinkPreferSystemDriver", SwitchPreferenceCompat.class);
        boolean gplay = BuildConfig.BUILD_TYPE.equals("gplay");
        boolean isAdreno = GpuUtils.getGlInfo().isAdreno();
        boolean hasSupport = DriverManager.isSupportedByDevice();
        customVk.setVisible(hasSupport && (!gplay || isAdreno));
        customVk.setChecked(LauncherPreferences.PREF_ZINK_PREFER_SYSTEM_DRIVER);

        computeVisibility();
    }

    private void showCustomThemeCreatorDialog() {
        android.widget.LinearLayout layout = new android.widget.LinearLayout(requireContext());
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);

        final android.widget.EditText primaryInput = new android.widget.EditText(requireContext());
        primaryInput.setHint("Kolor główny (hex, np. #6200EE)");
        primaryInput.setText(LauncherPreferences.PREF_CUSTOM_THEME_PRIMARY);
        layout.addView(primaryInput);

        final android.widget.EditText bgInput = new android.widget.EditText(requireContext());
        bgInput.setHint("Kolor tła (hex, np. #121212)");
        bgInput.setText(LauncherPreferences.PREF_CUSTOM_THEME_BG);
        layout.addView(bgInput);

        new androidx.appcompat.app.AlertDialog.Builder(requireContext())
                .setTitle("Kreator własnego motywu")
                .setView(layout)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String primary = primaryInput.getText().toString().trim();
                    String bg = bgInput.getText().toString().trim();
                    if (!primary.isEmpty()) LauncherPreferences.PREF_CUSTOM_THEME_PRIMARY = primary;
                    if (!bg.isEmpty()) LauncherPreferences.PREF_CUSTOM_THEME_BG = bg;
                    LauncherPreferences.PREF_LAUNCHER_THEME = "custom";
                    LauncherPreferences.DEFAULT_PREF.edit()
                            .putString("customThemePrimary", LauncherPreferences.PREF_CUSTOM_THEME_PRIMARY)
                            .putString("customThemeBackground", LauncherPreferences.PREF_CUSTOM_THEME_BG)
                            .putString("launcherTheme", "custom")
                            .apply();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    @Override
    public void onResume() {
        super.onResume();
        Activity activity = getActivity();
        if(activity != null) {
            requirePreference("ignoreNotch").setVisible(LauncherPreferences.hasNotch(activity));
        }
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String s) {
        super.onSharedPreferenceChanged(p, s);
        computeVisibility();
    }

    private void showCustomThemeCreatorDialog() {
        android.widget.LinearLayout layout = new android.widget.LinearLayout(requireContext());
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);

        final android.widget.EditText primaryInput = new android.widget.EditText(requireContext());
        primaryInput.setHint("Kolor główny (hex, np. #6200EE)");
        primaryInput.setText(LauncherPreferences.PREF_CUSTOM_THEME_PRIMARY);
        layout.addView(primaryInput);

        final android.widget.EditText bgInput = new android.widget.EditText(requireContext());
        bgInput.setHint("Kolor tła (hex, np. #121212)");
        bgInput.setText(LauncherPreferences.PREF_CUSTOM_THEME_BG);
        layout.addView(bgInput);

        new androidx.appcompat.app.AlertDialog.Builder(requireContext())
                .setTitle("Kreator własnego motywu")
                .setView(layout)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String primary = primaryInput.getText().toString().trim();
                    String bg = bgInput.getText().toString().trim();
                    if (!primary.isEmpty()) LauncherPreferences.PREF_CUSTOM_THEME_PRIMARY = primary;
                    if (!bg.isEmpty()) LauncherPreferences.PREF_CUSTOM_THEME_BG = bg;
                    LauncherPreferences.PREF_LAUNCHER_THEME = "custom";
                    LauncherPreferences.DEFAULT_PREF.edit()
                            .putString("customThemePrimary", LauncherPreferences.PREF_CUSTOM_THEME_PRIMARY)
                            .putString("customThemeBackground", LauncherPreferences.PREF_CUSTOM_THEME_BG)
                            .putString("launcherTheme", "custom")
                            .apply();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void computeVisibility(){
        requirePreference("force_vsync", SwitchPreferenceCompat.class)
                .setVisible(LauncherPreferences.PREF_USE_ALTERNATE_SURFACE);
        updateDriversPref();
    }

    private void openDriverDialog(){
        if(mDialogScreen == null) {
            mDialogScreen = new DriverConfigDialog();
            mDialogScreen.prepare(getContext(), mInstallDriver);
            mDialogScreen.onDismiss(this::updateDriversPref);
        }
        mDialogScreen.show();
    }
    private void updateDriversPref(){

        Preference preference = requirePreference("manageDrivers");
        boolean hasSupport = DriverManager.isSupportedByDevice();
        boolean gplay = BuildConfig.BUILD_TYPE.equals("gplay");
        if(LauncherPreferences.PREF_ZINK_PREFER_SYSTEM_DRIVER || gplay || !hasSupport){
            preference.setVisible(false);
            return;
        }
        Driver driver = DriverManager.getPreferredDriver();
        if(driver instanceof BuiltinDriver)
            preference.setSummary(BuiltinDriver.deviceHasDriver() ? R.string.driver_default_name : R.string.driver_config_pref_subtitle);
        else
            preference.setSummary(driver.getName());
        preference.setVisible(true);
    }
}
