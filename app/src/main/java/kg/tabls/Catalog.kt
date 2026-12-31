package kg.tabls

import android.content.Context
import android.net.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.*
import kotlinx.coroutines.*
import java.io.File
import java.util.zip.GZIPInputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import org.json.JSONArray

data class Snapshot(val date:String,val rows:String)
private val codePattern=Regex("[A-Z]{1,6}(?:[.][AB])?")
private val equity=Regex("common (stock|shares)|ordinary shares|american deposit[oa]ry|\\bADR\\b|class [AB] shares",RegexOption.IGNORE_CASE)
private val excluded=Regex("\\b(warrants?|rights|preferred|units|notes|debentures)\\b",RegexOption.IGNORE_CASE)
private val suffix=Regex(" (?:- )?(?:class [A-Z] )?(?:common stock|ordinary shares|common shares|american deposit[oa]ry shares).*",RegexOption.IGNORE_CASE)
fun parseListing(raw:String,nasdaq:Boolean):Snapshot{
    val lines=raw.trim().lines()
    require(lines.first().startsWith(if(nasdaq)"Symbol|Security Name|" else "ACT Symbol|Security Name|"))
    val date=LocalDate.parse(lines.last().substringAfter("File Creation Time: ").take(8),DateTimeFormatter.ofPattern("MMddyyyy"))
    val result=StringBuilder()
    for(line in lines.drop(1).dropLast(1)){
        val p=line.split('|')
        if(p.size<7 || !codePattern.matches(p[0]) || p[if(nasdaq)3 else 6]!="N")continue
        val fund=p[if(nasdaq)6 else 4]=="Y"
        if(!fund && (!equity.containsMatchIn(p[1]) || excluded.containsMatchIn(p[1])))continue
        val name=p[1].replace(suffix,"").trim().take(160)
        if(name.isNotEmpty())result.append(p[0]).append('|').append(if(fund)1 else 0).append('|').appendLine(name)
    }
    return Snapshot(date.toString(),result.toString())
}
fun cryptoList(raw:String):String{
    val a=JSONArray(raw)
    return buildString{
        for(i in 0 until a.length()){
            val v=a.getJSONObject(i)
            val code=v.optString("base_currency")
            if(v.optString("quote_currency")=="USD" && v.optString("status")=="online" && !v.optBoolean("trading_disabled") && code.matches(Regex("[A-Z0-9]{1,18}")))appendLine("$code|3|Coinbase · $code/USD")
        }
    }
}
@Composable
fun connected():Boolean{
    val ctx=LocalContext.current
    val cm=ctx.getSystemService(ConnectivityManager::class.java)
    fun online()=cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)==true
    var net by remember{mutableStateOf(online())}
    val lifecycle=generateSequence(ctx){(it as? android.content.ContextWrapper)?.baseContext}.filterIsInstance<MainActivity>().first().lifecycle
    var active by remember{mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))}
    DisposableEffect(cm,lifecycle){
        val cb=object:ConnectivityManager.NetworkCallback(){
            override fun onAvailable(network:Network){net=true}
            override fun onLost(network:Network){net=online()}
            override fun onCapabilitiesChanged(network:Network,caps:NetworkCapabilities){net=caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)}
        }
        val observer=LifecycleEventObserver{_,_->active=lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED);net=online()}
        lifecycle.addObserver(observer)
        val ok=runCatching{cm.registerDefaultNetworkCallback(cb)}.isSuccess
        onDispose{lifecycle.removeObserver(observer);if(ok)cm.unregisterNetworkCallback(cb)}
    }
    return active && net
}
private fun Context.snapshot(file:String,initial:()->Snapshot):Snapshot{
    val f=File(filesDir,file)
    return runCatching{val s=f.readText();Snapshot(s.substringBefore('\n'),s.substringAfter('\n').also{require(it.length>500)})}.getOrElse{initial()}
}
private fun Context.saveSnapshot(file:String,s:Snapshot){
    val tmp=File(filesDir,"$file.tmp")
    tmp.writeText(s.date+"\n"+s.rows)
    check(tmp.renameTo(File(filesDir,file)))
}
data class Index(val rows:List<Pick>,val day:String)
private fun buildIndex(s:Snapshot,coins:Snapshot):Index{
    val items=linkedMapOf<Pair<String,Int>,Pick>()
    instruments.filter{it.category>=3 || s.rows.isBlank()}.forEach{items[it.name to it.category]=it}
    val known=instruments.associateBy{it.name to it.category}
    for(src in listOf(s,coins))for(line in src.rows.lineSequence()){
        val p=line.split('|',limit=3)
        if(p.size!=3)continue
        val code=p[0];val type=p[1].toInt()
        val key=code to type
        items[key]=known[key]?:Pick(code,p[2],when(type){1->"ETF";3->"₿";else->code.take(1)},"",type)
    }
    val top=instruments.map{it.name to it.category}
    return Index(top.mapNotNull{items.remove(it)}+items.values.sortedBy{it.name},s.date)
}
@Composable
fun catalog(net:Boolean):Index{
    val ctx=LocalContext.current.applicationContext
    var index by remember{mutableStateOf(Index(instruments,""))}
    LaunchedEffect(net){
        withContext(Dispatchers.IO){
            var stock=ctx.snapshot("us.list"){
                // Android's asset merger normally unpacks .gz during the build.
                val bundled=runCatching{ctx.assets.open("symbols")}.recoverCatching{GZIPInputStream(ctx.assets.open("symbols.gz"))}.getOrNull()
                Snapshot("2026-12-30",bundled?.bufferedReader()?.use{it.readText()}.orEmpty())
            }
            var crypt=ctx.snapshot("crypto.list"){Snapshot("",ctx.assets.open("coins.txt").bufferedReader().use{it.readText()})}
            index=buildIndex(stock,crypt)
            val prefs=ctx.getSharedPreferences("catalog",0)
            while(net && isActive){
                val today=LocalDate.now().toString()
                if(prefs.getString("us","")!=today)runCatching{
                    val feeds=listOf("nasdaqlisted","otherlisted").mapIndexed{i,n->
                        parseListing(readFeed("https://www.nasdaqtrader.com/dynamic/SymDir/$n.txt"),i==0).also{require(it.rows.count{c->c=='\n'}>1500)}
                    }
                    val candidate=Snapshot(feeds.minOf{it.date},feeds.joinToString(""){it.rows})
                    require(candidate.date>=stock.date && candidate.rows.count{it=='\n'}>=stock.rows.count{it=='\n'}*0.8)
                    ctx.saveSnapshot("us.list",candidate);stock=candidate
                    prefs.edit().putString("us",today).apply()
                }
                if(prefs.getString("crypto","")!=today)runCatching{
                    val data=cryptoList(readFeed("https://api.exchange.coinbase.com/products"))
                    require(data.count{it=='\n'}>50)
                    crypt=Snapshot(today,data);ctx.saveSnapshot("crypto.list",crypt)
                    prefs.edit().putString("crypto",today).apply()
                }
                index=buildIndex(stock,crypt)
                delay(3600000)
            }
        }
    }
    return index
}
