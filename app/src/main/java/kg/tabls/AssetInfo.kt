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
import java.util.Locale
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight

internal fun Pick.description():String=when(name){
    "SPCX"->"Ракеты, космические запуски и спутниковый интернет Starlink.|Rockets, space launches and Starlink internet.|Ракеталар, космоско учуруу жана Starlink интернети."
    "RKLB"->"Запуск спутников, производство ракет и космических аппаратов.|Satellite launches, rockets and spacecraft.|Спутниктерди учуруу, ракеталар жана космостук аппараттар."
    "KSPI"->"Платежи, маркетплейс и финансовые сервисы Kaspi.kz.|Payments, marketplace and financial services.|Төлөмдөр, соода аянтчасы жана каржы кызматтары."
    "NVDA"->"Создаёт графические процессоры GeForce, ускорители для обучения ИИ, сети для дата-центров и платформу CUDA. Развивает решения для робототехники и автомобилей.|Develops GeForce GPUs, AI accelerators, data center networking and CUDA as well as robotics and automotive systems.|GeForce графикалык процессорлорун, жасалма интеллект үчүн чиптерди, маалымат борборлору үчүн тармактарды жана CUDA платформасын иштеп чыгат."
    "AMD","INTC","AVGO"->"Разработка чипов и решений для вычислительных систем.|Chips and computing systems.|Чиптер жана эсептөө системалары."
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


private fun Pick.notes():List<Facts> = when{
    category==0 && name=="NVDA"->listOf(
        Facts("Основание|Founded|Негизделген","1993",3),
        Facts("Основатели|Founders|Негиздөөчүлөр","Jensen Huang, Chris Malachowsky, Curtis Priem",3),
        Facts("Гендиректор · 2026|CEO · 2026|Жетекчи · 2026","Jensen Huang",3),
        Facts("Штаб-квартира|Headquarters|Башкы кеңсе","Санта-Клара, Калифорния, США|Santa Clara, California, US|Санта-Клара, Калифорния, АКШ",3),
        Facts("Сотрудники · 25.01.2026|Employees · 25 Jan 2026|Кызматкерлер · 25.01.2026","≈ 42 000",3),
        Facts("Источники выручки|Revenue sources|Киреше булактары","Чипы и системы для центров обработки данных, игр, визуализации и транспорта.|Data center, gaming, visualization and vehicle hardware and systems.|Маалымат борборлору, оюндар, визуалдаштыруу жана транспорт үчүн жабдуулар.",3),
        Facts("Конкуренты в разработке чипов|Chip competitors|Чип боюнча атаандаштар","AMD, Intel",3),
        Facts("История|History|Тарых","NVIDIA · 1993",3,link="https://www.nvidia.com/content/timeline/time_93.html"),
        Facts("Годовой отчёт|Annual report|Жылдык отчёт","SEC · 2026",3,link="https://www.sec.gov/Archives/edgar/data/1045810/000104581026000021/nvda-20260125.htm")
    )
    category==1 && name in listOf("SPY","VOO","VTI","QQQ")->listOf(
        Facts("Семейство фонда|Fund family|Фонддун тобу",when(name){"SPY"->"SPDR";"QQQ"->"Invesco";else->"Vanguard"}),
        Facts("Индекс|Index|Индекс",when(name){"QQQ"->"NASDAQ-100";"VTI"->"CRSP US Total Market";else->"S&P 500"},help="Набор ценных бумаг, динамику которого повторяет фонд.|The basket of securities tracked by the fund.|Фонд кайталаган баалуу кагаздардын жыйындысы."))
    category==4->listOf(Facts("Единица измерения|Unit|Бирдик","1 oz t ≈ 31,1035 г|1 oz t ≈ 31.1035 g|1 oz t ≈ 31,1035 г"))
    category==3->listOf(Facts("Пара|Pair|Жуп",name+"/USD"),Facts("Торги|Trading|Соода","24/7"))
    else->emptyList()
}

@Composable
private fun FactLine(row:Facts,tr:(String)->String){
    val uri=LocalUriHandler.current
    val label=tr(row.name)
    Column(Modifier.fillMaxWidth()){
        Row(verticalAlignment=Alignment.CenterVertically){
            Text(label,Modifier.weight(1f),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            if(row.help.isNotEmpty())HelpIcon(label,tr(row.help),tr)
        }
        if(row.link.isNotEmpty())TextButton(onClick={runCatching{uri.openUri(row.link)}}){Text(row.value+" ↗")}
        else Text(tr(row.value),style=MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun AssetInfo(item:Pick,tr:(String)->String,close:()->Unit){
    val ctx=LocalContext.current
    val code=item.name
    val locale=Locale.forLanguageTag(tr("ru|en|ky"))
    val category=item.category
    val isType=item.alias=="asset-type"
    val online=connected()
    var facts by remember(item){mutableStateOf<List<Facts>>(emptyList())}
    var price by remember(item){mutableStateOf("")}
    var source by remember(item){mutableStateOf("")}
    var status by remember(item){mutableStateOf("")}
    var group by remember(item){mutableIntStateOf(0)}
    val description=if(isType)"" else when(category){
        0,1->item.description()
        3->when(code){
            "BTC"->"Биткоин — цифровая валюта сети Bitcoin. Переводы подтверждают майнеры. Предельное количество — 21 млн BTC.|Bitcoin uses miners to verify transfers. Supply is capped at 21 million BTC.|Bitcoin которууларын майнерлер текшерет. Чеги 21 млн BTC."
            "ETH"->"ETH используется для оплаты операций и обеспечения работы сети Ethereum, включая смарт-контракты.|ETH pays for transactions and secures Ethereum, including smart contracts.|ETH Ethereum тармагында операцияларга төлөө жана коопсуздукту камсыз кылуу үчүн колдонулат."
            else->""
        }
        else->""
    }
    val notes=if(isType)emptyList() else item.notes()
    val token=remember(item){ctx.getSharedPreferences("feedSettings",0).getString("Finnhub",null)?.let{runCatching{Vault(ctx).unseal(it)}.getOrNull()}.orEmpty()}
    LaunchedEffect(item,online,locale){
        if(isType || !code.matches(Regex("[A-Z0-9.-]{1,20}")) || category !in listOf(0,1,3,5))return@LaunchedEffect
        if(!online){status="Нет сети|Offline|Интернет жок";return@LaunchedEffect}
        if(category==0)launch{
            val prefs=ctx.getSharedPreferences("feedSettings",0)
            val twelve=prefs.getString("Twelve Data",null)?.let{runCatching{Vault(ctx).unseal(it)}.getOrNull()}.orEmpty()
            if(twelve.isBlank())return@launch
            val profile=withContext(Dispatchers.IO){runCatching{
                JSONObject(readFeed("https://api.twelvedata.com/profile?symbol=$code",mapOf("Authorization" to "apikey $twelve")))
            }.getOrNull()}?:return@launch
            if(!profile.optString("symbol").equals(code,true))return@launch
            val more=buildList{
                fun addFact(key:String,title:String){
                    val raw=profile.optString(key)
                    if(raw.isNotBlank() && raw!="null")add(Facts(title,localizedNumber(raw,locale),3))
                }
                addFact("CEO","Руководитель|CEO|Жетекчи")
                addFact("city","Город|City|Шаар")
                addFact("employees","Сотрудники|Employees|Кызматкерлер")
                if(locale.language=="en")addFact("description","Описание|Description|Сүрөттөмө")
            }
            if(more.isNotEmpty())facts=facts+more+Facts("Источник|Source|Булак","Twelve Data",3)
        }
        if(category in 0..1 && token.isBlank()){
            status="Для данных Finnhub добавь ключ в «Ещё».|Add a Finnhub key in More.|Finnhub ачкычын «Дагы» бөлүмүнө кошуңуз."
            return@LaunchedEffect
        }
        status="Загрузка…|Loading…|Жүктөлүүдө…"
        val headers=mapOf("X-Finnhub-Token" to token)
        suspend fun fetch(path:String)=withContext(Dispatchers.IO){
            runCatching{JSONObject(readFeed("https://finnhub.io/api/v1/$path",headers))}.getOrNull()
        }
        val day="Изменение за день|Day change|Күн ичиндеги өзгөрүү"
        val high="Максимум дня|Day high|Күндүн максимуму"
        val low="Минимум дня|Day low|Күндүн минимуму"
        if(category==0)launch{
            val p=fetch("stock/profile2?symbol=$code")
            if(p!=null && p.optString("ticker").equals(code,true)){
                facts=facts+profileRows(p,locale,tr)
            }
        }
        if(category==0)launch{
            val metrics=fetch("stock/metric?symbol=$code&metric=all")?.optJSONObject("metric")
            if(metrics!=null)facts=facts+metricsRows(metrics,locale)
        }
        if(category==0)launch{
            val report=fetch("stock/financials-reported?symbol=$code&freq=annual")
            if(report!=null)facts=facts+annualRows(report,locale)
        }
        while(isActive){
            try{
                val market=mutableListOf<Facts>()
                val unit=if(category==5 && code=="USD")"KGS" else "USD"
                val q=when(category){
                    0,1->{
                        val j=requireNotNull(fetch("quote?symbol=$code"))
                        val current=j.get("c").toString().toBigDecimal()
                        require(current.signum()>0 && j.getLong("t")>0)
                        for((key,title) in listOf("dp" to day,"h" to high,"l" to low)){
                            val raw=j.optString(key).toBigDecimalOrNull()?:continue
                            if(key!="dp" && raw.signum()<=0)continue
                            market+=Facts(title,localizedNumber(raw.toPlainString(),locale)+if(key=="dp")" %" else " USD",1)
                        }
                        val stamp=java.text.DateFormat.getDateTimeInstance(3,2,locale).format(java.util.Date(j.getLong("t")*1000L))
                        Quote(code,current.toPlainString(),"Finnhub",stamp)
                    }
                    3->withContext(Dispatchers.IO){
                        val stats=JSONObject(readFeed("https://api.exchange.coinbase.com/products/$code-USD/stats"))
                        val last=stats.getString("last").toBigDecimal()
                        val opening=stats.getString("open").toBigDecimal()
                        require(last.signum()>0 && opening.signum()>0)
                        val change=(last-opening).movePointRight(2).divide(opening,2,java.math.RoundingMode.HALF_UP)
                        market+=Facts("За 24 часа|24h change|24 саатта",localizedNumber(change.toPlainString(),locale)+" %",1)
                        for((key,title) in listOf("high" to "Максимум за 24 ч|24h high|24 сааттык максимум","low" to "Минимум за 24 ч|24h low|24 сааттык минимум","volume" to "Объём за 24 ч|24h volume|24 сааттык көлөм")){
                            market+=Facts(title,localizedNumber(stats.getString(key),locale)+" "+if(key=="volume")code else "USD",1)
                        }
                        Quote(code,last.toPlainString(),"Coinbase",tr("Запрос|Fetched|Сурам")+" "+java.text.DateFormat.getTimeInstance(2,locale).format(java.util.Date()))
                    }
                    else->withContext(Dispatchers.IO){marketQuote("Frankfurter",code,unit)}
                }
                price=localizedNumber(q.price,locale)+" "+unit
                source=q.source+" · "+q.stamp
                facts=facts.filter{it.group!=1}+market
                status=""
            }catch(e:CancellationException){throw e}
            catch(_:Exception){status="Цена не обновилась|Price not updated|Баа жаңырган жок"}
            delay(if(category==5)3600000L else if(status.isEmpty())15000L else 60000L)
        }
    }
    AlertDialog(onDismissRequest=close,title={
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            if(!isType && category in listOf(0,1,3))Logo(item) else if(item.mark.isNotBlank())Text(item.mark)
            Column(Modifier.weight(1f)){
                Text(code,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                if(item.detail.isNotBlank())Text(item.detail,style=MaterialTheme.typography.bodyMedium,maxLines=3,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
    },text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
            if(price.isNotEmpty()){
                Text(tr(quoteTitle(category,category==5,code)),style=MaterialTheme.typography.labelMedium)
                Text(price,style=MaterialTheme.typography.headlineSmall,color=MaterialTheme.colorScheme.primary)
                Text(source,style=MaterialTheme.typography.bodySmall)
            }
            if(status.isNotEmpty())Text(tr(status),style=MaterialTheme.typography.bodySmall)
            if(description.isNotBlank())Text(tr(description))
            val titles=listOf("Обзор|Overview|Обзор","Динамика цены|Price changes|Баа өзгөрүшү","Показатели|Financials|Көрсөткүчтөр","О компании|Company|Компания жөнүндө")
            for(i in titles.indices){
                val rows=(notes+facts).filter{it.group==i}
                if(i!=0 && rows.isEmpty())continue
                SelectLine(tr(titles[i]),opened=group==i){group=if(group==i)-1 else i}
                if(group==i){
                    if(i==0)Text(tr(assetGuide(category)),style=MaterialTheme.typography.bodySmall)
                    for(row in rows){HorizontalDivider();FactLine(row,tr)}
                }
            }
        }
    },confirmButton={TextButton(onClick=close){Text(tr("Закрыть|Close|Жабуу"))}})
}
