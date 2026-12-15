package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.SettingsApplications
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.files.DefaultPdfHelper
import com.example.data.files.StoragePermissionHelper

enum class IndonesianPhoneBrand {
    SAMSUNG,
    XIAOMI,
    OPPO,
    VIVO
}

data class DeviceBrandGuideEntry(
    val brand: IndonesianPhoneBrand,
    @StringRes val brandTitleRes: Int,
    @StringRes val defaultPdfStepsRes: Int,
    @StringRes val allFilesStepsRes: Int,
    @StringRes val apkUpdateStepsRes: Int
)

object DeviceBrandGuideCatalog {
    val entries: List<DeviceBrandGuideEntry> = listOf(
        DeviceBrandGuideEntry(
            brand = IndonesianPhoneBrand.SAMSUNG,
            brandTitleRes = R.string.brand_samsung_name,
            defaultPdfStepsRes = R.string.brand_samsung_default_pdf,
            allFilesStepsRes = R.string.brand_samsung_all_files,
            apkUpdateStepsRes = R.string.brand_samsung_apk_update
        ),
        DeviceBrandGuideEntry(
            brand = IndonesianPhoneBrand.XIAOMI,
            brandTitleRes = R.string.brand_xiaomi_name,
            defaultPdfStepsRes = R.string.brand_xiaomi_default_pdf,
            allFilesStepsRes = R.string.brand_xiaomi_all_files,
            apkUpdateStepsRes = R.string.brand_xiaomi_apk_update
        ),
        DeviceBrandGuideEntry(
            brand = IndonesianPhoneBrand.OPPO,
            brandTitleRes = R.string.brand_oppo_name,
            defaultPdfStepsRes = R.string.brand_oppo_default_pdf,
            allFilesStepsRes = R.string.brand_oppo_all_files,
            apkUpdateStepsRes = R.string.brand_oppo_apk_update
        ),
        DeviceBrandGuideEntry(
            brand = IndonesianPhoneBrand.VIVO,
            brandTitleRes = R.string.brand_vivo_name,
            defaultPdfStepsRes = R.string.brand_vivo_default_pdf,
            allFilesStepsRes = R.string.brand_vivo_all_files,
            apkUpdateStepsRes = R.string.brand_vivo_apk_update
        )
    )

    fun detectCurrentBrand(
        manufacturer: String = Build.MANUFACTURER.orEmpty(),
        brand: String = Build.BRAND.orEmpty()
    ): IndonesianPhoneBrand? {
        val combined = "$manufacturer $brand".lowercase()
        return when {
            "samsung" in combined -> IndonesianPhoneBrand.SAMSUNG
            "xiaomi" in combined || "redmi" in combined || "poco" in combined -> IndonesianPhoneBrand.XIAOMI
            "oppo" in combined || "realme" in combined || "oneplus" in combined -> IndonesianPhoneBrand.OPPO
            "vivo" in combined || "iqoo" in combined -> IndonesianPhoneBrand.VIVO
            else -> null
        }
    }

    fun orderedForDevice(detectedBrand: IndonesianPhoneBrand?): List<DeviceBrandGuideEntry> {
        if (detectedBrand == null) return entries
        return entries.sortedByDescending { it.brand == detectedBrand }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceBrandGuidesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val detectedBrand = remember { DeviceBrandGuideCatalog.detectCurrentBrand() }
    val orderedEntries = remember(detectedBrand) {
        DeviceBrandGuideCatalog.orderedForDevice(detectedBrand)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("brand_guides_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.changelog_back_cd)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.brand_guides_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.brand_guides_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "quick_system_shortcuts") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.brand_guides_quick_actions_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.brand_guides_quick_actions_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        DefaultPdfHelper.openAppDetailsSettings(context, context.packageName)
                                    },
                                    modifier = Modifier.testTag("brand_guide_open_app_info")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.SettingsApplications,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.brand_guides_open_app_info))
                                }

                                if (StoragePermissionHelper.isAndroid11OrAbove()) {
                                    OutlinedButton(
                                        onClick = {
                                            StoragePermissionHelper.openAllFilesAccessSettings(context)
                                        },
                                        modifier = Modifier.testTag("brand_guide_open_all_files")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.FolderOpen,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.brand_guides_open_all_files))
                                    }
                                }
                            }
                        }
                    }
                }

                items(orderedEntries, key = { it.brand.name }) { entry ->
                    val isDetected = entry.brand == detectedBrand
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("brand_guide_card_${entry.brand.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PhoneAndroid,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = stringResource(entry.brandTitleRes),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (isDetected) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = stringResource(R.string.brand_guides_detected_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            BrandGuideTopicBlock(
                                icon = Icons.Outlined.Description,
                                title = stringResource(R.string.brand_guides_section_default_pdf),
                                body = stringResource(entry.defaultPdfStepsRes)
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            BrandGuideTopicBlock(
                                icon = Icons.Outlined.FolderOpen,
                                title = stringResource(R.string.brand_guides_section_all_files),
                                body = stringResource(entry.allFilesStepsRes)
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            BrandGuideTopicBlock(
                                icon = Icons.Outlined.SystemUpdate,
                                title = stringResource(R.string.brand_guides_section_apk_update),
                                body = stringResource(entry.apkUpdateStepsRes)
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun BrandGuideTopicBlock(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
        }
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
