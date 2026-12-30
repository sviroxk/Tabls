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
private fun stamp(time:Long)=DateFormat.getDateTimeInstance(3,3).format(Date(time*1000))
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
        "Twelve Data"->{
            require(key.isNotBlank())
            val v=JSONObject(readFeed("https://api.twelvedata.com/quote?symbol=$symbol",mapOf("Authorization" to "apikey $key")))
            require(v.getString("currency")==cur)
            Quote(id,v.get("close").toString(),source,stamp(v.getLong("timestamp")))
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
fun Market(e:Entry,tr:(String)->String,applyPrice:(String)->Unit){
    val ctx=LocalContext.current
    val fx=e.type==8 || e.asset==5
    val sources=if(fx)listOf("Frankfurter","НБКР") else listOf("Coinbase","Finnhub","Twelve Data")
    var enabled by remember{mutableStateOf(false)}
    var menu by remember{mutableStateOf(false)}
    var provider by remember(fx,e.asset){mutableStateOf(if(fx)"Frankfurter" else if(e.asset==3)"Coinbase" else "Finnhub")}
    val tokens=remember{mutableStateMapOf<String,String>()}
    val token=tokens[provider].orEmpty()
    var fallback by remember{mutableStateOf(false)}
    var auto by remember(e.symbol,e.currency,e.asset){mutableStateOf(false)}
    var attempt by remember(e.symbol,e.currency,e.asset){mutableStateOf(0)}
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
        val value=if(e.type==8 || e.each)q.price else (q.price.decimal()*e.soldQty.ifEmpty{e.fields[0]}.decimal()).stripTrailingZeros().toPlainString()
        value.decimal()
        applied=value
        applyPrice(value)
    }
    LaunchedEffect(e.fields[index]){
        if(e.fields[index]!=applied)follow=false
    }
    LaunchedEffect(quote,follow,e.each,e.fields[0],e.soldQty){
        if(follow)quote?.let{use(it)}
    }
    var status by remember(symbol,cur,provider){mutableStateOf("")}
    TextButton(onClick={enabled=!enabled;auto=false;attempt=0;follow=false}){Text(tr(if(enabled)"Скрыть котировки|Hide quotes|Бааны жашыруу" else "Котировки и курсы|Prices and rates|Баалар жана курстар"))}
    if(!enabled)return
    Text(tr(if(fx)"Справочный курс с датой источника|Reference rate with date|Датасы бар курс" else "Котировки могут запаздывать|Quotes may be delayed|Баа кечигиши мүмкүн"))
    val sourceTitle=tr("Источник данных|Data provider|Маалымат булагы")
    SelectLine(provider,sourceTitle){menu=true}
    if(menu)PickSheet(sourceTitle,sources.map{Pick(it,when(it){"Finnhub","Twelve Data"->tr("Личный API-ключ|Personal API key|Жеке API ачкычы");else->tr("Без ключа|No key required|Ачкычсыз")})},sources.indexOf(provider),tr,{menu=false}){auto=false;attempt=0;provider=sources[it]}
    val needsKey=provider in listOf("Finnhub","Twelve Data")
    var live by remember{mutableStateOf(true)}
    LaunchedEffect(enabled,live,token,provider,symbol,cur){
        if(enabled && live && (!needsKey || token.length>=4) && symbol.isNotBlank() && cur.length>=3){
            delay(900);auto=true;attempt++
        }
    }
    if(needsKey)OutlinedTextField(token,{tokens[provider]=it.trim().take(256);auto=false;attempt=0;status=""},Modifier.fillMaxWidth(),
        label={Text(tr("Личный API-ключ на сеанс|Personal session API key|Жеке API ачкычы"))},singleLine=true,visualTransformation=PasswordVisualTransformation())
    if(needsKey)Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
        Text(tr("Резервный источник со своим ключом|Fallback with separate key|Өз ачкычы бар кошумча булак"),Modifier.weight(1f))
        Switch(fallback,{fallback=it})
    }
    Row{
        TextButton(enabled=!needsKey || token.isNotBlank(),onClick={attempt++}){Text(tr("Обновить|Refresh|Жаңыртуу"))}
        TextButton(enabled=!needsKey || token.isNotBlank(),onClick={live=!auto;auto=live;attempt=if(auto)1 else 0;follow=false}){Text(if(auto)tr("■ Стоп|■ Stop|■ Токтотуу") else if(fx)"↻ 1 h" else if(provider=="Twelve Data" || fallback)"↻ 60 s" else "↻ 5 s")}
    }
    LaunchedEffect(attempt,auto,provider,symbol,cur,fallback,token){
        if(attempt==0){status="";return@LaunchedEffect}
        if(!auto && quote?.symbol!="$symbol/$cur" && status.isEmpty())delay(200)
        do{
            status="Загрузка…|Loading…|Жүктөлүүдө…"
            val keys=tokens.toMap()
            val next=withContext(Dispatchers.IO){
                val pool=if(fx)listOf(provider)+sources.filter{it!=provider} else if(needsKey && fallback)listOf(provider)+keys.keys.filter{it!=provider && !keys[it].isNullOrBlank()} else listOf(provider)
                pool.firstNotNullOfOrNull {s->runCatching{marketQuote(s,symbol,cur,keys[s].orEmpty(),false)}.getOrNull()}
            }
            status=if(next==null)"Нет новых данных. Доступен ручной ввод.|No fresh data. Manual input available.|Жаңы маалымат жок." else ""
            if(next!=null){
                quote=next.copy(bars=quote?.takeIf{it.source==next.source}?.bars.orEmpty())
                cache.edit().putString(cacheKey,JSONObject().put("value",next.price).put("provider",next.source).put("date",next.stamp).toString()).apply()
            }
            if(auto)delay(if(fx)3600000L else if(provider=="Twelve Data" || fallback)60000L else 5000L)
        }while(auto)
    }
    if(status.isNotEmpty())Text(tr(status))
    quote?.let {q->
        Text(q.price+" "+cur,color=MaterialTheme.colorScheme.onSurface.copy(alpha=0.65f),style=MaterialTheme.typography.titleLarge)
        Text(q.source+" · "+q.stamp+" · "+q.symbol,color=MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick={use(q).onFailure{status="Проверь количество|Check quantity|Санын текшериңиз"}}){
            Text(q.price+" "+cur+"   →   "+tr(if(e.type==8)"Курс|Rate|Курс" else "Продажа|Sale|Сатуу"))
        }
        if(auto)Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            Text(tr("Подставлять до ручного ввода|Follow until manual edit|Кол менен киргизгенге чейин"),Modifier.weight(1f))
            Switch(follow,{follow=it})
        }
        if(auto && e.type==0)LiveThreshold(e,q,tr)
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
private fun LiveThreshold(e:Entry,q:Quote,tr:(String)->String){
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
            val copy=e.copy(tariff=e.tariff.copy(name="threshold"),sellParts="",sellUnits="")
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
    Text(tr("Сигнал на открытом экране · один ордер продажи|On-screen alert · one sale order|Экрандагы белги · бир сатуу ордери"))
    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
        TextButton(onClick={kind=(kind+1)%names.size;armed=false}){Text(tr(names[kind]))}
        if(kind!=2)OutlinedTextField(target,{target=it.take(62);armed=false},Modifier.weight(1f),singleLine=true)
        Switch(checked=armed,onCheckedChange={armed=it},enabled=value!=null && goal!=null)
    }
    if(hit)Text("✓ "+tr(names[kind]),color=MaterialTheme.colorScheme.primary)
}
