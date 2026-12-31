package kg.tabls
import kotlinx.coroutines.launch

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
import androidx.compose.ui.focus.onFocusChanged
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


private val sample = arrayOf("5","10","20","0.40","1","0.04","0","0")

class MainActivity : ComponentActivity() {
    var lastTouch=android.os.SystemClock.elapsedRealtime()
    override fun onUserInteraction(){
        lastTouch=android.os.SystemClock.elapsedRealtime()
        super.onUserInteraction()
    }
    private external fun compute(values: Array<String>): String?

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        System.loadLibrary("tabls")
        enableEdgeToEdge()
        setContent {
            PrivateApp {theme,settings-> Calculator(theme,::compute,settings) }
        }
    }
}

private fun initial(t:Int)=Entry(t,when(t){0->"NVDA";8->"USD";else->""},if(t==8)"KGS" else "USD",
    if(t==0) sample.toList() else tools[t].initial).let{example->
        if(example.isTarget)example.investorExample() else example
    }

@Composable
private fun Calculator(theme: () -> Unit, calculate: (Array<String>) -> String?,settings:@Composable ((String)->String)->Unit) {
    val context=LocalContext.current
    val prefs=remember {context.getSharedPreferences("settings",0)}
    val online=connected()
    val feedPrefs=remember{context.getSharedPreferences("feedSettings",0)}
    var setup by rememberSaveable{mutableStateOf(!feedPrefs.getBoolean("introduced",false) && !feedPrefs.contains("Finnhub") && !feedPrefs.contains("Twelve Data"))}
    var revision by remember{mutableIntStateOf(0)}
    val directory=catalog(online)
    val vault=remember { Vault(context) }
    val saved=remember { runCatching { vault.read() } }
    var rows by remember { mutableStateOf(saved.getOrDefault(emptyList())) }
    var page by rememberSaveable { mutableStateOf(0) }
    var lang by rememberSaveable { mutableStateOf(prefs.getInt("lang",when(Locale.getDefault().language){"en"->1;"ky"->2;else->0})) }
    fun tr(s:String)=s.split('|').let{ parts -> parts.getOrElse(lang){parts[0]} }
    if(setup)FeedSetup(::tr){setup=false;revision++}
    fun notice(msg:String){Toast.makeText(context,tr(msg),Toast.LENGTH_SHORT).show()}
    val error="Не удалось прочитать или сохранить данные|Cannot read or save data|Маалыматты сактоо же окуу мүмкүн эмес"
    val draft=remember{androidx.compose.runtime.saveable.Saver<Entry,String>(save={vault.seal(encode(listOf(it)))},restore={runCatching{decode(vault.unseal(it)).single()}.getOrNull()})}
    var current by rememberSaveable(stateSaver=draft){mutableStateOf(rows.firstOrNull()?:initial(0))}
    var edited by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var choose by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var privacy by remember {mutableStateOf(false)}
    var csvSummary by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<List<Entry>?>(null) }
    val plans=remember{context.getSharedPreferences("plans",0)}
    var importedPlans by remember { mutableStateOf<String?>(null) }
    var toDelete by remember{mutableStateOf<Entry?>(null)}
    var deleting by remember { mutableStateOf(false) }
    val drafts=remember {mutableMapOf<Int,Entry>()}
    fun save(list:List<Entry>):Boolean{
        if(saved.isFailure) {notice(error); return false}
        return runCatching { vault.write(list); rows=list }.onFailure{notice(error)}.isSuccess
    }
    var original by remember{mutableStateOf<Entry?>(null)}
    fun open(e:Entry,editing:Boolean=false){
        original=if(editing)e else null
        drafts[current.type]=current
        current=if(editing)e else e.copy(star=false)
        edited=false
        page=0
        expanded=false
        choose=false
    }
    val (export,restore)=BackupPanel(rows,plans.getString("saved","[]")?:"[]",::tr){entries,merged->
        importedPlans=merged
        csvSummary=null
        pending=entries
    }
    fun replace(e:Entry){current=e;edited=true}
    val t=current.type
    val spec=tools[t]
    val f=current.fields
    fun fieldLabel(i:Int)=if(t!=0)tr(spec.fields[i]) else tr(listOf("Количество|Quantity|Саны",
                            if(current.each)"Цена покупки|Buy price|Алуу баасы" else "Сумма покупки|Buy total|Сатып алуу суммасы",
                            if(current.saleEach)"Цена продажи|Sell price|Сатуу баасы" else "Сумма продажи|Sale total|Сатуу суммасы",
                            "Комиссия %|Fee %|Комиссия %","Мин. за ордер|Minimum|Минимум","За единицу|Per unit|Бир даанага","Фикс. за ордер|Flat fee|Ордер үчүн","Налог суммой|Total tax|Жалпы салык")[i])
    fun evaluate(current:Entry):List<BigDecimal>?{
        val t=current.type
        val spec=tools[t]
        val f=current.fields
        return runCatching {
            val numbers=f.mapIndexed{i,x->if(current.saleOnly && i==1)BigDecimal.ZERO else x.decimal()}
            if(t!=0) listOf(toolResult(current,numbers)) else {
                val args=numbers.map {it.toPlainString()}.toTypedArray()
                for(i in 1..2)if(if(i==1)current.each else current.saleEach)args[i]=(if(i==1 && current.saleOnly)BigDecimal.ZERO else current.gross(i)).stripTrailingZeros().toPlainString()
                val base=if(current.saleOnly)List(8){if(it==7)args[2].toBigDecimal() else BigDecimal.ZERO} else requireNotNull(calculate(args)).split(';').take(8).map {it.toBigDecimal()}
                tradeResult(current,base,numbers)
            }
        }.getOrNull()
    }
    val result=remember(current){evaluate(current)}
    val amount=result?.get(current.resultIndex)
    val outcome=if(current.kind==CalculatorKind.SCENARIOS)"Сначала рост, затем падение|Rise then fall|Өсүү, андан соң төмөндөө" else if(current.saleOnly)"К получению от продажи|Net sale proceeds|Сатуудан түшөт" else if(t==0)"Чистая прибыль|Net profit|Таза пайда" else spec.output
    val valid=amount!=null && current.currency.isNotEmpty()
    fun store(){
        if(valid && edited){
            val next=current.copy(time=System.currentTimeMillis())
            val others=rows.filterNot{it==original}
            if(save(listOf(next)+others)){original=next;edited=false}
        }
    }
    LaunchedEffect(current,edited){if(edited && valid){delay(1500);store()}}
    androidx.activity.compose.BackHandler(enabled=page!=0 || privacy || expanded){
        when {
            privacy -> privacy=false
            page!=0 -> {page=0;query=""}
            else -> expanded=false
        }
    }
    val c=MaterialTheme.colorScheme
    val digitKey=if(t==0 && current.asset==3)"cryptoDigits" else "digits"
    var digits by remember(digitKey){mutableStateOf(prefs.getInt(digitKey,if(digitKey=="digits")2 else 8))}
    val modeNames=listOf("Ближайшее|Nearest|Жакын","К нулю|To zero|Нөлгө","Вверх|Ceiling|Жогору","Вниз|Floor|Төмөн")
    var mode by remember{mutableIntStateOf(prefs.getInt("rounding",0))}
    val rounding=listOf(HALF_UP,java.math.RoundingMode.DOWN,java.math.RoundingMode.CEILING,java.math.RoundingMode.FLOOR)[mode]
    val fmt=remember(digits,mode,lang) {DecimalFormat("#,##0.00",java.text.DecimalFormatSymbols.getInstance(Locale.forLanguageTag(listOf("ru","en","ky")[lang]))).apply{roundingMode=rounding;maximumFractionDigits=digits;minimumFractionDigits=minOf(digits,2)}}
    fun number(n:BigDecimal?):String=when {
        n==null -> "—"
        n.abs()<BigDecimal("0.01") && n.signum()!=0 -> n.stripTrailingZeros().toPlainString()
        else -> fmt.format(n)
    }
    val cur=current.currency
    val output=number(if(current.isTarget)amount?.setScale(digits,java.math.RoundingMode.CEILING) else amount)+" "+spec.unit.ifEmpty{cur}
    val accent=if((amount?.signum()?:0)<0)c.error else c.primary
    var quick by remember{mutableStateOf(false)}
    val jump=rememberCoroutineScope()
    val scroll=rememberScrollState()
    LaunchedEffect(page,t){scroll.scrollTo(0)}
    Surface(Modifier.fillMaxSize(),color=c.background) {
      Column(Modifier.safeDrawingPadding().imePadding()){
        Row(Modifier.fillMaxWidth().padding(horizontal=18.dp),verticalAlignment=Alignment.CenterVertically){
            Text("Tabls",Modifier.weight(1f),fontSize=25.sp)
            IconButton(onClick={if(privacy)privacy=false else quick=true},modifier=Modifier.semantics{contentDescription=tr("Быстрое меню|Quick menu|Меню")}){Text(if(privacy)"○" else "•••",fontSize=21.sp)}
            TextButton(onClick={lang=(lang+1)%3;prefs.edit().putInt("lang",lang).apply()}){Text(listOf("RU","EN","KY")[lang])}
            TextButton(onClick=theme){Text("◐",fontSize=24.sp)}
        }
        if(!privacy && page==0 && scroll.value>with(androidx.compose.ui.platform.LocalDensity.current){186.dp.roundToPx()}){
            Surface(onClick={jump.launch{scroll.animateScrollTo(0)}},color=c.surface,modifier=Modifier.fillMaxWidth()){
                Row(Modifier.padding(horizontal=18.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
                    Text(tr(outcome),Modifier.weight(1f),style=MaterialTheme.typography.labelLarge)
                    Text(output+"  ↑",Modifier.weight(1f),color=accent,textAlign=TextAlign.End)
                }
            }
        }
        if(!privacy)AutomaticUpdate(::tr)
        if(saved.isFailure)Text(tr(error),color=c.error)
        if(privacy){
            Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){Text("•••")}
        }else Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal=18.dp,vertical=10.dp),
            verticalArrangement=Arrangement.spacedBy(if(page==0 && t==0)7.dp else 12.dp)){
          if(page==0){
            var instrumentOpen by remember(t){mutableStateOf(t==8)}
            val pair=listOf(current.symbol,cur).filter{it.isNotBlank()}.joinToString(" · ").ifBlank{tr("Выбрать|Select|Тандоо")}
            if(t==0){
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Box(Modifier.weight(1f)){SelectLine(tr(spec.name),tr("Калькулятор|Calculator|Калькулятор")){choose=true}}
                    Box(Modifier.weight(1.25f)){SelectLine(pair,tr("Актив и валюта|Asset and currency|Актив жана валюта"),instrumentOpen){instrumentOpen=!instrumentOpen}}
                }
            }else SelectLine(tr(spec.name),tr("Калькулятор|Calculator|Калькулятор")){choose=true}
            Surface(shape=MaterialTheme.shapes.large,color=c.surface){
            Column(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=9.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(tr(outcome),Modifier.weight(1f),color=c.onSurfaceVariant)
                Text(tr("Авторасчёт|Auto calculation|Автоэсеп"),style=MaterialTheme.typography.labelMedium,color=c.primary)
            }
            Row(verticalAlignment=Alignment.CenterVertically){
            Text(output,fontSize=28.sp,lineHeight=34.sp,fontWeight=androidx.compose.ui.text.font.FontWeight.Bold,color=accent,modifier=Modifier.weight(1f).clickable{
                if(amount!=null)Toast.makeText(context,amount.stripTrailingZeros().toPlainString(),Toast.LENGTH_LONG).show()
            })
            if(result!=null && t==0 && !current.saleOnly){
                Text(number(result[5].movePointRight(2).divide(result[3],2,HALF_UP))+" %",color=accent)
            }

            }
            if(current.isTarget && amount!=null){
                val target=current.targetPrice()
                val rounded=target.minimumPrice(digits)
                Text(tr("Комиссия за покупку / продажу|Buy / sell fees|Алуу / сатуу акысы")+" · "+
                    (if(current.buyFeeIncluded)tr("учтена|included|кошулган") else number(target.purchaseFee))+
                    " / "+number(target.saleFee(rounded)))
            }
            if(t==13 && result!=null){
                val examples=current.scenarios()
                Text(tr("Только рост|Rise only|Өсүү гана")+"   "+number(examples.up)+" "+cur,color=c.primary)
                Text(tr("Только падение|Fall only|Төмөндөө гана")+"   "+number(examples.down)+" "+cur,color=c.error)
            }
            if(!valid)Text(tr(when{
                t==0 && f[0].toBigDecimalOrNull()?.signum()!=1 && f[0].replace(',','.').toBigDecimalOrNull()?.signum()!=1->"Введи количество больше нуля|Enter a positive quantity|Нөлдөн чоң сан жазыңыз"
                t==0 && f[2].isBlank()->"Введи сумму или цену продажи|Enter a sale price or total|Сатуу баасын жазыңыз"
                cur.isBlank()->"Выбери валюту|Select a currency|Валютаны тандаңыз"
                else->"Проверь значения и расходы|Check values and costs|Маанилерди жана чыгымдарды текшериңиз"
            }),color=c.error)
            }}
            var taxOpen by remember(t){mutableStateOf(false)}
            var feesOpen by remember(t){mutableStateOf(false)}
            var details by remember(t){mutableStateOf(false)}
            if(t!=0)SelectLine(pair,
                tr(if(t==8)"Валютная пара|Currency pair|Валюта жуптары" else "Актив и валюта|Asset and currency|Актив жана валюта"),instrumentOpen){instrumentOpen=!instrumentOpen}
            if(instrumentOpen)Panel{Instruments(current,directory,lang,::tr,::replace)}
            if(original!=null && instrumentOpen)TextButton(onClick={original=null;current=current.copy(star=false);edited=true}){Text(tr("Редактирование · создать копию|Editing · make a copy|Түзөтүү · көчүрүү"))}
            if(t==0 || t==8)key(revision){Market(current,online,::tr){value->replace(current.copy(fields=f.toMutableList().also{it[if(t==0)2 else 1]=value}))}}
            if(t==0 && current.saleOnly)Text(tr("Покупку можно пропустить — тогда увидишь, сколько получишь от продажи.|Skip purchase to see proceeds only.|Сатып алууну өткөрүп жиберсеңиз, сатуудан түшкөн акчаны көрөсүз."),style=MaterialTheme.typography.bodySmall,color=c.onSurfaceVariant)
            Surface(shape=MaterialTheme.shapes.large){
                Column(Modifier.padding(horizontal=14.dp)){
                    for(i in f.indices){
                        if(t==0 && i<3){
                            DealField(current,i,::tr,::replace){notice("Сначала введи количество|Enter quantity first|Алгач санын жазыңыз")}
                            continue
                        }
                        if(t==0 && i==3){
                            val feeValue=result?.let{number(it[0]+it[1])+" "+cur}.orEmpty()
                            SelectLine(tr("Комиссии|Fees|Комиссиялар")+"  "+feeValue,
                                current.tariff.name.ifBlank{tr("Тариф и ордера|Fees and orders|Тариф жана ордерлер")},feesOpen){feesOpen=!feesOpen}
                            if(feesOpen){
                            TariffPanel(current,::tr,::replace)
                            OrderCounts(current,::tr,::replace)
                            }
                        }
                        if(t==0 && i in 3..6 && !feesOpen)continue
                        if(t==0 && i==7){
                            SelectLine(tr("Налоги|Taxes|Салыктар")+"  "+result?.let{number(it[8])+" "+cur}.orEmpty(),opened=taxOpen){taxOpen=!taxOpen}
                            if(!taxOpen)continue
                        }
                        val label=fieldLabel(i)
                        Row(Modifier.heightIn(min=62.dp),verticalAlignment=Alignment.CenterVertically){
                            Text(label,Modifier.weight(1.35f))
                            var focused by remember{mutableStateOf(false)}
                            BasicTextField(if(focused)f[i] else compactAmount(f[i]),{next->
                                if(next.matches(Regex("[0-9]{0,30}([.,][0-9]{0,30})?")))
                                    replace(current.copy(fields=f.toMutableList().also{it[i]=next}))
                            },Modifier.weight(1f).onFocusChanged{focused=it.isFocused}.semantics{contentDescription=label}.padding(vertical=14.dp),
                                textStyle=MaterialTheme.typography.bodyLarge.copy(color=c.onSurface,textAlign=TextAlign.End),
                                singleLine=true,cursorBrush=SolidColor(c.primary),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                        }
                        HorizontalDivider(color=c.onSurface.copy(alpha=0.1f))
                    }
                }
            }
            if(t==0){
                if(taxOpen)SaleTaxes(current,::tr,::replace)
                SelectLine(tr("Другие расходы и ордера|Other costs and orders|Башка чыгымдар"),opened=expanded){expanded=!expanded}
            }else ExtraFees(current,::tr,::replace)
            if(t==0 && expanded){
                var more by remember{mutableIntStateOf(0)}
                SelectLine(tr("Дивиденды, конвертация и налоги|Dividends, FX and taxes|Дивиденддер, курс жана салыктар"),opened=more==1){more=if(more==1)0 else 1}
                if(more==1){
                var taxMenu by remember{mutableStateOf(false)}
                if(!current.saleOnly)TextButton(onClick={taxMenu=!taxMenu}){Text(tr("Примеры налоговых ставок ▾|Tax scenarios ▾|Салык мисалдары ▾"))}
                if(taxMenu && !current.saleOnly){
                    fun setRate(i:Int,rate:String){replace(current.copy(flow=current.flow.toMutableList().also{it[i]=rate}))}
                    TaxHelp(::tr){setRate(5,it)}
                    Text(tr("Примеры для одной ставки. Льготы, пороги и резидентство проверь по источнику.|Single-rate examples. Check exemptions, thresholds and residency.|Жеңилдиктерди, чектерди жана резиденттикти текшериңиз."))
                    val doc=remember{context.catalogue()}
                    val taxes=doc.optJSONArray("taxes")
                    if(taxes!=null)for(n in 0 until taxes.length()){
                        val j=taxes.getJSONObject(n)
                        TextButton(onClick={context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(j.getString("source"))))}){Text(j.getString("name")+" · "+doc.getString("checked")+" ↗")}
                        val rates=j.getJSONArray("rates")
                        Row{for(k in 0 until rates.length())TextButton(onClick={setRate(j.getInt("target"),rates.getString(k))}){Text(rates.getString(k)+" %")}}
                    }
                }
                for(i in flowLabels.indices){
                    if(current.saleOnly && i in listOf(2,5))continue
                    OutlinedTextField(current.flow[i],{value->
                        if(value.matches(Regex("[0-9]{0,30}([.,][0-9]{0,30})?")))replace(current.copy(flow=current.flow.toMutableList().also{it[i]=value}))
                    },Modifier.fillMaxWidth(),singleLine=true,label={Text(tr(flowLabels[i]))},placeholder={Text("0")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                }
                if(!current.saleOnly){
                    Text(tr("Уменьшать базу налога на прибыль на выбранные расходы, если это допустимо. Сами расходы вычитаются только один раз.|Select legally deductible costs. Costs are charged once.|Уруксат берилген чыгымдарды гана тандаңыз."))
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Checkbox(current.deductWithdrawal,{replace(current.copy(deductWithdrawal=it))})
                        Text(tr("Вывод и прочие расходы|Withdrawal and other costs|Чыгаруу чыгымы"))
                    }
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Checkbox(current.deductSaleTax,{replace(current.copy(deductSaleTax=it))})
                        Text(tr("Налоги с продажи|Sale taxes|Сатуу салыгы"))
                    }
                }
                if(!current.saleOnly)Text(tr("Укажи налог на прибыль суммой или процентом. База — положительная прибыль после комиссий, конвертации и выбранных вычетов. Дивиденды укажи за проданную часть.|Use either a fixed tax or a rate on positive gains after fees, FX and selected deductions. Enter dividends for sold units.|Салыкты сумма же пайыз менен жазыңыз. Сатылган бөлүктүн дивиденддерин киргизиңиз."))
                }
                SelectLine(tr("Частичная продажа и даты|Partial sale and dates|Жарым-жартылай сатуу жана күндөр"),opened=more==2){more=if(more==2)0 else 2}
                if(more==2){
                OutlinedTextField(current.soldQty,{value->
                    if(value.matches(Regex("[0-9]{0,30}([.,][0-9]{0,30})?")))replace(current.copy(soldQty=value))
                },Modifier.fillMaxWidth(),label={Text(tr("Продано (пусто = всё)|Sold units (blank = all)|Сатылганы (бош = баары)"))})
                if(current.soldQty.isNotBlank())Text(tr("Себестоимость и комиссия покупки распределены пропорционально.|Purchase cost and fee prorated.|Чыгым жана комиссия үлүшкө жараша бөлүнөт."))
                Row{
                    for(side in 0..1)TextButton(modifier=Modifier.weight(1f),onClick={
                        val now=java.time.LocalDate.now()
                        android.app.DatePickerDialog(context,{_,year,month,day->
                            val d=java.time.LocalDate.of(year,month+1,day).toString()
                            val next=if(side==0)current.copy(bought=d) else current.copy(sold=d)
                            if(next.sold.isNotEmpty() && next.bought>next.sold)notice("Проверь даты|Check dates|Күндөрдү текшериңиз") else replace(next)
                        },now.year,now.monthValue-1,now.dayOfMonth).show()
                    }){Text(if(side==0)current.bought.ifEmpty{tr("Дата покупки|Buy date|Сатып алуу күнү")} else current.sold.ifEmpty{tr("Дата продажи|Sale date|Сатуу күнү")})}
                }
                }
                SelectLine(tr("Разные суммы ордеров|Unequal orders|Ар башка ордерлер"),opened=more==3){more=if(more==3)0 else 3}
                if(more==3){
                Text(tr("Введи суммы через ; кроме последней. Остаток рассчитается сам. Для одного ордера оставь пустым.|Enter order values separated by ; except the last one. Remainder is automatic. Leave empty for one order.|Акыркыдан башка суммаларды ; аркылуу жазыңыз. Калдык автоматтык эсептелет. Бир ордер үчүн бош калтырыңыз."),fontSize=14.sp)
                for(side in 0..1){
                    if(side==0 && current.saleOnly)continue
                    val parts=if(side==0)current.buyParts else current.sellParts
                    OutlinedTextField(parts,{p->
                        if(p.matches(Regex("[0-9.,; ]{0,512}")))
                            replace(if(side==0)current.copy(buyParts=p) else current.copy(sellParts=p))
                    },Modifier.fillMaxWidth(),label={Text(tr(if(side==0)"Покупка|Buy|Сатып алуу" else "Продажа|Sell|Сатуу"))})
                    if(parts.isNotBlank() && current.tariff!=Tariff()){
                        OutlinedTextField(if(side==0)current.buyUnits else current.sellUnits,{s->
                            if(s.matches(Regex("[0-9.,; ]{0,512}")))replace(if(side==0)current.copy(buyUnits=s) else current.copy(sellUnits=s))
                        },Modifier.fillMaxWidth(),label={Text(tr("Количество по ордерам кроме последнего|Quantities except last|Акыркысынан башка сандар"))})
                    }
                    if(result!=null){
                        val orders=orderValues(if(side==0)f[1].decimal()*(if(current.each)f[0].decimal() else BigDecimal.ONE) else result[7],parts)
                        Text(orders.size.toString()+" ×   "+orders.joinToString(" + "){number(it)},fontSize=13.sp)
                    }
                }
                val rates=rows.filter{it.type==0 && it.tariff==Tariff()}.distinctBy{it.fields.subList(3,7)}.take(5)
                if(rates.isNotEmpty() && current.tariff==Tariff()){
                    Text(tr("Недавние тарифы|Recent fees|Акыркы тарифтер"))
                    for(r in rates)TextButton(onClick={replace(current.copy(fields=f.take(3)+r.fields.subList(3,7)+f.last()))}){
                        Text(r.symbol+" · "+r.fields[3]+"%   min "+r.fields[4]+"   + "+r.fields[5]+" / 1   + "+r.fields[6])
                    }
                }
            }
            }
            if(t==0){
                if(result!=null)SelectLine(tr("Как получился итог|Result breakdown|Жыйынтык кантип эсептелди"),opened=details){details=!details}
                if(details && result!=null)Panel{
                    if(current.buyCredit.decimal().signum()>0 || current.sellCredit.decimal().signum()>0)
                        Text(tr("Возврат включён со знаком минус|Rebates reduce fees|Кайтарым акыдан кемитилди"))
                    if(!current.saleOnly)Text(tr("Комиссия покупки|Buy fee|Алуу акысы")+"   "+number(result[0])+" "+cur)
                    Text(tr("Комиссия продажи|Sell fee|Сатуу акысы")+"   "+number(result[1])+" "+cur)
                    Text(tr("Комиссии брокера всего|Total broker fees|Жалпы комиссия")+"   "+number(result[0]+result[1])+" "+cur,color=c.primary)
                    if(result[9].signum()>0){
                        Text(tr("Дивиденды после налога отдельно|Net dividends, separate|Таза дивиденддер өзүнчө")+"   "+number(result[9]-result[12])+" "+cur)
                        Text(tr("Налог на дивиденды|Dividend tax|Дивиденд салыгы")+"   "+number(result[12])+" "+cur)
                    }
                    Text(tr("Налоги всего|Total taxes|Жалпы салык")+"   "+number(result[8])+" "+cur)
                    if(current.saleOnly)Text(tr("Покупка неизвестна. Прибыль и налог на прибыль не рассчитаны.|No cost basis. Gain and gain tax unavailable.|Алуу баасы жок. Пайда жана пайда салыгы эсептелген жок."))
                }
            }
            if(details && t==0 && result!=null && !current.saleOnly){
                run{
                    if(current.tariff==Tariff())Text(tr("Минимум применяется к проценту за каждый ордер. Плата за доли пропорциональна.|Per-order minimum on percentage, proportional unit fee.|Ар ордер үчүн минимум пайызга колдонулат, үлүш акысы пропорционалдуу."))
                    Text(tr("Комиссии покупки / продажи|Buy / sell fees|Алуу / сатуу акысы")+"   "+number(result[0])+" / "+number(result[1]))
                }
                run{
                    Text(tr("Продажа + дивиденды − покупка − расходы − налоги|Sale + dividends − purchase − costs − taxes|Сатуу + дивиденд − сатып алуу − чыгым − салык"))
                    Text(number(result[7])+" + "+number(result[9])+" − "+number(result[6])+" − "+number(result[2])+" − "+number(result[8])+" = "+number(result[5]))
                }
                val soldCount=current.soldQty.ifEmpty{f[0]}.decimal()
                Summary(result,soldCount,cur,::number,::tr)
            }
            if(details && t==0 && result!=null && !current.saleOnly)TradeCharts(result,result[8],::tr)
            if(t==14 || t==2)TaxHelp(::tr){rate->replace(current.copy(fields=f.toMutableList().also{it[if(t==14)2 else 3]=rate}))}
            if(t==13 && result!=null)SelectLine(tr("Таблица сценариев|Scenario table|Сценарийлер"),opened=details){details=!details}
            if(t==13 && result!=null && details){
                val base=f[0].decimal()
                val costs=f[3].decimal()+current.flow[0].ifBlank{"0"}.decimal()
                val points=listOf(-50,-25,-10,0,10,25,50)
                for(p in points){
                    val diff=base*p.toBigDecimal().movePointLeft(2)-costs-base*current.flow[1].ifBlank{"0"}.decimal().movePointLeft(2)-base*(BigDecimal.ONE+p.toBigDecimal().movePointLeft(2))*current.flow[2].ifBlank{"0"}.decimal().movePointLeft(2)
                    Text("$p%     "+number(diff)+" "+cur,color=if(diff.signum()<0)c.error else c.primary)
                    LinearProgressIndicator(progress={kotlin.math.abs(p)/50f},modifier=Modifier.fillMaxWidth(),color=if(diff.signum()<0)c.error else c.primary)
                }
            }
            Row {
                TextButton(onClick={open(initial(t))}){Text(tr("Пример|Example|Мисал"))}
                TextButton(onClick={original=null;replace(current.copy(star=false,symbol="",deductWithdrawal=false,deductSaleTax=false,buyN="1",sellN="1",buyFeeIncluded=false,buyCredit="0",sellCredit="0",saleTaxes=List(3){""},flow=List(6){""},buyParts="",sellParts="",buyUnits="",sellUnits="",soldQty="",bought="",sold="",tariff=Tariff(),fields=List(f.size){if(t==0 && it>=3)"0" else ""}))}){Text(tr("Очистить|Clear|Тазалоо"))}
                TextButton(enabled=valid,onClick={
                    val msg=tr(spec.name)+" "+current.symbol+"\n"+tr(outcome)+" "+output
                    val send=android.content.Intent(android.content.Intent.ACTION_SEND).apply{type="text/plain";putExtra(android.content.Intent.EXTRA_TEXT,msg)}
                    context.startActivity(android.content.Intent.createChooser(send,null))
                }){Text(tr("Поделиться|Share|Бөлүшүү"))}
            }
            if(result!=null && valid)Reports(buildList {
                add("Tabls" to tr(spec.name))
                add(tr("Инструмент|Instrument|Актив") to current.symbol)
                add(tr("Валюта|Currency|Валюта") to cur)
                f.forEachIndexed{i,x->add(fieldLabel(i) to x.replace(',','.'))}
                if(t==0){
                    add(tr("Число ордеров покупки / продажи|Buy / sell order counts|Ордер саны") to orderSummary(current))
                    add(tr("Дата покупки|Buy date|Сатып алуу күнү") to current.bought)
                    add(tr("Дата продажи|Sale date|Сатуу күнү") to current.sold)
                    add(tr("Продано|Sold|Сатылды") to current.soldQty.ifEmpty{f[0]})
                    if(!current.saleOnly)add(tr("Ордера покупки|Buy orders|Сатып алуу") to orderValues(f[1].decimal()*(if(current.each)f[0].decimal() else BigDecimal.ONE),current.buyParts).joinToString("; "){it.toPlainString()})
                    add(tr("Ордера продажи|Sell orders|Сатуу") to orderValues(result[7],current.sellParts).joinToString("; "){it.toPlainString()})
                    saleTaxLabels.forEachIndexed{i,label->add(tr(label) to current.saleTaxes[i].ifEmpty{"0"})}
                    flowLabels.forEachIndexed{i,label->add(tr(label) to current.flow[i].ifEmpty{"0"})}
                    add(tr("Налог на прибыль, расчёт|Calculated gain tax|Пайда салыгы") to result[13].toPlainString())
                    add(tr("Налог на дивиденды|Dividend tax|Дивиденд салыгы") to result[12].toPlainString())
                    add(tr("Налог с продажи|Sale tax|Сатуу салыгы") to result[14].toPlainString())
                    add(tr("Все налоги|Total taxes|Бардык салыктар") to result[8].toPlainString())
                    add(tr("Все расходы без налогов|Costs before taxes|Салыксыз чыгымдар") to result[2].toPlainString())
                    add(tr("К получению|Net proceeds|Ала турган сумма") to result[4].toPlainString())
                }
                if(current.isTarget){
                    add(tr("Ордеры покупки / продажи|Buy / sell orders|Ордер саны") to orderSummary(current))
                    add(tr("Покупка уже с комиссией|Buy fee included|Акы кошулган") to current.buyFeeIncluded.toString())
                }
                if(t!=0)extraLabels(t).forEachIndexed{i,n->add(tr(n) to current.flow[i].ifBlank{"0"})}
                if(current.kind==CalculatorKind.SCENARIOS){
                    val scenarios=current.scenarios()
                    add(tr("Только рост|Rise only|Өсүү гана") to number(scenarios.up))
                    add(tr("Только падение|Fall only|Төмөндөө гана") to number(scenarios.down))
                }
                add(tr(outcome) to output)
            },::tr,if(t==0 && !current.saleOnly)result else emptyList())
          }else if(page==1 || page==2){
            Text(tr(if(page==1)"История|History|Тарых" else "Избранное|Favorites|Тандалган"),fontSize=22.sp)
            OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),label={Text(tr("Поиск|Search|Издөө"))})
            var filter by remember{mutableStateOf(false)}
            TextButton(onClick={filter=!filter}){Text(if(filter)"✓ "+tr(spec.name)+" · "+cur else tr("Фильтр по инструменту и валюте|Filter by tool and currency|Курал жана валюта чыпкасы"))}
            val matches=rows.filter{(!filter || (it.type==t && it.currency==cur)) && (page==1 || it.star) && (it.symbol+" "+it.bought+" "+it.sold+" "+it.tariff.name+" "+tr(tools[it.type].name)+" "+it.currency+" "+DateFormat.getDateInstance().format(Date(it.time))).contains(query,true)}
            if(matches.isEmpty())Text(tr("Пока нет записей|No records|Жазуулар жок"))
            var chunk by remember(query,filter,page){mutableIntStateOf(0)}
            val lastPage=maxOf(0,(matches.size-1)/40)
            val visiblePage=minOf(chunk,lastPage)
            if(lastPage>0)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                TextButton(enabled=visiblePage>0,onClick={chunk=visiblePage-1}){Text("‹",fontSize=24.sp)}
                Text("${visiblePage+1} / ${lastPage+1} · ${matches.size}")
                TextButton(enabled=visiblePage<lastPage,onClick={chunk=visiblePage+1}){Text("›",fontSize=24.sp)}
            }
            for(e in matches.drop(visiblePage*40).take(40)){
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable {open(e,true)}){
                        Text(tr(tools[e.type].name)+" · "+e.symbol)
                        Text(DateFormat.getDateTimeInstance(3,3).format(Date(e.time))+" "+e.currency,fontSize=12.sp)
                        val total=remember(e){evaluate(e)?.get(e.resultIndex)}
                        Text(number(if(e.isTarget)total?.setScale(digits,java.math.RoundingMode.CEILING) else total)+" "+(if(tools[e.type].unit.isEmpty())e.currency else tools[e.type].unit),color=c.primary)
                        Text(e.fields.take(3).joinToString(" / "){compactAmount(it)},color=c.onSurfaceVariant)
                    }
                    TextButton(onClick={open(e);edited=true}){Text(tr("Копия|Copy|Көчүрүү"))}
                    TextButton(onClick={
                        val marked=e.copy(star=!e.star)
                        if(save(rows.map{if(it==e)marked else it}) && original==e){original=marked;current=current.copy(star=marked.star)}
                    }){Text(if(e.star)"★" else "☆",fontSize=22.sp)}
                    TextButton(onClick={toDelete=e}){Text("×",fontSize=22.sp)}
                }
                HorizontalDivider()
            }
          }else{
            Text(tr("Настройки|Settings|Жөндөөлөр"),fontSize=26.sp)
            Panel{settings(::tr)}
            Panel{SelectLine(tr("Котировки и API|Quotes and API|Баалар жана API")){setup=true}}
            Panel{Events(::tr)}
            Panel{
            TextButton(onClick={mode=(mode+1)%modeNames.size;prefs.edit().putInt("rounding",mode).apply()}){
                Text(tr("Округление|Rounding|Тегеректөө")+" · "+tr(modeNames[mode]))
            }
            Text((if(digitKey=="digits")"" else "BTC · ")+tr("Знаков после запятой|Decimal places|Үтүрдөн кийинки сандар")+" · "+digits)
            Slider(digits.toFloat(),{digits=it.toInt()},valueRange=0f..30f,steps=29,onValueChangeFinished={prefs.edit().putInt(digitKey,digits).apply()})
            }
            Panel{
            Text(tr("Данные на устройстве|Local storage|Жергиликтүү маалымат"),fontSize=22.sp)
            Text(tr("После паузы расчёт сохраняется в историю. История по 40 записей на странице. Перед удалением приложения сохрани копию. JSON не зашифрован.|History saves after a pause. 40 entries per page. Export before uninstalling. JSON is unencrypted.|Тарых тыныгуудан кийин сакталат. Ар бетте 40 жазуу. Өчүрүүдөн мурун көчүрмө алыңыз. JSON шифрленбейт."))
            Button(onClick={export()}){Text(tr("Создать копию|Back up|Көчүрмө түзүү"))}
            CsvImport(::tr){
                importedPlans=null
                pending=it.closed
                csvSummary=tr("Закрытых сделок|Closed trades|Жабылган соодалар")+" · "+it.closed.size+
                    "\n"+tr("Пропущено открытых лотов|Open lots skipped|Өткөрүлгөн ачык лоттор")+" · "+it.openLots+
                    if(it.estimatedOrder)"\n"+tr("Время указано не везде. В такие дни покупки идут перед продажами. Проверь порядок.|Missing times. Purchases precede sales on those days. Check the order.|Убакыт жок күндөрү сатып алуу сатуудан мурун эсептелди. Текшериңиз.") else ""
            }
            OutlinedButton(onClick={restore()}){Text(tr("Восстановить|Restore|Калыбына келтирүү"))}
            var wipe by remember{mutableStateOf(false)}
            TextButton(onClick={wipe=true}){Text(tr("Стереть все данные приложения|Erase all app data|Бардык маалыматты тазалоо"),color=c.error)}
            if(wipe)AlertDialog(onDismissRequest={wipe=false},title={Text(tr("Удалить историю, тарифы и настройки навсегда?|Permanently erase history, plans and settings?|Тарыхты, тарифтерди жана жөндөөлөрдү өчүрөсүзбү?"))},confirmButton={TextButton(onClick={context.getSystemService(android.app.ActivityManager::class.java).clearApplicationUserData()}){Text(tr("Удалить|Erase|Өчүрүү"))}},dismissButton={TextButton(onClick={wipe=false}){Text(tr("Отмена|Cancel|Жокко чыгаруу"))}})
            TextButton(onClick={deleting=true}){Text(tr("Удалить историю|Clear history|Тарыхты тазалоо"),color=c.error)}
            }
        }}
        if(!privacy)Dock(page,::tr){store();page=it;query=""}
      }
    }
    if(choose)PickSheet(tr("Калькуляторы|Calculators|Калькуляторлор"),toolPicks(::tr),t,::tr,{choose=false}){i->
        if(i!=t){store();open(drafts[i]?:initial(i))}
    }
    if(quick)PickSheet(tr("Быстрое меню|Quick menu|Меню"),listOf(
        Pick(tr("Скрыть экран|Hide screen|Экранды жашыруу"),mark="◉"),
        Pick(tr("Открыть калькуляторы|All calculators|Калькуляторлор"),mark="±"),
        Pick(tr("Создать копию|Back up|Көчүрмө түзүү"),tr("С паролем или JSON|Password or JSON|Сырсөз же JSON"),"↓"),
        Pick(tr("Настройки|Settings|Жөндөөлөр"),mark="⚙")
    ),-1,::tr,{quick=false}){i->
        store()
        when(i){
            0->privacy=true
            1->{page=0;choose=true}
            2->export()
            else->page=3
        }
    }
    toDelete?.let{record->
        AlertDialog(onDismissRequest={toDelete=null},
            title={Text(tr("Удалить расчёт?|Delete calculation?|Эсепти өчүрөсүзбү?"))},
            text={Text((if(record.star)"★ " else "")+tr(tools[record.type].name)+" · "+record.symbol+" "+record.currency+"\n"+DateFormat.getDateTimeInstance().format(Date(record.time)))},
            dismissButton={TextButton(onClick={toDelete=null}){Text(tr("Отмена|Cancel|Жокко чыгаруу"))}},
            confirmButton={TextButton(onClick={
                if(save(rows-record)){
                    if(original==record){original=null;edited=false;current=initial(record.type)}
                    drafts.remove(record.type)
                    toDelete=null
                }
            }){Text(tr("Удалить|Delete|Өчүрүү"),color=c.error)}}
        )
    }
    if(pending!=null || deleting)AlertDialog(onDismissRequest={pending=null;csvSummary=null;deleting=false},
        title={Text(if(deleting)tr("Удалить все записи?|Delete all records?|Баарын өчүрөсүзбү?") else if(csvSummary!=null)"CSV" else tr("Добавить записи из копии?|Merge backup?|Көчүрмөнү кошосузбу?"))},
        text={csvSummary?.let{Text(it)}},
        confirmButton={TextButton(onClick={
            if(save(if(deleting)emptyList() else (pending.orEmpty()+rows).distinct().sortedByDescending{it.time})){
                if(deleting){original=null;drafts.clear();current=initial(0);edited=false}
                else {
                    importedPlans?.let{plans.edit().putString("saved",it).apply()}
                    query=""
                    page=1
                }
            }
            importedPlans=null
            pending=null;csvSummary=null;deleting=false
        }){Text("OK")}},dismissButton={TextButton(onClick={pending=null;csvSummary=null;deleting=false}){Text(tr("Отмена|Cancel|Жокко чыгаруу"))}})
}

