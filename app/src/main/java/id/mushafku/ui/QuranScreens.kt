package id.mushafku.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import id.mushafku.R
import id.mushafku.data.AudioDownloader
import id.mushafku.data.AudioPlaybackMode
import id.mushafku.data.AyatItem
import id.mushafku.data.AyatSearchHit
import id.mushafku.data.BookmarkEntry
import id.mushafku.data.DailyQuote
import id.mushafku.data.FontSizePreset
import id.mushafku.data.QariCatalog
import id.mushafku.data.QuranRepository
import id.mushafku.data.SurahDetail
import id.mushafku.data.SurahSummary
import id.mushafku.data.SurahTafsir
import id.mushafku.ui.theme.AmiriFontFamily
import id.mushafku.ui.theme.LocalExtraColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun SurahListScreen(
    surahs: List<SurahSummary>,
    dailyQuotes: List<DailyQuote>,
    error: String?,
    lastRead: Pair<Int, Int>?,
    repo: QuranRepository,
    downloader: AudioDownloader,
    selectedQariId: String,
    audioRevision: Int,
    onOpenSurah: (Int, Int?) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var translationHits by remember { mutableStateOf<List<AyatSearchHit>>(emptyList()) }
    var searchingTranslations by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    val trimmedQuery = query.trim()
    val filtered = remember(surahs, trimmedQuery) {
        val q = trimmedQuery.lowercase()
        if (q.isEmpty()) surahs
        else surahs.filter {
            it.namaLatin.lowercase().contains(q) ||
                it.arti.lowercase().contains(q) ||
                it.nomor.toString() == q
        }
    }
    LaunchedEffect(trimmedQuery) {
        searchError = null
        if (trimmedQuery.length < 3) {
            translationHits = emptyList()
            searchingTranslations = false
            return@LaunchedEffect
        }
        searchingTranslations = true
        delay(300L)
        try {
            translationHits = repo.searchTranslations(trimmedQuery, limit = TRANSLATION_SEARCH_LIMIT)
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Exception) {
            translationHits = emptyList()
            searchError = "Gagal mencari terjemahan: ${err.message ?: "kesalahan baca data"}"
        } finally {
            searchingTranslations = false
        }
    }
    val extra = LocalExtraColors.current

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = "Mushafku",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Cari surat, arti, nomor, atau terjemahan") },
                leadingIcon = {
                    Icon(painterResource(R.drawable.ic_search), contentDescription = null)
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = "Hapus pencarian")
                        }
                    }
                },
            )
        }

        if (error != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                color = extra.warningContainer,
                shape = MaterialTheme.shapes.medium,
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_warning),
                        contentDescription = null,
                        tint = extra.onWarningContainer,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(error, color = extra.onWarningContainer, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        if (dailyQuotes.isNotEmpty() && query.isBlank()) {
            val todayQuote = remember(dailyQuotes) {
                val idx = Math.floorMod(LocalDate.now().toEpochDay().toInt(), dailyQuotes.size)
                dailyQuotes[idx]
            }
            DailyQuoteCard(
                quote = todayQuote,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        if (lastRead != null && query.isBlank()) {
            val lrSurah = surahs.firstOrNull { it.nomor == lastRead.first }
            if (lrSurah != null) {
                Surface(
                    onClick = { onOpenSurah(lrSurah.nomor, lastRead.second) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Terakhir dibaca",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                "${lrSurah.namaLatin} · Ayat ${lastRead.second}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Text(
                            "Lanjutkan",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
        }

        if (surahs.isEmpty() && error == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (filtered.isEmpty() && translationHits.isEmpty() && !searchingTranslations) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    when {
                        searchError != null -> searchError!!
                        trimmedQuery.length < 3 -> "Tidak ada surat yang cocok dengan \"$trimmedQuery\". Ketik minimal 3 huruf untuk mencari terjemahan."
                        else -> "Tidak ada surat atau terjemahan yang cocok dengan \"$trimmedQuery\"."
                    },
                    color = if (searchError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = floatingBarBottomSpace()),
            ) {
                items(filtered, key = { it.nomor }) { surah ->
                    val offlineReady = remember(surah.nomor, selectedQariId, audioRevision) {
                        downloader.isDownloaded(selectedQariId, surah.nomor)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenSurah(surah.nomor, null) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            modifier = Modifier.size(36.dp),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    surah.nomor.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    surah.namaLatin,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (offlineReady) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        painter = painterResource(R.drawable.ic_check),
                                        contentDescription = "Audio tersedia offline",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            Text(
                                "${surah.arti} · ${surah.jumlahAyat} ayat",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                surah.nama,
                                fontFamily = AmiriFontFamily,
                                fontSize = 20.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 64.dp, end = 16.dp),
                        color = extra.divider,
                    )
                }
                if (trimmedQuery.length >= 3) {
                    item(key = "translation-header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                if (searchingTranslations) {
                                    "Mencari di terjemahan..."
                                } else {
                                    "Hasil terjemahan (${translationHits.size}${if (translationHits.size >= TRANSLATION_SEARCH_LIMIT) "+" else ""})"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (searchingTranslations) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                    items(
                        translationHits,
                        key = { "hit-${it.surahNumber}-${it.ayatNumber}" },
                    ) { hit ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenSurah(hit.surahNumber, hit.ayatNumber) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                "${hit.surahName} · Ayat ${hit.ayatNumber}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                hit.textIndonesia,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = extra.divider,
                        )
                    }
                    if (!searchingTranslations && translationHits.size >= TRANSLATION_SEARCH_LIMIT) {
                        item(key = "translation-limit") {
                            Text(
                                "Menampilkan $TRANSLATION_SEARCH_LIMIT hasil pertama. Perjelas kata kunci.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyQuoteCard(
    quote: DailyQuote,
    modifier: Modifier = Modifier,
) {
    var showFullQuote by remember(quote) { mutableStateOf(false) }
    var isTruncated by remember(quote) { mutableStateOf(false) }
    val kindLabel = if (quote.kind == "ayat") "Ayat Hari Ini" else "Hadits Hari Ini"

    Surface(
        onClick = { showFullQuote = true },
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    kindLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    quote.source,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                quote.text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { isTruncated = it.hasVisualOverflow },
            )
            if (isTruncated) {
                Text(
                    "Ketuk untuk baca lengkap",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }

    if (showFullQuote) {
        AlertDialog(
            onDismissRequest = { showFullQuote = false },
            title = { Text(kindLabel) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        quote.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        quote.source,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showFullQuote = false }) { Text("Tutup") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SurahReaderScreen(
    surahNumber: Int,
    initialAyat: Int?,
    summary: SurahSummary?,
    repo: QuranRepository,
    downloader: AudioDownloader,
    audioRevision: Int,
    selectedQariId: String,
    fontSize: FontSizePreset,
    showLatin: Boolean,
    showTranslation: Boolean,
    keepScreenOn: Boolean,
    fullReadMode: Boolean,
    audioPlaybackMode: AudioPlaybackMode,
    lastRead: Pair<Int, Int>?,
    bookmarks: List<BookmarkEntry>,
    playback: PlaybackState,
    downloadProgress: Float?,
    ayahDownloadProgress: Map<String, Float>,
    batchAyahStatus: Pair<Int, Int>?,
    onBack: () -> Unit,
    onSelectQari: (String) -> Unit,
    onToggleFullReadMode: () -> Unit,
    onCycleAudioPlaybackMode: () -> Unit,
    onPlayToggle: (SurahSummary) -> Unit,
    onPlayFromAyat: (SurahSummary, Int) -> Unit,
    onDownload: (SurahSummary) -> Unit,
    onDeleteAudio: (SurahSummary) -> Unit,
    onPlayAyahToggle: (SurahSummary, Int) -> Unit,
    onDownloadAyah: (SurahSummary, Int) -> Unit,
    onDeleteAyah: (SurahSummary, Int) -> Unit,
    onToggleBatchAyahs: (SurahSummary) -> Unit,
    onDeleteAllAyahs: (SurahSummary) -> Unit,
    onToggleBookmark: (BookmarkEntry) -> Unit,
    onMarkLastRead: (Int, Int) -> Unit,
    onMessage: (String) -> Unit,
) {
    var detail by remember(surahNumber) { mutableStateOf<SurahDetail?>(null) }
    var tafsir by remember(surahNumber) { mutableStateOf<SurahTafsir?>(null) }
    var loadError by remember(surahNumber) { mutableStateOf<String?>(null) }
    var tafsirAyat by remember { mutableStateOf<Int?>(null) }
    var shareTargetAyat by remember { mutableStateOf<AyatItem?>(null) }
    var showQariDialog by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var showFullControls by remember(fullReadMode) { mutableStateOf(true) }
    var confirmDeleteAllAyahs by remember { mutableStateOf(false) }
    var pendingAnchorAyat by remember(surahNumber) { mutableStateOf<Int?>(null) }
    var consumedInitialAyat by remember(surahNumber, initialAyat) { mutableStateOf(false) }

    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val mushafListState = rememberLazyListState()
    val extra = LocalExtraColors.current

    val currentMediaId = "$selectedQariId:$surahNumber"
    val playingAyat = playingAyatForSurah(playback.mediaId, selectedQariId, surahNumber)
    val isThisPlaying = (playback.mediaId == currentMediaId || playingAyat != null) && playback.isPlaying
    val lastReadAyat = lastRead?.takeIf { it.first == surahNumber }?.second
    val activeAyat = playingAyat ?: lastReadAyat ?: 1

    val visibleAyatNow: () -> Int? = {
        val loaded = detail
        if (loaded == null) {
            null
        } else if (fullReadMode) {
            val chunkIdx = (mushafListState.firstVisibleItemIndex - 1).coerceAtLeast(0)
            loaded.ayat.getOrNull(chunkIdx * MUSHAF_CHUNK_SIZE)?.nomorAyat
        } else {
            loaded.ayat.getOrNull(listState.firstVisibleItemIndex)?.nomorAyat
        }
    }

    val toggleFullWithAnchor: () -> Unit = {
        val anchor = playingAyat ?: visibleAyatNow() ?: lastReadAyat ?: 1
        pendingAnchorAyat = anchor
        if (playingAyat == null) onMarkLastRead(surahNumber, anchor)
        onToggleFullReadMode()
    }

    val latestVisibleAyat by rememberUpdatedState(visibleAyatNow)
    val latestPlayingAyat by rememberUpdatedState(playingAyat)
    val latestOnMarkLastRead by rememberUpdatedState(onMarkLastRead)

    DisposableEffect(surahNumber) {
        onDispose {
            if (latestPlayingAyat == null) {
                latestVisibleAyat()?.let { latestOnMarkLastRead(surahNumber, it) }
            }
        }
    }

    DisposableEffect(view, keepScreenOn) {
        val prev = view.keepScreenOn
        if (keepScreenOn) view.keepScreenOn = true
        onDispose { view.keepScreenOn = prev }
    }

    DisposableEffect(view, context, fullReadMode) {
        val window = context.findActivity()?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        if (fullReadMode && insetsController != null) {
            insetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (fullReadMode && insetsController != null) {
                insetsController.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    BackHandler(enabled = fullReadMode) {
        toggleFullWithAnchor()
    }

    LaunchedEffect(surahNumber) {
        runCatching {
            detail = repo.getSurah(surahNumber)
            tafsir = repo.getTafsir(surahNumber)
            val target = initialAyat ?: if (lastRead?.first != surahNumber) 1 else null
            if (target != null) onMarkLastRead(surahNumber, target)
        }.onFailure {
            loadError = "Gagal memuat surat: ${it.message}"
        }
    }

    LaunchedEffect(detail, initialAyat, fullReadMode, pendingAnchorAyat) {
        val loaded = detail ?: return@LaunchedEffect
        val target = pendingAnchorAyat ?: if (!consumedInitialAyat && initialAyat != null) {
            consumedInitialAyat = true
            initialAyat
        } else {
            return@LaunchedEffect
        }
        pendingAnchorAyat = null
        val index = loaded.ayat.indexOfFirst { it.nomorAyat == target }
        if (index >= 0) {
            if (fullReadMode) {
                mushafListState.scrollToItem(1 + index / MUSHAF_CHUNK_SIZE)
            } else {
                listState.scrollToItem(index)
            }
        }
    }

    LaunchedEffect(playingAyat, detail, fullReadMode) {
        val loaded = detail ?: return@LaunchedEffect
        val target = playingAyat ?: return@LaunchedEffect
        val idx = loaded.ayat.indexOfFirst { it.nomorAyat == target }
        if (idx < 0) return@LaunchedEffect
        onMarkLastRead(surahNumber, target)
        if (fullReadMode) {
            mushafListState.animateScrollToItem(1 + idx / MUSHAF_CHUNK_SIZE)
        } else {
            listState.animateScrollToItem(idx)
        }
    }

    LaunchedEffect(listState, mushafListState, detail, fullReadMode, playingAyat) {
        val loaded = detail ?: return@LaunchedEffect
        if (playingAyat != null) return@LaunchedEffect
        snapshotFlow {
            val isScrolling = if (fullReadMode) mushafListState.isScrollInProgress else listState.isScrollInProgress
            if (isScrolling) {
                null
            } else if (fullReadMode) {
                val chunkIdx = (mushafListState.firstVisibleItemIndex - 1).coerceAtLeast(0)
                loaded.ayat.getOrNull(chunkIdx * MUSHAF_CHUNK_SIZE)?.nomorAyat
            } else {
                loaded.ayat.getOrNull(listState.firstVisibleItemIndex)?.nomorAyat
            }
        }
            .distinctUntilChanged()
            .drop(1)
            .collect { visibleAyat ->
                if (visibleAyat != null) {
                    delay(250L)
                    onMarkLastRead(surahNumber, visibleAyat)
                }
            }
    }
    var isDownloaded by remember(surahNumber, selectedQariId) { mutableStateOf(false) }
    var offlineAyahs by remember(surahNumber, selectedQariId) { mutableStateOf<Set<Int>>(emptySet()) }
    LaunchedEffect(surahNumber, selectedQariId, audioRevision) {
        val (fullReady, ayahSet) = withContext(Dispatchers.IO) {
            downloader.isDownloaded(selectedQariId, surahNumber) to
                downloader.downloadedAyahNumbers(selectedQariId, surahNumber)
        }
        isDownloaded = fullReady
        offlineAyahs = ayahSet
    }
    val ayahOfflineCount = offlineAyahs.size
    val localSummary = summary ?: detail?.let {
        SurahSummary(it.nomor, it.nama, it.namaLatin, it.jumlahAyat, it.tempatTurun, it.arti, it.audioFull)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!fullReadMode) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(painterResource(R.drawable.ic_back), contentDescription = "Kembali")
                        }
                    },
                    title = {
                        Column {
                            Text(
                                localSummary?.namaLatin ?: "Surat $surahNumber",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (localSummary != null) {
                                Text(
                                    "${localSummary.tempatTurun} · ${localSummary.jumlahAyat} ayat",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    actions = {
                        if (localSummary != null) {
                            TextButton(onClick = { showJumpDialog = true }) {
                                Text("Ayat")
                            }
                        }
                        IconButton(onClick = toggleFullWithAnchor) {
                            Icon(
                                painterResource(R.drawable.ic_fullscreen),
                                contentDescription = "Mode baca penuh",
                            )
                        }
                    },
                )
                HorizontalDivider(color = extra.divider)

                if (localSummary != null) {
                    Surface(color = MaterialTheme.colorScheme.surface) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(onClick = { onPlayToggle(localSummary) }) {
                                    Icon(
                                        painter = painterResource(if (isThisPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                                        contentDescription = if (isThisPlaying) "Jeda murottal" else "Putar murottal",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { showQariDialog = true }
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        QariCatalog.byId(selectedQariId).name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        when {
                                            downloadProgress != null -> "Mengunduh full ${(downloadProgress * 100).toInt()}%"
                                            isDownloaded -> "Full offline · ketuk ganti qari"
                                            playback.mediaId == currentMediaId && playback.isBuffering -> "Memuat audio..."
                                            else -> "Full online · ketuk ganti qari"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                TextButton(onClick = onCycleAudioPlaybackMode) {
                                    Text(audioPlaybackMode.label)
                                }
                                if (isDownloaded) {
                                    IconButton(onClick = { onDeleteAudio(localSummary) }) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_trash),
                                            contentDescription = "Hapus audio offline",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                } else if (downloadProgress == null) {
                                    IconButton(onClick = { onDownload(localSummary) }) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_download),
                                            contentDescription = "Unduh audio surat",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                            if (downloadProgress != null) {
                                LinearProgressIndicator(
                                    progress = { downloadProgress },
                                    modifier = Modifier.fillMaxWidth().height(2.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            HorizontalDivider(color = extra.divider)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    if (batchAyahStatus != null) {
                                        "Mengunduh per ayat ${batchAyahStatus.first}/${batchAyahStatus.second}"
                                    } else {
                                        "Per ayat: $ayahOfflineCount/${localSummary.jumlahAyat} offline"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Row {
                                    if (ayahOfflineCount > 0 && batchAyahStatus == null) {
                                        TextButton(onClick = { confirmDeleteAllAyahs = true }) {
                                            Text("Hapus ayat", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    if (batchAyahStatus != null || ayahOfflineCount < localSummary.jumlahAyat) {
                                        TextButton(onClick = { onToggleBatchAyahs(localSummary) }) {
                                            Text(if (batchAyahStatus != null) "Batalkan" else "Unduh semua ayat")
                                        }
                                    }
                                }
                            }
                            if (batchAyahStatus != null && batchAyahStatus.second > 0) {
                                LinearProgressIndicator(
                                    progress = { batchAyahStatus.first.toFloat() / batchAyahStatus.second.toFloat() },
                                    modifier = Modifier.fillMaxWidth().height(2.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = extra.divider)
                }
            }

            val loaded = detail
            when {
                loadError != null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(loadError!!, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                }
                loaded == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
                fullReadMode -> {
                    val chunks = remember(loaded.ayat) { loaded.ayat.chunked(MUSHAF_CHUNK_SIZE) }
                    val markerColor = MaterialTheme.colorScheme.primary
                    val activeBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    val activeFg = MaterialTheme.colorScheme.onPrimaryContainer
                    val rukuColor = MaterialTheme.colorScheme.primary
                    val rukuSize = (fontSize.arabSp * 0.6f).sp
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = mushafListState,
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { showFullControls = !showFullControls },
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 28.dp),
                        ) {
                            item(key = "mushaf-header") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Text(
                                            text = loaded.nama,
                                            fontFamily = AmiriFontFamily,
                                            fontSize = (fontSize.arabSp + 8).sp,
                                            color = MaterialTheme.colorScheme.onBackground,
                                        )
                                    }
                                    Text(
                                        "${loaded.namaLatin} · ${loaded.tempatTurun} · ${loaded.jumlahAyat} ayat",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (loaded.nomor != 1 && loaded.nomor != 9) {
                                        Spacer(Modifier.height(8.dp))
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                            Text(
                                                text = "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ",
                                                fontFamily = AmiriFontFamily,
                                                fontSize = fontSize.arabSp.sp,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    HorizontalDivider(color = extra.divider)
                                }
                            }
                            items(chunks.size, key = { "chunk-$it" }) { chunkIdx ->
                                val chunk = chunks[chunkIdx]
                                val paragraph = remember(chunk, markerColor, activeBg, activeFg, playingAyat, lastReadAyat, rukuSize) {
                                    buildAnnotatedString {
                                        chunk.forEachIndexed { idx, ayat ->
                                            val isPlayingAyat = playingAyat == ayat.nomorAyat
                                            val isMarked = playingAyat == null && lastReadAyat == ayat.nomorAyat
                                            val start = length
                                            appendArabicWithRuku(
                                                builder = this,
                                                raw = ayat.teksArab.trim(),
                                                rukuColor = if (isPlayingAyat) activeFg else rukuColor,
                                                rukuSize = rukuSize,
                                            )
                                            append("\u00A0")
                                            withStyle(
                                                SpanStyle(
                                                    color = if (isPlayingAyat) activeFg else markerColor,
                                                    fontWeight = if (isMarked || isPlayingAyat) FontWeight.Bold else FontWeight.Normal,
                                                ),
                                            ) {
                                                append("\u06DD")
                                                append(toArabicDigits(ayat.nomorAyat))
                                            }
                                            if (isPlayingAyat) {
                                                addStyle(SpanStyle(color = activeFg, background = activeBg), start, length)
                                            } else if (isMarked) {
                                                addStyle(SpanStyle(background = activeBg.copy(alpha = 0.25f)), start, length)
                                            }
                                            if (idx < chunk.lastIndex) append("  ")
                                        }
                                    }
                                }
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    Text(
                                        text = paragraph,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        fontFamily = AmiriFontFamily,
                                        fontSize = fontSize.arabSp.sp,
                                        lineHeight = (fontSize.arabLineHeightSp + 8).sp,
                                        textAlign = TextAlign.Right,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                }
                            }
                            item(key = "mushaf-bottom-pad") {
                                Spacer(Modifier.height(72.dp))
                            }
                        }
                        LinearProgressIndicator(
                            progress = { (activeAyat.toFloat() / loaded.jumlahAyat.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(2.dp).align(Alignment.TopCenter),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.Transparent,
                        )
                    }
                }
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                ) {
                    items(loaded.ayat, key = { it.nomorAyat }) { ayat ->
                        val bookmarked = bookmarks.any { it.surah == surahNumber && it.ayat == ayat.nomorAyat }
                        val ayahKey = "$selectedQariId:$surahNumber:${ayat.nomorAyat}"
                        val ayahOffline = ayat.nomorAyat in offlineAyahs
                        val isPlayingThis = playback.mediaId == ayahKey && playback.isPlaying
                        val isCurrentAudio = playingAyat == ayat.nomorAyat
                        val isLastRead = playingAyat == null && lastReadAyat == ayat.nomorAyat
                        AyatRow(
                            surahName = loaded.namaLatin,
                            surahNumber = surahNumber,
                            ayat = ayat,
                            fontSize = fontSize,
                            showLatin = showLatin,
                            showTranslation = showTranslation,
                            bookmarked = bookmarked,
                            ayahOffline = ayahOffline,
                            ayahPlaying = isPlayingThis,
                            isActiveAudio = isCurrentAudio,
                            isLastRead = isLastRead,
                            ayahProgress = ayahDownloadProgress[ayahKey],
                            onPlayAyah = { localSummary?.let { onPlayAyahToggle(it, ayat.nomorAyat) } },
                            onDownloadAyah = { localSummary?.let { onDownloadAyah(it, ayat.nomorAyat) } },
                            onDeleteAyah = { localSummary?.let { onDeleteAyah(it, ayat.nomorAyat) } },
                            onOpenTafsir = {
                                onMarkLastRead(surahNumber, ayat.nomorAyat)
                                tafsirAyat = ayat.nomorAyat
                            },
                            onShareAyah = { shareTargetAyat = ayat },
                            onToggleBookmark = {
                                onMarkLastRead(surahNumber, ayat.nomorAyat)
                                onToggleBookmark(
                                    BookmarkEntry(
                                        surah = surahNumber,
                                        surahName = loaded.namaLatin,
                                        ayat = ayat.nomorAyat,
                                        previewArab = ayat.teksArab.replace("\u08D6", "ع").take(70),
                                        savedAtMillis = System.currentTimeMillis(),
                                    ),
                                )
                            },
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = extra.divider,
                        )
                    }
                }
            }
        }

        if (fullReadMode) {
            AnimatedVisibility(
                visible = showFullControls,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp),
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 4.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        TextButton(onClick = toggleFullWithAnchor) {
                            Text("Keluar Full")
                        }
                        if (localSummary != null) {
                            TextButton(onClick = { showJumpDialog = true }) {
                                Text(
                                    if (playingAyat != null) {
                                        "Ayat $playingAyat/${localSummary.jumlahAyat}"
                                    } else {
                                        "Ayat $activeAyat/${localSummary.jumlahAyat}"
                                    },
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (isThisPlaying || playingAyat != null) {
                                        onPlayToggle(localSummary)
                                    } else {
                                        onPlayFromAyat(localSummary, activeAyat)
                                    }
                                },
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (isThisPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                                    ),
                                    contentDescription = if (isThisPlaying) "Jeda murottal" else "Putar dari ayat $activeAyat",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showJumpDialog && localSummary != null) {
        JumpToAyatDialog(
            maxAyat = localSummary.jumlahAyat,
            onJump = { targetAyat ->
                showJumpDialog = false
                onMarkLastRead(surahNumber, targetAyat)
                scope.launch {
                    if (fullReadMode) {
                        mushafListState.scrollToItem(1 + (targetAyat - 1) / MUSHAF_CHUNK_SIZE)
                    } else {
                        listState.scrollToItem(targetAyat - 1)
                    }
                }
            },
            onDismiss = { showJumpDialog = false },
        )
    }

    val pendingShare = shareTargetAyat
    if (pendingShare != null && localSummary != null) {
        val formatted = remember(pendingShare, localSummary) {
            formatAyatShareText(localSummary.namaLatin, surahNumber, pendingShare)
        }
        AlertDialog(
            onDismissRequest = { shareTargetAyat = null },
            title = { Text("${localSummary.namaLatin} · Ayat ${pendingShare.nomorAyat}") },
            text = {
                Text(
                    "Salin ke papan klip atau bagikan teks Arab, Latin, dan terjemahan.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        shareTargetAyat = null
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(ClipData.newPlainText("Ayat", formatted))
                        onMessage("Ayat disalin.")
                    },
                ) {
                    Text("Salin")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        shareTargetAyat = null
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, formatted)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(intent, "Bagikan ayat"))
                        }.onFailure {
                            onMessage("Tidak ada aplikasi untuk membagikan teks.")
                        }
                    },
                ) {
                    Text("Bagikan")
                }
            },
        )
    }

    if (confirmDeleteAllAyahs && localSummary != null) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAllAyahs = false },
            title = { Text("Hapus audio per ayat?") },
            text = {
                Text(
                    "Menghapus $ayahOfflineCount file audio ayat ${localSummary.namaLatin} dari penyimpanan offline.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAllAyahs = false }) { Text("Batal") }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteAllAyahs = false
                        onDeleteAllAyahs(localSummary)
                    },
                ) {
                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }

    if (showQariDialog) {
        QariPickerDialog(
            selectedQariId = selectedQariId,
            onSelectQari = { id ->
                onSelectQari(id)
                showQariDialog = false
            },
            onDismiss = { showQariDialog = false },
        )
    }

    val activeTafsirAyat = tafsirAyat
    if (activeTafsirAyat != null) {
        val text = tafsir?.tafsir?.firstOrNull { it.ayat == activeTafsirAyat }?.teks
            ?: "Tafsir tidak tersedia untuk ayat ini."
        ModalBottomSheet(
            onDismissRequest = { tafsirAyat = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
                Text(
                    "Tafsir ${localSummary?.namaLatin ?: ""} · Ayat $activeTafsirAyat",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "Kemenag RI via EQuran.id",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
fun QariPickerDialog(
    selectedQariId: String,
    onSelectQari: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pilih Qari") },
        text = {
            Column {
                QariCatalog.all.forEach { qari ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectQari(qari.id) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = qari.id == selectedQariId,
                            onClick = { onSelectQari(qari.id) },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(qari.name, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        },
    )
}

@Composable
private fun AyatRow(
    surahName: String,
    surahNumber: Int,
    ayat: AyatItem,
    fontSize: FontSizePreset,
    showLatin: Boolean,
    showTranslation: Boolean,
    bookmarked: Boolean,
    ayahOffline: Boolean,
    ayahPlaying: Boolean,
    isActiveAudio: Boolean,
    isLastRead: Boolean,
    ayahProgress: Float?,
    onPlayAyah: () -> Unit,
    onDownloadAyah: () -> Unit,
    onDeleteAyah: () -> Unit,
    onOpenTafsir: () -> Unit,
    onShareAyah: () -> Unit,
    onToggleBookmark: () -> Unit,
) {
    val rowBg = if (isActiveAudio) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    } else {
        Color.Transparent
    }
    val badgeBg = when {
        isActiveAudio -> MaterialTheme.colorScheme.primary
        isLastRead -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeFg = when {
        isActiveAudio -> MaterialTheme.colorScheme.onPrimary
        isLastRead -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = badgeBg,
            ) {
                Text(
                    text = "$surahNumber:${ayat.nomorAyat}",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = badgeFg,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPlayAyah) {
                    Icon(
                        painter = painterResource(if (ayahPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                        contentDescription = if (ayahPlaying) {
                            "Jeda ayat ${ayat.nomorAyat}"
                        } else {
                            "Putar ayat ${ayat.nomorAyat}"
                        },
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                if (ayahProgress != null) {
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            progress = { ayahProgress },
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else if (ayahOffline) {
                    IconButton(onClick = onDeleteAyah) {
                        Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = "Audio ayat ${ayat.nomorAyat} tersedia offline, ketuk untuk hapus",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else {
                    IconButton(onClick = onDownloadAyah) {
                        Icon(
                            painter = painterResource(R.drawable.ic_download),
                            contentDescription = "Unduh audio ayat ${ayat.nomorAyat}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onOpenTafsir) {
                    Icon(
                        painterResource(R.drawable.ic_tafsir),
                        contentDescription = "Tafsir $surahName ayat ${ayat.nomorAyat}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onShareAyah) {
                    Icon(
                        painterResource(R.drawable.ic_share),
                        contentDescription = "Salin atau bagikan $surahName ayat ${ayat.nomorAyat}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onToggleBookmark) {
                    Icon(
                        painter = painterResource(
                            if (bookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
                        ),
                        contentDescription = if (bookmarked) {
                            "Hapus bookmark $surahName ayat ${ayat.nomorAyat}"
                        } else {
                            "Simpan bookmark $surahName ayat ${ayat.nomorAyat}"
                        },
                        tint = if (bookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (isActiveAudio || isLastRead) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    isActiveAudio && ayahPlaying -> "Sedang diputar"
                    isActiveAudio -> "Audio aktif"
                    else -> "Terakhir dibaca"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (isActiveAudio) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(14.dp))
        val rukuColor = MaterialTheme.colorScheme.primary
        val rukuSize = (fontSize.arabSp * 0.6f).sp
        val arabText = remember(ayat.teksArab, rukuColor, rukuSize) {
            buildAnnotatedString {
                appendArabicWithRuku(this, ayat.teksArab, rukuColor, rukuSize)
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Text(
                text = arabText,
                modifier = Modifier.fillMaxWidth(),
                fontFamily = AmiriFontFamily,
                fontSize = fontSize.arabSp.sp,
                lineHeight = fontSize.arabLineHeightSp.sp,
                textAlign = TextAlign.Right,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        if (showLatin) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = ayat.teksLatin,
                fontSize = fontSize.latinSp.sp,
                lineHeight = (fontSize.latinSp + 8).sp,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (showTranslation) {
            Spacer(Modifier.height(if (showLatin) 6.dp else 12.dp))
            Text(
                text = ayat.teksIndonesia,
                fontSize = fontSize.translationSp.sp,
                lineHeight = (fontSize.translationSp + 8).sp,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

@Composable
private fun JumpToAyatDialog(
    maxAyat: Int,
    onJump: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lompat ke Ayat") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it.filter(Char::isDigit).take(3)
                        error = null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    placeholder = { Text("Nomor ayat (1–$maxAyat)") },
                    isError = error != null,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Text(
                        error!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val num = input.toIntOrNull()
                    if (num != null && num in 1..maxAyat) {
                        onJump(num)
                    } else {
                        error = "Masukkan angka 1–$maxAyat."
                    }
                },
            ) {
                Text("Lompat")
            }
        },
    )
}

internal fun formatAyatShareText(surahName: String, surahNumber: Int, ayat: AyatItem): String =
    buildString {
        appendLine(ayat.teksArab)
        appendLine()
        appendLine(ayat.teksLatin)
        appendLine()
        appendLine("\"${ayat.teksIndonesia}\"")
        append("— QS. $surahName ($surahNumber): ${ayat.nomorAyat}")
    }

internal fun toArabicDigits(value: Int): String =
    value.toString().map { ch ->
        if (ch in '0'..'9') ('\u0660' + (ch - '0')) else ch
    }.joinToString("")

internal fun playingAyatForSurah(mediaId: String?, qariId: String, surahNumber: Int): Int? {
    val parts = mediaId?.split(":") ?: return null
    if (parts.size != 3) return null
    if (parts[0] != qariId || parts[1].toIntOrNull() != surahNumber) return null
    return parts[2].toIntOrNull()
}

// Render Kemenag ruku' marker U+08D6 as small 'ع' because bundled Amiri omits glyph U+08D6.
private fun appendArabicWithRuku(
    builder: AnnotatedString.Builder,
    raw: String,
    rukuColor: Color,
    rukuSize: TextUnit,
) {
    if ('\u08D6' !in raw) {
        builder.append(raw)
        return
    }
    val segments = raw.split('\u08D6')
    segments.forEachIndexed { idx, segment ->
        builder.append(segment)
        if (idx < segments.lastIndex) {
            builder.withStyle(SpanStyle(color = rukuColor, fontSize = rukuSize)) {
                append('ع')
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private const val MUSHAF_CHUNK_SIZE = 10
private const val TRANSLATION_SEARCH_LIMIT = 40
