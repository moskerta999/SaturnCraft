package git.artdeell.mojo.fragments;

import static git.artdeell.mojo.Tools.openPath;
import static git.artdeell.mojo.Tools.shareLog;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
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
import java.io.InputStream;

public class MainMenuFragment extends Fragment {
    public static final String TAG = "MainMenuFragment";

    private mcVersionSpinner mVersionSpinner;
    private View mRootView;
    private View mBottomBarView;
    private ImageView mCharacterSkinHead;
    private TextView mCharacterNickname;

    private final ActivityResultLauncher<String> mSkinPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), this::onSkinPicked);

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
        Button mCustomControlButton = view.findViewById(R.id.custom_control_button);
        Button mInstallJarButton = view.findViewById(R.id.install_jar_button);
        Button mShareLogsButton = view.findViewById(R.id.share_logs_button);
        Button mOpenDirectoryButton = view.findViewById(R.id.open_files_button);

        ImageButton mEditProfileButton = view.findViewById(R.id.edit_profile_button);
        Button mPlayButton = view.findViewById(R.id.play_button);
        mVersionSpinner = view.findViewById(R.id.mc_version_spinner);
        mCharacterSkinHead = view.findViewById(R.id.character_skin_head);
        mCharacterNickname = view.findViewById(R.id.character_nickname);
        Button mChangeSkinButton = view.findViewById(R.id.change_skin_button);
        Button mChangeNickButton = view.findViewById(R.id.change_nick_button);
        Button mLoginButton = view.findViewById(R.id.login_button);
        View mDiscordSupportButton = view.findViewById(R.id.discord_support_button);

        if (mDiscordSupportButton != null) {
            mDiscordSupportButton.setOnClickListener(v ->
                    Tools.openURL(requireActivity(), "https://discord.gg/kYjv6EWstJ"));
        }

        if (mChangeSkinButton != null) {
            mChangeSkinButton.setOnClickListener(v -> {
                if (Accounts.getCurrent() == null) {
                    Toast.makeText(requireContext(), R.string.no_saved_accounts, Toast.LENGTH_SHORT).show();
                    return;
                }
                mSkinPickerLauncher.launch("image/png");
            });
        }

        if (mChangeNickButton != null) {
            mChangeNickButton.setOnClickListener(v -> showChangeNickDialog());
        }

        if (mLoginButton != null) {
            mLoginButton.setOnClickListener(v ->
                    Tools.swapFragment(requireActivity(), SelectAuthFragment.class, SelectAuthFragment.TAG, null));
        }
        updateCharacterView();

        mNewsButton.setOnClickListener(v -> Tools.openURL(requireActivity(), Tools.URL_HOME));
        mDiscordButton.setOnClickListener(v -> Tools.openURL(requireActivity(), getString(R.string.social_media_invite)));
        mCustomControlButton.setOnClickListener(v -> startActivity(new Intent(requireContext(), CustomControlsActivity.class)));
        mInstallJarButton.setOnClickListener(v -> runInstallerWithConfirmation());
        mEditProfileButton.setOnClickListener(v -> mVersionSpinner.openProfileEditor(requireActivity()));

        mPlayButton.setOnClickListener(v -> ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true));

        mShareLogsButton.setOnClickListener((v) -> shareLog(requireContext()));

        mOpenDirectoryButton.setOnClickListener((v)-> openGameDirectory(v.getContext()));


        mNewsButton.setOnLongClickListener((v)->{
            Tools.swapFragment(requireActivity(), GamepadMapperFragment.class, GamepadMapperFragment.TAG, null);
            return true;
        });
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
        if (mCharacterNickname == null || mCharacterSkinHead == null) return;
        Account account = Accounts.getCurrent();
        if (account == null) {
            mCharacterNickname.setText(R.string.no_saved_accounts);
            mCharacterSkinHead.setImageResource(R.drawable.ic_px_edit);
            return;
        }
        mCharacterNickname.setText(account.username);
        Bitmap face = account.getSkinFace();
        if (face != null) {
            mCharacterSkinHead.setImageBitmap(face);
        } else {
            mCharacterSkinHead.setImageResource(R.drawable.ic_px_edit);
        }
    }

    private void onSkinPicked(@Nullable Uri uri) {
        if (uri == null) return;
        Account account = Accounts.getCurrent();
        if (account == null) return;
        try (InputStream is = requireContext().getContentResolver().openInputStream(uri)) {
            Bitmap skinBitmap = BitmapFactory.decodeStream(is);
            if (skinBitmap != null && account.setCustomSkin(skinBitmap)) {
                skinBitmap.recycle();
                updateCharacterView();
                Toast.makeText(requireContext(), R.string.mcl_skin_updated, Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(requireContext(), R.string.mcl_skin_failed, Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Toast.makeText(requireContext(), R.string.mcl_skin_failed, Toast.LENGTH_SHORT).show();
        }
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
                        Accounts.saveAccount(account);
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
