package com.swipy.gallery.cleaner.photos.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swipy.gallery.cleaner.photos.BuildConfig
import com.swipy.gallery.cleaner.photos.R
import com.swipy.gallery.cleaner.photos.data.prefs.AppLanguage
import com.swipy.gallery.cleaner.photos.notifications.CleanupNotificationHelper
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyBlack
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyCard
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyGold
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyGoldBorder
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyKeepGreen
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyOutline
import com.swipy.gallery.cleaner.photos.ui.theme.SwipySurface
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyTextPrimary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AboutSupportScreen(
    selectedLanguage: AppLanguage,
    remindersEnabled: Boolean,
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleReminders: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val storeAppName = stringResource(R.string.play_store_app_name)
    val developerName = stringResource(R.string.developer_name)
    val supportUrl = stringResource(R.string.support_url)
    val developerEmail = stringResource(R.string.developer_email)
    val developerPhone = stringResource(R.string.developer_phone)
    val githubUrl = stringResource(R.string.github_url)
    val privacyPolicyUrl = stringResource(R.string.privacy_policy_url)
    val permissionDeniedMessage = stringResource(R.string.notifications_permission_denied)

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onToggleReminders(true)
        } else {
            onToggleReminders(false)
            coroutineScope.launch {
                snackbarHostState.showSnackbar(permissionDeniedMessage)
            }
        }
    }

    val hasNotificationPermission = CleanupNotificationHelper.hasNotificationPermission(context)

    fun openUri(uriString: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString))
            context.startActivity(intent)
        }
    }

    Scaffold(
        containerColor = SwipyBlack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SwipyBlack,
                    titleContentColor = SwipyTextPrimary,
                    navigationIconContentColor = SwipyTextPrimary
                ),
                title = { Text(stringResource(R.string.settings_about_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, SwipyGoldBorder),
                colors = CardDefaults.cardColors(containerColor = SwipyCard),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = storeAppName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = SwipyGold,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(
                            R.string.about_version_developer,
                            BuildConfig.VERSION_NAME,
                            developerName
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.about_description),
                        style = MaterialTheme.typography.bodyLarge,
                        color = SwipyTextPrimary
                    )
                }
            }

            // 100% Offline Privacy & On-Device Processing Section
            Text(
                text = stringResource(R.string.privacy_section_title),
                style = MaterialTheme.typography.titleMedium,
                color = SwipyGold,
                modifier = Modifier.padding(top = 6.dp)
            )

            Card(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.5.dp, SwipyGoldBorder),
                colors = CardDefaults.cardColors(containerColor = SwipyCard),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(SwipyGold.copy(alpha = 0.14f))
                            .padding(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = SwipyGold,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.privacy_core_motto),
                            style = MaterialTheme.typography.bodyLarge,
                            color = SwipyTextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    HorizontalDivider(color = SwipyOutline, thickness = 1.dp)

                    PrivacyGuaranteeRow(
                        icon = Icons.Rounded.Memory,
                        title = stringResource(R.string.privacy_item_ai_title),
                        description = stringResource(R.string.privacy_item_ai_desc)
                    )
                    PrivacyGuaranteeRow(
                        icon = Icons.Rounded.CloudOff,
                        title = stringResource(R.string.privacy_item_no_cloud_title),
                        description = stringResource(R.string.privacy_item_no_cloud_desc)
                    )
                    PrivacyGuaranteeRow(
                        icon = Icons.Rounded.Block,
                        title = stringResource(R.string.privacy_item_no_tracking_title),
                        description = stringResource(R.string.privacy_item_no_tracking_desc)
                    )
                    PrivacyGuaranteeRow(
                        icon = Icons.Rounded.Security,
                        title = stringResource(R.string.privacy_item_mediastore_title),
                        description = stringResource(R.string.privacy_item_mediastore_desc)
                    )
                }
            }

            // Randomized Motivational Cleanup Reminders Section
            Text(
                text = stringResource(R.string.notifications_section_title),
                style = MaterialTheme.typography.titleMedium,
                color = SwipyGold,
                modifier = Modifier.padding(top = 6.dp)
            )

            Card(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, SwipyOutline),
                colors = CardDefaults.cardColors(containerColor = SwipyCard),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SwipyGold.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = SwipyGold
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.notifications_toggle_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = SwipyTextPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.notifications_toggle_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = remindersEnabled && hasNotificationPermission,
                        onCheckedChange = { wantEnabled ->
                            if (!wantEnabled) {
                                onToggleReminders(false)
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !CleanupNotificationHelper.hasNotificationPermission(context)
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onToggleReminders(true)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = SwipyBlack,
                            checkedTrackColor = SwipyGold,
                            uncheckedThumbColor = SwipyTextPrimary,
                            uncheckedTrackColor = SwipySurface,
                            uncheckedBorderColor = SwipyOutline
                        )
                    )
                }
            }

            Text(
                text = stringResource(R.string.language_section_title),
                style = MaterialTheme.typography.titleMedium,
                color = SwipyGold,
                modifier = Modifier.padding(top = 6.dp)
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppLanguage.entries.forEach { language ->
                    val label = when (language) {
                        AppLanguage.SYSTEM -> stringResource(R.string.language_system_default)
                        AppLanguage.ENGLISH -> stringResource(R.string.language_english)
                        AppLanguage.ARABIC -> stringResource(R.string.language_arabic)
                    }
                    val isSelected = language == selectedLanguage
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectLanguage(language) },
                        label = {
                            Text(
                                text = label,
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

            Text(
                text = stringResource(R.string.developer_support_section),
                style = MaterialTheme.typography.titleMedium,
                color = SwipyGold,
                modifier = Modifier.padding(top = 6.dp)
            )

            SupportLinkRow(
                icon = Icons.Rounded.Language,
                title = stringResource(R.string.support_website),
                subtitle = supportUrl,
                onClick = { openUri(supportUrl) }
            )

            SupportLinkRow(
                icon = Icons.Rounded.Email,
                title = stringResource(R.string.developer_email_label),
                subtitle = developerEmail,
                onClick = { openUri("mailto:$developerEmail") }
            )

            SupportLinkRow(
                icon = Icons.Rounded.Phone,
                title = stringResource(R.string.developer_phone_label),
                subtitle = developerPhone,
                onClick = { openUri("tel:$developerPhone") }
            )

            SupportLinkRow(
                icon = Icons.Rounded.Code,
                title = stringResource(R.string.github_repository),
                subtitle = githubUrl,
                onClick = { openUri(githubUrl) }
            )

            SupportLinkRow(
                icon = Icons.Rounded.Policy,
                title = stringResource(R.string.privacy_policy),
                subtitle = privacyPolicyUrl,
                onClick = { openUri(privacyPolicyUrl) }
            )
        }
    }
}

@Composable
private fun PrivacyGuaranteeRow(
    icon: ImageVector,
    title: String,
    description: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(SwipyKeepGreen.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = SwipyKeepGreen,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = SwipyTextPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SupportLinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SwipyOutline),
        colors = CardDefaults.cardColors(containerColor = SwipyCard),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = SwipyGold,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = SwipyTextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
