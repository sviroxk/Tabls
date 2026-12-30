package kg.tabls

import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Offset
import android.widget.Toast
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.RoundingMode.HALF_UP
import java.text.DecimalFormat
import java.util.Locale

private val labels = listOf(R.string.qty, R.string.buy, R.string.sale, R.string.rate,
    R.string.minimum, R.string.unit, R.string.fixed, R.string.tax)
private val sample = arrayOf("5","10","20","0.40","1","0.04","0","0")

class MainActivity : ComponentActivity() {
    private external fun compute(values: Array<String>): String?

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        System.loadLibrary("tabls")
        enableEdgeToEdge()
        setContent {
            val config=getSharedPreferences("settings",0)
            var dark by rememberSaveable { mutableStateOf(config.getBoolean("dark",true)) }
            val colors = if (dark) darkColorScheme(background = Color.Black,
                surface = Color(0xFF151515), primary = Color(0xFFA6C69B))
            else lightColorScheme(background = Color(0xFFFAF9F6),
                surface = Color(0xFFEEEDE9), primary = Color(0xFF405E36))
            MaterialTheme(colorScheme = colors) {
                Calculator({ dark = !dark; config.edit().putBoolean("dark",dark).apply() }, ::compute)
            }
        }
    }
}

private fun initial(t:Int)=Entry(t,if(t==0)"NVDA" else "",if(t==8)"KGS" else "USD",
    if(t==0) sample.toList() else tools[t].initial)

@Composable
private fun Calculator(theme: () -> Unit, calculate: (Array<String>) -> String?) {
    val context=LocalContext.current
    val prefs=remember {context.getSharedPreferences("settings",0)}
    val vault=remember { Vault(context) }
    val saved=remember { runCatching { vault.read() } }
    var rows by remember { mutableStateOf(saved.getOrDefault(emptyList())) }
    var page by rememberSaveable { mutableStateOf(0) }
    var lang by rememberSaveable { mutableStateOf(prefs.getInt("lang",when(Locale.getDefault().language){"en"->1;"ky"->2;else->0})) }
    fun tr(s:String)=s.split('|').let{ parts -> parts.getOrElse(lang){parts[0]} }
    fun notice(msg:String){Toast.makeText(context,tr(msg),Toast.LENGTH_SHORT).show()}
    val error="Не удалось прочитать или сохранить данные|Cannot read or save data|Маалыматты сактоо же окуу мүмкүн эмес"
    var current by remember { mutableStateOf(rows.firstOrNull()?:initial(0)) }
    var edited by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var choose by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<List<Entry>?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val drafts=remember {mutableMapOf<Int,Entry>()}
    fun save(list:List<Entry>){
        if(saved.isFailure || list.size>500) {notice(error); return}
        runCatching { vault.write(list); rows=list }.onFailure{notice(error)}
    }
    fun open(e:Entry){
        drafts[current.type]=current
        current=e.copy(star=false)
        edited=false
        page=0
        expanded=false
        choose=false
    }
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {uri->
        if(uri!=null) runCatching {
            requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).use{ it.write(encode(rows).toByteArray()) }
            notice("Копия создана|Backup saved|Көчүрмө сакталды")
        }.onFailure { notice(error) }
    }
    val restore=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null) runCatching {
            val text=requireNotNull(context.contentResolver.openInputStream(uri)).bufferedReader().use {
                val buf=CharArray(8192)
                val out=StringBuilder()
                while(true){val n=it.read(buf);if(n<0)break;out.append(buf,0,n);require(out.length<=2000000)}
                out.toString()
            }
            pending=decode(text)
        }.onFailure { notice(error) }
    }
    fun replace(e:Entry){current=e;edited=true}
    val t=current.type
    val spec=tools[t]
    val f=current.fields
    val result=remember(current){
        runCatching {
            val numbers=f.map{it.decimal()}
            if(t!=0) listOf(spec.compute(numbers)) else {
                val args=numbers.map {it.toPlainString()}.toTypedArray()
                if(current.each) for(i in 1..2)args[i]=(numbers[0]*numbers[i]).stripTrailingZeros().toPlainString()
                val base=requireNotNull(calculate(args)).split(';').take(8).map {it.toBigDecimal()}
                adjustOrders(base,numbers,current.buyParts,current.sellParts)
            }
        }.getOrNull()
    }
    val amount=result?.get(if(t==0)5 else 0)
    val valid=amount!=null && current.currency.isNotEmpty()
    fun store(){
        if(valid && edited){
            val next=current.copy(time=System.currentTimeMillis())
            val others=rows.filterNot{it.copy(time=0,star=false)==next.copy(time=0,star=false) && !it.star}
            save(listOf(next)+others)
            edited=false
        }
    }
    LaunchedEffect(current,edited){if(edited && valid){delay(1500);store()}}
    val c=MaterialTheme.colorScheme
    var digits by remember {mutableStateOf(prefs.getInt("digits",2))}
    val fmt=remember(digits) {DecimalFormat("#,##0.00").apply{roundingMode=HALF_UP;maximumFractionDigits=digits;minimumFractionDigits=minOf(digits,2)}}
    fun number(n:BigDecimal?):String=when {
        n==null -> "—"
        n.abs()<BigDecimal("0.01") && n.signum()!=0 -> n.stripTrailingZeros().toPlainString()
        else -> fmt.format(n)
    }
    val cur=current.currency
    val output=number(amount)+" "+spec.unit.ifEmpty{cur}
    val accent=if((amount?.signum()?:0)<0)c.error else c.primary
    val tabs=listOf("Расчёт|Calculate|Эсеп","История|History|Тарых","★","Ещё|More|Дагы")
    val scroll=rememberScrollState()
    LaunchedEffect(page,t){scroll.scrollTo(0)}
    Surface(Modifier.fillMaxSize(),color=c.background) {
      Column(Modifier.safeDrawingPadding().imePadding()){
        Row(Modifier.fillMaxWidth().padding(horizontal=18.dp),verticalAlignment=Alignment.CenterVertically){
            Text("Tabls",Modifier.weight(1f),fontSize=25.sp)
            TextButton(onClick={lang=(lang+1)%3;prefs.edit().putInt("lang",lang).apply()}){Text(listOf("RU","EN","KY")[lang])}
            TextButton(onClick=theme){Text("◐",fontSize=24.sp)}
        }
        if(saved.isFailure)Text(tr(error),color=c.error)
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal=18.dp,vertical=10.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)){
          if(page==0){
            Text(tr(spec.name)+"  ▾",Modifier.fillMaxWidth().clickable{choose=true}.padding(vertical=8.dp),fontSize=24.sp)
            Text(tr(if(t==0)"Чистая прибыль|Net profit|Таза пайда" else spec.output),color=c.onSurfaceVariant)
            Text(output,fontSize=32.sp,lineHeight=38.sp,color=accent,modifier=Modifier.clickable{
                if(amount!=null)Toast.makeText(context,amount.stripTrailingZeros().toPlainString(),Toast.LENGTH_LONG).show()
            })
            if(!valid)Text(tr("Проверь значения|Check inputs|Маанилерди текшериңиз"),color=c.error)
            if(result!=null && t==0){
                Text(number(result[5].movePointRight(2).divide(result[3],2,HALF_UP))+" %",color=accent)
            }
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                OutlinedTextField(current.symbol,{if(it.matches(Regex("[A-Za-z0-9._/ -]{0,24}")))replace(current.copy(symbol=it))},
                    Modifier.weight(1.6f),singleLine=true,label={Text(tr("Тикер / метка|Ticker / label|Белги"))})
                OutlinedTextField(cur,{if(it.matches(Regex("[a-zA-Z]{0,8}")))replace(current.copy(currency=it.uppercase(Locale.ROOT)))},
                    Modifier.weight(1f),singleLine=true,label={Text(tr("Валюта|Currency|Валюта"))})
            }
            if(t==0)Row(verticalAlignment=Alignment.CenterVertically){
                Text(tr("Цена за единицу|Per unit|Бирдик баасы"),Modifier.weight(1f))
                Switch(current.each,{mode->
                    val values=f.toMutableList()
                    runCatching {
                        val q=f[0].decimal()
                        for(i in 1..2)values[i]=(if(mode)f[i].decimal().divide(q,30,HALF_UP) else f[i].decimal()*q)
                            .stripTrailingZeros().toPlainString().also{it.decimal()}
                        replace(current.copy(each=mode,fields=values))
                    }.onFailure {notice("Проверь количество и цены|Check quantity and prices|Санын жана баасын текшериңиз")}
                })
            }
            Surface(shape=MaterialTheme.shapes.large){
                Column(Modifier.padding(horizontal=14.dp)){
                    for(i in f.indices){
                        if(t==0 && i==3){
                            Row(Modifier.fillMaxWidth().clickable{expanded=!expanded}.padding(vertical=16.dp)){
                                Text(tr("Комиссии и налог|Fees and tax|Комиссия жана салык")+if(expanded)" −" else " +",Modifier.weight(1f),color=c.primary)
                                if(result!=null)Text(number(result[2]+f[7].decimal()))
                            }
                            if(!expanded)break
                        }
                        val label=if(t!=0)tr(spec.fields[i]) else tr(listOf("Количество|Quantity|Саны",
                            if(current.each)"Цена покупки|Buy price|Алуу баасы" else "Сумма покупки|Buy total|Сатып алуу суммасы",
                            if(current.each)"Цена продажи|Sell price|Сатуу баасы" else "Сумма продажи|Sale total|Сатуу суммасы",
                            "Комиссия %|Fee %|Комиссия %","Мин. за ордер|Minimum|Минимум","За единицу|Per unit|Бир даанага","Фикс. за ордер|Flat fee|Ордер үчүн","Налог суммой|Total tax|Жалпы салык")[i])
                        Row(Modifier.heightIn(min=54.dp),verticalAlignment=Alignment.CenterVertically){
                            Text(label,Modifier.weight(1.35f))
                            BasicTextField(f[i],{next->
                                if(next.matches(Regex("[0-9]{0,30}([.,][0-9]{0,30})?")))
                                    replace(current.copy(fields=f.toMutableList().also{it[i]=next}))
                            },Modifier.weight(1f).semantics{contentDescription=label}.padding(vertical=14.dp),
                                textStyle=MaterialTheme.typography.bodyLarge.copy(color=c.onSurface,textAlign=TextAlign.End),
                                singleLine=true,cursorBrush=SolidColor(c.primary),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                        }
                        HorizontalDivider(color=c.onSurface.copy(alpha=0.1f))
                    }
                }
            }
            if(t==0 && expanded){
                Text(tr("Несколько ордеров|Multiple orders|Бир нече ордер"),fontSize=19.sp)
                Text(tr("Введи суммы через ; кроме последней. Остаток рассчитается сам. Для одного ордера оставь пустым.|Enter order values separated by ; except the last one. Remainder is automatic. Leave empty for one order.|Акыркыдан башка суммаларды ; аркылуу жазыңыз. Калдык автоматтык эсептелет. Бир ордер үчүн бош калтырыңыз."),fontSize=14.sp)
                for(side in 0..1){
                    val parts=if(side==0)current.buyParts else current.sellParts
                    OutlinedTextField(parts,{p->
                        if(p.matches(Regex("[0-9.,; ]{0,512}")))
                            replace(if(side==0)current.copy(buyParts=p) else current.copy(sellParts=p))
                    },Modifier.fillMaxWidth(),label={Text(tr(if(side==0)"Покупка|Buy|Сатып алуу" else "Продажа|Sell|Сатуу"))})
                    if(result!=null){
                        val orders=orderValues(result[6+side],parts)
                        Text(orders.size.toString()+" ×   "+orders.joinToString(" + "){number(it)},fontSize=13.sp)
                    }
                }
                val rates=rows.filter{it.type==0}.distinctBy{it.fields.subList(3,7)}.take(5)
                if(rates.isNotEmpty()){
                    Text(tr("Недавние тарифы|Recent fees|Акыркы тарифтер"))
                    for(r in rates)TextButton(onClick={replace(current.copy(fields=f.take(3)+r.fields.subList(3,7)+f.last()))}){
                        Text(r.symbol+" · "+r.fields[3]+"%   min "+r.fields[4]+"   + "+r.fields[5]+" / 1   + "+r.fields[6])
                    }
                }
            }
            if(t==0 && result!=null){
                if(expanded){
                    Text(tr("Минимум применяется к проценту за каждый ордер. Плата за доли пропорциональна.|Per-order minimum on percentage, proportional unit fee.|Ар ордер үчүн минимум пайызга колдонулат, үлүш акысы пропорционалдуу."))
                    Text(tr("Комиссии покупки / продажи|Buy / sell fees|Алуу / сатуу акысы")+"   "+number(result[0])+" / "+number(result[1]))
                }
                Text(tr("Потрачено|Spent|Чыгым")+"   "+number(result[3])+" "+cur)
                Text(tr("К получению|Net proceeds|Ала турган сумма")+"   "+number(result[4])+" "+cur,fontSize=21.sp)
            }
            if(t==13 && result!=null){
                val base=f[0].decimal()
                val costs=f[3].decimal()
                val points=listOf(-50,-25,-10,0,10,25,50)
                for(p in points){
                    val diff=base*p.toBigDecimal().movePointLeft(2)-costs
                    Text("$p%     "+number(diff)+" "+cur,color=if(diff.signum()<0)c.error else c.primary)
                    LinearProgressIndicator(progress={kotlin.math.abs(p)/50f},modifier=Modifier.fillMaxWidth(),color=if(diff.signum()<0)c.error else c.primary)
                }
            }
            Row {
                TextButton(onClick={open(initial(t))}){Text(tr("Пример|Example|Мисал"))}
                TextButton(onClick={replace(current.copy(symbol="",buyParts="",sellParts="",fields=List(f.size){if(t==0 && it>=3)"0" else ""}))}){Text(tr("Очистить|Clear|Тазалоо"))}
                TextButton(enabled=valid,onClick={
                    val msg=tr(spec.name)+" "+current.symbol+"\n"+tr(spec.output)+" "+output
                    val send=android.content.Intent(android.content.Intent.ACTION_SEND).apply{type="text/plain";putExtra(android.content.Intent.EXTRA_TEXT,msg)}
                    context.startActivity(android.content.Intent.createChooser(send,null))
                }){Text(tr("Поделиться|Share|Бөлүшүү"))}
            }
          }else if(page==1 || page==2){
            Text(tr(if(page==1)"История|History|Тарых" else "Избранное|Favorites|Тандалган"),fontSize=22.sp)
            OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),label={Text(tr("Поиск|Search|Издөө"))})
            val matches=rows.filter{(page==1 || it.star) && (it.symbol+" "+tr(tools[it.type].name)+" "+it.currency+" "+DateFormat.getDateInstance().format(Date(it.time))).contains(query,true)}
            if(matches.isEmpty())Text(tr("Пока нет записей|No records|Жазуулар жок"))
            for(e in matches){
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable {open(e)}){
                        Text(tr(tools[e.type].name)+" · "+e.symbol)
                        Text(DateFormat.getDateTimeInstance(3,3).format(Date(e.time))+" "+e.currency,fontSize=12.sp)
                        Text(e.fields.take(3).joinToString(" / "),color=c.onSurfaceVariant)
                    }
                    TextButton(onClick={save(rows.map{if(it==e)it.copy(star=!e.star) else it})}){Text(if(e.star)"★" else "☆",fontSize=22.sp)}
                    TextButton(onClick={save(rows-e)}){Text("×",fontSize=22.sp)}
                }
                HorizontalDivider()
            }
          }else{
            Text(tr("Знаков после запятой|Decimal places|Үтүрдөн кийинки сандар")+" · "+digits)
            Slider(digits.toFloat(),{digits=it.toInt()},valueRange=0f..30f,steps=29,onValueChangeFinished={prefs.edit().putInt("digits",digits).apply()})
            Text(tr("Данные на устройстве|Local storage|Жергиликтүү маалымат"),fontSize=22.sp)
            Text(tr("После паузы расчёт сохраняется в историю. Лимит 500 записей. Перед удалением приложения сохрани копию. JSON не зашифрован.|History saves after a pause. Limit 500 records. Export before uninstalling. JSON is unencrypted.|Тарых тыныгуудан кийин сакталат. Чек 500 жазуу. Өчүрүүдөн мурун көчүрмө алыңыз. JSON шифрленбейт."))
            Button(onClick={export.launch("Tabls.json")}){Text(tr("Сохранить JSON|Export JSON|JSON сактоо"))}
            OutlinedButton(onClick={restore.launch(arrayOf("*/*"))}){Text(tr("Восстановить|Restore|Калыбына келтирүү"))}
            TextButton(onClick={deleting=true}){Text(tr("Удалить историю|Clear history|Тарыхты тазалоо"),color=c.error)}
        }}
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
            tabs.forEachIndexed{i,s->TextButton(onClick={store();page=i;query=""}){Text(tr(s),color=if(i==page)c.primary else c.onSurfaceVariant)}}
        }
      }
    }
    if(choose)AlertDialog(onDismissRequest={choose=false},confirmButton={},text={
        Column(Modifier.verticalScroll(rememberScrollState())){
            tools.forEachIndexed{i,v->Text(tr(v.name),Modifier.fillMaxWidth().clickable{store();open(drafts[i]?:initial(i))}.padding(vertical=13.dp),color=if(i==t)c.primary else c.onSurface)}
        }
    })
    if(pending!=null || deleting)AlertDialog(onDismissRequest={pending=null;deleting=false},
        title={Text(if(deleting)tr("Удалить все записи?|Delete all records?|Баарын өчүрөсүзбү?") else tr("Добавить записи из копии?|Merge backup?|Көчүрмөнү кошосузбу?"))},
        confirmButton={TextButton(onClick={
            save(if(deleting)emptyList() else (pending.orEmpty()+rows).distinct().sortedByDescending{it.time})
            pending=null;deleting=false
        }){Text("OK")}},dismissButton={TextButton(onClick={pending=null;deleting=false}){Text(tr("Отмена|Cancel|Жокко чыгаруу"))}})
}
