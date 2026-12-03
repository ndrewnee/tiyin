package uz.tiyin.core

import java.time.Duration
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * Everything is derived from the stored raw SMS and Payme export rows on every read, so a parser or
 * category fix applies to the whole history without migrations, and an SMS that arrives after an
 * export pairs with its row instead of being counted twice.
 */
class Ledger(
    raw: List<Sms>,
    lookedUpCategories: Map<String, String> = emptyMap(),
    payme: List<PaymeOp> = emptyList(),
    marks: Marks = Marks(),
) {
    val transactions: List<Txn>
    val unparsed: List<Sms>
    val ignored: Int

    /** Merchants of purchases that neither the dictionary, an earlier lookup nor the user could place. */
    val unknownMerchants: Set<String>
        get() = transactions.filter { it.kind == Kind.PURCHASE && it.category == Categories.OTHER && it.markedBy == null }.map { it.merchant }.toSet()

    init {
        val txns = mutableListOf<Txn>()
        val failed = mutableListOf<Sms>()
        var skipped = 0
        for (sms in dedupe(raw)) {
            when (val r = Parsers.parse(sms)) {
                is ParseResult.Parsed -> txns += r.txn
                is ParseResult.Unparsed -> failed += sms
                is ParseResult.Ignored -> skipped++
            }
        }
        val all = withPayme(txns, payme)
        val same = SameShop(all)
        transactions = all
            .map { t ->
                val (mark, scope) = marks.find(t)?.takeIf { it.first.fits(t.outgoing) }
                    ?: return@map t.copy(category = Categories.categorize(t, lookedUpCategories, same))
                val marked = t.copy(kind = mark.kind, markedBy = scope)
                marked.copy(category = mark.category.takeIf { mark.kind == Kind.PURCHASE } ?: Categories.categorize(marked, lookedUpCategories, same))
            }
            .sortedByDescending { it.at }
        unparsed = failed.sortedByDescending { it.receivedAt }
        ignored = skipped
    }

    fun between(from: LocalDateTime, to: LocalDateTime): List<Txn> =
        transactions.filter { !it.at.isBefore(from) && it.at.isBefore(to) }

    data class CategoryTotal(val category: String, val total: Money, val count: Int)

    /**
     * Rates the user's own exchanges went at. Moving $100 to a som card is two own transfers, one in each
     * currency, within a minute of each other.
     */
    private val exchanges: Map<String, List<Pair<LocalDateTime, Double>>> by lazy {
        val (som, foreign) = transactions.filter { it.kind == Kind.OWN_TRANSFER && it.amount.minor > 0 }.partition { it.amount.currency == "UZS" }
        val byMinute = som.groupBy { it.at.truncatedTo(ChronoUnit.MINUTES) }
        foreign.mapNotNull { f ->
            val minute = f.at.truncatedTo(ChronoUnit.MINUTES)
            val s = listOf(0L, 1L, -1L).firstNotNullOfOrNull { byMinute[minute.plusMinutes(it)]?.singleOrNull() } ?: return@mapNotNull null
            f.amount.currency to (f.at to s.amount.minor.toDouble() / f.amount.minor)
        }.groupBy({ it.first }, { it.second })
    }

    /** Roughly what [money] was worth in som around [at], for comparing sizes only; null without an exchange to judge by. */
    fun inSom(money: Money, at: LocalDateTime): Long? {
        if (money.currency == "UZS") return money.minor
        val near = exchanges[money.currency]?.sortedBy { Duration.between(it.first, at).abs() }?.take(NEAR_EXCHANGES) ?: return null
        // The median ignores an unrelated som transfer that happened in the same minute.
        return (money.minor * near.map { it.second }.sorted()[near.size / 2]).toLong()
    }

    /** A category with one sum per currency. [som] is their rough worth together, 0 when no exchange tells it. */
    data class CategoryRow(val category: String, val sums: List<Money>, val count: Int, val som: Long)

    /** Categories of [totals] and the sums inside them, largest first whatever the currency; those of unknown worth go last. */
    fun byCategory(totals: Map<String, List<CategoryTotal>>, at: LocalDateTime): List<CategoryRow> =
        totals.values.flatten().groupBy { it.category }
            .map { (category, list) ->
                CategoryRow(
                    category, list.map { it.total }.sortedByDescending { inSom(it, at) ?: -1 },
                    list.sumOf { it.count }, list.sumOf { inSom(it.total, at) ?: 0 },
                )
            }
            .sortedByDescending { it.som }

    companion object {
        private val paymePlaceholder = Regex("^PAYME\\b", RegexOption.IGNORE_CASE)
        private const val MATCH_WINDOW_SECONDS = 60L
        private const val NEAR_EXCHANGES = 5

        /**
         * Pairs each SMS with the export row for the same card, amount and minute. The SMS keeps kind,
         * amount and time; the row only names a merchant the SMS hides behind "PAYME OPLATA" and lends
         * its category. Rows nothing pairs with are operations the SMS never told about.
         */
        fun withPayme(txns: List<Txn>, ops: List<PaymeOp>): List<Txn> {
            if (ops.isEmpty()) return txns
            val pool = HashMap<Pair<String?, Money>, MutableList<PaymeOp>>()
            for (op in ops) pool.getOrPut(op.card to op.amount) { mutableListOf() } += op
            val paired = txns.sortedBy { it.at }.map { t ->
                val candidates = t.account?.let { pool[it to t.amount] } ?: return@map t
                fun gap(op: PaymeOp) = Math.abs(Duration.between(t.at, op.at.truncatedTo(ChronoUnit.MINUTES)).seconds)
                val op = candidates.filter { gap(it) <= MATCH_WINDOW_SECONDS }.minByOrNull(::gap) ?: return@map t
                candidates.remove(op)
                val named = paymePlaceholder.containsMatchIn(t.merchant) && op.supplier.isNotEmpty()
                t.copy(payme = op, merchant = if (named) op.supplier else t.merchant, outgoing = op.debit)
            }
            val alone = pool.values.flatten().map { op ->
                Txn(
                    sms = null, bank = op.cardName.takeIf { op.card != null && it.isNotEmpty() } ?: "Payme", account = op.card, kind = PaymeExport.kind(op),
                    amount = op.amount, merchant = op.supplier, at = op.at, balance = null, payme = op,
                )
            }
            return paired + alone
        }

        /**
         * The same SMS can be stored twice (delivered twice, or captured by the receiver and again from the
         * inbox with a different timestamp). Bank texts carry their own time and the new balance, so an
         * identical sender and text is always the same message.
         */
        fun dedupe(raw: List<Sms>): List<Sms> =
            raw.sortedBy { it.receivedAt }.distinctBy { (Parsers.bank(it.sender) ?: it.sender.uppercase()) to it.body.replace(Regex("\\s+"), " ").trim() }

        /** Totals per currency and category; own transfers are never counted. */
        fun totals(txns: List<Txn>, kinds: Set<Kind>): Map<String, List<CategoryTotal>> =
            txns.filter { it.kind in kinds }
                .groupBy { it.amount.currency }
                .mapValues { (currency, list) ->
                    list.groupBy { it.category }
                        .map { (cat, items) -> CategoryTotal(cat, Money(items.sumOf { it.amount.minor }, currency), items.size) }
                        .sortedByDescending { it.total.minor }
                }
    }
}
