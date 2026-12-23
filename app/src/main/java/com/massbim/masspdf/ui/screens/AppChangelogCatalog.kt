package com.massbim.masspdf.ui.screens

import androidx.annotation.StringRes
import com.massbim.masspdf.R

data class ChangelogReleaseEntry(
    val version: String,
    @StringRes val titleRes: Int,
    @StringRes val highlightResIds: List<Int>
)

object AppChangelogCatalog {
    val entries: List<ChangelogReleaseEntry> = listOf(
        ChangelogReleaseEntry(
            version = "1.4.2",
            titleRes = R.string.changelog_1_4_2_title,
            highlightResIds = listOf(
                R.string.changelog_1_4_2_h1,
                R.string.changelog_1_4_2_h2,
                R.string.changelog_1_4_2_h3,
                R.string.changelog_1_4_2_h4
            )
        ),
        ChangelogReleaseEntry(
            version = "1.4.1",
            titleRes = R.string.changelog_1_4_1_title,
            highlightResIds = listOf(
                R.string.changelog_1_4_1_h1,
                R.string.changelog_1_4_1_h2,
                R.string.changelog_1_4_1_h3
            )
        ),
        ChangelogReleaseEntry(
            version = "1.4.0",
            titleRes = R.string.changelog_1_4_0_title,
            highlightResIds = listOf(
                R.string.changelog_1_4_0_h1,
                R.string.changelog_1_4_0_h2,
                R.string.changelog_1_4_0_h3,
                R.string.changelog_1_4_0_h4
            )
        ),
        ChangelogReleaseEntry(
            version = "1.3.2",
            titleRes = R.string.changelog_1_3_2_title,
            highlightResIds = listOf(
                R.string.changelog_1_3_2_h1,
                R.string.changelog_1_3_2_h2,
                R.string.changelog_1_3_2_h3,
                R.string.changelog_1_3_2_h4
            )
        ),
        ChangelogReleaseEntry(
            version = "1.3.1",
            titleRes = R.string.changelog_1_3_1_title,
            highlightResIds = listOf(
                R.string.changelog_1_3_1_h1,
                R.string.changelog_1_3_1_h2,
                R.string.changelog_1_3_1_h3,
                R.string.changelog_1_3_1_h4
            )
        ),
        ChangelogReleaseEntry(
            version = "1.3.0",
            titleRes = R.string.changelog_1_3_0_title,
            highlightResIds = listOf(
                R.string.changelog_1_3_0_h1,
                R.string.changelog_1_3_0_h2,
                R.string.changelog_1_3_0_h3,
                R.string.changelog_1_3_0_h4,
                R.string.changelog_1_3_0_h5
            )
        ),
        ChangelogReleaseEntry(
            version = "1.2.1",
            titleRes = R.string.changelog_1_2_1_title,
            highlightResIds = listOf(
                R.string.changelog_1_2_1_h1,
                R.string.changelog_1_2_1_h2,
                R.string.changelog_1_2_1_h3
            )
        ),
        ChangelogReleaseEntry(
            version = "1.2.0",
            titleRes = R.string.changelog_1_2_0_title,
            highlightResIds = listOf(
                R.string.changelog_1_2_0_h1,
                R.string.changelog_1_2_0_h2,
                R.string.changelog_1_2_0_h3,
                R.string.changelog_1_2_0_h4,
                R.string.changelog_1_2_0_h5
            )
        ),
        ChangelogReleaseEntry(
            version = "1.1.1",
            titleRes = R.string.changelog_1_1_1_title,
            highlightResIds = listOf(
                R.string.changelog_1_1_1_h1,
                R.string.changelog_1_1_1_h2,
                R.string.changelog_1_1_1_h3,
                R.string.changelog_1_1_1_h4
            )
        ),
        ChangelogReleaseEntry(
            version = "1.1.0",
            titleRes = R.string.changelog_1_1_0_title,
            highlightResIds = listOf(
                R.string.changelog_1_1_0_h1,
                R.string.changelog_1_1_0_h2,
                R.string.changelog_1_1_0_h3,
                R.string.changelog_1_1_0_h4,
                R.string.changelog_1_1_0_h5,
                R.string.changelog_1_1_0_h6,
                R.string.changelog_1_1_0_h7
            )
        ),
        ChangelogReleaseEntry(
            version = "1.0.4",
            titleRes = R.string.changelog_1_0_4_title,
            highlightResIds = listOf(
                R.string.changelog_1_0_4_h1,
                R.string.changelog_1_0_4_h2,
                R.string.changelog_1_0_4_h3
            )
        ),
        ChangelogReleaseEntry(
            version = "1.0.3",
            titleRes = R.string.changelog_1_0_3_title,
            highlightResIds = listOf(
                R.string.changelog_1_0_3_h1,
                R.string.changelog_1_0_3_h2
            )
        ),
        ChangelogReleaseEntry(
            version = "1.0.2",
            titleRes = R.string.changelog_1_0_2_title,
            highlightResIds = listOf(
                R.string.changelog_1_0_2_h1,
                R.string.changelog_1_0_2_h2,
                R.string.changelog_1_0_2_h3
            )
        ),
        ChangelogReleaseEntry(
            version = "1.0.1",
            titleRes = R.string.changelog_1_0_1_title,
            highlightResIds = listOf(
                R.string.changelog_1_0_1_h1,
                R.string.changelog_1_0_1_h2,
                R.string.changelog_1_0_1_h3
            )
        ),
        ChangelogReleaseEntry(
            version = "1.0.0",
            titleRes = R.string.changelog_1_0_0_title,
            highlightResIds = listOf(
                R.string.changelog_1_0_0_h1,
                R.string.changelog_1_0_0_h2,
                R.string.changelog_1_0_0_h3
            )
        )
    )
}
