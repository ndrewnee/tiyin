package uz.tiyin

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.launch
import uz.tiyin.core.Categories
import uz.tiyin.core.Kind
import uz.tiyin.core.Ledger
import uz.tiyin.core.Money
import uz.tiyin.core.Txn

private val numeric = TextStyle(fontFamily = Jost, fontFeatureSettings = "tnum")

/**
 * Trims a text to this much above its first baseline and below its last one. Jost leaves a lot of air around digits, and
 * lineHeight cannot take it away, because Compose never makes a single line lower than the font asks.
 */
private fun Modifier.lineAround(above: TextUnit, below: TextUnit) = layout { measurable, constraints ->
    val text = measurable.measure(constraints)
    val baseline = above.roundToPx()
    val height = baseline + text[LastBaseline] - text[FirstBaseline] + below.roundToPx()
    layout(text.width, height, mapOf(FirstBaseline to baseline)) { text.place(0, baseline - text[FirstBaseline]) }
}

/** Resources that recompose when the app language changes. */
@Composable
@ReadOnlyComposable
fun resources(): Resources {
    LocalConfiguration.current
    return LocalContext.current.resources
}

private fun chevron(points: List<Pair<Float, Float>>) = ImageVector.Builder(
    defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
).path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
    moveTo(points[0].first, points[0].second)
    points.drop(1).forEach { (x, y) -> lineTo(x, y) }
}.build()

private val ChevronLeft = chevron(listOf(15f to 5f, 8f to 12f, 15f to 19f))
private val ChevronRight = chevron(listOf(9f to 5f, 16f to 12f, 9f to 19f))
private val ChevronDown = chevron(listOf(7f to 10f, 12f to 15f, 17f to 10f))
private val Magnifier = ImageVector.Builder(
    defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
).path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
    moveTo(16.5f, 10.5f)
    arcTo(6f, 6f, 0f, isMoreThanHalf = true, isPositiveArc = true, 4.5f, 10.5f)
    arcTo(6f, 6f, 0f, isMoreThanHalf = true, isPositiveArc = true, 16.5f, 10.5f)
    moveTo(15f, 15f)
    lineTo(20f, 20f)
}.build()

@Composable
private fun PeriodHeader(
    title: String, prevLabel: String, nextLabel: String, hasNext: Boolean,
    onTitle: () -> Unit, onSearch: () -> Unit, onPrev: () -> Unit, onNext: () -> Unit,
) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClickLabel = stringResource(R.string.pick_period), onClick = onTitle)
                .heightIn(min = 48.dp).padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.semantics { heading() }, fontFamily = Jost, fontSize = 34.sp, fontWeight = FontWeight.Medium, color = p.ink)
            Icon(ChevronDown, null, Modifier.size(24.dp), tint = p.ink)
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onSearch) { Icon(Magnifier, stringResource(R.string.search), tint = p.ink) }
        IconButton(onClick = onPrev) { Icon(ChevronLeft, prevLabel, tint = p.ink) }
        IconButton(onClick = onNext, enabled = hasNext, colors = IconButtonDefaults.iconButtonColors(disabledContentColor = p.faint)) {
            Icon(ChevronRight, nextLabel, tint = if (hasNext) p.ink else p.faint)
        }
    }
}

/** The labels go to the next line when a sum leaves them no room; in a Row they would wrap letter by letter instead. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BigTotal(som: Long, caption: String, otherCurrencies: List<String>) {
    val p = LocalPalette.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(groupDigits(som / 100), Modifier.alignByBaseline().lineAround(38.sp, 6.sp), style = numeric, fontSize = 52.sp, fontWeight = FontWeight.Medium, color = p.ink)
        Text(stringResource(R.string.som), Modifier.alignByBaseline(), fontFamily = Golos, fontSize = 18.sp, color = p.muted)
    }
    if (otherCurrencies.isNotEmpty()) {
        val and = stringResource(R.string.and)
        FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            otherCurrencies.forEachIndexed { i, sum ->
                val text = if (i < otherCurrencies.lastIndex) "$sum $and" else sum
                Text(text, Modifier.alignByBaseline().lineAround(26.sp, 6.sp), style = numeric, fontSize = 32.sp, fontWeight = FontWeight.Medium, color = p.ink)
            }
            Text(stringResource(R.string.foreign_card), Modifier.alignByBaseline(), fontFamily = Golos, fontSize = 15.sp, color = p.muted)
        }
    }
    Text(caption, Modifier.padding(top = 4.dp), fontFamily = Golos, fontSize = 15.sp, lineHeight = 20.sp, color = p.muted)
}

/** A prompt where the import helps: a month whose spending hides behind Payme, or a month without SMS. */
@Composable
private fun PaymePrompt(text: String, onImport: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(top = 20.dp).clip(RoundedCornerShape(4.dp)).background(p.track)
            .clickable(role = Role.Button, onClick = onImport).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(4.dp).height(40.dp).clip(RoundedCornerShape(2.dp)).background(p.dye(Categories.VIA_PAYME)))
        Column(Modifier.padding(start = 12.dp)) {
            Text(text, fontFamily = Golos, fontSize = 14.sp, lineHeight = 20.sp, color = p.muted)
            Text(
                stringResource(R.string.import_payme), Modifier.padding(top = 4.dp),
                fontFamily = Golos, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = p.ink, textDecoration = TextDecoration.Underline,
            )
        }
    }
}

private fun LazyListScope.categoryRows(
    rows: List<Ledger.CategoryRow>, selected: String? = null, canTap: (String) -> Boolean = { true }, onTap: ((String) -> Unit)? = null,
) {
    items(rows, key = { "cat-${it.category}" }) { c ->
        val p = LocalPalette.current
        val on = c.category == selected
        // Own transfers are not spending, so they stay grey like their rows in the day list.
        val own = c.category == Categories.OWN
        val ink = if (own) p.muted else p.ink
        val tap = if (onTap == null || !canTap(c.category)) Modifier else Modifier.filterTap(on) { onTap(c.category) }
        Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).then(tap), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp, 22.dp).background(if (own) p.faint else p.dye(c.category)))
            Text(
                resources().categoryLabel(c.category), Modifier.weight(1f).padding(start = 12.dp, end = 6.dp),
                fontFamily = Golos, fontSize = 16.sp, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
                fontWeight = if (on) FontWeight.SemiBold else null,
            )
            Text("${c.count}", Modifier.padding(end = 12.dp), fontFamily = Golos, fontSize = 14.sp, color = p.muted)
            Column(Modifier.padding(top = 4.dp, bottom = 4.dp, end = if (onTap != null) 6.dp else 0.dp), horizontalAlignment = Alignment.End) {
                c.sums.forEach { Text(amount(it), Modifier.lineAround(17.sp, 5.sp), style = numeric, fontSize = 18.sp, fontWeight = FontWeight.Medium, color = ink) }
            }
        }
    }
}

private fun threadsOf(rows: List<Ledger.CategoryRow>, p: Palette) = rows.filter { it.som > 0 }.map { Strand(it.som.toFloat(), p.dye(it.category)) }

private fun sumOf(totals: Map<String, List<Ledger.CategoryTotal>>, currency: String) =
    totals[currency]?.sumOf { it.total.minor } ?: 0L

private fun otherCurrencies(totals: Map<String, List<Ledger.CategoryTotal>>): List<String> =
    totals.filterKeys { it != "UZS" }.map { (cur, cats) -> amount(Money(cats.sumOf { it.total.minor }, cur)) }

/** One figure per currency, som first; "0" when there is nothing at all. */
private fun perCurrency(totals: Map<String, List<Ledger.CategoryTotal>>, sign: String = ""): List<String> =
    totals.keys.sortedBy { it != "UZS" }.map { sign + amount(Money(sumOf(totals, it), it)) }.ifEmpty { listOf("0") }

@Composable
fun MonthScreen(
    ledger: Ledger, ym: YearMonth, today: LocalDate,
    category: String?, onCategory: (String?) -> Unit,
    onPick: () -> Unit, onMonth: (YearMonth) -> Unit, onImport: () -> Unit, onTxn: (Txn) -> Unit, onSearch: () -> Unit,
) {
    val p = LocalPalette.current
    val res = resources()
    val d = remember(ledger, ym) { MonthData(ledger, ym) }
    val spend = d.spend
    val sent = d.sent
    val came = d.came
    val uzs = spend["UZS"].orEmpty()
    val others = otherCurrencies(spend)
    val isCurrent = ym == YearMonth.from(today)
    var showUnparsed by remember { mutableStateOf(false) }
    // The chosen category follows the user across months and years; a month without it shows everything.
    val only = category?.takeIf { c ->
        kindFilters[c]?.let { k -> d.days.values.any { list -> list.any { it.kind == k } } } ?: spend.values.flatten().any { it.category == c }
    }
    val onlyKind = kindFilters[only]
    val days = if (only == null) d.days else {
        d.days.mapValues { (_, list) -> list.filter { if (onlyKind != null) it.kind == onlyKind else it.kind == Kind.PURCHASE && it.category == only } }
            .filterValues { it.isNotEmpty() }
    }
    fun toggle(c: String) = onCategory(if (c == only) null else c)

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        item {
            PeriodHeader(
                title = res.monthName(ym) + if (ym.year != today.year) " ${ym.year}" else "",
                prevLabel = res.monthName(ym.minusMonths(1)),
                nextLabel = res.monthName(ym.plusMonths(1)),
                hasNext = !isCurrent, onTitle = onPick, onSearch = onSearch,
                onPrev = { onMonth(ym.minusMonths(1)) }, onNext = { onMonth(ym.plusMonths(1)) },
            )
            val threads = threadsOf(d.rows, p)
            if (threads.isEmpty()) {
                Box(Modifier.fillMaxWidth().height(132.dp).background(p.track))
            } else {
                IkatCloth(
                    threads,
                    Modifier.fillMaxWidth().height(132.dp).clip(RoundedCornerShape(3.dp))
                        .semantics { contentDescription = res.getString(R.string.cloth_desc, res.inMonth(ym)) },
                )
            }
            Spacer(Modifier.height(18.dp))
            val empty = uzs.isEmpty() && others.isEmpty()
            val caption = res.getString(if (empty) R.string.nothing_spent_in else R.string.spent_in, res.inMonth(ym))
            BigTotal(sumOf(spend, "UZS"), caption, others)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Figure(
                    stringResource(R.string.sent_to_people), perCurrency(sent), p.ink, Modifier.weight(1f).padding(end = 8.dp),
                    selected = only == Categories.TRANSFERS, onClick = { toggle(Categories.TRANSFERS) }.takeIf { sent.isNotEmpty() },
                )
                Figure(
                    stringResource(R.string.came_in), perCurrency(came, "+"), if (came.isNotEmpty()) p.income else p.ink, Modifier.weight(1f),
                    selected = only == Categories.INCOME, onClick = { toggle(Categories.INCOME) }.takeIf { came.isNotEmpty() },
                )
            }
            if (d.days.isEmpty()) PaymePrompt(res.getString(R.string.no_sms_month), onImport)
            Spacer(Modifier.height(12.dp))
        }
        categoryRows(d.rows, only) { toggle(it) }
        if (d.own.isNotEmpty()) {
            item(key = "own-gap") { Spacer(Modifier.height(12.dp)) }
            categoryRows(d.own, only) { toggle(it) }
        }
        if (category != null && only == null) item(key = "filter-absent") {
            Column(Modifier.padding(top = 20.dp)) {
                Text(stringResource(R.string.filter_absent, res.categoryLabel(category)), fontFamily = Golos, fontSize = 14.sp, color = p.muted)
                Text(
                    stringResource(R.string.filter_clear),
                    Modifier.clip(RoundedCornerShape(4.dp)).clickable(role = Role.Button) { onCategory(null) }.padding(vertical = 8.dp),
                    fontFamily = Golos, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = p.ink, textDecoration = TextDecoration.Underline,
                )
            }
        }
        if (only == Categories.VIA_PAYME) item(key = "payme-import") {
            Text(
                stringResource(R.string.import_payme),
                Modifier.padding(top = 20.dp).clip(RoundedCornerShape(4.dp)).clickable(role = Role.Button, onClick = onImport).padding(vertical = 8.dp),
                fontFamily = Golos, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = p.ink, textDecoration = TextDecoration.Underline,
            )
        }
        days.forEach { (day, list) ->
            item(key = "day-$day") {
                Text(
                    res.dayTitle(day, today), Modifier.padding(top = 32.dp, bottom = 6.dp).semantics { heading() },
                    fontFamily = Golos, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = p.ink,
                )
            }
            items(list, key = { "t-${it.key}" }) { TxnRow(it) { onTxn(it) } }
        }
        if (ledger.unparsed.isNotEmpty()) {
            item {
                Text(
                    stringResource(R.string.unparsed, ledger.unparsed.size),
                    Modifier.padding(top = 28.dp).clickable { showUnparsed = !showUnparsed }.padding(vertical = 8.dp),
                    fontFamily = Golos, fontSize = 14.sp, color = p.muted,
                )
            }
            if (showUnparsed) items(ledger.unparsed) { s ->
                Text("${s.sender}: ${s.body}", Modifier.padding(bottom = 8.dp), fontFamily = Golos, fontSize = 13.sp, color = p.muted)
            }
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}

/** Month filters that pick operations by kind rather than by spending category, keyed like categories. */
private val kindFilters = mapOf(Categories.TRANSFERS to Kind.TRANSFER_OUT, Categories.INCOME to Kind.INCOME, Categories.OWN to Kind.OWN_TRANSFER)

@Composable
private fun Modifier.filterTap(selected: Boolean, onClick: (() -> Unit)?): Modifier {
    if (onClick == null) return this
    val p = LocalPalette.current
    return clip(RoundedCornerShape(4.dp)).background(if (selected) p.track else Color.Transparent)
        .clickable(onClickLabel = stringResource(if (selected) R.string.filter_clear else R.string.filter_category), role = Role.Button, onClick = onClick)
}

@Composable
private fun Figure(label: String, values: List<String>, color: Color, modifier: Modifier, selected: Boolean = false, onClick: (() -> Unit)? = null) {
    val p = LocalPalette.current
    Column(modifier.filterTap(selected, onClick).padding(vertical = 4.dp)) {
        Text(label, fontFamily = Golos, fontSize = 13.sp, color = p.muted, fontWeight = if (selected) FontWeight.SemiBold else null)
        values.forEach { Text(it, Modifier.lineAround(19.sp, 6.sp), style = numeric, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = color) }
    }
}

@Composable
private fun TxnRow(t: Txn, onClick: () -> Unit) {
    val p = LocalPalette.current
    val thread = when (t.kind) {
        Kind.PURCHASE -> p.dye(t.category)
        Kind.TRANSFER_OUT -> p.ink
        Kind.INCOME -> p.income
        Kind.OWN_TRANSFER -> p.faint
    }
    val res = resources()
    val meta = when (t.kind) {
        Kind.PURCHASE -> "${res.categoryLabel(t.category)}, ${t.bank}"
        Kind.TRANSFER_OUT -> res.getString(R.string.sent_meta, t.bank)
        Kind.INCOME -> res.getString(R.string.came_meta, t.bank)
        Kind.OWN_TRANSFER -> res.getString(R.string.cat_own)
    } + if (t.markedBy != null) ", " + res.getString(R.string.mark_manual) else ""
    val own = t.kind == Kind.OWN_TRANSFER
    val value = (if (t.kind == Kind.INCOME) "+" else "") + amount(t.amount)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).clickable(onClickLabel = stringResource(R.string.edit), onClick = onClick).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(4.dp).height(42.dp).clip(RoundedCornerShape(2.dp)).background(thread))
        Text(
            "%02d:%02d".format(t.at.hour, t.at.minute), Modifier.padding(start = 12.dp).width(46.dp),
            style = numeric, fontSize = 15.sp, color = p.muted,
        )
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(t.merchant, fontFamily = Golos, fontSize = 16.sp, color = if (own) p.muted else p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(meta, fontFamily = Golos, fontSize = 13.sp, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            value, style = numeric, fontSize = 18.sp, fontWeight = FontWeight.Medium,
            color = when (t.kind) { Kind.INCOME -> p.income; Kind.OWN_TRANSFER -> p.muted; else -> p.ink },
        )
    }
}

private val YearMonth.middle get() = atDay(15).atStartOfDay()

/** Everything the month screen derives from the ledger, computed once per ledger and month rather than per frame. */
private class MonthData(ledger: Ledger, ym: YearMonth) {
    private val txns = Period.Month(ym).let { ledger.between(it.from, it.to) }
    val spend = Ledger.totals(txns, setOf(Kind.PURCHASE))
    val rows = ledger.byCategory(spend, ym.middle)
    val sent = Ledger.totals(txns, setOf(Kind.TRANSFER_OUT))
    val came = Ledger.totals(txns, setOf(Kind.INCOME))
    val own = ledger.byCategory(Ledger.totals(txns, setOf(Kind.OWN_TRANSFER)), ym.middle)
    val days = txns.groupBy { it.at.toLocalDate() }
}

class MonthSummary(val ym: YearMonth, val som: Long, val threads: List<Strand>, val byCategory: Map<String, Long>)

fun monthSummaries(ledger: Ledger, year: Int, p: Palette): List<MonthSummary> = (1..12).map { m ->
    val period = Period.Month(YearMonth.of(year, m))
    val spend = Ledger.totals(ledger.between(period.from, period.to), setOf(Kind.PURCHASE))
    val uzs = spend["UZS"].orEmpty()
    val threads = threadsOf(ledger.byCategory(spend, period.ym.middle), p)
    MonthSummary(period.ym, uzs.sumOf { it.total.minor }, threads, uzs.associate { it.category to it.total.minor })
}

@Composable
fun YearScreen(
    ledger: Ledger, year: Int, today: LocalDate, category: String?, onCategory: (String?) -> Unit,
    onPick: () -> Unit, onYear: (Int) -> Unit, onMonth: (YearMonth) -> Unit, onSearch: () -> Unit,
) {
    val p = LocalPalette.current
    val res = resources()
    val spend = remember(ledger, year) { Period.Year(year).let { Ledger.totals(ledger.between(it.from, it.to), setOf(Kind.PURCHASE)) } }
    val rows = remember(ledger, year) { ledger.byCategory(spend, YearMonth.of(year, 7).middle) }
    val months = remember(ledger, year, p) { monthSummaries(ledger, year, p) }
    val withData = months.filter { it.som > 0 }
    val total = sumOf(spend, "UZS")
    val others = otherCurrencies(spend)
    // Month bars are in som, so only a category with som spending can be shown by month.
    val inSom = spend["UZS"].orEmpty().map { it.category }.toSet()
    val only = category?.takeIf { it in inSom }
    fun shown(m: MonthSummary) = if (only == null) m.som else m.byCategory[only] ?: 0L
    val max = months.maxOf(::shown).coerceAtLeast(1)
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), state = list) {
        item {
            PeriodHeader(
                title = "$year", prevLabel = res.getString(R.string.year_n, year - 1), nextLabel = res.getString(R.string.year_n, year + 1),
                hasNext = year < today.year, onTitle = onPick, onSearch = onSearch,
                onPrev = { onYear(year - 1) }, onNext = { onYear(year + 1) },
            )
            val caption = if (withData.size >= 2) res.getString(R.string.spent_year_avg, year, res.shortSom(total / withData.size))
            else res.getString(R.string.spent_year, year)
            BigTotal(total, caption, others)
            Spacer(Modifier.height(16.dp))
        }
        items(months, key = { "m-${it.ym}" }) { m ->
            val has = m.som > 0
            val value = shown(m)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 34.dp).clickable(enabled = has, onClickLabel = res.getString(R.string.open_item, res.monthName(m.ym))) { onMonth(m.ym) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(res.monthShort(m.ym), Modifier.width(40.dp), fontFamily = Golos, fontSize = 14.sp, color = if (has) p.ink else p.muted)
                Box(Modifier.weight(1f).height(22.dp), contentAlignment = Alignment.CenterStart) {
                    if (value > 0) {
                        val threads = if (only == null) m.threads else listOf(Strand(1f, p.dye(only)))
                        ClothSwatch(threads, p.track, Modifier.fillMaxWidth(value.toFloat() / max).fillMaxHeight())
                    }
                }
                Text(
                    when { value <= 0 -> ""; only == null -> res.millions(value); else -> res.shortSom(value) },
                    Modifier.width(if (only == null) 52.dp else 76.dp), style = numeric, fontSize = 15.sp, color = p.ink, textAlign = TextAlign.End,
                )
            }
        }
        item {
            val note = if (only == null) stringResource(R.string.year_footnote) else stringResource(R.string.year_category_footnote, res.categoryLabel(only))
            Text(note, Modifier.padding(start = 40.dp, top = 8.dp, bottom = 28.dp), fontFamily = Golos, fontSize = 13.sp, color = p.muted)
        }
        categoryRows(rows, only, canTap = { it in inSom }) {
            val next = if (it == only) null else it
            onCategory(next)
            // The month bars sit above the categories; bring them into view so the change is visible.
            if (next != null) scope.launch { list.animateScrollToItem(1) }
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}

/** Every operation whose shop or person name contains the query, across all time, newest first. */
@Composable
fun SearchScreen(ledger: Ledger, today: LocalDate, onClose: () -> Unit, onTxn: (Txn) -> Unit) {
    val p = LocalPalette.current
    val res = resources()
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val q = query.trim()
    val found = remember(ledger, q) {
        if (q.length < 2) emptyList() else ledger.transactions.filter { it.merchant.contains(q, ignoreCase = true) }.sortedByDescending { it.at }
    }
    fun som(kinds: Set<Kind>) = found.filter { it.amount.currency == "UZS" && it.kind in kinds }.sumOf { it.amount.minor }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(ChevronLeft, stringResource(R.string.close), tint = p.ink) }
                BasicTextField(
                    query, { query = it }, Modifier.weight(1f).focusRequester(focus).padding(vertical = 12.dp),
                    singleLine = true, cursorBrush = SolidColor(p.ink),
                    textStyle = TextStyle(fontFamily = Golos, fontSize = 20.sp, color = p.ink),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    decorationBox = { field ->
                        Box {
                            if (query.isEmpty()) Text(stringResource(R.string.search_hint), fontFamily = Golos, fontSize = 20.sp, color = p.muted)
                            field()
                        }
                    },
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(p.track))
            if (q.length >= 2) {
                Column(Modifier.padding(top = 16.dp)) {
                    if (found.isEmpty()) {
                        Text(stringResource(R.string.search_nothing), fontFamily = Golos, fontSize = 15.sp, color = p.muted)
                    } else {
                        Text(stringResource(R.string.search_count, found.size), fontFamily = Golos, fontSize = 15.sp, color = p.muted)
                        val out = som(setOf(Kind.PURCHASE, Kind.TRANSFER_OUT))
                        val came = som(setOf(Kind.INCOME))
                        if (out > 0) Text(stringResource(R.string.search_out, groupDigits(out / 100)), style = numeric, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = p.ink)
                        if (came > 0) Text(stringResource(R.string.search_came, groupDigits(came / 100)), style = numeric, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = p.income)
                    }
                }
            }
        }
        found.groupBy { it.at.toLocalDate() }.forEach { (day, list) ->
            item(key = "day-$day") {
                Text(
                    res.dayTitle(day, today) + if (day.year != today.year) " ${day.year}" else "",
                    Modifier.padding(top = 28.dp, bottom = 6.dp).semantics { heading() },
                    fontFamily = Golos, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = p.ink,
                )
            }
            items(list, key = { "t-${it.key}" }) { TxnRow(it) { onTxn(it) } }
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}
