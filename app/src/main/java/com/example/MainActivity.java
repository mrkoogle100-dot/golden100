package com.example;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.example.data.database.entity.SongEntity;
import com.example.databinding.ActivityMainBinding;
import com.example.player.MusicPlaybackService;
import com.example.player.PlaybackController;
import com.example.ui.home.HomeFragment;
import com.example.ui.library.LibraryFragment;
import com.example.ui.nowplaying.NowPlayingFragment;
import com.example.ui.search.SearchFragment;
import com.example.ui.settings.SettingsFragment;
import com.example.ui.utils.FormatUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

/**
 * Main host activity managing bottom navigation, persistent golden mini-player,
 * edge-to-edge window insets, runtime audio permissions, and SAF folder access.
 */
public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;
    private PlaybackController playbackController;
    private AurumApplication app;
    private int currentTabId = R.id.nav_home;
    private long lastMiniArtworkSongId = -1L;

    private final ActivityResultLauncher<String[]> permissionLauncher =
        registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
            if (hasAudioPermission()) {
                app.getLibraryScanner().startFullScan(true);
            } else {
                Toast.makeText(this, "Audio permission denied. You can still pick folders manually.", Toast.LENGTH_LONG).show();
            }
        });

    private final ActivityResultLauncher<android.net.Uri> safFolderLauncher =
        registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), treeUri -> {
            if (treeUri != null) {
                app.getFolderManager().addSafFolder(treeUri, () ->
                    runOnUiThread(() -> app.getLibraryScanner().startFullScan(hasAudioPermission()))
                );
            }
        });

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(FormatUtils.wrapWithFontScale(newBase));
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        app = (AurumApplication) getApplication();
        FormatUtils.applyActivityThemeAndFont(this);
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        applyEdgeToEdgeInsets();

        playbackController = app.getPlaybackController();

        binding.bottomNav.setOnItemSelectedListener(item -> {
            switchTab(item.getItemId());
            return true;
        });

        binding.miniPlayerCard.setOnClickListener(v -> NowPlayingFragment.show(getSupportFragmentManager()));
        binding.btnMiniPlayPause.setOnClickListener(v -> playbackController.togglePlayPause());
        binding.btnMiniNext.setOnClickListener(v -> playbackController.next());
        binding.btnMiniStop.setOnClickListener(v -> playbackController.stopPlaybackExplicitly());

        observePlaybackForMiniPlayer();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (currentTabId != R.id.nav_home) {
                    navigateToTab(R.id.nav_home);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });

        if (savedInstanceState == null) {
            switchTab(R.id.nav_home);
            // Defer initial scan or permission dialog until after initial SurfaceSyncGroup frame commits
            binding.getRoot().postDelayed(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    if (hasAudioPermission()) {
                        if (FormatUtils.isAutoScanOnLaunch(this)) {
                            app.getLibraryScanner().startFullScan(true);
                        }
                    } else {
                        requestInitialPermissionsAndScan();
                    }
                }
            }, 250L);
        }

        handleIntent(getIntent());
    }

    private void applyEdgeToEdgeInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootContainer, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            binding.fragmentContainer.setPadding(bars.left, bars.top, bars.right, 0);
            android.view.ViewGroup.LayoutParams lp = binding.bottomNavDock.getLayoutParams();
            if (lp instanceof android.view.ViewGroup.MarginLayoutParams) {
                android.view.ViewGroup.MarginLayoutParams mlp = (android.view.ViewGroup.MarginLayoutParams) lp;
                mlp.leftMargin = bars.left + FormatUtils.dpToPx(this, 12);
                mlp.rightMargin = bars.right + FormatUtils.dpToPx(this, 12);
                mlp.bottomMargin = bars.bottom + FormatUtils.dpToPx(this, 8);
                binding.bottomNavDock.setLayoutParams(mlp);
            }
            binding.bottomNav.setPadding(0, 0, 0, 0);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void observePlaybackForMiniPlayer() {
        playbackController.observeCurrentSong().observe(this, song -> {
            if (song == null) {
                binding.miniPlayerCard.setVisibility(View.GONE);
                lastMiniArtworkSongId = -1L;
                return;
            }
            binding.miniPlayerCard.setVisibility(View.VISIBLE);
            binding.txtMiniTitle.setText(song.title);
            binding.txtMiniArtist.setText(song.artist);
            if (lastMiniArtworkSongId != song.songId) {
                lastMiniArtworkSongId = song.songId;
                app.getArtworkManager().loadArtwork(
                    binding.imgMiniArtwork, song.contentUri, song.albumId, FormatUtils.dpToPx(this, 48)
                );
            }
        });

        playbackController.observeIsPlaying().observe(this, playing -> {
            boolean p = Boolean.TRUE.equals(playing);
            binding.btnMiniPlayPause.setImageResource(p ? R.drawable.ic_pause : R.drawable.ic_play);
        });

        playbackController.observePositionMs().observe(this, pos -> {
            Long dur = playbackController.observeDurationMs().getValue();
            if (pos != null && dur != null && dur > 0L) {
                int progress = (int) Math.min(1000L, (pos * 1000L) / dur);
                binding.miniProgressBar.setProgress(progress);
            } else {
                binding.miniProgressBar.setProgress(0);
            }
        });

        playbackController.observePlaybackError().observe(this, err -> {
            if (err != null && !err.isEmpty()) {
                Toast.makeText(this, err, Toast.LENGTH_SHORT).show();
                playbackController.clearPlaybackError();
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        playbackController.connect();
    }

    @Override
    protected void onStop() {
        playbackController.persistCurrentPositionNow();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (isFinishing()) {
            playbackController.disconnect();
        }
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(@Nullable Intent intent) {
        if (intent != null && intent.getBooleanExtra(MusicPlaybackService.EXTRA_OPEN_NOW_PLAYING, false)) {
            NowPlayingFragment.show(getSupportFragmentManager());
        }
    }

    public void navigateToTab(@IdRes int itemId) {
        if (binding != null && binding.bottomNav.getSelectedItemId() != itemId) {
            binding.bottomNav.setSelectedItemId(itemId);
        } else {
            switchTab(itemId);
        }
    }

    private void switchTab(@IdRes int itemId) {
        currentTabId = itemId;
        Fragment target;
        if (itemId == R.id.nav_search) {
            target = new SearchFragment();
        } else if (itemId == R.id.nav_library) {
            target = new LibraryFragment();
        } else if (itemId == R.id.nav_settings) {
            target = new SettingsFragment();
        } else {
            target = new HomeFragment();
        }
        getSupportFragmentManager()
            .beginTransaction()
            .replace(R.id.fragmentContainer, target)
            .commit();
    }

    public boolean hasAudioPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
        }
        return ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
            == PackageManager.PERMISSION_GRANTED;
    }

    public void requestAudioPermission() {
        List<String> perms = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.READ_MEDIA_AUDIO);
            perms.add(Manifest.permission.POST_NOTIFICATIONS);
        } else {
            perms.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        }
        permissionLauncher.launch(perms.toArray(new String[0]));
    }

    private void requestInitialPermissionsAndScan() {
        if (hasAudioPermission()) {
            app.getLibraryScanner().startFullScan(true);
        } else {
            requestAudioPermission();
            // Also scan any previously granted SAF folders even if MediaStore permission is pending
            Executors.newSingleThreadExecutor().execute(() -> {
                if (!app.getDatabase().folderDao().getAllFoldersSync().isEmpty()) {
                    app.getLibraryScanner().startFullScan(false);
                }
            });
        }
    }

    public void launchSafFolderPicker() {
        safFolderLauncher.launch(null);
    }
}
