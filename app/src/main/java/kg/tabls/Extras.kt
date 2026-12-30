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
    val tax=index("tax","налог")
    val date=index("date","дата")
    val cur=index("currency","валюта")
    require(minOf(ticker,qty,purchase,sale,cur)>=0)
    return lines.drop(1).map{line->
        val cols=cells(line)
        require(cols.size==header.size)
        fun value(i:Int)=if(i==-1)"0" else cols[i].decimal().toPlainString()
        val half=value(fees).decimal().divide(BigDecimal("2")).stripTrailingZeros().toPlainString()
        val fields=listOf(value(qty),value(purchase),value(sale),"0","0","0",half,value(tax))
        require(fields[0].decimal().signum()>0 && fields[1].decimal().signum()>0)
        Entry(0,cols[ticker],cols[cur].uppercase(),fields,time=if(date==-1)System.currentTimeMillis()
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
    var show by remember{mutableStateOf(false)}
    TextButton(onClick={show=!show}){Text(tr("Сделки из CSV|Import trades from CSV|CSV соодалары"))}
    if(show){
        Text("symbol,quantity,buy,sell,currency,fees,tax,date")
        Text("NVDA,5,10,20,USD,2.40,0,2026-12-30")
        Text(tr("Одна закрытая сделка на строку. Суммы до комиссий. Общая комиссия делится поровну между покупкой и продажей.|One closed position per row. Gross amounts. Total fees split equally across buy and sell.|Ар сапка бир жабылган соода. Жалпы комиссия экиге бөлүнөт."))
        Button(onClick={picker.launch(arrayOf("*/*"))}){Text("CSV")}
    }
}

@Composable
fun TradeCharts(values:List<BigDecimal>,tax:BigDecimal,tr:(String)->String){
    var show by remember{mutableStateOf(false)}
    TextButton(onClick={show=!show}){Text(tr("Графики и расходы|Charts and costs|Графиктер жана чыгымдар"))}
    if(!show)return
    val c=MaterialTheme.colorScheme
    val fees=values.take(2)+tax
    val total=fees.reduce(BigDecimal::add)
    val palette=listOf(c.primary,c.tertiary,c.secondary)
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
                listOf("Покупка|Buy|Сатып алуу","Продажа|Sale|Сатуу","Налог|Tax|Салык").forEachIndexed{i,name->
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
