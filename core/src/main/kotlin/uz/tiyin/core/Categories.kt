package uz.tiyin.core

object Categories {
    const val OTHER = "Прочее"
    const val VIA_PAYME = "Оплата через Payme"
    const val TRANSFERS = "Переводы"
    const val INCOME = "Поступления"
    const val OWN = "Между своими счетами"
    const val TAXES = "Налоги и госуслуги"

    /** Every spending category the user can pick, in the order the picker shows them. */
    val spending = listOf(
        "Продукты и доставка", "Кафе и рестораны", "Такси", "Транспорт", "Авто", "Маркетплейсы", "Покупки", "Одежда",
        "Техника", "Дом", "Жильё", "Коммунальные", "Связь", "Подписки и сервисы", "Здоровье", "Красота", "Животные",
        "Спорт и развлечения", "Путешествия", "Образование", "Услуги", TAXES, "Криптовалюта", "Наличные", OTHER,
    )

    private val rules: List<Pair<String, Regex>> = listOf(
        "Такси" to "YANDEXGO TAXI|YANDEX GO|MYTAXI|WB TAXI|TAXI|\\bYGO UB\\b",
        "Продукты и доставка" to "LAVKA|YANDEX ?EATS|YANDEX EDA|EXPRESS24|KORZINKA|MAKRO|HAVAS|CARREFOUR|BAZAAR|FOOD|QANDOLAT|WHITE DRINK",
        "Кафе и рестораны" to "\\bKOFE\\b|\\bCOFFEE\\b",
        "Животные" to "ZOO|\\bVET|\\bPES I KOT\\b",
        "Здоровье" to "FARM|PHARM|APTEKA|DORIXONA|MED CENTER|MEDICAL|CLINIC|KLINIKA|\\bMED\\b|KOINOT ?RADIO ?TEXNIKA",
        "Путешествия" to "AIRWAYS|AIRLINES|CENTRUM ?AIR|AVIA|HOTEL|BOOKING",
        "Маркетплейсы" to "OZON|ALIEXPRESS|WB INT|WILDBERRIES|UZUM MARKET|UZUM",
        "Подписки и сервисы" to "ANTHROPIC|OPENAI|GOOGLE|APPLE\\.COM|NETFLIX|SPOTIFY|STEAM|YOUTUBE|LINODE|^RAILWAY(>|$)|YANDEX PLUS",
        "Одежда" to "FASHION|ZARA|LC WAIKIKI|DEFACTO|SPORTMASTER",
        "Дом" to "KITCHEN|HOME|MEBEL|TEXTILE",
        // "BN 1 OPLATA" is how a card top-up of Binance is named.
        "Криптовалюта" to "BINANCE|\\bBN 1 OPLATA\\b",
        "Наличные" to "ATM|BANKOMAT|NALICH",
        TAXES to "MUNIS|SOLIQ|GOS PLATEJ|DAVLAT BOJ",
        // Only names that say nothing about the shop: "CLICK OPLATA BEELINE" or "CLICK KOMUNAL" do.
        VIA_PAYME to "^(AO )?CLICK( OPLATA)?$|\\bCLICK QR\\b|^(Tez|Единый) QR$",
    ).map { (name, re) -> name to Regex(re, RegexOption.IGNORE_CASE) }

    private val payme = Regex("PAYME", RegexOption.IGNORE_CASE)

    /**
     * The dictionary wins, then Payme's own category, then other purchases in the [same] shop, then
     * [looked]: categories found for merchants the dictionary does not know (see [Orginfo]).
     */
    fun categorize(txn: Txn, looked: Map<String, String> = emptyMap(), same: SameShop = SameShop()): String = when (txn.kind) {
        Kind.OWN_TRANSFER -> OWN
        Kind.INCOME -> INCOME
        Kind.TRANSFER_OUT -> TRANSFERS
        Kind.PURCHASE -> known(txn) ?: same.category(txn.merchant) ?: looked[txn.merchant] ?: OTHER
    }

    /** What the purchase itself tells, without other purchases or lookups. */
    internal fun known(txn: Txn): String? {
        // A name taken from Payme's export is the real merchant, so "Payme Plus" is not a payment via Payme.
        val fromPayme = txn.payme != null && txn.merchant == txn.payme.supplier
        return rules.firstOrNull { (_, re) -> re.containsMatchIn(txn.merchant) }?.first
            ?: VIA_PAYME.takeIf { !fromPayme && payme.containsMatchIn(txn.merchant) }
            ?: txn.payme?.let { PaymeExport.category(it.category) }
    }
}

/** Categories of shops by name, learned from the purchases that tell their own category. */
class SameShop(purchases: List<Txn> = emptyList()) {
    private val byName: Map<String, String> = purchases
        .filter { it.kind == Kind.PURCHASE }
        .sortedByDescending { it.at }
        .mapNotNull { t -> Categories.known(t)?.takeIf { it != Categories.VIA_PAYME }?.let { MerchantNames.normalize(t.merchant) to it } }
        .groupBy({ it.first }, { it.second })
        // Payme may file one shop differently; the usual category wins, the latest one on a tie.
        .mapValues { (_, found) -> found.groupingBy { it }.eachCount().maxBy { it.value }.key }

    fun category(merchant: String): String? {
        val name = MerchantNames.normalize(merchant)
        return if (name.length < 3) null else byName[name]
    }
}
