package com.yatha.moneytracker.ui.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yatha.moneytracker.R
import com.yatha.moneytracker.ui.components.AppCard
import com.yatha.moneytracker.ui.theme.AppSpacing

object AnalyticsScreenTags {
    const val SCREEN = "analytics_screen"
}

@Composable
fun AnalyticsScreen(
    state: SpendingAnalyticsUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag(AnalyticsScreenTags.SCREEN),
        contentPadding = PaddingValues(
            start = AppSpacing.large,
            top = contentPadding.calculateTopPadding() + AppSpacing.large,
            end = AppSpacing.large,
            bottom = contentPadding.calculateBottomPadding() + AppSpacing.xLarge,
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.large),
    ) {
        item(key = "analytics_header") {
            Text(
                text = stringResource(R.string.nav_analytics),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
        }
        item(key = "analytics_content") {
            AppCard(Modifier.fillMaxWidth()) {
                MonthlySpendingSection(
                    state = state,
                    onPreviousMonth = onPreviousMonth,
                    onNextMonth = onNextMonth,
                    topPadding = 0.dp,
                )
            }
        }
    }
}
