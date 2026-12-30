package kg.tabls

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*
import org.json.JSONObject

@Suppress("DEPRECATION")
private fun download(ctx:Context,link:String):Intent{
    require(link.startsWith("https://github.com/sviroxk/Tabls/releases/download/"))
    val dir=ctx.cacheDir.resolve("updates").apply{mkdirs()}
    val apk=dir.resolve("Tabls.apk")
    val c=URL(link).openConnection() as HttpsURLConnection
    try{
        c.connectTimeout=10000
        c.readTimeout=30000
        c.inputStream.use{src->apk.outputStream().use{out->
            val buf=ByteArray(32768)
            var all=0
            while(true){
                val n=src.read(buf);if(n<0)break
                all+=n;require(all<150000000)
                out.write(buf,0,n)
            }
        }}
    }finally{c.disconnect()}
    val manager=ctx.packageManager
    val pkg=requireNotNull(manager.getPackageArchiveInfo(apk.path,PackageManager.GET_SIGNATURES))
    val old=manager.getPackageInfo(ctx.packageName,PackageManager.GET_SIGNATURES)
    require(pkg.packageName==ctx.packageName && pkg.versionCode>old.versionCode)
    val certs=requireNotNull(old.signatures)
    require(certs.isNotEmpty() && certs.contentEquals(pkg.signatures))
    val uri=FileProvider.getUriForFile(ctx,ctx.packageName+".updates",apk)
    return Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

@Composable
fun InstallRelease(release:JSONObject,tr:(String)->String){
    val ctx=LocalContext.current
    val jobs=rememberCoroutineScope()
    val list=release.optJSONArray("assets")?:return
    val link=(0 until list.length()).map{list.getJSONObject(it).optString("browser_download_url")}.firstOrNull{it.endsWith(".apk")}?:return
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf(false)}
    Button(enabled=!busy,onClick={
        busy=true
        jobs.launch{
            error=runCatching{
                val request=withContext(Dispatchers.IO){download(ctx,link)}
                ctx.startActivity(request)
            }.isFailure
            busy=false
        }
    }){Text(if(busy)"…" else tr("Загрузить и проверить APK|Download and verify APK|APK жүктөө жана текшерүү"))}
    if(error)Text(tr("Установка недоступна. Проверь сеть, версию и подпись.|Check network, version and signature.|Тармакты, версияны жана кол тамганы текшериңиз."))
}
