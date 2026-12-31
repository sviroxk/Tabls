package kg.tabls

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class ImportPreview(val closed:List<Entry>,val openLots:Int=0,val estimatedOrder:Boolean=false)
class CsvIssue(val line:Int,val reason:String):IllegalArgumentException("CSV $line $reason")
private data class Row(val number:Int,val cells:List<String>)
private data class Instrument(val account:String,val ticker:String,val currency:String)
private data class Execution(
    val line:Int,val instrument:Instrument,val day:LocalDate,val clock:LocalTime?,
    val buy:Boolean,val price:BigDecimal,val units:BigDecimal,val fee:BigDecimal
)
private data class Lot(val trade:Execution,var left:BigDecimal,var fee:BigDecimal)
private fun BigDecimal.plain()=stripTrailingZeros().toPlainString().also{it.decimal()}
private fun BigDecimal.expense()=max(BigDecimal.ZERO).plain()
private fun BigDecimal.credit()=negate().max(BigDecimal.ZERO).plain()
private val columnsError="Неверное число столбцов|Wrong column count|Мамыча саны туура эмес"
private fun cells(row:String,sep:Char,line:Int):List<String>{
    val fields=mutableListOf<String>()
    var quote=false
    val buf=StringBuilder()
    var i=0
    while(i<row.length){
        val c=row[i++]
        when{
            c=='"' && quote && row.getOrNull(i)=='"'->{buf.append('"');i++}
            c=='"'->quote=!quote
            c==sep && !quote->{fields+=buf.toString().trim();buf.clear()}
            else->buf.append(c)
        }
    }
    if(quote)throw CsvIssue(line,"Незакрытая кавычка|Unclosed quote|Тырмакча жабылган жок")
    return fields+buf.toString().trim()
}

fun brokerCsv(text:String)=previewCsv(text).closed

fun previewCsv(text:String):ImportPreview{
    val lines=text.removePrefix("\uFEFF").lineSequence().withIndex().filter{it.value.isNotBlank()}.toList()
    if(lines.size<2)throw CsvIssue(1,"Нет строк сделок|No trades|Соода жок")
    val first=lines.first()
    val sep=if(first.value.count{it==';'}>first.value.count{it==','})';' else ','
    val header=cells(first.value,sep,first.index+1).map{it.lowercase()}
    fun index(vararg names:String)=header.indexOfFirst{it in names}
    fun required(vararg names:String)=index(*names).also{
        if(it<0)throw CsvIssue(first.index+1,"Нет поля ${names.first()}|Missing ${names.first()}|${names.first()} жок")
    }
    val ticker=required("symbol","ticker","тикер")
    val quantity=required("quantity","qty","количество")
    val currency=required("currencyprimary","currency","валюта")
    val rows=lines.drop(1).map{(index,value)->
        val n=index+1
        val row=cells(value,sep,n)
        if(row.size!=header.size)throw CsvIssue(n,columnsError)
        if(!row[ticker].matches(Regex("[A-Za-z0-9._/ -]{1,24}")))throw CsvIssue(n,"Неверный тикер|Invalid symbol|Тикер туура эмес")
        if(!row[currency].uppercase().matches(Regex("[A-Z]{1,8}")))throw CsvIssue(n,"Неверная валюта|Invalid currency|Валюта туура эмес")
        Row(n,row)
    }
    fun Row.numberAt(idx:Int,signed:Boolean=false):BigDecimal{
        if(idx<0)return BigDecimal.ZERO
        val raw=cells[idx]
        val unsigned=if(signed && raw.firstOrNull() in listOf('+','-'))raw.drop(1) else raw
        val value=runCatching{unsigned.decimal()}.getOrElse{
            throw CsvIssue(number,"Не число в ${header[idx]}|Invalid number in ${header[idx]}|${header[idx]} саны туура эмес")
        }
        return if(raw.startsWith("-"))-value else value
    }
    fun Row.date(raw:String)=runCatching{
        LocalDate.parse(raw,if(raw.length==8)DateTimeFormatter.BASIC_ISO_DATE else DateTimeFormatter.ISO_LOCAL_DATE)
    }.getOrElse{throw CsvIssue(number,"Неверная дата|Invalid date|Дата туура эмес")}
    fun Row.positive(x:BigDecimal):BigDecimal{
        if(x.signum()<=0)throw CsvIssue(number,"Цена и количество должны быть больше нуля|Price and quantity must be positive|Баа жана сан нөлдөн чоң болушу керек")
        return x
    }
    val side=index("buy/sell","buysell")
    if(side<0){
        val buy=required("buy","buy_total","покупка")
        val sale=required("sell","sell_total","продажа")
        val fees=index("fees","комиссии")
        val a=index("buy_fee","комиссия покупки")
        val b=index("sell_fee","комиссия продажи")
        if((a<0)!=(b<0) || (fees>=0 && a>=0))throw CsvIssue(first.index+1,"Укажи fees или пару buy_fee и sell_fee|Use fees or both buy_fee and sell_fee|Комиссия мамычаларын текшериңиз")
        val tax=index("tax","налог")
        val bought=index("buy_date","дата покупки")
        val sold=index("date","дата","sell_date")
        val now=System.currentTimeMillis()
        return ImportPreview(rows.map{r->
            val day=if(sold>=0)r.date(r.cells[sold]) else null
            val start=if(bought>=0)r.date(r.cells[bought]) else null
            if(day!=null && start!=null && start>day)throw CsvIssue(r.number,"Продажа раньше покупки|Sale before purchase|Сатуу сатып алуудан мурун")
            val half=r.numberAt(fees).divide(BigDecimal("2"))
            val flat=if(a<0)half else r.numberAt(a)
            val fields=listOf(r.positive(r.numberAt(quantity)),r.positive(r.numberAt(buy)),r.numberAt(sale),
                BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO,flat,r.numberAt(tax))
            try{
                Entry(0,r.cells[ticker],r.cells[currency].uppercase(),fields.map{it.plain()},
                    bought=start?.toString().orEmpty(),sold=day?.toString().orEmpty(),
                    tariff=if(b<0)Tariff() else Tariff("CSV",sell=listOf("0","0","0",r.numberAt(b).plain())),
                    time=(day?.atStartOfDay(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()?:now)+r.number)
            }catch(e:CsvIssue){throw e}
            catch(_:Exception){throw CsvIssue(r.number,"Слишком много знаков|Too many decimal places|Сан өтө узун")}
        })
    }
    val price=required("tradeprice","trade price")
    val commission=required("ibcommission","ib commission")
    val datetime=index("datetime","date/time","date time")
    val day=if(datetime<0)required("tradedate","trade date") else index("tradedate","trade date")
    val clock=index("tradetime","trade time","time")
    val account=index("clientaccountid","accountid")
    val feeCurrency=index("ibcommissioncurrency")
    val executions=rows.map{r->
        val fields=r.cells
        val cur=fields[currency].uppercase()
        if(feeCurrency>=0 && fields[feeCurrency].isNotBlank() && fields[feeCurrency].uppercase()!=cur)
            throw CsvIssue(r.number,"Комиссия в другой валюте|Fee currency mismatch|Комиссия башка валютада")
        val buy=when(fields[side].uppercase()){
            "BUY","BOT"->true
            "SELL","SLD"->false
            else->throw CsvIssue(r.number,"Ожидается BUY или SELL|Expected BUY or SELL|BUY же SELL керек")
        }
        val stamp=fields.getOrNull(datetime).orEmpty().split(Regex("[;, T]+"),limit=2)
        val date=r.date(fields.getOrNull(day).orEmpty().ifBlank{stamp.first()})
        val time=fields.getOrNull(clock).orEmpty().ifBlank{stamp.getOrNull(1).orEmpty()}
        val parsed=if(time.isBlank())null else runCatching{
            LocalTime.parse(if(time.matches(Regex("[0-9]{6}")))time.chunked(2).joinToString(":") else time)
        }.getOrElse{throw CsvIssue(r.number,"Неверное время|Invalid trade time|Убакыт туура эмес")}
        val key=Instrument(fields.getOrNull(account).orEmpty(),fields[ticker].uppercase(),cur)
        Execution(r.number,key,date,parsed,buy,r.positive(r.numberAt(price)),r.positive(r.numberAt(quantity,true).abs()),-r.numberAt(commission,true))
    }
    val closed=mutableListOf<Entry>()
    val lots=mutableMapOf<Instrument,ArrayDeque<Lot>>()
    var assumed=false
    val groups=executions.sortedBy{it.day}.groupBy{it.instrument to it.day}
    for(group in groups.values){
        val timed=group.all{it.clock!=null}
        if(!timed && group.size>1)assumed=true
        val ordered=if(timed)group.sortedWith(compareBy<Execution>{it.clock}.thenBy{it.line})
            else group.sortedBy{!it.buy}
        for(trade in ordered){
            val key=trade.instrument
            val queue=lots.getOrPut(key){ArrayDeque()}
            var remaining=trade.units
            var fee=trade.fee
            if(trade.buy){queue.addLast(Lot(trade,remaining,fee));continue}
            while(remaining.signum()>0){
                val lot=queue.firstOrNull()?:throw CsvIssue(trade.line,
                    "${key.ticker} · не хватает покупок. Проверь период и время|${key.ticker} · not enough buys. Check period and time|${key.ticker} · сатып алуу жетишсиз")
                val amount=minOf(remaining,lot.left)
                fun share(total:BigDecimal,n:BigDecimal)=if(n==amount)total else total.multiply(amount).divide(n,30,RoundingMode.DOWN)
                val buyFee=share(lot.fee,lot.left)
                val sellFee=share(fee,remaining)
                val values=listOf(amount.plain(),lot.trade.price.plain(),trade.price.plain(),"0","0","0",buyFee.expense(),"0")
                closed+=Entry(0,key.ticker,key.currency,values,each=true,bought=lot.trade.day.toString(),
                    sold=trade.day.toString(),time=trade.day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()+closed.size,
                    tariff=Tariff("IBKR FIFO",sell=listOf("0","0","0",sellFee.expense())),
                    buyCredit=buyFee.credit(),sellCredit=sellFee.credit())
                lot.left-=amount
                lot.fee-=buyFee
                remaining-=amount
                fee-=sellFee
                if(lot.left.signum()==0)queue.removeFirst()
            }
        }
    }
    return ImportPreview(closed,lots.values.sumOf{it.size},assumed)
}
