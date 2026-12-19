package com.yatha.moneytracker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yatha.moneytracker.R
import com.yatha.moneytracker.domain.model.Expense
import com.yatha.moneytracker.domain.model.ExpenseCategory
import com.yatha.moneytracker.domain.money.MoneyFormatter
import com.yatha.moneytracker.domain.time.CalendarDateFormatter
import com.yatha.moneytracker.ui.app.AppDestination
import com.yatha.moneytracker.ui.expense.ExpenseScreenTags
import com.yatha.moneytracker.ui.expense.labelRes
import com.yatha.moneytracker.ui.theme.AppSpacing

@Composable
fun AppCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    ElevatedCard(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(AppSpacing.medium),
            modifier = Modifier.padding(AppSpacing.large),
            content = content,
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                modifier = Modifier.sizeIn(minHeight = 48.dp),
            ) { Text(actionLabel) }
        }
    }
}

@Composable
fun AppStatePanel(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    AppCard(modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (actionLabel != null && onAction != null) {
            Button(onClick = onAction, modifier = Modifier.sizeIn(minHeight = 48.dp)) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun CategoryIcon(category: ExpenseCategory, modifier: Modifier = Modifier) {
    val tint = categoryTint(category)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(44.dp)
            .background(tint.copy(alpha = 0.14f), CircleShape),
    ) {
        Canvas(Modifier.size(24.dp)) { drawCategoryGlyph(category, tint) }
    }
}

@Composable
fun DestinationGlyph(destination: AppDestination, modifier: Modifier = Modifier) {
    val color = androidx.compose.material3.LocalContentColor.current
    Canvas(modifier.size(24.dp)) {
        val stroke = Stroke(width = 2.dp.toPx())
        when (destination) {
            AppDestination.HOME -> {
                val house = Path().apply {
                    moveTo(size.width * 0.12f, size.height * 0.48f)
                    lineTo(size.width * 0.5f, size.height * 0.16f)
                    lineTo(size.width * 0.88f, size.height * 0.48f)
                    lineTo(size.width * 0.78f, size.height * 0.48f)
                    lineTo(size.width * 0.78f, size.height * 0.84f)
                    lineTo(size.width * 0.22f, size.height * 0.84f)
                    lineTo(size.width * 0.22f, size.height * 0.48f)
                    close()
                }
                drawPath(house, color = color, style = stroke)
            }
            AppDestination.TRANSACTIONS -> repeat(3) { index ->
                val y = size.height * (0.25f + index * 0.25f)
                drawCircle(color, radius = 1.5.dp.toPx(), center = Offset(size.width * 0.16f, y))
                drawLine(color, Offset(size.width * 0.3f, y), Offset(size.width * 0.86f, y), stroke.width)
            }
            AppDestination.ANALYTICS -> {
                listOf(0.35f, 0.68f, 0.9f).forEachIndexed { index, height ->
                    val barWidth = size.width * 0.18f
                    val left = size.width * (0.14f + index * 0.27f)
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(left, size.height * (0.9f - height)),
                        size = Size(barWidth, size.height * height),
                        cornerRadius = CornerRadius(2.dp.toPx()),
                    )
                }
            }
            AppDestination.SETTINGS -> {
                drawCircle(color, radius = size.minDimension * 0.34f, style = stroke)
                drawCircle(color, radius = size.minDimension * 0.12f, style = stroke)
                repeat(8) { index ->
                    val angle = Math.toRadians((index * 45).toDouble())
                    val center = Offset(size.width / 2, size.height / 2)
                    val inner = size.minDimension * 0.38f
                    val outer = size.minDimension * 0.48f
                    drawLine(
                        color,
                        Offset(center.x + kotlin.math.cos(angle).toFloat() * inner, center.y + kotlin.math.sin(angle).toFloat() * inner),
                        Offset(center.x + kotlin.math.cos(angle).toFloat() * outer, center.y + kotlin.math.sin(angle).toFloat() * outer),
                        stroke.width,
                    )
                }
            }
        }
    }
}

@Composable
fun TransactionCard(
    expense: Expense,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    showDate: Boolean = true,
) {
    val amount = MoneyFormatter.format(expense.amount, expense.currencyCode)
    val category = stringResource(expense.category.labelRes())
    val date = CalendarDateFormatter.format(expense.transactionDate)
    val editDescription = stringResource(R.string.edit_expense_action_description, amount, category, date)
    val deleteDescription = stringResource(R.string.delete_expense_action_description, amount, category, date)
    AppCard(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryIcon(expense.category)
            Spacer(Modifier.width(AppSpacing.medium))
            Column(Modifier.weight(1f)) {
                Text(
                    text = expense.description.ifBlank { category },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.testTagIfDescription(expense),
                )
                Text(
                    text = if (showDate) "$category · $date" else category,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = amount,
            style = MaterialTheme.typography.headlineSmall,
            autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 24.sp),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.testTag(ExpenseScreenTags.amount(expense.id)),
        )
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            TextButton(
                onClick = onEdit,
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics { contentDescription = editDescription }
                    .testTag(ExpenseScreenTags.edit(expense.id)),
            ) { Text(stringResource(R.string.edit_expense_action)) }
            TextButton(
                onClick = onDelete,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics { contentDescription = deleteDescription }
                    .testTag(ExpenseScreenTags.delete(expense.id)),
            ) { Text(stringResource(R.string.delete_expense_action)) }
        }
    }
}

private fun Modifier.testTagIfDescription(expense: Expense): Modifier =
    if (expense.description.isBlank()) this else testTag(ExpenseScreenTags.description(expense.id))

@Composable
private fun categoryTint(category: ExpenseCategory): Color {
    val colors = listOf(
        MaterialTheme.colorScheme.primary,
        Color(0xFF897000),
        Color(0xFF3166A8),
        Color(0xFF9A416D),
        Color(0xFF5C6F19),
        Color(0xFFB34A3B),
        Color(0xFF6E5EA8),
        Color(0xFF2C7563),
        Color(0xFF7A5548),
        MaterialTheme.colorScheme.secondary,
    )
    return colors[category.ordinal]
}

private fun DrawScope.drawCategoryGlyph(category: ExpenseCategory, color: Color) {
    val stroke = Stroke(width = 1.8.dp.toPx())
    when (category) {
        ExpenseCategory.FOOD -> {
            drawCircle(color, radius = size.minDimension * 0.3f, center = center, style = stroke)
            drawLine(color, Offset(size.width * 0.14f, size.height * 0.2f), Offset(size.width * 0.14f, size.height * 0.82f), stroke.width)
            drawLine(color, Offset(size.width * 0.08f, size.height * 0.32f), Offset(size.width * 0.2f, size.height * 0.32f), stroke.width)
        }
        ExpenseCategory.GROCERIES, ExpenseCategory.SHOPPING -> {
            drawRoundRect(color, Offset(size.width * 0.2f, size.height * 0.3f), Size(size.width * 0.6f, size.height * 0.56f), CornerRadius(3.dp.toPx()), style = stroke)
            drawArc(color, 180f, 180f, false, Offset(size.width * 0.34f, size.height * 0.12f), Size(size.width * 0.32f, size.height * 0.36f), style = stroke)
        }
        ExpenseCategory.TRANSPORT -> {
            drawRoundRect(color, Offset(size.width * 0.12f, size.height * 0.34f), Size(size.width * 0.76f, size.height * 0.36f), CornerRadius(4.dp.toPx()), style = stroke)
            drawCircle(color, 2.5.dp.toPx(), Offset(size.width * 0.28f, size.height * 0.76f))
            drawCircle(color, 2.5.dp.toPx(), Offset(size.width * 0.72f, size.height * 0.76f))
        }
        ExpenseCategory.EDUCATION -> {
            drawLine(color, Offset(size.width * 0.5f, size.height * 0.2f), Offset(size.width * 0.5f, size.height * 0.82f), stroke.width)
            drawLine(color, Offset(size.width * 0.1f, size.height * 0.25f), Offset(size.width * 0.45f, size.height * 0.34f), stroke.width)
            drawLine(color, Offset(size.width * 0.9f, size.height * 0.25f), Offset(size.width * 0.55f, size.height * 0.34f), stroke.width)
            drawLine(color, Offset(size.width * 0.1f, size.height * 0.25f), Offset(size.width * 0.1f, size.height * 0.75f), stroke.width)
            drawLine(color, Offset(size.width * 0.9f, size.height * 0.25f), Offset(size.width * 0.9f, size.height * 0.75f), stroke.width)
        }
        ExpenseCategory.HEALTH -> {
            drawRect(color, Offset(size.width * 0.4f, size.height * 0.16f), Size(size.width * 0.2f, size.height * 0.68f))
            drawRect(color, Offset(size.width * 0.16f, size.height * 0.4f), Size(size.width * 0.68f, size.height * 0.2f))
        }
        ExpenseCategory.ENTERTAINMENT -> {
            drawCircle(color, radius = size.minDimension * 0.38f, style = stroke)
            val play = Path().apply {
                moveTo(size.width * 0.42f, size.height * 0.32f)
                lineTo(size.width * 0.7f, size.height * 0.5f)
                lineTo(size.width * 0.42f, size.height * 0.68f)
                close()
            }
            drawPath(play, color)
        }
        ExpenseCategory.UTILITIES -> {
            val bolt = Path().apply {
                moveTo(size.width * 0.57f, size.height * 0.08f)
                lineTo(size.width * 0.25f, size.height * 0.55f)
                lineTo(size.width * 0.48f, size.height * 0.55f)
                lineTo(size.width * 0.4f, size.height * 0.92f)
                lineTo(size.width * 0.76f, size.height * 0.42f)
                lineTo(size.width * 0.52f, size.height * 0.42f)
                close()
            }
            drawPath(bolt, color)
        }
        ExpenseCategory.RENT -> {
            val house = Path().apply {
                moveTo(size.width * 0.12f, size.height * 0.46f)
                lineTo(size.width * 0.5f, size.height * 0.14f)
                lineTo(size.width * 0.88f, size.height * 0.46f)
                lineTo(size.width * 0.78f, size.height * 0.46f)
                lineTo(size.width * 0.78f, size.height * 0.84f)
                lineTo(size.width * 0.22f, size.height * 0.84f)
                lineTo(size.width * 0.22f, size.height * 0.46f)
                close()
            }
            drawPath(house, color, style = stroke)
        }
        ExpenseCategory.OTHER -> repeat(3) { index ->
            drawCircle(color, 2.4.dp.toPx(), Offset(size.width * (0.25f + index * 0.25f), size.height * 0.5f))
        }
    }
}
