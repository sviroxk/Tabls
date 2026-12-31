package kg.tabls

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun DealField(e:Entry,i:Int,tr:(String)->String,change:(Entry)->Unit,invalid:()->Unit){
    val value=e.fields[i]
    val perUnit=if(i==1)e.each else e.saleEach
    var focused by remember{mutableStateOf(false)}
    val title=tr(when(i){
        0->"1. Количество|1. Quantity|1. Саны"
        1->"2. Покупка|2. Purchase|2. Сатып алуу"
        else->"3. Продажа|3. Sale|3. Сатуу"
    })
    Column(Modifier.fillMaxWidth().padding(vertical=6.dp)){
        if(i!=0)Row(verticalAlignment=Alignment.CenterVertically){
            Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
            for(unit in listOf(false,true)){
                FilterChip(selected=unit==perUnit,onClick={
                    if(unit!=perUnit)runCatching{change(e.changePriceMode(i,unit))}.onFailure{invalid()}
                },label={Text(tr(if(unit)"За 1 шт.|Per unit|Бир даана" else "Всего|Total|Баары"),style=MaterialTheme.typography.labelMedium)})
                if(!unit)Spacer(Modifier.width(4.dp))
            }
        }
        val label=when{
            i==0->title
            i==1->tr(if(perUnit)"Цена покупки · необязательно|Buy price · optional|Алуу баасы · милдеттүү эмес" else "Сумма покупки · необязательно|Buy total · optional|Алуу суммасы · милдеттүү эмес")
            else->tr(if(perUnit)"Цена продажи|Sale price|Сатуу баасы" else "Сумма продажи|Sale total|Сатуу суммасы")
        }
        OutlinedTextField(if(focused)value else compactAmount(value),{s->
            if(s.matches(Regex("[0-9]{0,30}([.,][0-9]{0,30})?"))){
                val next=e.copy(fields=e.fields.toMutableList().also{it[i]=s})
                change(when(i){1->next.copy(buyTotal="");2->next.copy(sellTotal="");else->next})
            }
        },Modifier.fillMaxWidth().onFocusChanged{focused=it.isFocused},singleLine=true,
            label={Text(label,style=MaterialTheme.typography.bodySmall)},
            placeholder={Text(if(i==0)"0,25" else "0,00")},
            suffix={Text(if(i==0)e.symbol else e.currency)},
            keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
    }
}
