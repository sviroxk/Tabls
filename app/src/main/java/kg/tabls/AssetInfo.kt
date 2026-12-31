package kg.tabls

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONObject

internal fun Pick.description():String=when(name){
    "SPCX"->"Ракеты, космические запуски и спутниковый интернет Starlink.|Rockets, space launches and Starlink internet.|Ракеталар, космоско учуруу жана Starlink интернети."
    "RKLB"->"Запуск спутников, производство ракет и космических аппаратов.|Satellite launches, rockets and spacecraft.|Спутниктерди учуруу, ракеталар жана космостук аппараттар."
    "KSPI"->"Платежи, маркетплейс и финансовые сервисы Kaspi.kz.|Payments, marketplace and financial services.|Төлөмдөр, соода аянтчасы жана каржы кызматтары."
    "NVDA","AMD","INTC","AVGO"->"Разработка чипов и решений для вычислительных систем.|Chips and computing systems.|Чиптер жана эсептөө системалары."
    "AAPL"->"Устройства iPhone, Mac и цифровые сервисы Apple.|iPhone, Mac and Apple services.|iPhone, Mac жана Apple кызматтары."
    "MSFT","IBM","ORCL","PLTR"->"Программное обеспечение и технологии для бизнеса.|Software and enterprise technology.|Бизнес үчүн программалар жана технологиялар."
    "TSLA"->"Электромобили и системы хранения энергии.|Electric vehicles and energy storage.|Электромобилдер жана энергия сактоо."
    "GOOGL"->"Поиск Google, YouTube, реклама и облачные сервисы.|Google Search, YouTube, ads and cloud services.|Google издөө, YouTube, жарнама жана булут кызматтары."
    "META"->"Социальные сети, мессенджеры и реклама.|Social networks, messaging and ads.|Социалдык тармактар, билдирүүлөр жана жарнама."
    "AMZN","BABA"->"Электронная торговля и облачные сервисы.|E-commerce and cloud services.|Электрондук соода жана булут кызматтары."
    "UBER"->"Сервисы поездок и доставки.|Ride hailing and delivery.|Жол жүрүү жана жеткирүү."
    "NKE"->"Спортивная обувь и одежда.|Sports footwear and apparel.|Спорттук бут кийим жана кийим."
    "MA","V","PYPL"->"Электронные платежи.|Digital payments.|Электрондук төлөмдөр."
    "NFLX","DIS"->"Кино, сериалы и потоковое видео.|Film, TV and streaming.|Кино, сериалдар жана видео."
    "F"->"Производство автомобилей.|Vehicle manufacturing.|Автоунаа өндүрүшү."
    "BA"->"Авиация и космическая техника.|Aerospace.|Авиация жана космос техникасы."
    "KO"->"Безалкогольные напитки.|Non-alcoholic beverages.|Алкоголсуз суусундуктар."
    "JPM"->"Банковские и инвестиционные услуги.|Banking and investment services.|Банк жана инвестиция кызматтары."
    "PFE"->"Лекарства и вакцины.|Medicines and vaccines.|Дары-дармек жана вакциналар."
    "MCD"->"Сеть ресторанов и франчайзинг.|Restaurants and franchising.|Ресторандар жана франчайзинг."
    "SPY","VOO"->"Фонд отслеживает индекс S&P 500.|Tracks the S&P 500 index.|S&P 500 индексин көзөмөлдөйт."
    "QQQ"->"Фонд отслеживает индекс Nasdaq-100.|Tracks the Nasdaq-100 index.|Nasdaq-100 индексин көзөмөлдөйт."
    "VTI"->"Фонд широкого рынка акций США.|Total US stock market fund.|АКШнын кеңири акция рыногунун фонду."
    else->""
}

internal fun assetGuide(type:Int)=when(type){
    0->"Акция — доля компании. Тикер обозначает бумагу на бирже.|A stock represents company ownership. The ticker identifies the security.|Акция — компаниянын үлүшү. Тикер баалуу кагазды аныктайт."
    1->"ETF — доля фонда. Перед расчётом проверь состав фонда и ежегодные расходы.|An ETF is a fund share. Check holdings and annual expenses.|ETF — фонддун үлүшү. Курамын жана жылдык чыгымын текшериңиз."
    2->"Облигация — долг эмитента. Важны номинал, купон и срок погашения.|A bond is issuer debt. Check par, coupon and maturity.|Облигация — карыз. Номиналын, купонун жана мөөнөтүн караңыз."
    3->"Цена за одну монету. Можно указать долю. Цены на площадках могут различаться.|Price per coin. Fractions are allowed. Prices vary by exchange.|Бир монетанын баасы. Үлүшүн жазса болот. Баа биржага жараша өзгөрөт."
    4->"Металлы обычно котируются за тройскую унцию (31,1035 г). Проверь единицу у брокера.|Metals usually trade per troy ounce (31.1035 g). Check broker units.|Металлдар көбүнчө трой унциясы (31,1035 г) менен бааланат."
    5->"Курс показывает, сколько второй валюты дают за единицу первой.|The rate gives units of the second currency per unit of the first.|Курс биринчи валютанын бирдигине канча экинчи валюта туура келерин көрсөтөт."
    else->"Проверь единицу цены перед расчётом.|Check the price unit before calculating.|Эсептөөдөн мурда баа бирдигин текшериңиз."
}

private data class Facts(val name:String,val value:String)
private fun JSONObject.rows(vararg labels:Pair<String,String>)=labels.mapNotNull{(key,label)->
    optString(key).takeIf{it.isNotBlank() && it!="null"}?.let{Facts(label,it)}
}
@Composable
fun AssetInfo(item:Pick,tr:(String)->String,close:()->Unit){
    val ctx=LocalContext.current
    val code=item.name
    var facts by remember(item){mutableStateOf<List<Facts>>(emptyList())}
    var state by remember(item){mutableStateOf("")}
    LaunchedEffect(item){
        if(item.alias=="asset-type" || !code.matches(Regex("[A-Z0-9.-]{1,20}")) || item.category !in listOf(0,1,3,5))return@LaunchedEffect
        state="Загрузка…|Loading…|Жүктөлүүдө…"
        try{
            facts=withContext(Dispatchers.IO){
                when(item.category){
                    3->JSONObject(readFeed("https://api.exchange.coinbase.com/products/$code-USD/stats")).rows(
                        "last" to "Цена, USD|Price, USD|Баа, USD","high" to "Максимум за 24 ч|24h high|24 сааттык максимум",
                        "low" to "Минимум за 24 ч|24h low|24 сааттык минимум","volume" to "Объём за 24 ч|24h volume|24 сааттык көлөм")
                    5->{
                        val to=if(code=="USD")"KGS" else "USD"
                        val q=marketQuote("Frankfurter",code,to)
                        listOf(Facts("1 $code",q.price+" "+to),Facts("Дата|Date|Күн",q.stamp))
                    }
                    else->{
                        val token=ctx.getSharedPreferences("feedSettings",0).getString("Finnhub",null)?.let{Vault(ctx).unseal(it)}
                        if(token.isNullOrBlank())return@withContext emptyList<Facts>()
                        val headers=mapOf("X-Finnhub-Token" to token)
                        val profile=if(item.category==1)emptyList() else runCatching{
                            JSONObject(readFeed("https://finnhub.io/api/v1/stock/profile2?symbol=$code",headers)).rows(
                                "finnhubIndustry" to "Отрасль|Industry|Тармак","country" to "Страна|Country|Өлкө",
                                "exchange" to "Биржа|Exchange|Биржа","currency" to "Валюта|Currency|Валюта",
                                "ipo" to "Дата IPO|IPO date|IPO күнү","weburl" to "Сайт|Website|Сайт")
                        }.getOrDefault(emptyList())
                        profile+runCatching{val q=marketQuote("Finnhub",code,"USD",token,false)
                            listOf(Facts("Цена, USD|Price, USD|Баа, USD",q.price),Facts("Данные на|As of|Убакыт",q.stamp))
                        }.getOrDefault(emptyList())
                    }
                }
            }
            state=when{
                item.category in 0..1 && facts.isEmpty() && !ctx.getSharedPreferences("feedSettings",0).contains("Finnhub")->"Для данных Finnhub добавь ключ в «Ещё».|Add a Finnhub key in More.|Finnhub ачкычын «Дагы» бөлүмүнө кошуңуз."
                facts.isEmpty()->"Нет данных у источника|No provider data|Маалымат жок"
                item.category==3->"Coinbase · $code/USD"
                item.category==5->"Frankfurter"
                else->"Finnhub"
            }
        }catch(e:CancellationException){throw e}
        catch(_:Exception){state="Данные сейчас недоступны|Data unavailable|Маалымат жеткиликсиз"}
    }
    AlertDialog(onDismissRequest=close,title={Text(code)},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text(item.detail,style=MaterialTheme.typography.titleMedium)
            if(item.category in 0..1 && item.description().isNotEmpty())Text(tr(item.description()))
            Text(tr(assetGuide(item.category)))
            for(row in facts){
                HorizontalDivider()
                Text(tr(row.name),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
                Text(row.value)
            }
            if(state.isNotEmpty())Text(tr(state),style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton(onClick=close){Text(tr("Закрыть|Close|Жабуу"))}})
}
