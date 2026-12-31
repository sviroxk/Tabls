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
    var show by remember{mutableStateOf(e.saleTaxes.any{it.isNotBlank()})}
    SelectLine(tr("Налог с продажи|Sale taxes|Сатуу салыгы")){show=!show}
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
        4,5->listOf(order,unit,"Комиссия покупки, %|Buy fee, %|Алуу акысы, %")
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
    Panel{
        Text(tr("Дополнительные комиссии|Additional fees|Кошумча комиссиялар"),style=MaterialTheme.typography.titleMedium)
        if(e.type in 3..5)Text(tr("Две операции. Не дублируй сборы в фиксированных расходах.|Two trades. Exclude these fees from fixed costs.|Эки бүтүм. Чыгымдарды кайталабаңыз."))
        labels.forEachIndexed{i,label->
            OutlinedTextField(e.flow[i],{s->if(s.matches(Regex("[0-9]{0,30}([.,][0-9]{0,30})?")))change(e.copy(flow=e.flow.toMutableList().also{it[i]=s}))},Modifier.fillMaxWidth(),singleLine=true,label={Text(tr(label))},placeholder={Text("0")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
        }
    }
}
fun toolResult(e:Entry,v:List<D>):D{
    val x=e.flow.map{it.ifBlank{"0"}.decimal()}
    val a=x[0];val b=x[1];val rate=x[2].movePointLeft(2)
    val base=tools[e.type].compute(v)
    val data=v.toMutableList()
    when(e.type){
        2->return base-a*v[2]
        3->data[4]+=a*D("2")+b*(v[0]+v[2])+rate*(v[0]*v[1]+v[2]*v[3])
        4,5->data[2]+=D("2")*(a+b*v[0])+rate*v[1]
        6->if(v[3].signum()>0){require(v[3]>=a);data[3]-=a}
        7->{
            val r=v[1].movePointLeft(2)*(D.ONE-v[3].movePointLeft(2))*v[4].movePointLeft(2)
            var balance=v[0]
            repeat(v[2].intValueExact()){balance+=(balance.multiply(r,mc)-a).max(D.ZERO)}
            return balance
        }
        8->return base-a
        9->return base+a-b
        10->{if(a>=v[0])return D.ZERO;data[0]-=a}
        12,13->{
            val sale=if(e.type==12)v[0]*(D.ONE-v[1].movePointLeft(2)) else v[0]*(D.ONE+v[1].movePointLeft(2))*(D.ONE-v[2].movePointLeft(2))
            data[data.lastIndex]+=a+v[0]*b.movePointLeft(2)+sale*rate
        }
        15->data[2]+=a
        else->return base
    }
    return tools[e.type].compute(data)
}
