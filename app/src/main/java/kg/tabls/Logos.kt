package kg.tabls

import android.content.Context
import java.io.File
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.luminance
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

private val known by lazy{instruments.map{it.name+if(it.category==3)"USD" else ""}.toSet()}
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
    val file=File(ctx.cacheDir,"symbol-$key.png")
    val local=packed(ctx,key)?.let{Base64.decode(it,Base64.DEFAULT)}
    val disk=if(local==null && file.length() in 1L..524288L && System.currentTimeMillis()-file.lastModified()<604800000L)
        runCatching{file.readBytes()}.getOrNull() else null
    val bytes=local?:disk?:run{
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
    return BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)?.also{
        images.put(key,it)
        if(local==null && disk==null)runCatching{
            val temp=File.createTempFile("icon",null,ctx.cacheDir)
            try{temp.writeBytes(bytes);temp.renameTo(file)}finally{temp.delete()}
        }
    }
}
@Composable
fun Logo(item:Pick){
    val ctx=LocalContext.current
    val key=item.name.replace('.','-')+if(item.category==3)"USD" else ""
    val image by androidx.compose.runtime.key(key){produceState(images.get(key),key){
        value=images.get(key)
        if(value==null && key.matches(Regex("[A-Z0-9-]{1,18}"))){
            if(!known.contains(key))delay(90)
            value=withContext(Dispatchers.IO){requests.withPermit{
                try{logo(ctx,key)}catch(_:java.io.IOException){null}catch(_:IllegalArgumentException){null}
            }}
            if(value==null)missing.put(key,System.currentTimeMillis()+300000)
        }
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
            val tone=remember(bitmap){
                if(!transparent)0 else {
                    var low=255
                    var high=0
                    val pixels=IntArray(bitmap.width*bitmap.height)
                    bitmap.getPixels(pixels,0,bitmap.width,0,0,bitmap.width,bitmap.height)
                    for(pixel in pixels)if((pixel ushr 24)>128){
                        val r=(pixel ushr 16) and 255
                        val g=(pixel ushr 8) and 255
                        val b=pixel and 255
                        low=minOf(low,r,g,b)
                        high=maxOf(high,r,g,b)
                    }
                    when{low>190->1;high<65->-1;else->0}
                }
            }
            val ink=MaterialTheme.colorScheme.onSurface
            val contrast=if(ink.luminance()<.5f)1 else -1
            Image(bitmap.asImageBitmap(),null,Modifier.fillMaxSize().padding(if(transparent)4.dp else 0.dp),
                colorFilter=if(tone==contrast)ColorFilter.tint(ink) else null)
        }
    }
}
