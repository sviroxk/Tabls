package kg.tabls

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.util.Currency
import java.util.Locale
import java.math.BigDecimal

private val card=RoundedCornerShape(22.dp)
private val mid=RoundedCornerShape(15.dp)
data class Pick(val name:String,val detail:String="",val mark:String="",val alias:String="",val category:Int=-1)

@Composable
fun Panel(content:@Composable ColumnScope.()->Unit){
    val c=MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(),shape=card,color=c.surface,border=BorderStroke(1.dp,c.onSurface.copy(alpha=.075f))){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
    }
}

@Composable
fun Arrow(){
    val ink=MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(20.dp)){
        val p=Path().apply{moveTo(3.dp.toPx(),7.dp.toPx());lineTo(10.dp.toPx(),14.dp.toPx());lineTo(17.dp.toPx(),7.dp.toPx())}
        drawPath(p,ink,style=Stroke(2.dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round))
    }
}

@Composable
fun SelectLine(name:String,detail:String="",opened:Boolean?=null,click:()->Unit){
    val c=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(c.primary.copy(alpha=.09f),mid).clickable(onClick=click).heightIn(min=52.dp).padding(horizontal=10.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){
            if(detail.isNotEmpty())Text(detail,color=c.onSurfaceVariant,fontSize=13.sp)
            Text(name,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
        }
        Box(Modifier.graphicsLayer{rotationZ=when(opened){true->180f;false->0f;null->-90f}}){Arrow()}
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickSheet(title:String,options:List<Pick>,selected:Int,tr:(String)->String,close:()->Unit,choose:(Int)->Unit){
    val c=MaterialTheme.colorScheme
    var info by remember{mutableStateOf<Pick?>(null)}
    info?.let{AssetInfo(it,tr){info=null}}
    var query by remember{mutableStateOf("")}
    val found=remember(options,query){
        val q=query.trim()
        if(q.isEmpty())options.indices.toList() else options.indices.filter{
            val x=options[it];x.name.contains(q,true)||x.detail.contains(q,true)||x.alias.contains(q,true)
        }.sortedBy{if(options[it].name.equals(q,true))0 else if(options[it].name.startsWith(q,true))1 else 2}
    }
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=c.surface,shape=RoundedCornerShape(topStart=28.dp,topEnd=28.dp)){
        Column(Modifier.fillMaxWidth().padding(horizontal=18.dp).navigationBarsPadding().imePadding()){
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(title,Modifier.weight(1f),fontSize=23.sp,fontWeight=FontWeight.Bold)
                IconButton(onClick=close){Text("×",fontSize=28.sp)}
            }
            if(options.size>7)OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,shape=mid,placeholder={Text(tr("Поиск по названию или коду|Search name or code|Ат же код менен издөө"))})
            Spacer(Modifier.height(12.dp))
            if(found.isEmpty())Text(tr("Ничего не найдено|No results|Табылган жок"),Modifier.padding(18.dp))
            key(query){
                LazyColumn(Modifier.heightIn(max=510.dp),contentPadding=PaddingValues(bottom=20.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    items(found){i->
                        val item=options[i]
                        val on=i==selected
                        Row(Modifier.fillMaxWidth().background(if(on)c.primary.copy(alpha=.17f) else c.onSurface.copy(alpha=.045f),mid).clickable{choose(i);close()}.heightIn(min=66.dp).padding(start=10.dp,end=4.dp,top=8.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
                            if(item.alias!="asset-type" && item.category in listOf(0,1,3))Logo(item)
                            else if(item.mark.isNotEmpty())Box(Modifier.size(42.dp).background(c.primary.copy(alpha=.10f),RoundedCornerShape(13.dp)),contentAlignment=Alignment.Center){
                                Text(item.mark,color=c.primary,fontSize=if(item.mark.length>2 && item.mark.first().isLetter())13.sp else 21.sp,fontWeight=FontWeight.SemiBold)
                            }
                            Column(Modifier.weight(1f)){
                                Text(item.name,fontSize=18.sp,fontWeight=FontWeight.SemiBold,color=if(on)c.primary else c.onSurface)
                                if(item.detail.isNotBlank())Text(item.detail,fontSize=14.sp,lineHeight=19.sp,color=c.onSurfaceVariant)
                            }
                            val tag=when(item.category){
                                0->tr("Акция|Stock|Акция")
                                1->"ETF"
                                2->tr("Облигация|Bond|Облигация")
                                3->tr("Крипто|Crypto|Крипто")
                                4->tr("Металл|Metal|Металл")
                                5->tr("Валюта|Currency|Валюта")
                                else->""
                            }
                            if(item.alias!="asset-type" && tag.isNotEmpty())Text(tag,fontSize=13.sp,color=c.onSurface.copy(alpha=.60f))
                            if(item.category>=0){
                                val hint=tr("Сведения|Details|Маалымат")+" "+item.name
                                IconButton(onClick={info=item},modifier=Modifier.size(48.dp).semantics{contentDescription=hint}){
                                    Box(Modifier.size(24.dp).border(1.dp,c.primary.copy(alpha=.65f),CircleShape),contentAlignment=Alignment.Center){
                                        Text("!",fontSize=15.sp,lineHeight=17.sp,color=c.primary,fontWeight=FontWeight.Bold)
                                    }
                                }
                            }
                            if(on && tag.isEmpty())Text("✓",color=c.primary,fontSize=23.sp)
                        }
                    }
                }
            }
        }
    }
}

private fun flag(iso:String)=iso.map{String(Character.toChars(0x1f1e6+it.code-65))}.joinToString("")
private fun currencies(lang:Int):List<Pick>{
    val locale=Locale.forLanguageTag(listOf("ru","en","ky")[lang])
    val country=mutableMapOf("USD" to "US","GBP" to "GB","RUB" to "RU","KGS" to "KG","KZT" to "KZ","CNY" to "CN","CHF" to "CH","AUD" to "AU","NZD" to "NZ","INR" to "IN","TRY" to "TR","JPY" to "JP","CAD" to "CA")
    for(iso in Locale.getISOCountries()){
        val cur=runCatching{Currency.getInstance(Locale("",iso))?.currencyCode}.getOrNull()?:continue
        country.putIfAbsent(cur,iso)
    }
    val codes=listOf("USD","KGS","EUR","RUB","KZT","UZS","CNY","GBP","BTC","ETH","USDT")+Currency.getAvailableCurrencies().map{it.currencyCode}.sorted()
    return codes.distinct().map{code->
        val iso=country[code]
        val name=runCatching{Currency.getInstance(code).getDisplayName(locale)}.getOrDefault(when(code){"BTC"->"Bitcoin";"ETH"->"Ethereum";else->"Tether"})
        val region=when(code){
            "EUR"->listOf("Еврозона","Euro area","Евроаймак")[lang]
            "XOF","XAF","XCD"->listOf("Несколько стран","Several countries","Бир нече өлкө")[lang]
            else->iso?.let{Locale("",it).getDisplayCountry(locale)}.orEmpty()
        }
        val mark=when(code){"EUR"->"🇪🇺";"XOF","XAF","XCD"->"◎";else->iso?.let{flag(it)}?:"◇"}
        Pick(code,listOf(region,name).filter{it.isNotBlank()}.joinToString(" · "),mark,category=5)
    }
}

internal val instruments=listOf(
    "SPCX:SpaceX:спейс икс спейсикс space exploration","RKLB:Rocket Lab:рокет лаб","KSPI:Kaspi.kz:каспи","DOGE:Dogecoin:догикоин","ADA:Cardano:кардано","XPT:Platinum:платина","XPD:Palladium:палладий","NVDA:NVIDIA:нвидиа","AAPL:Apple:эпл айфон","MSFT:Microsoft:майкрософт","TSLA:Tesla:тесла","GOOGL:Alphabet · Google:гугл","AMZN:Amazon:амазон","META:Meta · Facebook:фейсбук","AMD:Advanced Micro Devices:амд","INTC:Intel:интел","NFLX:Netflix:нетфликс","KO:Coca-Cola:кола","DIS:Disney:дисней","JPM:JPMorgan Chase","V:Visa","MA:Mastercard","MCD:McDonald’s","BA:Boeing","F:Ford","ORCL:Oracle","PLTR:Palantir","AVGO:Broadcom","IBM:IBM","UBER:Uber","PYPL:PayPal","BABA:Alibaba","NKE:Nike","PFE:Pfizer","SPY:SPDR S&P 500","VOO:Vanguard S&P 500","QQQ:Invesco QQQ","VTI:Vanguard Total Stock Market","BTC:Bitcoin:биткоин","ETH:Ethereum:эфир","SOL:Solana","XRP:XRP","LTC:Litecoin","XAU:Gold:золото","XAG:Silver:серебро"
).map{val a=it.split(':');Pick(a[0],a[1],a[1].take(1),it,kind(a[0]))}
private fun kind(code:String)=when(code){
    "SPY","VOO","QQQ","VTI"->1
    "BTC","ETH","SOL","XRP","LTC","DOGE","ADA"->3
    "XAU","XAG","XPT","XPD"->4
    else->0
}

@Composable
fun Instruments(e:Entry,index:Index,lang:Int,tr:(String)->String,change:(Entry)->Unit){
    val c=MaterialTheme.colorScheme
    val fx=e.type==8 || e.asset==5
    val types=listOf("Акции|Stocks|Акциялар","ETF","Облигации|Bonds|Облигациялар","Криптовалюта|Crypto|Криптовалюта","Металлы|Metals|Металлдар","Валюты|Currencies|Валюталар","Другое|Other|Башка").map(tr)
    var picker by remember(e.type){mutableIntStateOf(0)}
    val money=remember(lang){currencies(lang)}
    val symbols=remember(index,e.asset,fx){if(fx)money else index.rows.filter{it.category==e.asset}+index.rows.filter{it.category!=e.asset}}
    val source=tr(if(fx)"Из валюты|From currency|Баштапкы валюта" else if(e.type==0)"Актив или компания|Asset or company|Актив же компания" else "Метка расчёта|Label|Белги")
    val target=tr(if(fx)"В валюту|To currency|Максаттуу валюта" else "Валюта|Currency|Валюта")
    val category=tr("Тип актива|Asset type|Активдин түрү")
    if(e.type==0)SelectLine(types[e.asset],category){picker=3}
    @Composable fun field(value:String,label:String,id:Int,options:List<Pick>,edit:(String)->Unit){
        val item=options.find{it.name==value}
        OutlinedTextField(value,edit,Modifier.fillMaxWidth(),singleLine=true,shape=mid,label={Text(label,fontSize=15.sp)},
            textStyle=MaterialTheme.typography.titleMedium.copy(fontSize=19.sp),
            leadingIcon=if(item!=null && (id==2 || fx)){{Text(item.mark,fontSize=23.sp)}}else if(item!=null && item.category in listOf(0,1,3)){{Logo(item)}}else null,
            trailingIcon={IconButton(onClick={picker=id},modifier=Modifier.size(54.dp).semantics{contentDescription=label}){Arrow()}})
        if(item!=null)Text(item.detail,Modifier.padding(start=8.dp),color=c.onSurfaceVariant,fontSize=14.sp)
    }
    field(e.symbol,source,1,symbols){s->if(s.matches(Regex("[A-Za-z0-9._/ -]{0,24}")))change(e.copy(symbol=s.uppercase(Locale.ROOT)))}
    if(!fx && e.type==0 && index.day.isNotEmpty())Text("Nasdaq Trader · "+index.day,style=MaterialTheme.typography.bodySmall,color=c.onSurfaceVariant)
    if(!fx && e.type==0)Text(tr("Нажми стрелку для поиска по названию или введи код акции, например AAPL.|Tap the arrow to search by name or enter a ticker such as AAPL.|Жебеден атын издеңиз же AAPL сыяктуу код жазыңыз."),fontSize=14.sp,lineHeight=19.sp,color=c.onSurfaceVariant)
    field(e.currency,target,2,money){s->if(s.matches(Regex("[a-zA-Z]{0,8}")))change(e.copy(currency=s.uppercase(Locale.ROOT)))}
    if(picker!=0){
        val items=when(picker){1->symbols;2->money;else->types.mapIndexed{i,n->Pick(n,mark=listOf("↗","▦","%","₿","◆","⇄","＋")[i],category=i,alias="asset-type")}}
        PickSheet(when(picker){1->source;2->target;else->category},items,when(picker){1->items.indexOfFirst{it.name==e.symbol};2->items.indexOfFirst{it.name==e.currency};else->e.asset},tr,{picker=0}){i->
            val name=items[i].name
            change(when(picker){
                1->e.copy(symbol=name,asset=if(!fx && e.type==0)items[i].category else e.asset)
                2->e.copy(currency=name)
                else->e.copy(asset=i,symbol=when(i){5->if(e.asset==5)e.symbol else "USD";e.asset->e.symbol;else->""})
            })
        }
    }
}
@Composable
fun Dock(page:Int,tr:(String)->String,onPage:(Int)->Unit){
    val c=MaterialTheme.colorScheme
    val labels=listOf("Расчёт|Calculate|Эсеп","История|History|Тарых","Избранное|Favorites|Тандалган","Ещё|More|Дагы")
    Surface(color=c.surface,tonalElevation=3.dp,shadowElevation=6.dp){
        Row(Modifier.fillMaxWidth().padding(4.dp)){
            labels.forEachIndexed{i,key->
                val ink=if(i==page)c.primary else c.onSurfaceVariant
                Column(Modifier.weight(1f).background(if(i==page)c.primary.copy(alpha=.14f) else Color.Transparent,mid).clickable{onPage(i)}.heightIn(min=66.dp).padding(vertical=6.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                    Canvas(Modifier.size(22.dp)){
                        val w=size.width
                        val stroke=Stroke(w*.073f,cap=StrokeCap.Round,join=StrokeJoin.Round)
                        fun line(a:Float,b:Float,x:Float,y:Float)=drawLine(ink,Offset(w*a,w*b),Offset(w*x,w*y),w*.075f,StrokeCap.Round)
                        when(i){
                            0->{
                                drawRoundRect(ink,Offset(.14f*w,.04f*w),Size(.72f*w,.92f*w),CornerRadius(.12f*w),style=stroke)
                                line(.3f,.3f,.7f,.3f)
                                for(x in listOf(.32f,.5f,.68f))for(y in listOf(.54f,.74f))drawCircle(ink,.045f*w,Offset(x*w,y*w))
                            }
                            1->{drawCircle(ink,.43f*w,style=stroke);line(.5f,.23f,.5f,.52f);line(.5f,.52f,.69f,.64f)}
                            2->{
                                val p=Path()
                                repeat(10){n->val a=n*Math.PI/5-Math.PI/2;val r=if(n%2==0).46 else .23
                                    val x=w*(.5+r*kotlin.math.cos(a)).toFloat();val y=w*(.53+r*kotlin.math.sin(a)).toFloat()
                                    if(n==0)p.moveTo(x,y) else p.lineTo(x,y)
                                };p.close();drawPath(p,ink,style=stroke)
                            }
                            else->for(x in listOf(.08f,.57f))for(y in listOf(.08f,.57f))drawRoundRect(ink,Offset(x*w,y*w),Size(.35f*w,.35f*w),CornerRadius(.08f*w),style=stroke)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(tr(key),fontSize=14.sp,lineHeight=17.sp,fontWeight=FontWeight.Medium,color=ink,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun Summary(v:List<BigDecimal>,qty:BigDecimal,cur:String,fmt:(BigDecimal)->String,tr:(String)->String){
    val c=MaterialTheme.colorScheme
    Panel{
        Row(verticalAlignment=Alignment.CenterVertically){
            Text(tr("Итоги сделки|Trade summary|Сооданын жыйынтыгы"),Modifier.weight(1f),fontSize=21.sp,fontWeight=FontWeight.Bold)
            Text(cur,color=c.primary,fontWeight=FontWeight.Bold)
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            for(i in 6..7)Column(Modifier.weight(1f).background(c.onSurface.copy(alpha=.055f),mid).padding(12.dp)){
                Text(tr(if(i==6)"Покупка|Buy|Сатып алуу" else "Продажа|Sell|Сатуу"),color=c.onSurfaceVariant)
                Text(fmt(v[i]),fontSize=22.sp,fontWeight=FontWeight.SemiBold)
                Text(fmt(v[i].divide(qty,mc))+" / "+tr("шт.|unit|даана"),fontSize=14.sp,color=c.onSurfaceVariant)
            }
        }
        @Composable fun item(name:String,value:BigDecimal){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Text(tr(name),Modifier.weight(1f),color=c.onSurfaceVariant)
                Text(fmt(value),fontWeight=FontWeight.SemiBold,fontSize=17.sp)
            }
        }
        item("Потрачено|Spent|Чыгым",v[3])
        item("Сборы и комиссии|Fees and charges|Жыйымдар",v[2])
        if(v[8].signum()!=0)item("Налоги|Taxes|Салыктар",v[8])
        if(v[9].signum()!=0)item("Дивиденды до налога|Gross dividends|Дивиденддер",v[9])
        HorizontalDivider(color=c.onSurface.copy(alpha=.12f))
        Column(Modifier.fillMaxWidth().background(c.primary.copy(alpha=.12f),mid).padding(14.dp)){
            Text(tr("К получению от продажи|Net sale proceeds|Сатуудан түшөт"),color=c.onSurfaceVariant)
            Text(fmt(v[4])+" "+cur,color=c.primary,fontSize=26.sp,fontWeight=FontWeight.Bold)
        }
        item("Чистая прибыль|Net profit|Таза пайда",v[5])
    }
}

fun toolPicks(tr:(String)->String):List<Pick>{
    val marks=listOf("↗","%","₿","≈","±","◎","ⁿ","↻","⇄","⇆","＋","↓","!","∿","%","≡")
    return tools.mapIndexed{i,t->Pick(tr(t.name),tr(t.output),marks[i])}
}
