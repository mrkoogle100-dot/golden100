package com.example.search;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.AurumApplication;
import com.example.data.database.entity.SearchHistoryEntity;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Local-only search ViewModel with ~200ms debounce, query cancellation,
 * and obsolete-result protection.
 */
public class SearchViewModel extends AndroidViewModel {

    private static final long DEBOUNCE_MS = 200L;

    private final SearchRepository searchRepository;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicInteger requestGeneration = new AtomicInteger(0);

    private final MutableLiveData<SearchRepository.SearchResults> results = new MutableLiveData<>(
        new SearchRepository.SearchResults("", Collections.emptyList(), Collections.emptyList(), Collections.emptyList())
    );
    private final MutableLiveData<Boolean> searching = new MutableLiveData<>(false);
    private final MutableLiveData<String> currentQuery = new MutableLiveData<>("");

    private Runnable pendingSearch;
    private Future<?> activeFuture;
    private int songLimit = 30;
    private int albumLimit = 12;
    private int artistLimit = 12;

    public SearchViewModel(@NonNull Application application) {
        super(application);
        this.searchRepository = ((AurumApplication) application).getSearchRepository();
    }

    public LiveData<SearchRepository.SearchResults> observeResults() { return results; }
    public LiveData<Boolean> observeSearching() { return searching; }
    public LiveData<String> observeCurrentQuery() { return currentQuery; }
    public LiveData<List<SearchHistoryEntity>> observeRecentSearches() { return searchRepository.observeRecentSearches(); }

    public void setQuery(@NonNull String rawQuery) {
        currentQuery.setValue(rawQuery);
        if (pendingSearch != null) {
            mainHandler.removeCallbacks(pendingSearch);
        }
        String trimmed = rawQuery.trim();
        if (trimmed.isEmpty()) {
            requestGeneration.incrementAndGet();
            if (activeFuture != null) activeFuture.cancel(true);
            searching.setValue(false);
            results.setValue(new SearchRepository.SearchResults(
                "", Collections.emptyList(), Collections.emptyList(), Collections.emptyList()
            ));
            return;
        }
        songLimit = 30;
        albumLimit = 12;
        artistLimit = 12;

        pendingSearch = () -> executeSearch(trimmed);
        mainHandler.postDelayed(pendingSearch, DEBOUNCE_MS);
    }

    public void submitQuery(@NonNull String rawQuery) {
        String trimmed = rawQuery.trim();
        if (trimmed.isEmpty()) return;
        searchRepository.saveSearchQuery(trimmed);
        if (pendingSearch != null) {
            mainHandler.removeCallbacks(pendingSearch);
        }
        executeSearch(trimmed);
    }

    public void expandCategorySongs() {
        songLimit += 50;
        String q = currentQuery.getValue();
        if (q != null && !q.trim().isEmpty()) {
            executeSearch(q.trim());
        }
    }

    public void expandCategoryAlbums() {
        albumLimit += 30;
        String q = currentQuery.getValue();
        if (q != null && !q.trim().isEmpty()) {
            executeSearch(q.trim());
        }
    }

    public void expandCategoryArtists() {
        artistLimit += 30;
        String q = currentQuery.getValue();
        if (q != null && !q.trim().isEmpty()) {
            executeSearch(q.trim());
        }
    }

    public void deleteHistoryItem(long id) {
        searchRepository.deleteSearchHistory(id);
    }

    public void clearHistory() {
        searchRepository.clearSearchHistory();
    }

    private void executeSearch(@NonNull String query) {
        final int gen = requestGeneration.incrementAndGet();
        if (activeFuture != null && !activeFuture.isDone()) {
            activeFuture.cancel(true);
        }
        searching.setValue(true);
        final int sLim = songLimit;
        final int aLim = albumLimit;
        final int rLim = artistLimit;

        activeFuture = executor.submit(() -> {
            SearchRepository.SearchResults res = searchRepository.searchLocalSync(query, sLim, aLim, rLim);
            // Obsolete-result protection
            if (gen == requestGeneration.get()) {
                results.postValue(res);
                searching.postValue(false);
            }
        });
    }

    @Override
    protected void onCleared() {
        if (pendingSearch != null) mainHandler.removeCallbacks(pendingSearch);
        if (activeFuture != null) activeFuture.cancel(true);
        executor.shutdownNow();
        super.onCleared();
    }
}
