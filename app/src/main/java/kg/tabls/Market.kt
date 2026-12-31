package kg.tabls

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date
import java.text.DateFormat
import kotlinx.coroutines.*

data class Bar(val open:Double,val high:Double,val low:Double,val close:Double)
data class Quote(val symbol:String,val price:String,val source:String,val stamp:String,val bars:List<Bar> = emptyList())
internal fun readFeed(url:String, headers:Map<String,String> = emptyMap()):String{
    val c=URL(url).openConnection() as HttpsURLConnection
    return try{
        c.instanceFollowRedirects=false
        c.connectTimeout=7000
        c.readTimeout=10000
        c.setRequestProperty("User-Agent","Tabls Android")
        headers.forEach{(k,v)->c.setRequestProperty(k,v)}
        require(c.responseCode==200)
        c.inputStream.bufferedReader().use{reader->
            val text=StringBuilder()
            val buf=CharArray(4096)
            while(true){
                val n=reader.read(buf)
                if(n<0)break
                text.append(buf,0,n)
                require(text.length<1500000)
            }
            text.toString()
        }
    }finally{c.disconnect()}
}
private fun stamp(time:Long)=DateFormat.getDateTimeInstance(3,2).format(Date(time*1000))
fun marketQuote(source:String,symbol:String,cur:String,key:String="",history:Boolean=true):Quote {
    require(symbol.matches(Regex("[A-Z0-9.:-]{1,20}")) && cur.matches(Regex("[A-Z]{2,8}")))
    val id="$symbol/$cur"
    fun obj(url:String)=JSONObject(readFeed(url))
    val q=when(source){
        "Frankfurter"->{
            val v=obj("https://api.frankfurter.dev/v2/rate/$symbol/$cur")
            require(v.getString("quote").equals(cur,true))
            Quote(id,v.get("rate").toString(),source,v.getString("date"))
        }
        "НБКР"->{
            val xml=readFeed("https://www.nbkr.kg/XML/daily.xml")
            fun rate(code:String):BigDecimal{
                if(code=="KGS")return BigDecimal.ONE
                val node=Regex("""<Currency[^>]*ISOCode="$code"[^>]*>([\s\S]*?)</Currency>""").find(xml)!!.groupValues[1]
                fun value(tag:String)=Regex("<$tag>([^<]+)</$tag>").find(node)!!.groupValues[1].trim().decimal()
                return value("Value").divide(value("Nominal"),mc)
            }
            val day=xml.substringAfter("Date=\"","").substringBefore('"')
            Quote(id,rate(symbol).divide(rate(cur),18,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(),source,day)
        }
        "Coinbase"->{
            val root="https://api.exchange.coinbase.com/products/$symbol-$cur"
            val v=obj("$root/ticker")
            val bars=if(!history)emptyList() else runCatching{
                val arr=JSONArray(readFeed("$root/candles?granularity=86400"))
                List(minOf(arr.length(),300)){i->
                    val b=arr.getJSONArray(i)
                    Bar(b.getDouble(3),b.getDouble(2),b.getDouble(1),b.getDouble(4))
                }.reversed()
            }.getOrDefault(emptyList())
            Quote(id,v.get("price").toString(),source,v.optString("time").take(19)+" UTC",bars)
        }
        "Finnhub"->{
            require(cur=="USD" && key.isNotBlank())
            val v=JSONObject(readFeed("https://finnhub.io/api/v1/quote?symbol=$symbol",mapOf("X-Finnhub-Token" to key)))
            Quote(id,v.get("c").toString(),source,stamp(v.getLong("t")))
        }
        "Twelve FX"->{
            require(key.isNotBlank())
            val v=JSONObject(readFeed("https://api.twelvedata.com/quote?symbol=$id",mapOf("Authorization" to "apikey $key")))
            require(v.getString("symbol").equals(id,true))
            Quote(id,v.get("close").toString(),source,stamp(v.optLong("last_quote_at",v.getLong("timestamp"))))
        }
        "Twelve Data"->{
            require(key.isNotBlank())
            val v=JSONObject(readFeed("https://api.twelvedata.com/quote?symbol=$symbol",mapOf("Authorization" to "apikey $key")))
            require(v.getString("currency")==cur)
            Quote(id,v.get("close").toString(),source,stamp(v.optLong("last_quote_at",v.getLong("timestamp"))))
        }
        else->error("source")
    }
    require(q.price.toBigDecimal().signum()>0)
    return q.copy(price=q.price.toBigDecimal().stripTrailingZeros().toPlainString().also{it.decimal()})
}
@Composable
fun Chart(bars:List<Bar>,tr:(String)->String){
    if(bars.size<2)return
    var limit by remember{mutableStateOf(30)}
    var candles by remember{mutableStateOf(false)}
    val visible=bars.takeLast(limit)
    val lo=visible.minOf{it.low}
    val span=(visible.maxOf{it.high}-lo).coerceAtLeast(1e-15)
    val positive=MaterialTheme.colorScheme.primary
    val negative=MaterialTheme.colorScheme.error
    Row{
        for(n in listOf(7,30,90))TextButton(onClick={limit=n}){Text("$n")}
        TextButton(onClick={candles=!candles}){Text(tr(if(candles)"Линия|Line|Сызык" else "Свечи|Candles|Шамдар"))}
    }
    Canvas(Modifier.fillMaxWidth().height(132.dp).pointerInput(bars.size){
        detectTransformGestures {_,_,zoom,_->limit=(limit/zoom).toInt().coerceIn(2,bars.size)}
    }){
        val step=size.width/visible.size
        fun y(x:Double)=size.height*(1-(x-lo)/span).toFloat()
        visible.forEachIndexed{i,b->
            val x=(i+0.5f)*step
            if(candles){
                val color=if(b.close>=b.open)positive else negative
                drawLine(color,Offset(x,y(b.high)),Offset(x,y(b.low)),1.5f)
                drawRect(color,Offset(x-step*.3f,minOf(y(b.open),y(b.close))),
                    Size(step*.6f,kotlin.math.abs(y(b.close)-y(b.open)).coerceAtLeast(2f)))
            }else if(i>0)drawLine(positive,Offset(x-step,y(visible[i-1].close)),Offset(x,y(b.close)),3f)
        }
    }
}
@Composable
fun Market(e:Entry,online:Boolean,tr:(String)->String,applyPrice:(String)->Unit){
    val ctx=LocalContext.current
    val fx=e.type==8 || e.asset==5
    val sources=if(fx)listOf("Twelve FX","Frankfurter","НБКР") else if(e.asset==3)listOf("Coinbase") else listOf("Finnhub","Twelve Data")
    val prefs=remember{ctx.getSharedPreferences("feedSettings",0)}
    val vault=remember{Vault(ctx)}
    fun id(s:String)=if(s=="Twelve FX")"Twelve Data" else s
    val tokens=remember{mutableStateMapOf<String,String>().apply{
        for(s in listOf("Finnhub","Twelve Data"))prefs.getString(s,null)?.let{enc->runCatching{put(s,vault.unseal(enc))}}
    }}
    val group=if(fx)"fx" else if(e.asset==3)"crypto" else "stock"
    var provider by remember(group){mutableStateOf(prefs.getString(group,null)?.takeIf{it in sources}?:when{
        fx && tokens["Twelve Data"].isNullOrEmpty()->"Frankfurter"
        group=="stock" && tokens["Finnhub"].isNullOrEmpty() && !tokens["Twelve Data"].isNullOrEmpty()->"Twelve Data"
        else->sources.first()
    })}
    val token=tokens[id(provider)].orEmpty()
    val needsKey=provider in listOf("Finnhub","Twelve Data","Twelve FX")
    val fallback=prefs.getBoolean("fallback",true)
    val auto=prefs.getBoolean("live",true)
    var cached by remember(e.symbol,e.currency,provider){mutableStateOf(true)}
    var show by remember{mutableStateOf(false)}
    val symbol=e.symbol.trim().uppercase()
    val cache=remember{ctx.getSharedPreferences("quotes",Context.MODE_PRIVATE)}
    val cacheKey="$provider:$symbol:${e.currency}"
    val cur=e.currency
    var quote by remember(symbol,cur,provider){mutableStateOf<Quote?>(cache.getString(cacheKey,null)?.let{
        val j=JSONObject(it)
        Quote("$symbol/$cur",j.getString("value"),j.getString("provider"),j.getString("date"))
    })}
    var follow by remember(symbol,cur,provider){mutableStateOf(false)}
    var applied by remember(symbol,cur,provider){mutableStateOf<String?>(null)}
    val index=if(e.type==8)1 else 2
    fun use(q:Quote)=runCatching{
        val value=e.quoteInput(q.price)
        value.decimal()
        applied=value
        applyPrice(value)
    }
    LaunchedEffect(e.fields[index]){
        if(e.fields[index].isBlank())follow=true else if(e.fields[index]!=applied)follow=false
    }
    LaunchedEffect(quote,follow,e.saleEach,e.fields[0],e.soldQty,cached){
        if(follow && !cached)quote?.let{use(it)}
    }
    var status by remember(symbol,cur,provider){mutableStateOf("")}
    val ready=(!needsKey || token.isNotBlank()) && symbol.matches(Regex("[A-Z0-9.:-]{1,20}")) && cur.length>=2
    val reference=provider in listOf("Frankfurter","НБКР")
    val delayMs=if(reference)3600000L else if(provider.startsWith("Twelve"))10000L else if(provider=="Coinbase")2500L else 5000L
    if(!auto)Text(tr("Автообновление выключено|Auto refresh disabled|Автожаңыртуу өчүк"))
    LaunchedEffect(online,auto,provider,symbol,cur,token,fallback){
        cached=true;status=""
        if(!online || !auto || !ready)return@LaunchedEffect
        delay(350)
        var failures=0
        while(isActive){
            val start=android.os.SystemClock.elapsedRealtime()
            if(quote==null)status="Загрузка…|Loading…|Жүктөлүүдө…"
            val keys=tokens.toMap()
            val pool=when{
                fx && fallback->listOf(provider)+sources.filter{it!=provider && it!="Twelve FX"}
                fallback && needsKey->listOf(provider)+keys.keys.filter{it!=provider && !keys[it].isNullOrBlank()}
                else->listOf(provider)
            }
            val next=withContext(Dispatchers.IO){
                pool.firstNotNullOfOrNull{s->runCatching{marketQuote(s,symbol,cur,keys[id(s)].orEmpty(),false)}.getOrNull()}
            }
            if(next==null){
                cached=true;failures++
                status="Нет данных. Проверь код, ключ или лимит запросов.|No data. Check symbol, key or quota.|Кодду, ачкычты же чекти текшериңиз."
            }else{
                failures=0;cached=false;status=""
                quote=next.copy(bars=quote?.takeIf{it.source==next.source}?.bars.orEmpty())
                cache.edit().putString(cacheKey,JSONObject().put("value",next.price).put("provider",next.source).put("date",next.stamp).toString()).apply()
            }
            val period=when{
                failures>0->minOf(60000L,5000L*failures)
                next?.source!=provider->60000L
                else->delayMs
            }
            delay(maxOf(500L,period-(android.os.SystemClock.elapsedRealtime()-start)))
        }
    }
    var open by remember(symbol,cur){mutableStateOf(false)}
    fun pretty(price:String)=compactAmount(price).let{if(tr("ru|en|ky")=="en")it else it.replace('.',',')}
    val summary=when{
        quote!=null->pretty(quote!!.price)+" "+cur
        !online->tr("Нет сети|Offline|Интернет жок")
        needsKey && token.isBlank()->tr("Ещё → Котировки и API|More → Quotes and API|Дагы → Баалар жана API")
        else->tr(status)
    }
    if(symbol.isNotEmpty() && summary.isNotBlank()){
        val stale=cached || !online || !auto
        if(quote!=null){
            val q=quote!!
            val label=tr(quoteTitle(e.asset,fx,symbol))
            val note=when{
                stale->tr("Сохранено|Cached|Сакталган")
                q.source in listOf("Frankfurter","НБКР")->tr("Справочно|Reference|Маалымат")
                else->tr("Котировка|Quote|Баа")
            }
            SelectLine(summary,label+" · "+note,open){open=!open}
            Text(q.source+" · "+q.stamp,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        else if(status.isNotEmpty())Text(summary,style=MaterialTheme.typography.bodySmall)
    }
    quote?.let {q->
        if(open){
            if(status.isNotEmpty())Text(tr(status))
            val total=runCatching{e.quoteInput(q.price)}.getOrNull()
            if(e.type==0 && !e.saleEach && total!=null){
                val quantity=e.soldQty.ifEmpty{e.fields[0]}
                Text(pretty(q.price)+" × "+pretty(quantity)+" = "+pretty(total)+" "+cur)
                Text(tr("До комиссий и налогов|Before fees and tax|Комиссия жана салыктарга чейин"),style=MaterialTheme.typography.bodySmall)
            }
            Button(enabled=total!=null,onClick={use(q).onFailure{status="Проверь количество|Check quantity|Санын текшериңиз"}}){
                Text(tr(if(e.type==8)"Использовать курс|Use rate|Курсту колдонуу" else "Подставить в продажу|Use for sale|Сатууга колдонуу"))
            }
            if(auto)Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                Text(tr(if(e.type==8)"Обновлять курс в расчёте|Update rate in calculation|Эсептеги курсту жаңыртуу" else "Обновлять цену продажи до ручного ввода|Update sale until edited|Кол менен өзгөрткөнгө чейин жаңыртуу"),Modifier.weight(1f))
                Switch(follow,{follow=it})
            }
        }
        if(auto && !cached && online && e.type==0 && !e.saleOnly)LiveThreshold(e,q,tr,open)
        if(!open)return@let
        if(q.source=="Coinbase" || (q.source=="Twelve Data" && !tokens[q.source].isNullOrBlank())){
            val chartKey=tokens[q.source].orEmpty()
            LaunchedEffect(show,q.source,symbol,cur){
                if(show && q.bars.isEmpty()){
                    val bars=withContext(Dispatchers.IO){runCatching{
                        if(q.source=="Coinbase")marketQuote(q.source,symbol,cur).bars else {
                            val data=JSONObject(readFeed("https://api.twelvedata.com/time_series?symbol=$symbol&interval=1day&outputsize=100",mapOf("Authorization" to "apikey $chartKey")))
                            require(data.getJSONObject("meta").getString("currency")==cur)
                            val a=data.getJSONArray("values")
                            List(minOf(100,a.length())){i->val b=a.getJSONObject(i);Bar(b.getDouble("open"),b.getDouble("high"),b.getDouble("low"),b.getDouble("close"))}.reversed()
                        }
                    }.getOrDefault(emptyList())}
                    if(bars.size>1)quote=quote?.copy(bars=bars) else {show=false;status="График недоступен|Chart unavailable|График жеткиликсиз"}
                }
            }
            TextButton(onClick={show=!show}){Text(tr("График по дням|Daily chart|Күндүк график"))}
            if(show && q.bars.size>1)Chart(q.bars,tr)
        }
    }
}

@Composable
private fun LiveThreshold(e:Entry,q:Quote,tr:(String)->String,visible:Boolean){
    val ctx=LocalContext.current
    var kind by remember(e.symbol){mutableIntStateOf(0)}
    var target by remember{mutableStateOf("")}
    var armed by remember{mutableStateOf(false)}
    val names=listOf("Цена ≥|Price ≥|Баа ≥","Цена ≤|Price ≤|Баа ≤","Безубыточность|Break-even|Чыгымсыз","Прибыль ≥|Profit ≥|Пайда ≥","Падение от покупки %|Drop since buy %|Алуудан түшүү %")
    val value=remember(e,q,kind){runCatching{
        val v=e.fields.map{it.decimal()}
        val price=q.price.decimal()
        val qty=e.soldQty.ifEmpty{e.fields[0]}.decimal()
        val bought=if(e.each)v[1]*v[0] else v[1]
        val sale=qty*price
        if(kind<2)price else if(kind==4)(BigDecimal.ONE-price.multiply(v[0]).divide(bought,mc)).movePointRight(2) else {
            val copy=e.copy(tariff=e.tariff.copy(name="threshold"),sellParts="",sellUnits="",sellN="1")
            val base=MutableList(8){BigDecimal.ZERO}
            base[6]=bought;base[7]=sale
            tradeResult(copy,base,v)[5]
        }
    }.getOrNull()}
    val goal=if(kind==2)BigDecimal.ZERO else runCatching{target.decimal()}.getOrNull()
    val hit=value!=null && goal!=null && (if(kind==1)value<=goal else value>=goal)
    LaunchedEffect(hit,armed){
        if(armed && hit){
            android.widget.Toast.makeText(ctx,tr(names[kind])+" ✓ "+q.symbol,android.widget.Toast.LENGTH_LONG).show()
            armed=false
        }
    }
    var editAlert by remember(e.symbol){mutableStateOf(false)}
    if(!visible)return
    SelectLine(tr("Сигнал о цене или прибыли|Price or profit alert|Баа же пайда белгиси"),if(armed)tr(names[kind])+" "+target else tr("Необязательно|Optional|Милдеттүү эмес"),editAlert){editAlert=!editAlert}
    if(!editAlert)return
    Text(tr("Выбери условие и включи сигнал. Он сработает один раз, пока открыт расчёт. Для прибыли учитывается один ордер продажи.|Pick a condition and enable the alert. It fires once on this screen. Profit assumes one sale order.|Шарт тандап, белгини күйгүзүңүз. Бул экранда бир жолу иштейт. Пайда бир сатуу ордери менен эсептелет."))
    var pick by remember{mutableStateOf(false)}
    SelectLine(tr(names[kind])){pick=true}
    if(pick)PickSheet(tr("Условие|Condition|Шарт"),names.map{Pick(tr(it))},kind,tr,{pick=false}){kind=it;armed=false;target=""}
    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
        if(kind!=2)OutlinedTextField(target,{target=it.take(62);armed=false},Modifier.weight(1f),singleLine=true,label={Text(if(kind==4)"%" else e.currency)})
        else Text(tr("Без убытка|Break-even|Чыгымсыз"),Modifier.weight(1f))
        Switch(checked=armed,onCheckedChange={armed=it},enabled=value!=null && goal!=null)
    }
    if(hit)Text("✓ "+tr(names[kind]),color=MaterialTheme.colorScheme.primary)
}
