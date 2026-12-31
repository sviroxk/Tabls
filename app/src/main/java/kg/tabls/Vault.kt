package kg.tabls

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject

data class Entry(val type:Int,val symbol:String,val currency:String,val fields:List<String>,
                 val each:Boolean=false,val star:Boolean=false,val time:Long=System.currentTimeMillis(),
                 val buyParts:String="",val sellParts:String="",val tariff:Tariff=Tariff(),
                 val buyUnits:String="",val sellUnits:String="",val asset:Int=0,val bought:String="",val sold:String="",val soldQty:String="",val flow:List<String> = List(6){""},val saleEach:Boolean=each,val buyN:String="1",val sellN:String="1",val saleTaxes:List<String> = List(3){""},
                 val deductWithdrawal:Boolean=false,val deductSaleTax:Boolean=false,
                 val buyFeeIncluded:Boolean=false,val buyCredit:String="0",val sellCredit:String="0",val buyTotal:String="",val sellTotal:String="") {
    fun json()=JSONObject().put("type",type).put("deductWithdrawal",deductWithdrawal).put("deductSaleTax",deductSaleTax).put("saleTaxes",JSONArray(saleTaxes)).put("saleEach",saleEach).put("buyN",buyN).put("sellN",sellN).put("flow",JSONArray(flow)).put("asset",asset).put("bought",bought).put("sold",sold).put("soldQty",soldQty).put("symbol",symbol).put("currency",currency)
        .put("buyFeeIncluded",buyFeeIncluded).put("buyCredit",buyCredit).put("sellCredit",sellCredit).put("buyTotal",buyTotal).put("sellTotal",sellTotal)
        .put("fields",JSONArray(fields)).put("each",each).put("star",star).put("time",time)
        .put("tariff",tariff.json()).put("buyUnits",buyUnits).put("sellUnits",sellUnits)
        .put("buyParts",buyParts).put("sellParts",sellParts)
}
fun encode(rows:List<Entry>)=JSONObject().put("tabls",2).put("records",JSONArray(rows.map{it.json()})).toString()
fun decode(text:String):List<Entry> {
    val root=JSONObject(text)
    require(root.getInt("tabls")==2)
    val a=root.getJSONArray("records")
    return List(a.length()) { n ->
        val j=a.getJSONObject(n)
        val t=j.getInt("type")
        val f=j.getJSONArray("fields")
        require(f.length()==if(t==0) 8 else tools[t].fields.size)
        val symbol=j.getString("symbol")
        val cur=j.getString("currency")
        require(symbol.matches(Regex("[A-Za-z0-9._/ -]{0,24}")) && cur.matches(Regex("[A-Z]{0,8}")))
        Entry(t,symbol,cur,List(f.length()){ f.getString(it).also { v -> if(!(t==0 && it==1 && v.isBlank()))v.decimal() } },
            j.getBoolean("each"),j.getBoolean("star"),j.getLong("time"),
            j.optString("buyParts").also{require(it.matches(Regex("[0-9.,; ]{0,512}")))},
            j.optString("sellParts").also{require(it.matches(Regex("[0-9.,; ]{0,512}")))},Tariff.from(j.optJSONObject("tariff")),j.optString("buyUnits").take(512),j.optString("sellUnits").take(512),j.optInt("asset",0).also{require(it in 0..6)},j.optString("bought").take(10),j.optString("sold").take(10),j.optString("soldQty").take(62),List(6){i->j.optJSONArray("flow")?.optString(i).orEmpty().also{if(it.isNotEmpty())it.decimal()}},j.optBoolean("saleEach",j.getBoolean("each")),j.optString("buyN","1").take(3),j.optString("sellN","1").take(3),List(3){i->j.optJSONArray("saleTaxes")?.optString(i).orEmpty().also{if(it.isNotEmpty())it.decimal()}},
            j.optBoolean("deductWithdrawal",false),j.optBoolean("deductSaleTax",false),
            j.optBoolean("buyFeeIncluded",false),j.optString("buyCredit","0").also{it.decimal()},
            j.optString("sellCredit","0").also{it.decimal()},
            j.optString("buyTotal").also{if(it.isNotBlank())it.decimal()},
            j.optString("sellTotal").also{if(it.isNotBlank())it.decimal()})
    }
}

class Vault(context:Context) {
    private val file=AtomicFile(context.filesDir.resolve("vault"))
    private val key:SecretKey by lazy {
        val ks=KeyStore.getInstance("AndroidKeyStore").apply{ load(null) }
        ks.getKey("tabls",null) as? SecretKey ?: KeyGenerator.getInstance("AES","AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder("tabls",KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }
    private fun cipher()=Cipher.getInstance("AES/GCM/NoPadding")
    fun seal(text:String):String{
        val c=cipher()
        c.init(Cipher.ENCRYPT_MODE,key)
        require(c.iv.size==12)
        c.updateAAD("watch".toByteArray())
        return android.util.Base64.encodeToString(c.iv+c.doFinal(text.toByteArray()),android.util.Base64.NO_WRAP)
    }
    fun unseal(data:String):String{
        val bytes=android.util.Base64.decode(data,android.util.Base64.NO_WRAP)
        val c=cipher()
        c.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,bytes.copyOfRange(0,12)))
        c.updateAAD("watch".toByteArray())
        return String(c.doFinal(bytes,12,bytes.size-12),Charsets.UTF_8)
    }
    fun read():List<Entry>{
        if(!file.baseFile.exists()) return emptyList()
        val bytes=file.readFully()
        val c=cipher()
        c.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,bytes.copyOfRange(0,12)))
        return decode(String(c.doFinal(bytes,12,bytes.size-12),Charsets.UTF_8))
    }
    fun write(rows:List<Entry>){
        val c=cipher()
        c.init(Cipher.ENCRYPT_MODE,key)
        require(c.iv.size==12)
        val data=c.iv+c.doFinal(encode(rows).toByteArray())
        val stream=file.startWrite()
        try {stream.write(data);file.finishWrite(stream)}
        catch(e:Exception){file.failWrite(stream);throw e}
    }
}

fun backup(rows:List<Entry>,plans:String):String =
    JSONObject(encode(rows)).put("plans",JSONArray(plans)).toString()

fun mergedPlans(backup:String,existing:String):String {
    val incoming=JSONObject(backup).optJSONArray("plans")?:return existing
    require(incoming.length()<=500)
    val keep=JSONArray(existing)
    val names=(0 until keep.length()).map{keep.getJSONObject(it).getString("name")}.toMutableSet()
    for(i in 0 until incoming.length()){
        val item=incoming.getJSONObject(i)
        val spec=Tariff.from(item)
        require(spec.name.isNotBlank() && spec.base in setOf("percent","total"))
        if(!names.add(spec.name)) continue
        val safe=spec.json()
        val currency=item.getString("currency")
        require(currency.matches(Regex("[A-Z]{1,8}")))
        safe.put("currency",currency)
        for(k in listOf("rate","minimum","unit","flat")){
            val value=item.getString(k)
            value.decimal()
            safe.put(k,value)
        }
        (spec.sell+listOf(spec.cap,spec.limit)).filter{it.isNotEmpty()}.forEach{it.decimal()}
        keep.put(safe)
    }
    require(keep.length()<=500)
    return keep.toString()
}

val Entry.saleOnly get()=type==0 && fields[1].isBlank()
val Entry.resultIndex get()=if(type!=0)0 else if(saleOnly)4 else 5
