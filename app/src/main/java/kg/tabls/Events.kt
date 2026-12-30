package kg.tabls

import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.app.*
import android.app.job.*
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.*
import java.time.LocalDate
import org.json.JSONObject
import java.util.concurrent.Executors

private const val repo="https://github.com/sviroxk/Tabls"
private const val path="https://api.github.com/repos/sviroxk/Tabls/releases/latest"
private const val channel="events"
private const val notificationPermission="android.permission.POST_NOTIFICATIONS"
private fun allowed(ctx:Context)=Build.VERSION.SDK_INT<33 || ctx.checkSelfPermission(notificationPermission)==PackageManager.PERMISSION_GRANTED
private fun Context.prefs()=getSharedPreferences("events",Context.MODE_PRIVATE)
private fun latest():JSONObject{
    val release=JSONObject(readFeed(path))
    require(!release.getBoolean("draft") && !release.getBoolean("prerelease"))
    return release
}
private fun Context.version()=packageManager.getPackageInfo(packageName,0).versionName.orEmpty()
private fun newer(a:String,b:String):Boolean{
    fun parts(s:String)=s.removePrefix("v").substringBefore('-').split('.').map{it.toIntOrNull()?:0}
    val x=parts(a);val y=parts(b)
    for(i in 0..2){
        val d=x.getOrElse(i){0}.compareTo(y.getOrElse(i){0})
        if(d!=0)return d>0
    }
    return false
}
private fun schedule(ctx:Context){
    val p=ctx.prefs()
    val scheduler=ctx.getSystemService(JobScheduler::class.java)
    if(listOf("updates","watch","date","rates").none{p.getBoolean(it,false)})scheduler.cancel(800)
    else scheduler.schedule(JobInfo.Builder(800,ComponentName(ctx,EventJob::class.java))
        .setPeriodic(15*60*1000L).setPersisted(true).build())
}
class EventJob:JobService(){
    private val executor=Executors.newSingleThreadExecutor()
    private var future:java.util.concurrent.Future<*>?=null
    private fun notifyUser(code:Int,ru:String,en:String,ky:String){
        if(!allowed(this))return
        val p=getSharedPreferences("settings",0)
        val msg=listOf(ru,en,ky)[p.getInt("lang",when(java.util.Locale.getDefault().language){"en"->1;"ky"->2;else->0})]
        val manager=getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(channel,"Tabls",NotificationManager.IMPORTANCE_DEFAULT))
        val action=PendingIntent.getActivity(this,code,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify(code,Notification.Builder(this,channel).setContentTitle("Tabls").setContentText(msg)
            .setContentIntent(action).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setSmallIcon(kg.tabls.R.drawable.logo).build())
    }
    override fun onStartJob(params:JobParameters):Boolean{
        future=executor.submit{
            try{
                val p=prefs()
                runCatching{
                    if(p.getBoolean("date",false) && !LocalDate.now().isBefore(LocalDate.parse(p.getString("day","")))){
                        notifyUser(1,"Дата выплаты дивидендов","Dividend date","Дивиденд күнү")
                        p.edit().putBoolean("date",false).apply()
                    }
                }
                runCatching{
                    if(p.getBoolean("watch",false)){
                        val q=marketQuote(p.getString("source","").orEmpty(),p.getString("ticker","").orEmpty(),p.getString("cur","").orEmpty())
                        val cmp=q.price.decimal().compareTo(p.getString("limit","").orEmpty().decimal())
                        if(if(p.getBoolean("above",true))cmp>=0 else cmp<=0){
                            notifyUser(2,"Достигнута заданная цена","Price target reached","Белгиленген баага жетти")
                            p.edit().putBoolean("watch",false).apply()
                        }
                    }
                }
                val today=LocalDate.now().toString()
                runCatching{
                    if(p.getBoolean("updates",false) && today!=p.getString("last","")){
                        val tag=latest().getString("tag_name")
                        if(newer(tag,version()) && tag!=p.getString("shown",""))notifyUser(3,"Доступно обновление","Update available","Жаңыртуу жеткиликтүү")
                        p.edit().putString("last",today).putString("shown",tag).apply()
                    }
                }
                runCatching{
                    if(p.getBoolean("rates",false) && today!=p.getString("checked","")){
                        val doc=verifiedCatalogue(readFeed("https://raw.githubusercontent.com/sviroxk/Tabls/main/app/src/main/assets/tariffs.json"))
                        val day=LocalDate.parse(doc.getString("checked"))
                        val old=LocalDate.parse(JSONObject(assets.open("tariffs.json").bufferedReader().use{it.readText()}).getString("checked"))
                        if(day>old && p.getString("tariffDay","")!=day.toString())notifyUser(4,"Обновлён справочник тарифов","Fee catalogue updated","Тарифтер жаңырды")
                        p.edit().putString("catalogue",doc.toString()).putString("tariffDay",day.toString()).putString("checked",today).apply()
                    }
                }
            } finally {if(!Thread.currentThread().isInterrupted)jobFinished(params,false)}
        }
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean{future?.cancel(true);return true}
    override fun onDestroy(){executor.shutdownNow();super.onDestroy()}
}

@Composable
fun Events(tr:(String)->String){
    val ctx=LocalContext.current
    val p=ctx.prefs()
    var show by remember{mutableStateOf(false)}
    var news by remember{mutableStateOf<JSONObject?>(null)}
    var status by remember{mutableStateOf("")}
    val scope=rememberCoroutineScope()
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){
        if(!it)Toast.makeText(ctx,tr("Нет разрешения|Permission denied|Уруксат жок"),Toast.LENGTH_SHORT).show()
    }
    TextButton(onClick={show=!show}){Text(tr("Уведомления и обновления|Alerts and updates|Билдирүүлөр жана жаңыртуулар"))}
    if(!show)return
    Text(tr("Проверки в фоне могут задерживаться. Не чаще раза в 15 минут.|Background checks may be delayed. At most every 15 minutes.|Текшерүү кечигиши мүмкүн. Аралыгы 15 мүнөттөн кем эмес."))
    @Composable fun toggle(key:String,title:String,save:()->Unit={}){
        var on by remember{mutableStateOf(p.getBoolean(key,false))}
        Row(verticalAlignment=Alignment.CenterVertically){
            Text(tr(title),Modifier.weight(1f))
            Switch(on,{enabled->
                if(enabled && !allowed(ctx)){permission.launch(notificationPermission);return@Switch}
                runCatching{
                    if(enabled)save()
                    p.edit().putBoolean(key,enabled).apply()
                    on=enabled;schedule(ctx)
                }.onFailure{Toast.makeText(ctx,tr("Проверь данные|Check inputs|Маалыматты текшериңиз"),Toast.LENGTH_SHORT).show()}
            })
        }
    }
    toggle("updates","Новые версии GitHub|GitHub releases|Жаңы версиялар")
    toggle("rates","Изменение тарифов|Fee updates|Тариф өзгөрүүлөрү")
    Text("Tabls "+ctx.version())
    OutlinedButton(onClick={
        scope.launch{
            status="…"
            news=withContext(Dispatchers.IO){runCatching{latest()}.getOrNull()}
            status=if(news==null)tr("Публикация недоступна|Release unavailable|Жеткиликсиз") else news!!.getString("tag_name")
        }
    }){Text(tr("Проверить обновления|Check for updates|Жаңыртууларды издөө"))}
    Text(status)
    news?.let {n->
        Text(n.optString("body").take(2000))
        InstallRelease(n,tr)
        TextButton(onClick={ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("$repo/releases/latest")))}){Text("GitHub Releases ↗")}
    }
    var day by remember{mutableStateOf(p.getString("day",LocalDate.now().plusDays(1).toString()).orEmpty())}
    OutlinedTextField(day,{day=it},label={Text("YYYY-MM-DD")},singleLine=true)
    toggle("date","Напомнить о дивидендах|Dividend reminder|Дивиденд эскертүүсү"){
        require(!LocalDate.parse(day).isBefore(LocalDate.now()))
        p.edit().putString("day",day).apply()
    }
    var source by remember{mutableStateOf(p.getString("source","Frankfurter").orEmpty())}
    var ticker by remember{mutableStateOf(p.getString("ticker","USD").orEmpty())}
    var cur by remember{mutableStateOf(p.getString("cur","KGS").orEmpty())}
    var limit by remember{mutableStateOf(p.getString("limit","").orEmpty())}
    var above by remember{mutableStateOf(p.getBoolean("above",true))}
    TextButton(onClick={source=if(source=="Frankfurter")"Coinbase" else "Frankfurter"}){Text("$source ▾")}
    Row{
        OutlinedTextField(ticker,{ticker=it.uppercase()},Modifier.weight(1f),singleLine=true,label={Text("USD / BTC")})
        OutlinedTextField(cur,{cur=it.uppercase()},Modifier.weight(1f),singleLine=true,label={Text("KGS / USD")})
    }
    Row(verticalAlignment=Alignment.CenterVertically){
        TextButton(onClick={above=!above}){Text(if(above)"≥" else "≤")}
        OutlinedTextField(limit,{limit=it},label={Text(tr("Порог|Target|Чек"))},singleLine=true)
    }
    toggle("watch","Уведомить о цене|Price alert|Баа эскертүүсү"){
        require(limit.decimal().signum()>0 && ticker.matches(Regex("[A-Z0-9]{1,20}")) && cur.matches(Regex("[A-Z]{2,8}")))
        p.edit().putString("source",source).putString("ticker",ticker).putString("cur",cur).putString("limit",limit).putBoolean("above",above).apply()
    }
    Text(tr("После изменения параметров выключи и включи напоминание заново.|Toggle off and on to save changed targets.|Өзгөрүүлөр үчүн өчүрүп кайра күйгүзүңүз."))
}
