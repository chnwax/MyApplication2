package com.example.myapplication

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@HiltViewModel
class DownloadViewModel @Inject constructor(
    private val downloadService: DownloadService,
    private val imageStore: SeriesImageStore
) : ViewModel() {

    private val _downloads = MutableStateFlow<Map<String, List<DownloadedEpisode>>>(emptyMap())
    val downloads: StateFlow<Map<String, List<DownloadedEpisode>>> = _downloads.asStateFlow()

    fun refreshDownloads() {
        _downloads.value = downloadService.listDownloads()
    }

    fun deleteDownloadedEpisode(seriesName: String, filename: String) {
        downloadService.deleteEpisode(seriesName, filename)
        refreshDownloads()
    }

    fun deleteSeriesDownloads(seriesName: String) {
        downloadService.deleteSeries(seriesName)
        refreshDownloads()
    }
}
