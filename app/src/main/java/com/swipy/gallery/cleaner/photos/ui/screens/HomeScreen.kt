package com.swipy.gallery.cleaner.photos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.swipy.gallery.cleaner.photos.R
import com.swipy.gallery.cleaner.photos.data.prefs.AppLanguage
import com.swipy.gallery.cleaner.photos.model.AlbumBucket
import com.swipy.gallery.cleaner.photos.model.CumulativeStats
import com.swipy.gallery.cleaner.photos.model.GalleryFilter
import com.swipy.gallery.cleaner.photos.model.SortOrder
import com.swipy.gallery.cleaner.photos.model.localizedLabel
import com.swipy.gallery.cleaner.photos.ui.components.formatStorageSize
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyBlack
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyCard
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyGold
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyGoldBorder
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyOutline
import com.swipy.gallery.cleaner.photos.ui.theme.SwipySurface
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyTextPrimary
import com.swipy.gallery.cleaner.photos.viewmodel.GalleryUiState

@Composable
fun HomeScreen(
    uiState: GalleryUiState,
    cumulativeStats: CumulativeStats,
    selectedLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    onRequestPermission: () -> Unit,
    onSelectFilter: (GalleryFilter) -> Unit,
    onSelectSortOrder: (SortOrder) -> Unit,
    onStartSwiping: (forceAiRescan: Boolean) -> Unit,
    onConsumeNotificationJump: () -> Unit,
    onOpenAbout: () -> Unit,
    onClearError: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var showLanguageDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.errorMessage) {
        val msg = uiState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onClearError()
    }

    LaunchedEffect(uiState.openSmartFiltersPending, uiState.hasPermission) {
        if (uiState.openSmartFiltersPending && uiState.hasPermission) {
            listState.animateScrollToItem(3)
            onConsumeNotificationJump()
        }
    }

    if (showLanguageDialog) {
        LanguagePickerDialog(
            selectedLanguage = selectedLanguage,
            onSelect = { language ->
                showLanguageDialog = false
                onSelectLanguage(language)
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

    Scaffold(
        containerColor = SwipyBlack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (uiState.hasPermission) {
                Surface(
                    color = SwipySurface,
                    tonalElevation = 0.dp
                ) {
                    Column(modifier = Modifier.navigationBarsPadding()) {
                        HorizontalDivider(color = SwipyOutline, thickness = 1.dp)
                        if (uiState.isScanningAi) {
                            val progress = uiState.aiScanProgress
                            val statusText = when {
                                progress == null || progress.total <= 0 ->
                                    stringResource(R.string.ai_scanning_preparing)
                                uiState.activeFilter is GalleryFilter.AiTempScreenshots ->
                                    stringResource(
                                        R.string.ai_scanning_temp_screenshots,
                                        progress.processed,
                                        progress.total
                                    )
                                else ->
                                    stringResource(
                                        R.string.ai_scanning_best_shots,
                                        progress.processed,
                                        progress.total
                                    )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SwipyGold,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (progress != null && progress.total > 0) {
                                    LinearProgressIndicator(
                                        progress = { progress.fraction },
                                        color = SwipyGold,
                                        trackColor = SwipyCard,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        color = SwipyGold,
                                        trackColor = SwipyCard,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = { onStartSwiping(false) },
                            enabled = !uiState.isLoading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                                .height(54.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SwipyGold,
                                contentColor = SwipyBlack
                            )
                        ) {
                            if (uiState.isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = SwipyBlack,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = when {
                                        uiState.isScanningAi -> stringResource(R.string.ai_scanning_preparing)
                                        uiState.isScanningDuplicates -> stringResource(R.string.home_scanning_duplicates)
                                        else -> stringResource(R.string.home_loading_photos)
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Icon(Icons.Rounded.Swipe, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(
                                        R.string.home_start_swiping,
                                        uiState.activeFilter.localizedLabel()
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (!uiState.hasPermission) {
            PermissionPrompt(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                onRequestPermission = onRequestPermission,
                onOpenLanguage = { showLanguageDialog = true },
                onOpenAbout = onOpenAbout
            )
            return@Scaffold
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineLarge,
                            color = SwipyGold
                        )
                        Text(
                            text = stringResource(R.string.home_subtitle),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SwipyCard,
                            border = BorderStroke(1.dp, SwipyGoldBorder)
                        ) {
                            IconButton(onClick = { showLanguageDialog = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.Language,
                                    contentDescription = stringResource(R.string.language_section_title),
                                    tint = SwipyGold
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SwipyCard,
                            border = BorderStroke(1.dp, SwipyGoldBorder)
                        ) {
                            IconButton(onClick = onOpenAbout) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = stringResource(R.string.settings_about_title),
                                    tint = SwipyGold
                                )
                            }
                        }
                    }
                }
            }

            item {
                LifetimeStatsCard(stats = cumulativeStats)
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.home_smart_filters),
                        style = MaterialTheme.typography.titleMedium
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            SmartFilterCard(
                                title = stringResource(R.string.filter_all_photos),
                                icon = Icons.Rounded.PhotoLibrary,
                                selected = uiState.activeFilter is GalleryFilter.AllPhotos,
                                onClick = { onSelectFilter(GalleryFilter.AllPhotos) }
                            )
                        }
                        item {
                            SmartFilterCard(
                                title = stringResource(R.string.filter_screenshots_only),
                                icon = Icons.Rounded.Screenshot,
                                selected = uiState.activeFilter is GalleryFilter.ScreenshotsOnly,
                                onClick = { onSelectFilter(GalleryFilter.ScreenshotsOnly) }
                            )
                        }
                        item {
                            SmartFilterCard(
                                title = stringResource(R.string.filter_duplicates_similar),
                                icon = Icons.Rounded.FilterNone,
                                selected = uiState.activeFilter is GalleryFilter.DuplicateAndSimilar,
                                onClick = { onSelectFilter(GalleryFilter.DuplicateAndSimilar) }
                            )
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = SwipyGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.ai_section_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = SwipyTextPrimary
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SwipyGold.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, SwipyGoldBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = SwipyGold,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.ai_on_device_badge),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SwipyGold
                                )
                            }
                        }
                    }

                    Text(
                        text = stringResource(R.string.ai_section_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OfflineAiFilterCard(
                        title = stringResource(R.string.ai_filter_temp_screenshots_title),
                        description = stringResource(R.string.ai_filter_temp_screenshots_desc),
                        icon = Icons.Rounded.DocumentScanner,
                        selected = uiState.activeFilter is GalleryFilter.AiTempScreenshots,
                        cachedBadge = uiState.cachedTempScreenshotsCount?.let { count ->
                            stringResource(R.string.ai_cached_ready_count, count)
                        },
                        onClick = { onSelectFilter(GalleryFilter.AiTempScreenshots) },
                        onRescan = if (uiState.cachedTempScreenshotsCount != null && !uiState.isLoading) {
                            {
                                onSelectFilter(GalleryFilter.AiTempScreenshots)
                                onStartSwiping(true)
                            }
                        } else {
                            null
                        }
                    )

                    OfflineAiFilterCard(
                        title = stringResource(R.string.ai_filter_best_shot_title),
                        description = stringResource(R.string.ai_filter_best_shot_desc),
                        icon = Icons.Rounded.AutoFixHigh,
                        selected = uiState.activeFilter is GalleryFilter.AiBestShotPicker,
                        cachedBadge = if (uiState.cachedBestShotClusterCount != null &&
                            uiState.cachedBestShotExtraCount != null
                        ) {
                            stringResource(
                                R.string.ai_best_shot_cached_summary,
                                uiState.cachedBestShotClusterCount,
                                uiState.cachedBestShotExtraCount
                            )
                        } else {
                            null
                        },
                        onClick = { onSelectFilter(GalleryFilter.AiBestShotPicker) },
                        onRescan = if (uiState.cachedBestShotClusterCount != null && !uiState.isLoading) {
                            {
                                onSelectFilter(GalleryFilter.AiBestShotPicker)
                                onStartSwiping(true)
                            }
                        } else {
                            null
                        }
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = SwipyGold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.home_sort_order),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SortOrder.entries) { order ->
                            val isSelected = uiState.activeSortOrder == order
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSelectSortOrder(order) },
                                label = {
                                    Text(
                                        text = order.localizedLabel(),
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = SwipyCard,
                                    labelColor = SwipyTextPrimary,
                                    selectedContainerColor = SwipyGold,
                                    selectedLabelColor = SwipyBlack
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = SwipyOutline,
                                    selectedBorderColor = SwipyGold
                                )
                            )
                        }
                    }
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Collections,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = SwipyGold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.home_all_albums),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }

            if (uiState.albums.isEmpty() && !uiState.isLoading) {
                item {
                    Text(
                        text = stringResource(R.string.home_no_albums),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(uiState.albums, key = { it.bucketId }) { album ->
                    val isSelected = (uiState.activeFilter as? GalleryFilter.Album)?.bucketId == album.bucketId
                    AlbumRow(
                        album = album,
                        selected = isSelected,
                        onClick = {
                            onSelectFilter(GalleryFilter.Album(album.bucketId, album.name))
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun OfflineAiFilterCard(
    title: String,
    description: String,
    icon: ImageVector,
    selected: Boolean,
    cachedBadge: String?,
    onClick: () -> Unit,
    onRescan: (() -> Unit)?
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) SwipyGold else SwipyGoldBorder
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) SwipyGold.copy(alpha = 0.14f) else SwipyCard
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SwipyGold.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = SwipyGold,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (selected) SwipyGold else SwipyTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (cachedBadge != null || onRescan != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (cachedBadge != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = SwipySurface,
                                border = BorderStroke(1.dp, SwipyOutline)
                            ) {
                                Text(
                                    text = cachedBadge,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SwipyGold,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (onRescan != null) {
                            Surface(
                                onClick = onRescan,
                                shape = RoundedCornerShape(8.dp),
                                color = SwipySurface,
                                border = BorderStroke(1.dp, SwipyGoldBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = stringResource(R.string.ai_rescan),
                                        tint = SwipyGold,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.ai_rescan),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SwipyGold,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguagePickerDialog(
    selectedLanguage: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        containerColor = SwipyCard,
        titleContentColor = SwipyGold,
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.language_section_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLanguage.entries.forEach { lang ->
                    val label = when (lang) {
                        AppLanguage.SYSTEM -> stringResource(R.string.language_system_default)
                        AppLanguage.ENGLISH -> stringResource(R.string.language_english)
                        AppLanguage.ARABIC -> stringResource(R.string.language_arabic)
                    }
                    val isSelected = lang == selectedLanguage
                    Surface(
                        onClick = { onSelect(lang) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) SwipyGold.copy(alpha = 0.16f) else SwipySurface,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) SwipyGold else SwipyOutline
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isSelected) SwipyGold else SwipyTextPrimary,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = SwipyGold,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = SwipyGold)
            }
        }
    )
}

@Composable
private fun PermissionPrompt(
    modifier: Modifier = Modifier,
    onRequestPermission: () -> Unit,
    onOpenLanguage: () -> Unit,
    onOpenAbout: () -> Unit
) {
    Box(modifier = modifier) {
        Row(
            modifier = Modifier.align(Alignment.TopEnd),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onOpenLanguage) {
                Icon(
                    imageVector = Icons.Rounded.Language,
                    contentDescription = stringResource(R.string.language_section_title),
                    tint = SwipyGold
                )
            }
            IconButton(onClick = onOpenAbout) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = stringResource(R.string.settings_about_title),
                    tint = SwipyGold
                )
            }
        }
        Column(
            modifier = Modifier.align(Alignment.Center),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(SwipyCard),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoLibrary,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = SwipyGold
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.home_permission_title),
                style = MaterialTheme.typography.headlineMedium,
                color = SwipyTextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.home_permission_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onRequestPermission,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SwipyGold,
                    contentColor = SwipyBlack
                ),
                modifier = Modifier.height(50.dp)
            ) {
                Text(stringResource(R.string.home_permission_grant), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun LifetimeStatsCard(stats: CumulativeStats) {
    Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, SwipyGoldBorder),
        colors = CardDefaults.cardColors(
            containerColor = SwipyCard
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SwipyGold.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = SwipyGold
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = stringResource(R.string.stats_since_started),
                    style = MaterialTheme.typography.labelLarge,
                    color = SwipyGold
                )
                Text(
                    text = stringResource(
                        R.string.stats_lifetime_line,
                        stats.totalPhotosDeleted,
                        formatStorageSize(stats.totalBytesSaved)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SwipyTextPrimary
                )
            }
        }
    }
}

@Composable
private fun SmartFilterCard(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) SwipyGold else SwipyOutline
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) SwipyGold.copy(alpha = 0.14f) else SwipyCard
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) SwipyGold else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) SwipyGold else SwipyTextPrimary
            )
        }
    }
}

@Composable
private fun AlbumRow(
    album: AlbumBucket,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) SwipyGold else SwipyOutline
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) SwipyGold.copy(alpha = 0.10f) else SwipyCard
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (album.coverUri != null) {
                AsyncImage(
                    model = album.coverUri,
                    contentDescription = album.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SwipySurface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = SwipyGold)
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = album.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = SwipyTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.album_photo_count, album.photoCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Text(
                    text = stringResource(R.string.album_selected),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = SwipyGold,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
        }
    }
}
