package git.artdeell.mojo.fragments;

import static git.artdeell.mojo.Tools.openPath;
import static git.artdeell.mojo.Tools.shareLog;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.kdt.mcgui.ProgressLayout;
import com.kdt.mcgui.mcVersionSpinner;

import git.artdeell.mojo.CustomControlsActivity;
import git.artdeell.mojo.LauncherActivity;
import git.artdeell.mojo.R;

import git.artdeell.mojo.Tools;
import git.artdeell.mojo.authenticator.accounts.Account;
import git.artdeell.mojo.authenticator.accounts.Accounts;
import git.artdeell.mojo.contracts.OpenDocumentWithExtension;
import git.artdeell.mojo.extra.ExtraConstants;
import git.artdeell.mojo.extra.ExtraCore;
import git.artdeell.mojo.instances.Instance;
import git.artdeell.mojo.instances.Instances;
import git.artdeell.mojo.utils.FileUtils;

import java.io.File;
import java.io.IOException;

public class MainMenuFragment extends Fragment {
    public static final String TAG = "MainMenuFragment";

    private mcVersionSpinner mVersionSpinner;
    private View mRootView;
    private View mBottomBarView;
    private TextView mCharacterNickname;

    private final ActivityResultLauncher<Object> mModInstallerLauncher =
            registerForActivityResult(new OpenDocumentWithExtension("jar"), (data)->{
                if(data != null) Tools.launchModInstaller(requireContext(), data);
            });

    public MainMenuFragment(){
        super(R.layout.fragment_launcher);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mRootView = view;
        mBottomBarView = view.findViewById(R.id._background_display_view);
        LauncherActivity.applyFragmentBackground(mRootView, mBottomBarView);
        Button mNewsButton = view.findViewById(R.id.news_button);
        Button mDiscordButton = view.findViewById(R.id.social_media_button);
        Button mModsButton = view.findViewById(R.id.mods_button);
        Button mResourcePacksButton = view.findViewById(R.id.resource_packs_button);
        Button mSkinsButton = view.findViewById(R.id.skins_button);
        Button mCustomControlButton = view.findViewById(R.id.custom_control_button);
        Button mInstallJarButton = view.findViewById(R.id.install_jar_button);
        Button mShareLogsButton = view.findViewById(R.id.share_logs_button);
        Button mOpenDirectoryButton = view.findViewById(R.id.open_files_button);

        ImageButton mEditProfileButton = view.findViewById(R.id.edit_profile_button);
        Button mPlayButton = view.findViewById(R.id.play_button);
        mVersionSpinner = view.findViewById(R.id.mc_version_spinner);
        mCharacterNickname = view.findViewById(R.id.character_nickname);
        Button mChangeNickButton = view.findViewById(R.id.change_nick_button);
        Button mLoginButton = view.findViewById(R.id.login_button);
        View mDiscordSupportButton = view.findViewById(R.id.discord_support_button);

        if (mDiscordSupportButton != null) {
            mDiscordSupportButton.setOnClickListener(v ->
                    Tools.openURL(requireActivity(), "https://discord.gg/kYjv6EWstJ"));
        }

        if (mChangeNickButton != null) {
            mChangeNickButton.setOnClickListener(v -> showChangeNickDialog());
        }

        if (mLoginButton != null) {
            mLoginButton.setOnClickListener(v ->
                    Tools.swapFragment(requireActivity(), SelectAuthFragment.class, SelectAuthFragment.TAG, null));
        }
        updateCharacterView();

        if (mNewsButton != null) {
            mNewsButton.setOnClickListener(v -> Tools.openURL(requireActivity(), Tools.URL_HOME));
            mNewsButton.setOnLongClickListener((v)->{
                Tools.swapFragment(requireActivity(), GamepadMapperFragment.class, GamepadMapperFragment.TAG, null);
                return true;
            });
        }
        mDiscordButton.setOnClickListener(v -> Tools.openURL(requireActivity(), getString(R.string.social_media_invite)));
        if (mModsButton != null) {
            mModsButton.setOnClickListener(v ->
                    Tools.swapFragment(requireActivity(), SearchModFragment.class, SearchModFragment.TAG, null));
        }
        if (mResourcePacksButton != null) {
            mResourcePacksButton.setOnClickListener(v ->
                    Tools.swapFragment(requireActivity(), ResourcePacksFragment.class, ResourcePacksFragment.TAG, null));
        }
        if (mSkinsButton != null) {
            mSkinsButton.setOnClickListener(v ->
                    Tools.swapFragment(requireActivity(), SkinsFragment.class, SkinsFragment.TAG, null));
        }
        mCustomControlButton.setOnClickListener(v -> startActivity(new Intent(requireContext(), CustomControlsActivity.class)));
        mInstallJarButton.setOnClickListener(v -> runInstallerWithConfirmation());
        mEditProfileButton.setOnClickListener(v -> mVersionSpinner.openProfileEditor(requireActivity()));

        mPlayButton.setOnClickListener(v -> ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true));

        EditText quickJoinInput = view.findViewById(R.id.quick_join_server_input);
        Button quickJoinButton = view.findViewById(R.id.quick_join_button);
        if (quickJoinInput != null) {
            quickJoinInput.setText(git.artdeell.mojo.prefs.LauncherPreferences.PREF_QUICK_JOIN_SERVER);
        }
        if (quickJoinButton != null) {
            quickJoinButton.setOnClickListener(v -> {
                String serverIp = quickJoinInput != null ? quickJoinInput.getText().toString().trim() : "";
                git.artdeell.mojo.prefs.LauncherPreferences.PREF_QUICK_JOIN_SERVER = serverIp;
                git.artdeell.mojo.prefs.LauncherPreferences.DEFAULT_PREF.edit()
                        .putString("quickJoinServer", serverIp)
                        .apply();
                ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true);
            });
        }

        mShareLogsButton.setOnClickListener((v) -> shareLog(requireContext()));

        mOpenDirectoryButton.setOnClickListener((v)-> openGameDirectory(v.getContext()));



    }

    private void openGameDirectory(Context context) {
        Instance instance = Instances.loadSelectedInstance();
        if(instance == null) {
            Toast.makeText(context, R.string.no_instance, Toast.LENGTH_LONG).show();
            return;
        }
        File gameDirectory = instance.getGameDirectory();
        if(FileUtils.ensureDirectorySilently(gameDirectory)) {
            openPath(context, gameDirectory, false);
        }else {
            Toast.makeText(context, R.string.gamedir_open_failed, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        LauncherActivity.applyFragmentBackground(mRootView, mBottomBarView);
        ExtraCore.setValue(ExtraConstants.REFRESH_ACCOUNT_SPINNER, true);
        updateCharacterView();
    }

    private void updateCharacterView() {
        if (mCharacterNickname == null) return;
        Account account = Accounts.getCurrent();
        if (account == null) {
            mCharacterNickname.setText(R.string.no_saved_accounts);
            return;
        }
        mCharacterNickname.setText(account.username);
    }

    private void showChangeNickDialog() {
        Account account = Accounts.getCurrent();
        if (account == null) {
            Tools.swapFragment(requireActivity(), LocalLoginFragment.class, LocalLoginFragment.TAG, null);
            return;
        }
        EditText input = new EditText(requireContext());
        input.setText(account.username);
        input.setSingleLine(true);
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.mcl_change_nick)
                .setView(input)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String newNick = input.getText().toString().trim();
                    if (!newNick.isEmpty()) {
                        account.username = newNick;
                        try {
                            account.save();
                        } catch (IOException e) {
                            Tools.showError(requireContext(), e);
                        }
                        ExtraCore.setValue(ExtraConstants.REFRESH_ACCOUNT_SPINNER, true);
                        updateCharacterView();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void runInstallerWithConfirmation() {
        if(!ProgressLayout.ensureNoOngoingTasks(requireContext())) return;
        mModInstallerLauncher.launch(null);
    }
}
