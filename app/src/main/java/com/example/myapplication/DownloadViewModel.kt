package com.example.myapplication

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DownloadViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloadService: DownloadService,
    private val imageStore: SeriesImageStore
) : ViewModel() {

    private val _downloads = MutableStateFlow<Map<String, List<DownloadedEpisode>>>(emptyMap())
    val downloads: StateFlow<Map<String, List<DownloadedEpisode>>> = _downloads.asStateFlow()

    // Live in-flight downloads, sourced from the running workers' published progress.
    val activeDownloads: StateFlow<List<ActiveDownload>> =
        WorkManager.getInstance(context)
            .getWorkInfosByTagFlow("anime_download")
            .map { infos ->
                infos.filter { it.state == WorkInfo.State.RUNNING }
                    .mapNotNull { info ->
                        val series = info.progress.getString(DownloadWorker.KEY_SERIES_NAME)
                        val file   = info.progress.getString(DownloadWorker.KEY_FILENAME)
                        if (series == null || file == null) return@mapNotNull null
                        ActiveDownload(
                            seriesName  = series,
                            filename    = file,
                            progress    = info.progress.getFloat(DownloadWorker.KEY_PROGRESS, 0f),
                            bytesPerSec = info.progress.getLong(DownloadWorker.KEY_SPEED, 0L),
                            etaSeconds  = info.progress.getLong(DownloadWorker.KEY_ETA, -1L)
                        )
                    }
                    .sortedBy { it.seriesName + it.filename }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun refreshDownloads() {
        viewModelScope.launch(Dispatchers.IO) {
            _downloads.value = downloadService.listDownloads()
        }
    }

    fun deleteDownloadedEpisode(seriesName: String, filename: String) {
        viewModelScope.launch(Dispatchers.IO) {
            downloadService.deleteEpisode(seriesName, filename)
            _downloads.value = downloadService.listDownloads()
        }
    }

    fun deleteSeriesDownloads(seriesName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            downloadService.deleteSeries(seriesName)
            _downloads.value = downloadService.listDownloads()
        }
    }
}
