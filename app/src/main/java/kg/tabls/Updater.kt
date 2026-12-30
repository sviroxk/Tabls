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
private fun download(ctx:Context,link:String,expected:Long,hash:String):Intent{
    require(link.startsWith("https://github.com/sviroxk/Tabls/releases/download/"))
    val dir=ctx.cacheDir.resolve("updates").apply{mkdirs()}
    val apk=dir.resolve("Tabls.apk")
    require(expected in 1L..150000000L)
    val temp=dir.resolve(link.substringAfterLast('/').also{require(it.matches(Regex("[A-Za-z0-9._-]+[.]apk")))}+".part")
    for(attempt in 0..3){
        if(temp.length()==expected)break
        if(temp.length()>expected)temp.delete()
        val offset=temp.length()
        val c=URL(link).openConnection() as HttpsURLConnection
        try{
            c.connectTimeout=12000
            c.readTimeout=20000
            c.setRequestProperty("Accept-Encoding","identity")
            if(offset>0)c.setRequestProperty("Range","bytes=$offset-")
            val partial=c.responseCode==206
            if(partial)require(c.getHeaderField("Content-Range")?.startsWith("bytes $offset-")==true)
            else if(c.responseCode!=200)throw java.io.IOException("HTTP")
            c.inputStream.use{src->java.io.FileOutputStream(temp,partial).use{out->
                val buf=ByteArray(32768)
                var all=if(partial)offset else 0L
                while(true){
                    val n=src.read(buf);if(n<0)break
                    all+=n;require(all<=expected)
                    out.write(buf,0,n)
                }
            }}
        }catch(e:java.io.IOException){if(attempt==3)throw e}
        finally{c.disconnect()}
        if(temp.length()!=expected)Thread.sleep(800L*(attempt+1))
    }
    require(temp.length()==expected)
    if(hash.startsWith("sha256:")){
        val digest=java.security.MessageDigest.getInstance("SHA-256")
        temp.inputStream().use{java.security.DigestInputStream(it,digest).use{d->val buf=ByteArray(32768);while(d.read(buf)>=0){}}}
        if("sha256:"+digest.digest().joinToString(""){"%02x".format(it)}!=hash){temp.delete();error("checksum")}
    }
    require(temp.renameTo(apk))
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
    val asset=(0 until list.length()).map{list.getJSONObject(it)}.firstOrNull{it.optString("browser_download_url").endsWith(".apk")}?:return
    val link=asset.getString("browser_download_url")
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf(false)}
    Button(enabled=!busy,onClick={
        busy=true
        jobs.launch{
            error=runCatching{
                val request=withContext(Dispatchers.IO){download(ctx,link,asset.optLong("size"),asset.optString("digest"))}
                ctx.startActivity(request)
            }.isFailure
            busy=false
        }
    }){Text(if(busy)tr("Загрузка и проверка…|Downloading…|Жүктөлүүдө…") else tr("Загрузить и проверить APK|Download and verify APK|APK жүктөө жана текшерүү"))}
    if(error)Text(tr("Установка недоступна. Проверь сеть, версию и подпись.|Check network, version and signature.|Тармакты, версияны жана кол тамганы текшериңиз."))
}
