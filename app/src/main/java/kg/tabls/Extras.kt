package kg.tabls

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

fun brokerCsv(text:String):List<Entry>{
    val lines=text.removePrefix("\uFEFF").lineSequence().filter{it.isNotBlank()}.toList()
    require(lines.size in 2..501)
    val separator=if(lines[0].count{it==';'}>lines[0].count{it==','})';' else ','
    fun cells(s:String):List<String>{
        val values=mutableListOf<String>()
        val buf=StringBuilder()
        var quote=false
        for(c in s){
            if(c=='"')quote=!quote
            else if(!quote && c==separator){values+=buf.toString().trim();buf.clear()}
            else buf.append(c)
        }
        require(!quote)
        return values+buf.toString().trim()
    }
    val header=cells(lines.first()).map{it.lowercase()}
    fun index(vararg names:String)=header.indexOfFirst{it in names}
    val ticker=index("symbol","ticker","тикер")
    val qty=index("quantity","qty","количество")
    val purchase=index("buy","buy_total","покупка")
    val sale=index("sell","sell_total","продажа")
    val fees=index("fees","комиссии")
    val buyFee=index("buy_fee","комиссия покупки")
    val sellFee=index("sell_fee","комиссия продажи")
    val bought=index("buy_date","дата покупки")
    require((buyFee<0 && sellFee<0) || (buyFee>=0 && sellFee>=0 && fees<0))
    val tax=index("tax","налог")
    val date=index("date","дата","sell_date")
    val cur=index("currency","валюта")
    if(index("buy/sell")>=0){
        val side=index("buy/sell")
        val price=index("tradeprice","trade price")
        val commission=index("ibcommission","ib commission")
        val day=index("tradedate","trade date")
        val cash=index("currencyprimary","currency")
        val account=index("clientaccountid")
        val cc=index("ibcommissioncurrency")
        require(minOf(ticker,qty,price,commission,day,cash)>=0)
        data class Lot(val date:String,var qty:BigDecimal,val price:BigDecimal,var fee:BigDecimal)
        val lots=mutableMapOf<List<String>,ArrayDeque<Lot>>()
        val entries=mutableListOf<Entry>()
        fun BigDecimal.plain()=stripTrailingZeros().toPlainString().also{it.decimal()}
        fun dateOf(row:List<String>)=LocalDate.parse(row[day],if(row[day].length==8)java.time.format.DateTimeFormatter.BASIC_ISO_DATE else java.time.format.DateTimeFormatter.ISO_LOCAL_DATE)
        for(row in lines.drop(1).map{cells(it).also{r->require(r.size==header.size)}}.sortedBy{dateOf(it)}){
            val dateText=dateOf(row).toString()
            val queue=lots.getOrPut(listOf(row[ticker],row[cash],row.getOrNull(account).orEmpty())){ArrayDeque()}
            require(cc<0 || row[cc]==row[cash])
            val px=row[price].decimal()
            var remaining=row[qty].removePrefix("-").decimal()
            var fee=row[commission].removePrefix("-").decimal()
            require(remaining.signum()>0 && px.signum()>0)
            if(row[side]=="BUY"){queue.addLast(Lot(dateText,remaining,px,fee));continue}
            require(row[side]=="SELL")
            while(remaining.signum()>0){
                val lot=queue.first()
                val amount=minOf(remaining,lot.qty)
                fun fraction(total:BigDecimal,n:BigDecimal)=if(n==amount)total else total.multiply(amount).divide(n,30,java.math.RoundingMode.DOWN)
                val a=fraction(lot.fee,lot.qty)
                val b=fraction(fee,remaining)
                entries+=Entry(0,row[ticker],row[cash],listOf(amount.plain(),lot.price.plain(),px.plain(),"0","0","0",a.plain(),"0"),each=true,bought=lot.date,sold=dateText,time=dateOf(row).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()+entries.size,
                    tariff=Tariff("IBKR FIFO",sell=listOf("0","0","0",b.plain())))
                lot.qty-=amount;lot.fee-=a;remaining-=amount;fee-=b
                if(lot.qty.signum()==0)queue.removeFirst()
            }
        }
        require(entries.isNotEmpty() && lots.values.all{it.isEmpty()})
        return decode(encode(entries))
    }
    require(minOf(ticker,qty,purchase,sale,cur)>=0)
    return lines.drop(1).map{line->
        val cols=cells(line)
        require(cols.size==header.size)
        fun value(i:Int)=if(i==-1)"0" else cols[i].decimal().toPlainString()
        val half=value(fees).decimal().divide(BigDecimal("2")).stripTrailingZeros().toPlainString()
        val fields=listOf(value(qty),value(purchase),value(sale),"0","0","0",if(buyFee<0)half else value(buyFee),value(tax))
        require(fields[0].decimal().signum()>0 && fields[1].decimal().signum()>0)
        Entry(0,cols[ticker],cols[cur].uppercase(),fields,
            bought=if(bought<0)"" else LocalDate.parse(cols[bought]).toString(),
            sold=if(date<0)"" else LocalDate.parse(cols[date]).toString(),
            tariff=if(sellFee<0)Tariff() else Tariff("CSV",sell=listOf("0","0","0",value(sellFee))),
            time=if(date==-1)System.currentTimeMillis()
            else LocalDate.parse(cols[date]).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
    }.let{decode(encode(it))}
}

@Composable
fun CsvImport(tr:(String)->String,accept:(List<Entry>)->Unit){
    val ctx=LocalContext.current
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)runCatching{
            val src=requireNotNull(ctx.contentResolver.openInputStream(uri))
            val text=src.bufferedReader().use{reader->
                val out=StringBuilder()
                val b=CharArray(8192)
                while(true){val n=reader.read(b);if(n<0)break;out.append(b,0,n);require(out.length<1000000)}
                out.toString()
            }
            accept(brokerCsv(text))
        }.onFailure{Toast.makeText(ctx,tr("Проверь формат CSV|Check CSV layout|CSV форматын текшериңиз"),Toast.LENGTH_LONG).show()}
    }
    var show by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(false)}
    TextButton(onClick={show=!show}){Text(tr("Сделки из CSV|Import trades from CSV|CSV соодалары"))}
    if(show){
        Text(tr("IBKR Flex CSV · закрытые длинные позиции FIFO, в порядке исполнения, комиссия в валюте сделки. Открытые остатки отклоняются.|IBKR Flex CSV · closed longs FIFO in execution order, same currency fees. Open lots rejected.|IBKR Flex CSV · жабылган FIFO соодалары, бир валютада."))
        Text("Symbol,Quantity,TradePrice,Buy/Sell,IBCommission,TradeDate,CurrencyPrimary")
        Text("symbol,quantity,buy,sell,currency,fees,tax,date")
        Text("symbol,quantity,buy,sell,currency,buy_fee,sell_fee,tax,buy_date,sell_date")
        Text("NVDA,5,10,20,USD,2.40,0,2026-12-30")
        Text(tr("Одна закрытая сделка на строку. Суммы до комиссий. Общая комиссия делится поровну между покупкой и продажей.|One closed position per row. Gross amounts. Total fees split equally across buy and sell.|Ар сапка бир жабылган соода. Жалпы комиссия экиге бөлүнөт."))
        Button(onClick={picker.launch(arrayOf("*/*"))}){Text("CSV")}
    }
}

@Composable
fun TradeCharts(values:List<BigDecimal>,tax:BigDecimal,tr:(String)->String){
    var show by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(false)}
    TextButton(onClick={show=!show}){Text(tr("Графики и расходы|Charts and costs|Графиктер жана чыгымдар"))}
    if(!show)return
    val c=MaterialTheme.colorScheme
    val fees=values.take(2)+tax+(values[2]-values[0]-values[1])
    val total=fees.reduce(BigDecimal::add)
    val palette=listOf(c.primary,c.tertiary,c.secondary,c.outline)
    if(total.signum()>0){
        Row{
            Canvas(Modifier.size(105.dp).padding(12.dp)){
                var start=-90f
                fees.forEachIndexed{i,x->
                    val sweep=x.divide(total,mc).toFloat()*360f
                    drawArc(palette[i],start,sweep,false,style=Stroke(16f))
                    start+=sweep
                }
            }
            Column{
                listOf("Покупка|Buy|Сатып алуу","Продажа|Sale|Сатуу","Налог|Tax|Салык","Прочее|Other|Башка").forEachIndexed{i,name->
                    Text(tr(name)+" · "+fees[i].movePointRight(2).divide(total,1,java.math.RoundingMode.HALF_UP)+"%",color=palette[i])
                }
            }
        }
    }
    Text(tr("Прибыль при изменении суммы продажи от −50 до +50% с неизменными расходами|Profit if sale amount changes from −50 to +50%, costs held fixed|Сатуу −50…+50%, чыгымдар өзгөрбөйт"))
    val series=(-50..50).map{n->
        val price=(values[5]+values[7]*n.toBigDecimal().movePointLeft(2)).toDouble()
        Bar(price,price,price,price)
    }
    Canvas(Modifier.fillMaxWidth().height(120.dp)){
        val low=minOf(0.0,series.first().close)
        val span=maxOf(0.0,series.last().close)-low
        if(span>0){
            fun point(i:Int)=androidx.compose.ui.geometry.Offset(size.width*i/100,size.height*(1-(series[i].close-low)/span).toFloat())
            val y=size.height*(1+low/span).toFloat()
            drawLine(c.outline,androidx.compose.ui.geometry.Offset(0f,y),androidx.compose.ui.geometry.Offset(size.width,y),1f)
            for(i in 1..100)drawLine(if(series[i].close<0)c.error else c.primary,point(i-1),point(i),4f)
            drawCircle(c.primary,8f,point(50))
        }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("−50 %");Text("0 %");Text("+50 %")}
}

@Composable
fun TaxHelp(tr:(String)->String,apply:(String)->Unit){
    val ctx=LocalContext.current
    Text(tr("КР · ст. 197. Общая ставка, не учитывает льготы и вид дохода. Проверь применимость перед использованием.|KG · Art. 197. General rate only. Check exemptions and type of income.|КР · 197-берене. Жалпы чен. Жеңилдиктерди жана кирешенин түрүн текшериңиз."))
    Row{
        TextButton(onClick={apply("10")}){Text("KG · 10 %")}
        TextButton(onClick={apply("0")}){Text("0 %")}
        TextButton(onClick={ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://cbd.minjust.gov.kg/112340/edition/57656/ru")))}){Text("2026-12-30 ↗")}
    }
}
