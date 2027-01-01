package kg.tabls

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal as D
import java.math.RoundingMode
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

data class Tariff(val name:String="",val base:String="percent",val cap:String="",val limit:String="",
                  val sell:List<String> = emptyList(),val round:Int=-1,val fraction:Boolean=false){
    fun json()=JSONObject().put("name",name).put("base",base).put("capPercent",cap).put("limit",limit)
        .put("sell",JSONArray(sell)).put("round",round).put("fraction",fraction)
    companion object{
        fun from(j:JSONObject?):Tariff {
            if(j==null)return Tariff()
            val arr=j.optJSONArray("sell")?:JSONArray()
            require(arr.length() in listOf(0,4))
            return Tariff(j.optString("name").take(50),j.optString("base","percent"),
                j.optString("capPercent"),j.optString("limit"),List(arr.length()){arr.getString(it)},
                j.optInt("round",-1).also{require(it in -1..30)},j.optBoolean("fraction"))
        }
    }
}
private fun brokerResult(e:Entry, base:List<D>,v:List<D>):List<D>{
    val plan=e.tariff
    if(e.buyCredit=="0" && e.sellCredit=="0" && !e.saleOnly && e.buyN=="1" && e.sellN=="1" && plan==Tariff() && e.soldQty.isEmpty())return adjustOrders(base,v,e.buyParts,e.sellParts)
    fun fees(total:D, parts:String, selling:Boolean):D{
        val (rate,minimum,unit,flat)=if(selling && plan.sell.isNotEmpty())plan.sell.map{it.decimal()} else v.subList(3,7)
        val n=if(parts.isBlank())(if(selling)e.sellN else e.buyN).toInt().also{require(it in 1..999)} else 1
        val orders=orderValues(total,parts).map{it.divide(n.toBigDecimal(),mc)}
        val count=if(selling && e.soldQty.isNotEmpty())e.soldQty.decimal() else v[0]
        val equal=count.divide(n.toBigDecimal(),mc)
        val explicitlySplit=orders.size>1 && (plan.base=="total" || plan.fraction || plan.cap!="" || plan.limit!="" || plan.round>=0)
        val quantities=if(explicitlySplit) {
            val split=if(selling)e.sellUnits else e.buyUnits
            orderValues(count,split).also{require(it.size==orders.size)}
        } else emptyList()
        return orders.mapIndexed {i,value->
            val units=if(explicitlySplit)quantities[i] else if(i==0)equal else D.ZERO
            val billedUnits=if(plan.fraction)units.setScale(0,RoundingMode.CEILING) else units
            var charge=OrderFee(rate,minimum,unit,flat).charge(value,billedUnits,plan.base=="total")
            if(plan.cap.isNotBlank())charge=minOf(charge,value*plan.cap.decimal().movePointLeft(2))
            if(plan.limit.isNotBlank())charge=minOf(charge,plan.limit.decimal())
            if(plan.round>=0)charge.setScale(plan.round,RoundingMode.HALF_UP) else charge
        }.fold(D.ZERO,D::add)*n.toBigDecimal()
    }
    val a=if(e.saleOnly)D.ZERO else fees(base[6],e.buyParts,false)-e.buyCredit.decimal()
    val b=fees(base[7],e.sellParts,true)-e.sellCredit.decimal()
    val sold=if(e.soldQty.isEmpty())v[0] else e.soldQty.decimal()
    require(sold.signum()>0 && sold<=v[0])
    val share=sold.divide(v[0],mc)
    val spent=(base[6]+a)*share
    val income=base[7]-b-v[7]
    return listOf(a*share,b,a*share+b,spent,income,income-spent,base[6]*share,base[7])
}

@Composable
fun TariffPanel(e:Entry,tr:(String)->String,update:(Entry)->Unit){
    val ctx=LocalContext.current
    val storage=remember{ctx.getSharedPreferences("plans",Context.MODE_PRIVATE)}
    var list by remember{mutableStateOf(storage.getString("saved","[]")?:"[]")}
    val local=remember(list){JSONArray(list)}
    val catalog=remember{ctx.catalogue()}
    val defaults=catalog.getJSONArray("templates")
    val plan=e.tariff
    var menu by remember{mutableStateOf(false)}
    var advanced by remember{mutableStateOf(false)}
    fun applyPlan(j:JSONObject){
        val rates=listOf("rate","minimum","unit","flat").map{j.getString(it)}
        update(e.copy(fields=e.fields.take(3)+rates+e.fields.last(),tariff=Tariff.from(j),currency=j.getString("currency")))
        menu=false
        advanced=false
    }
    val label=tr("Тариф брокера|Broker plan|Брокер тарифи")
    SelectLine(plan.name.ifEmpty{tr("Выбрать тариф|Choose fees|Тариф тандоо")},label){menu=true}
    var creating by remember{mutableStateOf(false)}
    val createLabel=tr("Создать свой тариф|Create custom plan|Өз тарифимди түзүү")
    val plans=listOf(local,defaults).flatMap{a->List(a.length()){a.getJSONObject(it)}}
    if(menu){
        val add=Pick(createLabel,e.currency,"+")
        val options=plans.map{Pick(it.getString("name"),it.getString("currency")+" · "+it.getString("rate")+" %","%")}
        val index=plans.indexOfFirst{it.getString("name")==plan.name}
        PickSheet(label,listOf(add)+options,if(index<0)-1 else index+1,tr,{menu=false}){i->
            if(i==0){menu=false;creating=true}else applyPlan(plans[i-1])
        }
    }
    if(creating){
        var name by remember{mutableStateOf("")}
        var fees by remember{mutableStateOf(List(4){"0"})}
        val duplicate=plans.any{it.getString("name").trim().equals(name.trim(),true)}
        val valid=name.isNotBlank() && !duplicate && fees.all{runCatching{it.decimal()}.isSuccess}
        AlertDialog(onDismissRequest={creating=false},title={Text(createLabel)},text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
                OutlinedTextField(name,{name=it.take(50)},Modifier.fillMaxWidth(),singleLine=true,
                    label={Text(tr("Название тарифа|Plan name|Тарифтин аталышы"))},isError=duplicate)
                if(duplicate)Text(tr("Такой тариф уже есть|Name already taken|Мындай тариф бар"),color=MaterialTheme.colorScheme.error)
                val labels=listOf("Комиссия, %|Fee, %|Комиссия, %","Минимум за ордер|Minimum per order|Ордердин минимуму",
                    "За единицу|Per unit|Бирдикке","Доплата за ордер|Flat per order|Ордер үчүн кошумча")
                labels.forEachIndexed{i,title->
                    NumberInput(fees[i],tr(title),listOf("rate","min","unit","flat")[i],e.currency,tr){value->
                        fees=fees.toMutableList().also{it[i]=value}
                    }
                }
            }
        },confirmButton={
            TextButton(enabled=valid,onClick={
                val j=Tariff(name=name.trim()).json().put("currency",e.currency)
                listOf("rate","minimum","unit","flat").forEachIndexed{i,k->j.put(k,fees[i])}
                val saved=JSONArray().put(j)
                for(i in 0 until local.length())saved.put(local.getJSONObject(i))
                list=saved.toString()
                storage.edit().putString("saved",list).apply()
                creating=false
                applyPlan(j)
            }){Text(tr("Сохранить и применить|Save and apply|Сактоо жана колдонуу"))}
        },dismissButton={TextButton(onClick={creating=false}){Text(tr("Отмена|Cancel|Баш тартуу"))}})
    }
    for(i in 0 until defaults.length()){
        val j=defaults.getJSONObject(i)
        if(plan.name==j.getString("name")){
            Text(tr("Пример для акций США. Без сторонних сборов. Проверено |US stock example. External fees excluded. Checked |АКШ акциялары. Кошумча төлөмдөрсүз. Текшерилди ")+catalog.getString("checked"))
            TextButton(onClick={ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(j.getString("source"))))}){Text(tr("Источник|Source|Булак"))}
        }
    }
    TextButton(onClick={advanced=!advanced}){Text(tr("Параметры тарифа|Fee settings|Тариф параметрлери"))}
    if(!advanced)return
    fun change(p:Tariff)=update(e.copy(tariff=p))
    OutlinedTextField(plan.name,{change(plan.copy(name=it.take(50)))},Modifier.fillMaxWidth(),singleLine=true,label={Text(tr("Название|Name|Аты"))})
    @Composable fun option(label:String,on:Boolean,action:(Boolean)->Unit){
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            Text(tr(label),Modifier.weight(1f))
            Switch(on,action)
        }
    }
    @Composable fun input(label:String,s:String,action:(String)->Unit){
        val kind=when{
            label.startsWith("Максимум")->"cap"
            label.contains('%')->"rate"
            label.startsWith("Минимум")->"min"
            label.startsWith("За единицу")->"unit"
            else->"flat"
        }
        NumberInput(s,tr(label),kind,e.currency,tr,change=action)
    }
    option("Минимум включает плату за акции|Minimum includes per-share fee|Минимумга акция акысы кирет",plan.base=="total"){change(plan.copy(base=if(it)"total" else "percent"))}
    option("Округлять доли вверх для комиссии|Round up billable shares|Үлүштөрдү өйдө тегеректөө",plan.fraction){change(plan.copy(fraction=it))}
    option("Округлять до центов за ордер|Round per order to cents|Ордерди центке тегеректөө",plan.round==2){change(plan.copy(round=if(it)2 else -1))}
    input("Максимум %|Cap %|Чеги %",plan.cap){change(plan.copy(cap=it))}
    input("Максимум за ордер|Maximum per order|Ордер чеги",plan.limit){change(plan.copy(limit=it))}
    option("Отдельные ставки продажи|Separate sale fees|Сатуу чени өзүнчө",plan.sell.isNotEmpty()){change(plan.copy(sell=if(it)e.fields.subList(3,7) else emptyList()))}
    plan.sell.forEachIndexed{i,x->
        input(listOf("Продажа %|Sell %|Сатуу %","Минимум|Minimum|Минимум","За единицу|Per unit|Бирдикке","Фиксированная|Flat|Туруктуу")[i],x){
            change(plan.copy(sell=plan.sell.toMutableList().also{a->a[i]=it}))
        }
    }
    val values=e.fields.subList(3,7)
    fun persist(add:Boolean){
        val a=JSONArray()
        if(add){
            val j=plan.json().put("currency",e.currency)
            listOf("rate","minimum","unit","flat").forEachIndexed{i,k->j.put(k,values[i])}
            a.put(j)
        }
        for(i in 0 until local.length())if(local.getJSONObject(i).getString("name")!=plan.name)a.put(local.getJSONObject(i))
        list=a.toString()
        storage.edit().putString("saved",list).apply()
    }
    Row{
        TextButton(enabled=plan.name.isNotBlank() && (values+plan.sell).all {runCatching{it.decimal()}.isSuccess},onClick={persist(true)}){Text(tr("Сохранить тариф|Save plan|Сактоо"))}
        if((0 until local.length()).any{local.getJSONObject(it).getString("name")==plan.name})
            TextButton(onClick={persist(false)}){Text(tr("Удалить|Remove|Өчүрүү"))}
    }
}

fun Context.catalogue():JSONObject =
    assets.open("tariffs.json").bufferedReader().use { verifiedCatalogue(it.readText()) }

fun verifiedCatalogue(raw:String):JSONObject {
    require(raw.length<=100000)
    val doc=JSONObject(raw)
    require(doc.getInt("version")==1)
    java.time.LocalDate.parse(doc.getString("checked"))
    val a=doc.getJSONArray("templates")
    require(a.length() in 1..100)
    for(i in 0 until a.length()){
        val j=a.getJSONObject(i)
        val url=java.net.URI(j.getString("source"))
        require(url.scheme=="https" && url.host in setOf("www.interactivebrokers.com","s3-prod.minvest.kg","minvest.kg","www.minvest.kg"))
        require(j.getString("currency").matches(Regex("[A-Z]{3,8}")))
        require(j.getString("name").length in 1..50)
        val t=Tariff.from(j)
        require(t.base in setOf("percent","total"))
        for(k in listOf("rate","minimum","unit","flat"))j.getString(k).decimal()
        (t.sell+listOf(t.cap,t.limit)).filter{it.isNotEmpty()}.forEach{it.decimal()}
    }
    doc.optJSONArray("taxes")?.let{taxes->
        require(taxes.length()<=50)
        for(i in 0 until taxes.length()){
            val j=taxes.getJSONObject(i)
            val url=java.net.URI(j.getString("source"))
            require(url.scheme=="https" && url.host in setOf("www.irs.gov","www.gov.uk","cbd.minjust.gov.kg"))
            require(j.getInt("target") in setOf(1,5) && j.getString("name").length in 1..60)
            val rates=j.getJSONArray("rates")
            require(rates.length() in 1..5)
            for(n in 0 until rates.length())require(rates.getString(n).decimal()<=D("100"))
        }
    }
    return doc
}

val flowLabels=listOf("Дивиденды до налога|Gross dividends|Дивиденддер","Налог на дивиденды, %|Dividend tax, %|Дивиденд салыгы, %","Конвертация при покупке, %|Buy FX fee, %|Алууда алмашуу, %","Конвертация при продаже, %|Sell FX fee, %|Сатууда алмашуу, %","Вывод и прочие расходы|Withdrawal and other costs|Чыгаруу жана башка чыгымдар","Налог на прибыль, %|Gain tax, %|Пайда салыгы, %")
fun tradeResult(e:Entry,base:List<D>,inputs:List<D>):List<D>{
    val broker=BrokerTotals.from(brokerResult(e,base,inputs))
    return settle(e,broker,inputs.last())
}
