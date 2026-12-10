package com.swipy.gallery.cleaner.photos.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.swipy.gallery.cleaner.photos.R
import com.swipy.gallery.cleaner.photos.model.GalleryFilter
import com.swipy.gallery.cleaner.photos.model.PhotoItem
import com.swipy.gallery.cleaner.photos.model.SimilarityType
import com.swipy.gallery.cleaner.photos.model.localizedLabel
import com.swipy.gallery.cleaner.photos.ui.components.formatStorageSize
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyBlack
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyCard
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyDeleteRed
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyGold
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyGoldBorder
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyKeepGreen
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyTextPrimary
import com.swipy.gallery.cleaner.photos.viewmodel.GalleryUiState
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val SwipeDeleteOverlayColor = Color(0xD9FF2D55)
private val SwipeKeepOverlayColor = Color(0xD928CD41)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeScreen(
    uiState: GalleryUiState,
    onBack: () -> Unit,
    onSwipeLeftDelete: () -> Unit,
    onSwipeRightKeep: () -> Unit,
    onUndo: () -> Unit,
    onOpenReview: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var hasAutoNavigatedToReview by rememberSaveable(
        uiState.queue.size,
        uiState.activeFilter.toString()
    ) { mutableStateOf(false) }

    LaunchedEffect(uiState.isBatchComplete, uiState.currentIndex) {
        if (!uiState.isBatchComplete) {
            hasAutoNavigatedToReview = false
        } else if (!hasAutoNavigatedToReview) {
            hasAutoNavigatedToReview = true
            onOpenReview()
        }
    }

    Scaffold(
        containerColor = SwipyBlack,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SwipyBlack,
                    titleContentColor = SwipyTextPrimary,
                    navigationIconContentColor = SwipyTextPrimary
                ),
                title = {
                    Column {
                        Text(
                            text = uiState.activeFilter.localizedLabel(),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${uiState.activeSortOrder.localizedLabel()} • ${
                                if (uiState.queue.isEmpty()) "0 / 0"
                                else "${(uiState.currentIndex + 1).coerceAtMost(uiState.queue.size)} / ${uiState.queue.size}"
                            }",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                actions = {
                    if (uiState.markedForDeletion.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = onOpenReview,
                            modifier = Modifier.padding(end = 8.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = SwipyGold
                            ),
                            border = BorderStroke(1.dp, SwipyGoldBorder)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.swipe_review_count,
                                    uiState.markedForDeletion.size
                                ),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (uiState.queue.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.swipe_no_photos_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = SwipyTextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.swipe_no_photos_body),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = onBack,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SwipyGold,
                            contentColor = SwipyBlack
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.swipe_back_to_home),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            return@Scaffold
        }

        if (uiState.isBatchComplete || uiState.currentPhoto == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = SwipyGold,
                        modifier = Modifier.size(64.dp)
                    )
                    Text(
                        text = stringResource(R.string.swipe_batch_complete_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = SwipyTextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(
                            R.string.swipe_batch_complete_body,
                            uiState.markedForDeletion.size
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (uiState.markedForDeletion.isNotEmpty()) {
                        Button(
                            onClick = onOpenReview,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SwipyGold,
                                contentColor = SwipyBlack
                            )
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.swipe_open_review,
                                    uiState.markedForDeletion.size
                                ),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Button(
                            onClick = onBack,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SwipyGold,
                                contentColor = SwipyBlack
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.swipe_back_to_home),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (uiState.canUndo) {
                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUndo()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, SwipyGoldBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SwipyGold)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.swipe_undo_last),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
            return@Scaffold
        }

        val currentPhoto = uiState.currentPhoto ?: return@Scaffold
        val nextPhoto = uiState.nextPhoto

        val offsetX = remember(currentPhoto.id) { Animatable(0f) }
        val swipeThreshold = 260f
        var crossedThreshold by remember(currentPhoto.id) { mutableStateOf(false) }
        var isAnimatingSwipe by remember(currentPhoto.id) { mutableStateOf(false) }

        val deleteLabel = stringResource(R.string.action_delete)
        val keepLabel = stringResource(R.string.action_keep)

        fun triggerAnimatedDelete() {
            if (isAnimatingSwipe) return
            isAnimatingSwipe = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            scope.launch {
                offsetX.animateTo(-1200f, tween(200))
                onSwipeLeftDelete()
            }
        }

        fun triggerAnimatedKeep() {
            if (isAnimatingSwipe) return
            isAnimatingSwipe = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            scope.launch {
                offsetX.animateTo(1200f, tween(200))
                onSwipeRightKeep()
            }
        }

        val bestShotForCurrent = if (uiState.activeFilter is GalleryFilter.AiBestShotPicker) {
            currentPhoto.clusterId?.let { uiState.bestShotsByCluster[it] }
        } else {
            null
        }
        val originalLayoutDirection = LocalLayoutDirection.current

        // Keep physical Left = Delete and physical Right = Keep fixed regardless of RTL/LTR
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                if (bestShotForCurrent != null) {
                    CompositionLocalProvider(LocalLayoutDirection provides originalLayoutDirection) {
                        BestShotComparisonBanner(
                            bestShot = bestShotForCurrent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val dragProgress = (abs(offsetX.value) / swipeThreshold).coerceIn(0f, 1f)

                    if (nextPhoto != null) {
                        val nextScale = 0.92f + (0.08f * dragProgress)
                        PhotoCard(
                            photo = nextPhoto,
                            borderColor = SwipyGoldBorder,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = 8.dp)
                                .graphicsLayer {
                                    scaleX = nextScale
                                    scaleY = nextScale
                                }
                                .alpha(0.85f + 0.15f * dragProgress)
                        )
                    }

                    val activeBorderColor = when {
                        offsetX.value < -30f -> SwipyDeleteRed.copy(alpha = 0.35f + 0.65f * dragProgress)
                        offsetX.value > 30f -> SwipyKeepGreen.copy(alpha = 0.35f + 0.65f * dragProgress)
                        else -> SwipyGoldBorder
                    }

                    PhotoCard(
                        photo = currentPhoto,
                        borderColor = activeBorderColor,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 8.dp)
                            .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                            .graphicsLayer {
                                rotationZ = offsetX.value / 24f
                            }
                            .pointerInput(currentPhoto.id) {
                                detectDragGestures(
                                    onDragEnd = {
                                        if (isAnimatingSwipe) return@detectDragGestures
                                        scope.launch {
                                            when {
                                                // Physical Swipe LEFT = DELETE
                                                offsetX.value < -swipeThreshold -> {
                                                    isAnimatingSwipe = true
                                                    offsetX.animateTo(-1200f, tween(180))
                                                    onSwipeLeftDelete()
                                                }
                                                // Physical Swipe RIGHT = KEEP
                                                offsetX.value > swipeThreshold -> {
                                                    isAnimatingSwipe = true
                                                    offsetX.animateTo(1200f, tween(180))
                                                    onSwipeRightKeep()
                                                }
                                                else -> {
                                                    offsetX.animateTo(
                                                        0f,
                                                        spring(
                                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                                            stiffness = Spring.StiffnessMedium
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    onDragCancel = {
                                        if (isAnimatingSwipe) return@detectDragGestures
                                        scope.launch {
                                            offsetX.animateTo(0f, spring())
                                        }
                                    },
                                    onDrag = { change, dragAmount ->
                                        if (isAnimatingSwipe) return@detectDragGestures
                                        change.consume()
                                        scope.launch {
                                            val newX = offsetX.value + dragAmount.x
                                            offsetX.snapTo(newX)
                                            val nowCrossed = abs(newX) >= swipeThreshold
                                            if (nowCrossed && !crossedThreshold) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                            crossedThreshold = nowCrossed
                                        }
                                    }
                                )
                            },
                        overlayContent = {
                            if (offsetX.value < -20f) {
                                FullCardSwipeOverlay(
                                    text = deleteLabel,
                                    icon = Icons.Rounded.DeleteOutline,
                                    overlayColor = SwipeDeleteOverlayColor,
                                    progress = (-offsetX.value / swipeThreshold).coerceIn(0f, 1f)
                                )
                            } else if (offsetX.value > 20f) {
                                FullCardSwipeOverlay(
                                    text = keepLabel,
                                    icon = Icons.Rounded.Check,
                                    overlayColor = SwipeKeepOverlayColor,
                                    progress = (offsetX.value / swipeThreshold).coerceIn(0f, 1f)
                                )
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Physical Bottom Action Buttons: Left = Delete, Center = Undo, Right = Keep
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Bottom-LEFT: Red Delete/Trash button (triggers animated Swipe-Left Delete)
                    FilledIconButton(
                        onClick = ::triggerAnimatedDelete,
                        enabled = !isAnimatingSwipe,
                        modifier = Modifier.size(64.dp),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = SwipyDeleteRed.copy(alpha = 0.18f),
                            contentColor = SwipyDeleteRed
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_photo),
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    // Bottom-CENTER: Golden/Yellow Undo button
                    FilledIconButton(
                        onClick = {
                            if (!isAnimatingSwipe) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUndo()
                            }
                        },
                        enabled = uiState.canUndo && !isAnimatingSwipe,
                        modifier = Modifier.size(52.dp),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = SwipyGold,
                            contentColor = SwipyBlack,
                            disabledContainerColor = SwipyCard,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = stringResource(R.string.cd_undo_swipe)
                        )
                    }

                    // Bottom-RIGHT: Green Keep/Check button (triggers animated Swipe-Right Keep)
                    FilledIconButton(
                        onClick = ::triggerAnimatedKeep,
                        enabled = !isAnimatingSwipe,
                        modifier = Modifier.size(64.dp),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = SwipyKeepGreen.copy(alpha = 0.18f),
                            contentColor = SwipyKeepGreen
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = stringResource(R.string.cd_keep_photo),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BestShotComparisonBanner(
    bestShot: PhotoItem,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SwipyGoldBorder),
        colors = CardDefaults.cardColors(containerColor = SwipyCard)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = bestShot.uri,
                contentDescription = bestShot.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = SwipyGold,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.ai_best_shot_banner_label),
                            color = SwipyBlack,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    bestShot.aiScore?.let { score ->
                        Text(
                            text = stringResource(R.string.ai_score_format, score.roundToInt()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SwipyGold,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.ai_best_shot_vs_current),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PhotoCard(
    photo: PhotoItem,
    borderColor: Color,
    modifier: Modifier = Modifier,
    overlayContent: @Composable BoxScope.() -> Unit = {}
) {
    val similarityLabel = when (photo.similarityType) {
        SimilarityType.EXACT_DUPLICATE -> stringResource(R.string.label_exact_duplicate)
        SimilarityType.SIMILAR_PHOTO -> stringResource(R.string.label_similar_photo)
        null -> null
    }
    val smartTagLabel = photo.smartTag?.localizedLabel()
    val scoreText = photo.aiScore?.let { score ->
        stringResource(R.string.ai_score_format, score.roundToInt())
    }

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.5.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        colors = CardDefaults.cardColors(containerColor = SwipyBlack)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = photo.uri,
                contentDescription = photo.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f))
                        )
                    )
                    .padding(18.dp)
            ) {
                Column {
                    if (smartTagLabel != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = 6.dp)
                        ) {
                            Surface(
                                color = SwipyGold,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = SwipyBlack,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = smartTagLabel,
                                        color = SwipyBlack,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                            if (scoreText != null) {
                                Surface(
                                    color = SwipyBlack.copy(alpha = 0.78f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, SwipyGoldBorder)
                                ) {
                                    Text(
                                        text = scoreText,
                                        color = SwipyGold,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    } else if (similarityLabel != null) {
                        Surface(
                            color = SwipyGold,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.padding(bottom = 6.dp)
                        ) {
                            Text(
                                text = similarityLabel,
                                color = SwipyBlack,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(
                        text = photo.displayName,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${photo.bucketName} • ${formatStorageSize(photo.sizeBytes)}",
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            overlayContent()
        }
    }
}

/**
 * Full-card translucent swipe feedback overlay covering the entire photo card with icon and label.
 */
@Composable
private fun FullCardSwipeOverlay(
    text: String,
    icon: ImageVector,
    overlayColor: Color,
    progress: Float
) {
    val bgAlpha = (0.85f * progress).coerceIn(0.08f, 0.85f)
    val contentAlpha = (0.35f + 0.65f * progress).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(overlayColor.copy(alpha = bgAlpha)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.alpha(contentAlpha),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = Color.White,
                modifier = Modifier.size(72.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = text,
                color = Color.White,
                fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 2.sp
            )
        }
    }
}
