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

import kotlinx.coroutines.*

@Composable
fun CsvImport(tr:(String)->String,accept:(ImportPreview)->Unit){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var error by remember{mutableStateOf<String?>(null)}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)scope.launch{
            try{
                val preview=withContext(Dispatchers.IO){
                    requireNotNull(ctx.contentResolver.openInputStream(uri)).bufferedReader().use{reader->
                        val out=StringBuilder()
                        val b=CharArray(8192)
                        while(true){
                            val n=reader.read(b)
                            if(n<0)break
                            out.append(b,0,n)
                            if(out.length>8000000)throw CsvIssue(1,"Файл слишком большой|File too large|Файл өтө чоң")
                        }
                        previewCsv(out.toString())
                    }
                }
                if(preview.closed.isEmpty())error=tr("Нет закрытых сделок. Открытых лотов|No closed trades. Open lots|Жабылган соода жок. Ачык лоттор")+" · "+preview.openLots
                else accept(preview)
            }catch(e:CsvIssue){
                error=tr("Строка|Line|Сап")+" "+e.line+" · "+tr(e.reason)
            }catch(e:CancellationException){throw e}
            catch(e:Exception){error=tr("Не удалось прочитать CSV|Cannot read CSV|CSV окулган жок")}
        }
    }
    error?.let{message->AlertDialog(onDismissRequest={error=null},title={Text("CSV")},text={Text(message)},confirmButton={TextButton(onClick={error=null}){Text("OK")}})}
    var show by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(false)}
    TextButton(onClick={show=!show}){Text(tr("Сделки из CSV|Import trades from CSV|CSV соодалары"))}
    if(show){
        Text(tr("IBKR Flex CSV · закрытые длинные позиции FIFO, в порядке исполнения, комиссия в валюте сделки. Открытые остатки пропускаются.|IBKR Flex CSV · closed longs FIFO in execution order, same currency fees. Open lots skipped.|IBKR Flex CSV · жабылган FIFO соодалары, бир валютада."))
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
    val fees=(values.take(2)+tax+(values[2]-values[0]-values[1])).map{it.max(BigDecimal.ZERO)}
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
