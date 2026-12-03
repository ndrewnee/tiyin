package uz.tiyin.core

import java.io.File
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ParsersTest {
    private val now = LocalDateTime.of(2026, 11, 24, 12, 0)

    private fun parsed(sender: String, body: String): Txn {
        val r = Parsers.parse(Sms(sender, body, now))
        assertIs<ParseResult.Parsed>(r, "not parsed: $body")
        return r.txn
    }

    @Test
    fun humoPurchase() {
        val t = parsed("HUMO", "HUMOCARD *1111: oplata 25500.00 UZS; YandexGO Taxi UB OPL; 26-11-24 09:10;  Dostupno: 100000.00 UZS")
        assertEquals(Kind.PURCHASE, t.kind)
        assertEquals(Money(2_550_000, "UZS"), t.amount)
        assertEquals("YandexGO Taxi UB OPL", t.merchant)
        assertEquals(LocalDateTime.of(2026, 11, 24, 9, 10), t.at)
        assertEquals(Money(10_000_000, "UZS"), t.balance)
        assertEquals("Такси", Categories.categorize(t))
    }

    @Test
    fun humoMerchantCutAtCity() {
        val t = parsed("HUMO", "HUMOCARD *1111: oplata 716000.00 UZS; ZOO DOCTOR XK>TASHKE; 26-11-23 10:51;  Dostupno: 100000.00 UZS")
        assertEquals("ZOO DOCTOR XK", t.merchant)
        assertEquals("Животные", Categories.categorize(t))
    }

    @Test
    fun humoTransfers() {
        assertEquals(Kind.TRANSFER_OUT, parsed("HUMO", "HUMOCARD *1111: oplata 200000.00 UZS; PAYME P2P HUMO NA UZ; 26-11-16 14:40; Dostupno: 100000.00 UZS").kind)
        assertEquals(Kind.TRANSFER_OUT, parsed("HUMO", "HUMOCARD *1111: operacija 500000.00 UZS; PAYME P2P H2H>TASHKE; 26-11-20 10:27; Dostupno: 100000.00 UZS").kind)
        assertEquals(Kind.TRANSFER_OUT, parsed("HUMO", "HUMOCARD *1111: oplata 3000000.00 UZS; ASAKABANK HUMO UZCAR; 26-11-18 23:10; Dostupno: 100000.00 UZS").kind)
        assertEquals(Kind.OWN_TRANSFER, parsed("HUMO", "HUMOCARD *1111: popolnenie 1198000.00 UZS; VISA USD KB to HUMO; 26-11-15 17:10; Dostupno: 100000.00 UZS").kind)
        assertEquals(Kind.INCOME, parsed("HUMO", "HUMOCARD *1111: popolnenie 650.00 UZS; YANDEX LAVKA POPOL K; 26-11-18 15:23; Dostupno: 100000.00 UZS").kind)
    }

    @Test
    fun humoPaymeHasNoMerchant() {
        val t = parsed("HUMO", "HUMOCARD *1111: oplata 1500000.00 UZS; PAYME OPLATA QR>TASH; 26-11-21 10:00; Dostupno: 100000.00 UZS")
        assertEquals(Kind.PURCHASE, t.kind)
        assertEquals(Categories.VIA_PAYME, Categories.categorize(t))
    }

    @Test
    fun uzcardPurchase() {
        val t = parsed("UZCARD", "Xarid: ZOO DOCTOR XK, TASHKENT, MIRABAD 33 22.11.26 14:21 karta ***2222. Miqdor:295000.00 UZS, Qoldiq:100000.00 UZS")
        assertEquals(Kind.PURCHASE, t.kind)
        assertEquals("ZOO DOCTOR XK", t.merchant)
        assertEquals("2222", t.account)
        assertEquals(LocalDateTime.of(2026, 11, 22, 14, 21), t.at)
        assertEquals(Money(29_500_000, "UZS"), t.amount)
    }

    @Test
    fun uzcardCommaSeparated() {
        val income = parsed("UZCARD", "Kirim: TOSHKENT SH., ORIENT FINANS KHAT BANKI, UZ,02.12.26 16:21,karta ***2222. Miqdor:500000.00 UZS Qoldiq:600000.00 UZS")
        assertEquals(Kind.INCOME, income.kind)
        assertEquals("ORIENT FINANS KHAT BANKI", income.merchant)
        assertEquals("2222", income.account)
        assertEquals(LocalDateTime.of(2026, 12, 2, 16, 21), income.at)
        assertEquals(Money(50_000_000, "UZS"), income.amount)
        assertEquals(Money(60_000_000, "UZS"), income.balance)

        val out = parsed("UZCARD", "Kartadan chiqim: TOSHKENT SH., ASAKA AT BANKINING BOSH, UZ,02.12.26 16:30,karta ***2222. Miqdor:200000.00 UZS Qoldiq:400000.00 UZS")
        assertEquals(Kind.TRANSFER_OUT, out.kind)
        assertEquals("ASAKA AT BANKINING BOSH", out.merchant)

        val deposit = parsed("UZCARD", "To'lov: ANB DEPOZIT ANORMOBILE, UZ,03.12.26 09:34,karta ***2222. Miqdor:300000.00 UZS Qoldiq:100000.00 UZS")
        assertEquals(Kind.OWN_TRANSFER, deposit.kind)
        assertEquals("ANB DEPOZIT ANORMOBILE", deposit.merchant)

        val shop = parsed("UZCARD", "To'lov: ZOO DOCTOR XK, UZ,03.12.26 10:00,karta ***2222. Miqdor:50000.00 UZS Qoldiq:50000.00 UZS")
        assertEquals(Kind.PURCHASE, shop.kind)
        assertEquals("ZOO DOCTOR XK", shop.merchant)
    }

    @Test
    fun kapitalbankCard() {
        val out = parsed("kapitalbank", "Snyatiye, 15.11.26 v 17:10. Karta (*3333). Summa: 100.00 USD. VISA MC USD 2 HUMO KB>Tashkent UZ. Dostupno: 100000.00 USD")
        assertEquals(Kind.OWN_TRANSFER, out.kind)
        assertEquals(Money(10_000, "USD"), out.amount)
        assertEquals(LocalDateTime.of(2026, 11, 15, 17, 10), out.at)

        val fromDeposit = parsed("kapitalbank", "Popolneniye, 18.11.26 v 09:09. Karta (*3333). Summa: 500.00 USD. DEP USD 2 VISA MC USD>Tashkent UZ. Dostupno: 100000.00 USD")
        assertEquals(Kind.OWN_TRANSFER, fromDeposit.kind)

        val buy = parsed("kapitalbank", "Karta *3333. Xarid/Pokupka \"ANTHROPIC* CLAUDE SU\", -200.00, USD, \"19-11-2026 15:05\". Dostupno: 100.00, USD.")
        assertEquals(Kind.PURCHASE, buy.kind)
        assertEquals(Money(20_000, "USD"), buy.amount)
        assertEquals("Подписки и сервисы", Categories.categorize(buy))
    }

    @Test
    fun kapitalbankVisaToVisaIsSomeoneElse() {
        val came = parsed("kapitalbank", "Popolneniye, 03.12.26 v 12:58. Karta (*3333). Summa: 100.00 USD. VISA MC USD 2 VISA MC USD>Tashkent UZ. Dostupno: 200.00 USD")
        assertEquals(Kind.INCOME, came.kind)
        assertEquals(Money(10_000, "USD"), came.amount)
        val sent = parsed("kapitalbank", "Snyatiye, 03.12.26 v 13:00. Karta (*3333). Summa: 50.00 USD. VISA MC USD 2 VISA MC USD>Tashkent UZ. Dostupno: 150.00 USD")
        assertEquals(Kind.TRANSFER_OUT, sent.kind)
        val interest = parsed("kapitalbank", "Popolneniye, 22.11.26 v 14:15. Karta (*3333). Summa: 10.00 USD. ACCOUNT USD 2 VISA MC USD>Tashkent UZ. Dostupno: 160.00 USD")
        assertEquals(Kind.OWN_TRANSFER, interest.kind)
    }

    @Test
    fun anorbankPurchase() {
        val body = "30.11.2026 00:07 Pokupka 10.50 USD komissia 0.00 UZS po karte 999999***5555 v terminale aliexpress, SG, ostatok 1000.00 UZS"
        val received = LocalDateTime.of(2026, 11, 29, 21, 8)
        val t = assertIs<ParseResult.Parsed>(Parsers.parse(Sms("Anor_Bank", body, received))).txn
        assertEquals(Kind.PURCHASE, t.kind)
        assertEquals(Money(1_050, "USD"), t.amount)
        assertEquals("aliexpress", t.merchant)
        assertEquals("5555", t.account)
        assertEquals(received, t.at)
        assertEquals("Маркетплейсы", Categories.categorize(t))

        val late = assertIs<ParseResult.Parsed>(Parsers.parse(Sms("Anor_Bank", body, received.plusDays(2)))).txn
        assertEquals(LocalDateTime.of(2026, 11, 30, 0, 7), late.at)

        val code = Sms("Anor_Bank", "Card: 999999******5555; Amount: 10.50 USD; Date: 29-11-26 21:07; Merchant: aliexpress; OTP:1234", received)
        kotlin.test.assertFalse(Parsers.shouldStore(code))
    }

    @Test
    fun dictionaryCategories() {
        fun category(merchant: String) =
            Categories.categorize(parsed("HUMO", "HUMOCARD *1111: oplata 5000.00 UZS; $merchant; 26-11-24 10:00; Dostupno: 100000.00 UZS"))
        assertEquals("Кафе и рестораны", category("OOO RASSVET KOFE"))
        assertEquals("Животные", category("VETCLINIC 24"))
        assertEquals("Животные", category("OOO PES I KOT"))
        assertEquals("Путешествия", category("UZUMBANK OPLATA CENTRUMAIR"))
        assertEquals("Маркетплейсы", category("OOO UZUM MARKET"))
        assertEquals("Такси", category("OOO YGO UB"))
        assertEquals("Подписки и сервисы", category("YANDEX PLUS"))
        assertEquals("Подписки и сервисы", category("LINODE . AKAMAI>CAMB"))
        assertEquals("Подписки и сервисы", category("RAILWAY"))
        assertEquals(Categories.OTHER, category("UZ RAILWAY TICKETS"))
        assertEquals("Здоровье", category("KOINOT RADIOTEXNIKA"))
        assertEquals("Здоровье", category("KOINOTRADIO TEXNIKA MOLLAR"))
        assertEquals("Криптовалюта", category("BN 1 OPLATA"))
        assertEquals("Криптовалюта", category("COINPAY BINANCE OPLATA"))
        for (hidden in listOf("AO CLICK>Toshkent", "CLICK OPLATA", "AAB CLICK QR OPLATA", "Tez Qr", "Единый QR", "PAYME OPLATA")) {
            assertEquals(Categories.VIA_PAYME, category(hidden), hidden)
        }
        assertEquals(Categories.OTHER, category("CLICK OPLATA BEELINE"))
        assertEquals(Categories.TAXES, category("CLICK MUNIS GOS PLAT"))
    }

    @Test
    fun kapitalbankShortNumber() {
        val body = "Snyatiye, 15.11.26 v 14:32. Karta (*3333). Summa: 100.00 USD. VISA MC USD 2 HUMO KB>Tashkent UZ. Dostupno: 100.00 USD"
        val out = parsed("2212", body)
        assertEquals("KAPITALBANK", out.bank)
        assertEquals(Kind.OWN_TRANSFER, out.kind)

        val at = LocalDateTime.of(2026, 11, 15, 14, 33)
        val both = Ledger(listOf(Sms("2212", body, at), Sms("kapitalbank", body, at.plusMinutes(1))))
        assertEquals(1, both.transactions.size)
    }

    @Test
    fun kapitalbankDeposits() {
        val out = parsed("kapitalbank", "S vklada 'Test vklad' spisano 500.00 USD. Ostatok - 1000.00 USD. 18.11.2026.")
        assertEquals(Kind.OWN_TRANSFER, out.kind)
        val interest = parsed("kapitalbank", "Vyplata % po vkladu 'Test vklad' - 10.00 USD. Ostatok na schete 20200000000000000001 - 10.00 USD. 19.11.2026")
        assertEquals(Kind.INCOME, interest.kind)
        assertEquals(Money(1_000, "USD"), interest.amount)

        val uz = Parsers.parse(Sms("kapitalbank", "'Test vklad' omonatidan 500.00 USD yechildi. Qoldiq - 1000.00 USD. 18.11.2026.", now))
        assertIs<ParseResult.Ignored>(uz)
    }

    @Test
    fun asakabankDeposit() {
        val t = parsed("ASAKABANK", "Po vkladu XX-908 proizvedena operatsiya \"Prisoedinenie nachislennyh\" na summu 1 234 567.89 sum. Ostatok vklada 50 000 000.00 sum, Data 24.11.2026")
        assertEquals(Kind.INCOME, t.kind)
        assertEquals(Money(123_456_789, "UZS"), t.amount)
        assertEquals(now, t.at)
    }

    @Test
    fun depositToCardIsOwnTransfer() {
        val out = parsed("ASAKABANK", "Po vkladu XX-1960 proizvedena operatsiya \"Rashod beznalichnymi(Digit\" na summu -1 000 000.00 sum. Ostatok vklada 2 000 000.00 sum, Data 24.11.2026")
        assertEquals(Kind.OWN_TRANSFER, out.kind)
        assertEquals(Money(100_000_000, "UZS"), out.amount)

        val toCard = parsed("HUMO", "HUMOCARD *4444: popolnenie 1000000.00 UZS; ASAKABANK OMONAT>Tas; 26-11-24 15:40;  Dostupno: 100000.00 UZS")
        assertEquals(Kind.OWN_TRANSFER, toCard.kind)
    }

    @Test
    fun codesAndStrangersAreIgnored() {
        assertIs<ParseResult.Ignored>(Parsers.parse(Sms("Payme", "Payme: kod 123456. Hech kimga bermang", now)))
        assertIs<ParseResult.Ignored>(Parsers.parse(Sms("Beeline", "Balans 1000 sum", now)))
        assertIs<ParseResult.Unparsed>(Parsers.parse(Sms("HUMO", "Yangi aksiya! HUMO bilan cashback", now)))
    }

    @Test
    fun onlyBankSmsWithoutCodesAreStored() {
        assertTrue(Parsers.shouldStore(Sms("HUMO", "HUMOCARD *1111: oplata 5000.00 UZS; CODE CAFE; 26-11-19 09:03; Dostupno: 100000.00 UZS", now)))
        assertTrue(Parsers.shouldStore(Sms("HUMO", "Yangi aksiya! HUMO bilan cashback", now)))
        kotlin.test.assertFalse(Parsers.shouldStore(Sms("Payme", "Payme: kod 123456. Hech kimga bermang", now)))
        kotlin.test.assertFalse(Parsers.shouldStore(Sms("Beeline", "Balans 1000 sum", now)))
    }

    @Test
    fun duplicatesWithinMinutesCollapse() {
        val body = "HUMOCARD *1111: oplata 39000.00 UZS; YandexGO Taxi UB OPL; 26-11-23 22:16; Dostupno: 100000.00 UZS"
        val ledger = Ledger(listOf(Sms("HUMO", body, now), Sms("HUMO", body, now.plusSeconds(30)), Sms("humo", "$body ", now.plusHours(2))))
        assertEquals(1, ledger.transactions.size)
    }

    @Test
    fun dollarsWeighAsMuchAsTheUsersOwnExchanges() {
        fun out(time: String) = Sms("kapitalbank", "Snyatiye, 15.11.26 v $time. Karta (*3333). Summa: 100.00 USD. VISA MC USD 2 HUMO KB>Tashkent UZ. Dostupno: 500.00 USD", now)
        fun into(time: String, som: String) = Sms("HUMO", "HUMOCARD *1111: popolnenie $som UZS; VISA USD KB to HUMO; 26-11-15 $time; Dostupno: 100000.00 UZS", now)
        val spending = listOf(
            Sms("kapitalbank", "Karta *3333. Xarid/Pokupka \"GOOGLE*PLAY>MOUNTAIN\", -20.00, USD, \"20-11-2026 10:00\". Dostupno: 480.00, USD.", now),
            Sms("HUMO", "HUMOCARD *1111: oplata 200000.00 UZS; KORZINKA; 26-11-20 10:00; Dostupno: 100000.00 UZS", now),
            Sms("HUMO", "HUMOCARD *1111: oplata 10000.00 UZS; YANDEX PLUS; 26-11-20 11:00; Dostupno: 100000.00 UZS", now),
        )
        val at = LocalDateTime.of(2026, 11, 15, 0, 0)
        fun rows(l: Ledger) = Ledger.totals(l.transactions, setOf(Kind.PURCHASE)).values.flatten()

        val ledger = Ledger(spending + out("10:00") + into("10:00", "1198000.00") + out("11:00") + into("11:01", "1200000.00") + out("12:00") + into("12:00", "5000.00"))
        assertEquals(1_198_000_00, ledger.inSom(Money(100_00, "USD"), at))
        assertEquals(listOf("Подписки и сервисы" to 249_600_00L, "Продукты и доставка" to 200_000_00L), ledger.weights(rows(ledger), at))
        assertEquals(listOf("USD", "UZS", "UZS"), ledger.byWorth(rows(ledger), at).map { it.total.currency })

        val noExchange = Ledger(spending)
        assertEquals(null, noExchange.inSom(Money(100_00, "USD"), at))
        assertEquals(listOf("Продукты и доставка" to 200_000_00L, "Подписки и сервисы" to 10_000_00L), noExchange.weights(rows(noExchange), at))
        assertEquals("USD", noExchange.byWorth(rows(noExchange), at).last().total.currency)
    }

    /** Runs over a local export of real SMS (sender<TAB>body per line) when TIYIN_SAMPLES points to one. */
    @Test
    fun realSamplesAllParse() {
        val path = System.getenv("TIYIN_SAMPLES") ?: return
        val sms = File(path).readLines().filter { it.isNotBlank() }.map {
            val (sender, body) = it.split("\t", limit = 2)
            Sms(sender, body, now)
        }
        val failed = sms.filter { Parsers.parse(it) is ParseResult.Unparsed }
        assertTrue(failed.isEmpty(), "unparsed:\n" + failed.joinToString("\n") { "${it.sender}: ${it.body}" })
    }
}
