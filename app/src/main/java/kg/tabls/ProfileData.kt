package kg.tabls

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import org.json.JSONObject

internal fun regionFlag(code:String):String=if(code in Locale.getISOCountries())code.map{String(Character.toChars(0x1f1e6+it.code-65))}.joinToString("") else ""
internal fun countryName(code:String,locale:Locale):String{
    val iso=code.uppercase(Locale.ROOT)
    if(regionFlag(iso).isEmpty())return code
    val name=when{
        iso=="US" && locale.language=="ru"->"США"
        iso=="US" && locale.language=="ky"->"АКШ"
        else->Locale("",iso).getDisplayCountry(locale)
    }
    return regionFlag(iso)+" "+name
}
internal fun moneyName(code:String,locale:Locale)=runCatching{
    val unit=Currency.getInstance(code)
    val flag=when(code){
        "EUR"->"🇪🇺"
        "XAF","XOF","XCD"->""
        else->regionFlag(code.take(2))
    }
    (flag+" "+unit.getDisplayName(locale).replaceFirstChar{it.titlecase(locale)}+" ($code)").trim()
}.getOrDefault(code)
internal fun ipoDate(raw:String,locale:Locale)=runCatching{
    LocalDate.parse(raw).format(DateTimeFormatter.ofPattern(when(locale.language){
        "ru"->"d MMMM yyyy 'года'"
        "en"->"MMMM d, yyyy"
        else->"d MMMM yyyy"
    },locale))
}.getOrDefault(raw)
internal fun industry(raw:String,tr:(String)->String)=when(raw.lowercase(Locale.ROOT)){
    "semiconductors","semiconductor","semiconductors & semiconductor equipment"->tr("Полупроводники|Semiconductors|Жарым өткөргүчтөр")
    "technology","technology hardware, storage & peripherals"->tr("Технологии и оборудование|Technology and hardware|Технология жана жабдуу")
    "software","software - infrastructure","software - application"->tr("Программное обеспечение|Software|Программалар")
    "banks","banking","banks - diversified"->tr("Банковские услуги|Banking|Банк кызматтары")
    "automobiles","auto manufacturers"->tr("Автомобилестроение|Automobiles|Автоунаа өндүрүшү")
    "aerospace & defense"->tr("Авиация, космос и оборона|Aerospace and defense|Авиация, космос жана коргонуу")
    "internet & direct marketing retail","internet retail"->tr("Интернет-торговля|Online retail|Интернет соодасы")
    "financial services","diversified financial services"->tr("Финансовые услуги|Financial services|Каржы кызматтары")
    "entertainment"->tr("Развлечения|Entertainment|Көңүл ачуу")
    "pharmaceuticals"->tr("Фармацевтика|Pharmaceuticals|Фармацевтика")
    "retail"->tr("Розничная торговля|Retail|Чекене соода")
    "interactive media & services","internet content & information"->tr("Интернет-сервисы и медиа|Internet and media|Интернет жана медиа")
    "textiles, apparel & luxury goods","footwear & accessories"->tr("Одежда и обувь|Apparel and footwear|Кийим жана бут кийим")
    "restaurants"->tr("Рестораны|Restaurants|Ресторандар")
    "beverages"->tr("Напитки|Beverages|Суусундуктар")
    "transportation","ground transportation"->tr("Транспорт|Transport|Унаа")
    else->raw
}
internal fun exchangeName(raw:String,tr:(String)->String)=when(raw.uppercase(Locale.ROOT)){
    "NASDAQ NMS - GLOBAL MARKET","NASDAQ GLOBAL MARKET"->"NASDAQ · "+tr("Глобальный рынок|Global Market|Дүйнөлүк рынок")
    "NASDAQ GS - GLOBAL SELECT MARKET","NASDAQ GLOBAL SELECT MARKET"->"NASDAQ · Global Select"
    "NEW YORK STOCK EXCHANGE, INC.","NEW YORK STOCK EXCHANGE"->tr("NYSE · Нью-Йоркская биржа|NYSE · New York Stock Exchange|NYSE · Нью-Йорк биржасы")
    else->raw
}
internal fun localizedNumber(raw:String,locale:Locale):String{
    val n=raw.toBigDecimalOrNull()?:return raw
    return NumberFormat.getNumberInstance(locale).apply{
        maximumFractionDigits=if(n.abs()<BigDecimal.ONE)maxOf(6,n.scale()-n.precision()+5) else 4
        roundingMode=RoundingMode.HALF_UP
    }.format(n)
}

internal data class Facts(val name:String,val value:String,val group:Int=0,val help:String="",val link:String="")
internal val peHelp="Цена акции, делённая на прибыль на акцию за последние 12 месяцев. При убытке показатель трудно сравнивать.|Price divided by earnings per share for the past 12 months. Losses limit comparisons.|Акция баасы акыркы 12 айдагы бир акциянын пайдасына бөлүнөт."
internal val yieldHelp="Дивиденды за 12 месяцев в процентах от цены акции. Будущие выплаты могут измениться.|Dividends over 12 months as a share of the price. Future payments may change.|12 айлык дивиденддин баага карата пайызы. Төлөм өзгөрүшү мүмкүн."
internal val capHelp="Рыночная стоимость всех акций компании. Это не её выручка.|Market value of all outstanding shares, distinct from revenue.|Компаниянын бардык акцияларынын рыноктук баасы."

internal fun profileRows(j:JSONObject,locale:Locale,tr:(String)->String)=buildList{
    fun field(key:String,title:String,help:String="",format:(String)->String={it}){
        val raw=j.optString(key).trim()
        if(raw.isNotEmpty() && raw!="null")add(Facts(title,format(raw),0,help))
    }
    field("country","Страна|Country|Өлкө"){countryName(it,locale)}
    field("finnhubIndustry","Отрасль|Industry|Тармак"){industry(it,tr)}
    field("exchange","Биржа|Exchange|Биржа","Площадка, где торгуется бумага.|The venue where the security trades.|Баалуу кагаз сатылган жер."){exchangeName(it,tr)}
    field("currency","Валюта|Currency|Валюта"){moneyName(it,locale)}
    field("ipo","Выход на биржу (IPO)|IPO date|Биржага чыгуу (IPO)","Первое публичное размещение акций компании.|The first public offering of shares.|Акцияларды биринчи жолу элге сунуштоо."){ipoDate(it,locale)}
    val site=j.optString("weburl")
    val host=runCatching{java.net.URI(site).takeIf{it.scheme=="https" && it.userInfo==null}?.host}.getOrNull()
    if(!host.isNullOrBlank())add(Facts("Сайт компании|Website|Сайт",host.removePrefix("www."),link=site))
    val cap=j.optString("marketCapitalization").toBigDecimalOrNull()
    if(cap!=null && cap.signum()>0 && j.optString("currency")=="USD")
        add(Facts("Капитализация|Market cap|Капиталдаштыруу",localizedNumber(cap.movePointRight(6).toPlainString(),locale)+" USD",2,capHelp))
}

internal fun metricsRows(j:JSONObject,locale:Locale)=buildList{
    fun amount(key:String,title:String,suffix:String,help:String=""){
        val v=j.optString(key).toBigDecimalOrNull()?:return
        add(Facts(title,localizedNumber(v.toPlainString(),locale)+suffix,2,help))
    }
    amount("52WeekHigh","Максимум за 52 недели|52-week high|52 жумадагы максимум"," USD")
    amount("52WeekLow","Минимум за 52 недели|52-week low|52 жумадагы минимум"," USD")
    amount("peTTM","P/E · 12 мес.|P/E · 12 months|P/E · 12 ай","",peHelp)
    amount("dividendYieldIndicatedAnnual","Прогнозная дивдоходность|Indicated annual yield|Болжолдуу жылдык кирешелүүлүк"," %","Годовая оценка на основе заявленных выплат. Не гарантирована.|Annual estimate from indicated payouts. Not guaranteed.|Төлөмдөрдүн негизиндеги жылдык баа. Кепилдик жок.")
    amount("currentDividendYieldTTM","Дивидендная доходность · 12 мес.|Dividend yield · 12 months|Дивиденд кирешеси · 12 ай"," %",yieldHelp)
}
internal fun annualRows(j:JSONObject,locale:Locale):List<Facts>{
    val filing=j.optJSONArray("data")?.optJSONObject(0)?:return emptyList()
    val year=filing.optString("year")
    val statement=filing.optJSONObject("report")?.optJSONArray("ic")?:return emptyList()
    val values=mutableMapOf<String,String>()
    for(i in 0 until statement.length()){
        val row=statement.optJSONObject(i)?:continue
        if(!row.optString("unit").equals("USD",true))continue
        val raw=row.optString("value").toBigDecimalOrNull()?:continue
        values[row.optString("concept").substringAfterLast('_').substringAfterLast(':')]=localizedNumber(raw.toPlainString(),locale)+" USD"
    }
    return buildList{
        listOf("Revenues","RevenueFromContractWithCustomerExcludingAssessedTax","SalesRevenueNet").firstNotNullOfOrNull{values[it]}?.let{
            add(Facts("Выручка · $year|Revenue · $year|Түшүм · $year",it,2,"Доход от продаж до вычета расходов за финансовый год.|Sales before expenses for the fiscal year.|Финансы жылындагы чыгымга чейинки сатуу."))
        }
        values["NetIncomeLoss"]?.let{add(Facts("Чистая прибыль · $year|Net income · $year|Таза пайда · $year",it,2,"Итог за финансовый год после расходов и налогов.|Fiscal year result after costs and taxes.|Чыгымдардан жана салыктан кийинки жылдык жыйынтык."))}
    }
}
