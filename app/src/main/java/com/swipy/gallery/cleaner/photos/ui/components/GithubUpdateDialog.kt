package com.swipy.gallery.cleaner.photos.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swipy.gallery.cleaner.photos.R
import com.swipy.gallery.cleaner.photos.data.update.GithubUpdateUiState
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyBlack
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyCard
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyDeleteRed
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyGold
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyGoldBorder
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyOutline
import com.swipy.gallery.cleaner.photos.ui.theme.SwipySurface
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyTextPrimary
import java.io.File

@Composable
fun GithubUpdateDialog(
    state: GithubUpdateUiState,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallApk: (File) -> Unit,
    onOpenReleasePage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (state is GithubUpdateUiState.Hidden) return

    val release = when (state) {
        is GithubUpdateUiState.Available -> state.release
        is GithubUpdateUiState.Downloading -> state.release
        is GithubUpdateUiState.ReadyToInstall -> state.release
        is GithubUpdateUiState.Error -> state.release
        GithubUpdateUiState.Hidden -> return
    }

    AlertDialog(
        containerColor = SwipyCard,
        titleContentColor = SwipyTextPrimary,
        textContentColor = SwipyTextPrimary,
        onDismissRequest = {
            if (state !is GithubUpdateUiState.Downloading) {
                onDismiss()
            }
        },
        icon = {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (state is GithubUpdateUiState.Error) {
                            SwipyDeleteRed.copy(alpha = 0.16f)
                        } else {
                            SwipyGold.copy(alpha = 0.16f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (state) {
                        is GithubUpdateUiState.ReadyToInstall -> Icons.Rounded.InstallMobile
                        is GithubUpdateUiState.Error -> Icons.Rounded.ErrorOutline
                        else -> Icons.Rounded.SystemUpdate
                    },
                    contentDescription = null,
                    tint = if (state is GithubUpdateUiState.Error) SwipyDeleteRed else SwipyGold,
                    modifier = Modifier.size(28.dp)
                )
            }
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(R.string.github_update_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = SwipyTextPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SwipyGold.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, SwipyGoldBorder)
                ) {
                    Text(
                        text = stringResource(R.string.github_update_version_badge, release.versionName),
                        style = MaterialTheme.typography.labelLarge,
                        color = SwipyGold,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (state) {
                    is GithubUpdateUiState.Available -> {
                        val notes = release.releaseNotes.ifBlank {
                            stringResource(R.string.github_update_default_notes)
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SwipySurface,
                            border = BorderStroke(1.dp, SwipyOutline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = notes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .heightIn(max = 180.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(12.dp)
                            )
                        }
                        if (release.apkSizeBytes > 0L) {
                            Text(
                                text = stringResource(
                                    R.string.github_update_package_size,
                                    formatStorageSize(release.apkSizeBytes)
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    is GithubUpdateUiState.Downloading -> {
                        Text(
                            text = stringResource(
                                R.string.github_update_downloading_progress,
                                state.progressPercent
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = SwipyGold,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (state.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                                color = SwipyGold,
                                trackColor = SwipySurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(6.dp))
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = formatStorageSize(state.downloadedBytes),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatStorageSize(state.totalBytes),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LinearProgressIndicator(
                                color = SwipyGold,
                                trackColor = SwipySurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(6.dp))
                            )
                        }
                    }

                    is GithubUpdateUiState.ReadyToInstall -> {
                        Text(
                            text = stringResource(R.string.github_update_ready_to_install),
                            style = MaterialTheme.typography.bodyLarge,
                            color = SwipyTextPrimary
                        )
                    }

                    is GithubUpdateUiState.Error -> {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SwipyDeleteRed
                        )
                    }

                    GithubUpdateUiState.Hidden -> Unit
                }
            }
        },
        confirmButton = {
            when (state) {
                is GithubUpdateUiState.Available -> {
                    if (release.apkDownloadUrl != null) {
                        Button(
                            onClick = onStartDownload,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SwipyGold,
                                contentColor = SwipyBlack
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.github_update_download_install),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Button(
                            onClick = { onOpenReleasePage(release.releasePageUrl) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SwipyGold,
                                contentColor = SwipyBlack
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.github_update_open_release),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                is GithubUpdateUiState.Downloading -> {
                    TextButton(onClick = onCancelDownload) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            color = SwipyGold,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                is GithubUpdateUiState.ReadyToInstall -> {
                    Button(
                        onClick = { onInstallApk(state.apkFile) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SwipyGold,
                            contentColor = SwipyBlack
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.InstallMobile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.github_update_install_now),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                is GithubUpdateUiState.Error -> {
                    Button(
                        onClick = {
                            if (release.apkDownloadUrl != null) {
                                onStartDownload()
                            } else {
                                onOpenReleasePage(release.releasePageUrl)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SwipyGold,
                            contentColor = SwipyBlack
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.github_update_retry),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                GithubUpdateUiState.Hidden -> Unit
            }
        },
        dismissButton = {
            if (state !is GithubUpdateUiState.Downloading) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.github_update_later),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    )
}
