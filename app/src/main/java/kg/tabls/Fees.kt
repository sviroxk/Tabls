package kg.tabls
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.material3.*
import java.math.BigDecimal as D

fun Entry.orderCount(sale:Boolean):Int{
    val parts=if(sale)sellParts else buyParts
    if(parts.isNotBlank())return parts.count{it==';'}+2
    return (if(sale)sellN else buyN).toInt().also{require(it in 1..999)}
}
fun orderSummary(e:Entry)=(if(e.saleOnly)"—" else e.orderCount(false).toString())+" / "+e.orderCount(true)

@Composable
fun OrderCounts(e:Entry,tr:(String)->String,change:(Entry)->Unit){
    Text(tr("Равные ордера · количество|Equal orders · count|Бирдей ордерлер · саны"),style=MaterialTheme.typography.bodyMedium)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        for(sale in listOf(false,true)){
            if(e.saleOnly && !sale)continue
            val manual=(if(sale)e.sellParts else e.buyParts).isNotBlank()
            OutlinedTextField(if(manual)e.orderCount(sale).toString() else if(sale)e.sellN else e.buyN,{s->
                if(s.matches(Regex("[0-9]{0,3}")))change(if(sale)e.copy(sellN=s) else e.copy(buyN=s))
            },Modifier.weight(1f),readOnly=manual,label={Text(tr(if(sale)"Продажа|Sale|Сатуу" else "Покупка|Buy|Алуу"))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
        }
    }
}
val saleTaxLabels=listOf("Налог от суммы продажи, %|Tax on sale value, %|Сатуу суммасынан салык, %","Налог за ордер продажи|Tax per sale order|Сатуу ордерине салык","Налог за проданную акцию|Tax per sold share|Сатылган акцияга салык")
@Composable
fun SaleTaxes(e:Entry,tr:(String)->String,change:(Entry)->Unit){
    var show by remember{mutableStateOf(false)}
    SelectLine(tr("Налог с продажи|Sale taxes|Сатуу салыгы"),opened=show){show=!show}
    if(show){
        Text(tr("Укажи только применимые сборы. Они складываются с налогом суммой. Один сбор вводи один раз.|Enter only applicable charges. Added to fixed tax. Do not duplicate.|Тиешелүү төлөмдөрдү бир гана жолу жазыңыз."))
        saleTaxLabels.forEachIndexed{i,name->
            OutlinedTextField(e.saleTaxes[i],{s->if(s.matches(Regex("[0-9]{0,30}([.,][0-9]{0,30})?")))change(e.copy(saleTaxes=e.saleTaxes.toMutableList().also{it[i]=s}))},Modifier.fillMaxWidth(),singleLine=true,label={Text(tr(name))},placeholder={Text("0")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
        }
    }
}
fun extraLabels(t:Int):List<String>{
    val order="Фикс. за ордер|Flat per order|Ордер акысы"
    val unit="За акцию|Per share|Бир акцияга"
    return when(t){
        2->listOf("Сбор за выплату|Fee per payment|Төлөм акысы")
        3->listOf(order,unit,"Комиссия покупки, %|Buy fee, %|Алуу акысы, %")
        4,5->listOf("Фикс. за каждый ордер|Flat per order|Ар бир ордер","За акцию при покупке|Buy per share|Алууда даанага","Комиссия покупки, %|Buy fee, %|Алуу акысы, %","Минимум покупки|Buy minimum|Алуу минимуму","Минимум продажи|Sell minimum|Сатуу минимуму","За акцию при продаже|Sell per share|Сатууда даанага")
        6->listOf("Сбор за взнос|Deposit fee|Салым акысы")
        7->listOf("Сбор за реинвестирование|Fee per reinvestment|Кайра салуу акысы")
        8->listOf("Фикс. в целевой валюте|Flat in target currency|Максаттуу валютада акы")
        9->listOf("A · "+order,"B · "+order)
        10->listOf(order)
        12,13->listOf("Доп. сборы за сделку|Additional fees|Кошумча акы","С покупки, %|Buy fee, %|Алуудан, %","С продажи, %|Sale fee, %|Сатуудан, %")
        15->listOf("Сбор за покупку облигации|Fee per bond|Облигация акысы")
        else->emptyList()
    }
}
@Composable
fun ExtraFees(e:Entry,tr:(String)->String,change:(Entry)->Unit){
    val labels=extraLabels(e.type)
    if(labels.isEmpty())return
    var opened by remember(e.type){mutableStateOf(false)}
    SelectLine(tr("Дополнительные комиссии|Additional fees|Кошумча комиссиялар"),opened=opened){opened=!opened}
    if(!opened)return
    Panel{
        if(e.kind==CalculatorKind.AVERAGE)Text(tr("Две операции. Не дублируй сборы в фиксированных расходах.|Two trades. Exclude these fees from fixed costs.|Эки бүтүм. Чыгымдарды кайталабаңыз."))
        if(e.isTarget){
            OrderCounts(e,tr,change)
            Row{
                Checkbox(e.buyFeeIncluded,{change(e.copy(buyFeeIncluded=it))})
                Text(tr("Комиссия покупки уже в прочих расходах|Purchase fee included in other costs|Алуу акысы чыгымдарга кирген"))
            }
            Text(tr("Минимум действует на каждый равный ордер. Пустая ставка за акцию при продаже повторяет ставку покупки.|Minimum per equal order. Blank sale unit fee uses purchase rate.|Ар бир ордерге минимум. Бош сатуу акысы алуу ченин колдонот."))
            TextButton(onClick={
                change(e.investorExample())
            }){Text(tr("Инвестор · заменить расходы и ставки|Investor · replace costs and fees|Инвестор · чыгымдарды алмаштыруу"))}
            Text(tr("Цена округляется вверх. Пример для акций США без сторонних сборов.|Price rounds up. US stock example, excludes third-party fees.|Баа өйдө тегеректелет. АКШ акцияларынын мисалы."))
        }
        labels.forEachIndexed{i,label->
            if(e.isTarget && e.buyFeeIncluded && i in 2..3)return@forEachIndexed
            OutlinedTextField(e.flow[i],{s->if(s.matches(Regex("[0-9]{0,30}([.,][0-9]{0,30})?")))change(e.copy(flow=e.flow.toMutableList().also{it[i]=s}))},Modifier.fillMaxWidth(),singleLine=true,label={Text(tr(label))},placeholder={Text("0")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
        }
    }
}
fun toolResult(e:Entry,v:List<D>):D{
    val x=e.flow.map{it.ifBlank{"0"}.decimal()}
    val a=x[0];val b=x[1];val rate=x[2].movePointLeft(2)
    val base=tools[e.type].compute(v)
    val data=v.toMutableList()
    when(e.kind){
        CalculatorKind.DIVIDENDS->return base-a*v[2]
        CalculatorKind.AVERAGE->data[4]+=a*D("2")+b*(v[0]+v[2])+rate*(v[0]*v[1]+v[2]*v[3])
        CalculatorKind.BREAK_EVEN,CalculatorKind.TARGET->return e.targetPrice().minimumPrice(90)
        CalculatorKind.COMPOUND->if(v[3].signum()>0){require(v[3]>=a);data[3]-=a}
        CalculatorKind.REINVEST->{
            val r=v[1].movePointLeft(2)*(D.ONE-v[3].movePointLeft(2))*v[4].movePointLeft(2)
            var balance=v[0]
            repeat(v[2].intValueExact()){balance+=(balance.multiply(r,mc)-a).max(D.ZERO)}
            return balance
        }
        CalculatorKind.FX->return base-a
        CalculatorKind.BROKERS->return base+a-b
        CalculatorKind.BUYING_POWER->{if(a>=v[0])return D.ZERO;data[0]-=a}
        CalculatorKind.SCENARIOS->return e.scenarios().sequential
        CalculatorKind.RISK->{
            val sale=v[0]*(D.ONE-v[1].movePointLeft(2))
            data[data.lastIndex]+=a+v[0]*b.movePointLeft(2)+sale*rate
        }
        CalculatorKind.BOND->data[2]+=a
        else->return base
    }
    return tools[e.type].compute(data)
}
