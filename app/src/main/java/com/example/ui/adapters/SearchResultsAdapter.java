package com.example.ui.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.data.database.entity.AlbumEntity;
import com.example.data.database.entity.ArtistEntity;
import com.example.data.database.entity.SongEntity;
import com.example.data.media.ArtworkManager;
import com.example.databinding.ItemArtistBinding;
import com.example.databinding.ItemSectionHeaderBinding;
import com.example.databinding.ItemSongBinding;
import com.example.search.SearchRepository;
import com.example.ui.utils.FormatUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Multi-section local search adapter displaying Songs, Albums, and Artists categories.
 */
public class SearchResultsAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface Listener {
        void onSongClick(@NonNull SongEntity song, @NonNull List<SongEntity> allResultSongs, int songIndex);
        void onSongMoreClick(@NonNull SongEntity song, @NonNull View anchor);
        void onAlbumClick(@NonNull AlbumEntity album);
        void onArtistClick(@NonNull ArtistEntity artist);
        void onSeeAllSongs();
        void onSeeAllAlbums();
        void onSeeAllArtists();
    }

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_SONG = 1;
    private static final int TYPE_ALBUM_ROW = 2;
    private static final int TYPE_ARTIST = 3;

    private static final int CAT_SONGS = 1;
    private static final int CAT_ALBUMS = 2;
    private static final int CAT_ARTISTS = 3;

    private static class Item {
        final int viewType;
        final int category;
        final String headerTitle;
        final SongEntity song;
        final int songIndex;
        final AlbumEntity album;
        final ArtistEntity artist;

        Item(int category, String headerTitle) {
            this.viewType = TYPE_HEADER;
            this.category = category;
            this.headerTitle = headerTitle;
            this.song = null;
            this.songIndex = -1;
            this.album = null;
            this.artist = null;
        }

        Item(SongEntity song, int songIndex) {
            this.viewType = TYPE_SONG;
            this.category = CAT_SONGS;
            this.headerTitle = null;
            this.song = song;
            this.songIndex = songIndex;
            this.album = null;
            this.artist = null;
        }

        Item(AlbumEntity album) {
            this.viewType = TYPE_ALBUM_ROW;
            this.category = CAT_ALBUMS;
            this.headerTitle = null;
            this.song = null;
            this.songIndex = -1;
            this.album = album;
            this.artist = null;
        }

        Item(ArtistEntity artist) {
            this.viewType = TYPE_ARTIST;
            this.category = CAT_ARTISTS;
            this.headerTitle = null;
            this.song = null;
            this.songIndex = -1;
            this.album = null;
            this.artist = artist;
        }
    }

    private final ArtworkManager artworkManager;
    private final Listener listener;
    private final List<Item> items = new ArrayList<>();
    private List<SongEntity> currentSongs = new ArrayList<>();

    public SearchResultsAdapter(@NonNull Context context, @NonNull Listener listener) {
        this.artworkManager = ArtworkManager.getInstance(context);
        this.listener = listener;
    }

    public void submitResults(@NonNull SearchRepository.SearchResults res) {
        items.clear();
        currentSongs = new ArrayList<>(res.songs);

        if (!res.songs.isEmpty()) {
            items.add(new Item(CAT_SONGS, "Songs (" + res.songs.size() + ")"));
            for (int i = 0; i < res.songs.size(); i++) {
                items.add(new Item(res.songs.get(i), i));
            }
        }
        if (!res.albums.isEmpty()) {
            items.add(new Item(CAT_ALBUMS, "Albums (" + res.albums.size() + ")"));
            for (AlbumEntity album : res.albums) {
                items.add(new Item(album));
            }
        }
        if (!res.artists.isEmpty()) {
            items.add(new Item(CAT_ARTISTS, "Artists (" + res.artists.size() + ")"));
            for (ArtistEntity artist : res.artists) {
                items.add(new Item(artist));
            }
        }
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return items.get(position).viewType;
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_HEADER) {
            return new HeaderHolder(ItemSectionHeaderBinding.inflate(inflater, parent, false));
        } else if (viewType == TYPE_SONG) {
            return new SongHolder(ItemSongBinding.inflate(inflater, parent, false));
        }
        return new MetaHolder(ItemArtistBinding.inflate(inflater, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Item item = items.get(position);
        if (holder instanceof HeaderHolder) {
            ((HeaderHolder) holder).bind(item);
        } else if (holder instanceof SongHolder && item.song != null) {
            ((SongHolder) holder).bind(item.song, item.songIndex);
        } else if (holder instanceof MetaHolder) {
            ((MetaHolder) holder).bind(item);
        }
    }

    class HeaderHolder extends RecyclerView.ViewHolder {
        private final ItemSectionHeaderBinding binding;

        HeaderHolder(@NonNull ItemSectionHeaderBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull Item item) {
            binding.txtSectionTitle.setText(item.headerTitle);
            binding.btnSeeAll.setOnClickListener(v -> {
                if (item.category == CAT_SONGS) listener.onSeeAllSongs();
                else if (item.category == CAT_ALBUMS) listener.onSeeAllAlbums();
                else listener.onSeeAllArtists();
            });
        }
    }

    class SongHolder extends RecyclerView.ViewHolder {
        private final ItemSongBinding binding;

        SongHolder(@NonNull ItemSongBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull SongEntity song, int songIndex) {
            binding.txtTitle.setText(song.title);
            binding.txtArtist.setText(song.artist + " • " + song.album);
            binding.txtDuration.setText(FormatUtils.formatDuration(song.durationMs));
            binding.imgPlayingIndicator.setVisibility(View.GONE);
            int artPx = FormatUtils.dpToPx(binding.getRoot().getContext(), 52);
            artworkManager.loadArtwork(binding.imgArtwork, song.contentUri, song.albumId, artPx);
            binding.getRoot().setOnClickListener(v -> listener.onSongClick(song, currentSongs, songIndex));
            binding.btnMore.setOnClickListener(v -> listener.onSongMoreClick(song, v));
        }
    }

    class MetaHolder extends RecyclerView.ViewHolder {
        private final ItemArtistBinding binding;

        MetaHolder(@NonNull ItemArtistBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull Item item) {
            int artPx = FormatUtils.dpToPx(binding.getRoot().getContext(), 52);
            if (item.album != null) {
                binding.txtArtistName.setText(item.album.albumName);
                binding.txtArtistCount.setText(item.album.artistName + " • " + item.album.songCount + " songs");
                artworkManager.loadArtwork(binding.imgArtistArt, item.album.artworkSongUri, item.album.albumId, artPx);
                binding.getRoot().setOnClickListener(v -> listener.onAlbumClick(item.album));
            } else if (item.artist != null) {
                binding.txtArtistName.setText(item.artist.artistName);
                binding.txtArtistCount.setText(item.artist.songCount + " songs • " + item.artist.albumCount + " albums");
                artworkManager.loadArtwork(binding.imgArtistArt, item.artist.artworkSongUri, -1L, artPx);
                binding.getRoot().setOnClickListener(v -> listener.onArtistClick(item.artist));
            }
        }
    }
}
