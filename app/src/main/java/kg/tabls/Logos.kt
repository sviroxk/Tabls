package kg.tabls

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private val images=android.util.LruCache<String,Bitmap>(90)
private val requests=Semaphore(4)
private val missing=android.util.LruCache<String,Long>(500)
private var bundled:Map<String,String>?=null
@Synchronized private fun packed(ctx:Context,key:String):String?{
    if(bundled==null)bundled=ctx.assets.open("logos.txt").bufferedReader().useLines{lines->
        lines.associate{it.substringBefore(' ') to it.substringAfter(' ')}
    }
    return bundled?.get(key)
}
private fun logo(ctx:Context,key:String):Bitmap?{
    images.get(key)?.let{return it}
    if((missing.get(key)?:0)>System.currentTimeMillis())return null
    val bytes=packed(ctx,key)?.let{Base64.decode(it,Base64.DEFAULT)}?:run{
        val conn=URL("https://images.financialmodelingprep.com/symbol/$key.png").openConnection() as HttpsURLConnection
        try{
            conn.connectTimeout=3500
            conn.readTimeout=4500
            conn.instanceFollowRedirects=false
            require(conn.responseCode==200)
            conn.inputStream.use{source->
                val out=java.io.ByteArrayOutputStream()
                val buffer=ByteArray(8192)
                while(true){
                    val n=source.read(buffer)
                    if(n<0)break
                    require(out.size()+n<=524288)
                    out.write(buffer,0,n)
                }
                out.toByteArray()
            }
        }finally{conn.disconnect()}
    }
    val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
    require(opts.outWidth in 8..2048 && opts.outHeight in 8..2048)
    opts.inJustDecodeBounds=false
    while(maxOf(opts.outWidth,opts.outHeight)/opts.inSampleSize.coerceAtLeast(1)>256)opts.inSampleSize=opts.inSampleSize.coerceAtLeast(1)*2
    return BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)?.also{images.put(key,it)}
}
@Composable
fun Logo(item:Pick){
    val ctx=LocalContext.current
    val key=item.name.replace('.','-')+if(item.category==3)"USD" else ""
    val image by produceState(images.get(key),key){
        value=images.get(key)
        if(value==null && key.matches(Regex("[A-Z0-9-]{1,18}"))){
            delay(125)
            value=withContext(Dispatchers.IO){requests.withPermit{
                try{logo(ctx,key)}catch(_:java.io.IOException){null}catch(_:IllegalArgumentException){null}
            }}
            if(value==null)missing.put(key,System.currentTimeMillis()+300000)
        }
    }
    val bitmap=image
    val shape=RoundedCornerShape(12.dp)
    Box(
        Modifier.size(40.dp)
            .clip(shape)
            .border(1.dp,MaterialTheme.colorScheme.onSurface.copy(alpha=.20f),shape),
        contentAlignment=Alignment.Center
    ){
        if(bitmap==null)Text(item.name.take(1))
        else {
            // Keep the original canvas flush with the outline, inset transparent marks only.
            val transparent=remember(bitmap){android.graphics.Color.alpha(bitmap.getPixel(0,0))==0}
            Image(bitmap.asImageBitmap(),null,Modifier.fillMaxSize().padding(if(transparent)4.dp else 0.dp))
        }
    }
}
