package com.massbim.masspdf.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.massbim.masspdf.R
import com.massbim.masspdf.data.files.PdfSourceFilter
import com.massbim.masspdf.data.files.StoragePermissionHelper
import com.massbim.masspdf.data.local.ReadingHistoryEntity
import com.massbim.masspdf.pdf.ThumbnailCacheManager
import com.massbim.masspdf.ui.components.RecentMiniCard

@Composable
fun AllFilesAccessPermissionCard(onGrantClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        ),
        modifier = modifier.testTag("all_files_permission_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.all_files_card_title),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = stringResource(R.string.all_files_card_body),
                style = MaterialTheme.typography.bodySmall
            )
            Button(
                onClick = onGrantClick,
                modifier = Modifier.testTag("grant_all_files_button")
            ) {
                Text(
                    stringResource(
                        if (StoragePermissionHelper.isAndroid11OrAbove()) {
                            R.string.all_files_card_btn_android11
                        } else {
                            R.string.all_files_card_btn_legacy
                        }
                    )
                )
            }
        }
    }
}

@Composable
fun RecentHistoryCarouselSection(
    recentHistory: List<ReadingHistoryEntity>,
    thumbnailCache: ThumbnailCacheManager,
    onOpenHistory: (ReadingHistoryEntity) -> Unit,
    onSeeAllRecent: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.recent_section_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold
            )
            TextButton(
                onClick = onSeeAllRecent,
                modifier = Modifier.testTag("see_all_recent_button")
            ) {
                Text(stringResource(R.string.recent_see_all))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(
                items = recentHistory.take(15),
                key = { "mini_${it.docKey}" }
            ) { entry ->
                RecentMiniCard(
                    entry = entry,
                    thumbnailCache = thumbnailCache,
                    onClick = { onOpenHistory(entry) }
                )
            }
        }
    }
}

@Composable
fun EmptyLibraryState(sourceFilter: PdfSourceFilter, onResetFilter: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_pdf_1797080671906),
            contentDescription = stringResource(R.string.empty_library_illustration_cd),
            modifier = Modifier
                .size(width = 210.dp, height = 158.dp)
                .clip(RoundedCornerShape(20.dp)),
            contentScale = ContentScale.Crop
        )

        Text(
            text = if (sourceFilter == PdfSourceFilter.ALL) {
                stringResource(R.string.empty_library_title_all)
            } else {
                stringResource(
                    R.string.empty_library_title_filtered,
                    stringResource(sourceFilter.labelRes)
                )
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Text(
            text = if (sourceFilter == PdfSourceFilter.ALL) {
                stringResource(R.string.empty_library_body_all)
            } else {
                stringResource(R.string.empty_library_body_filtered)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        if (sourceFilter != PdfSourceFilter.ALL) {
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(onClick = onResetFilter) {
                Text(stringResource(R.string.empty_library_reset_filter))
            }
        }
    }
}
