package kg.tabls

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun fieldKind(t:Int,i:Int):String {
    val keys=listOf(
        "qty buy sale rate min unit flat tax","qty amount rate min unit flat orders",
        "qty dividend periods percent","qty price qty price costs",
        "qty buy costs rate","qty buy costs rate goal","amount percent months deposit",
        "amount percent periods percent reinvest","from fx rate",
        "amount qty rate min unit rate min unit","amount price rate min unit",
        "amount percent years","amount percent costs","amount percent percent costs",
        "amount deduction percent paid","face percent price")
    return keys[t].split(" ")[i]
}

internal fun inputHelp(kind:String)=when(kind){
    "qty"->"Количество целых единиц или долей. Например, 1 или 0,1. Это не сумма денег.|Enter units or fractions, such as 1 or 0.1, not a cash amount.|Бүтүн же бөлчөк санын жазыңыз. Мисалы, 1 же 0,1."
    "sold"->"Проданная часть не может превышать покупку. Пусто — продано всё.|Leave blank to sell all units. Cannot exceed units bought.|Бош болсо баары сатылат. Алган сандан ашпайт."
    "buy"->"Сколько заплатили за все единицы до комиссии. Не добавляйте сюда отдельные сборы.|Total paid for all units before fees. Do not count fees twice.|Комиссиясыз бардык бирдикке төлөнгөн сумма."
    "sale"->"Сколько получите за все продаваемые единицы до вычета расходов.|Gross proceeds for all units sold before fees and taxes.|Чыгымдарды алып салганга чейинки сатуу суммасы."
    "price"->"Стоимость одной единицы. Например, при 5 акциях за 10 цена одной равна 2.|Price of one unit. Five shares for 10 means a price of 2.|Бир даана баасы. 5 акция 10 болсо, бирөө 2."
    "orders"->"Сколько отдельных заявок вы подали. Одна заявка на 50 акций — это 1 ордер.|Number of separate orders. One order for 50 shares counts as 1.|Өтүнмөлөрдүн саны. 50 акцияга бир өтүнмө — 1 ордер."
    "min"->"Нижняя граница комиссии за один ордер. Если процент дал 0,40, а минимум равен 1, брокер возьмёт 1. Доплаты зависят от тарифа.|Fee floor per order. If the percentage gives 0.40 and the minimum is 1, the fee is 1 before applicable extras.|Ар ордерге эң аз акы. Пайыз 0,40 болсо, минимум 1 болсо, акы 1 болот."
    "unit"->"Сбор за одну единицу. При ставке 0,04 за 5 акций получится 0,20.|Fee per unit. At 0.04 per share, 5 shares cost 0.20 in fees.|Бир даанага акы. 0,04 болсо 5 акцияга 0,20."
    "flat"->"Постоянная доплата за каждый ордер независимо от суммы. Два ордера по 1 добавят 2.|A fixed extra for each order. Two orders at 1 add 2.|Ар бир ордерге туруктуу акы. Эки ордерге 1ден болсо 2."
    "tax"->"Укажите готовую сумму налога в деньгах. Не вводите тот же налог ещё раз в процентах.|Enter a cash tax amount. Do not repeat the same tax as a percentage.|Салыктын суммасын жазыңыз. Пайыз менен кайра кошпоңуз."
    "rate"->"Процент от суммы операции. Для 0,4 % введите 0,4. При сумме 1000 это 4 до применения лимитов.|Percentage of the amount. Enter 0.4 for 0.4%. On 1000 that is 4 before limits.|Суммадан пайыз. 0,4% үчүн 0,4 жазыңыз. 1000ден 4 болот."
    "cap"->"Верхний предел комиссии за ордер. Оставьте пустым, если предела нет.|Maximum fee per order. Leave blank for no cap.|Ордер акысынын жогорку чеги. Чек жок болсо бош калтырыңыз."
    "percent"->"Введите процент без знака %. Например, 10 означает одну десятую суммы.|Enter a percentage without %. For example, 10 means one tenth.|Пайызды % белгисиз жазыңыз. Мисалы, 10 — ондон бир."
    "dividend"->"Выплата на одну акцию за один раз до удержания налога.|Gross dividend per share per payment.|Бир төлөмдө бир акцияга салыкка чейинки дивиденд."
    "periods","months","years"->"Введите целое число за весь срок расчёта. Например, 12 месяцев или 4 выплаты.|Enter the total whole count for the calculation, e.g. 12 months or 4 payments.|Жалпы бүтүн санды жазыңыз. Мисалы, 12 ай же 4 төлөм."
    "goal"->"Желаемая прибыль сверх вложений после указанных расходов.|Desired profit above cost after the listed fees.|Чыгымдан кийин каалаган таза пайда."
    "costs"->"Общая сумма прочих расходов. Не дублируйте суммы, указанные отдельно.|Total other costs. Exclude amounts already entered separately.|Башка чыгымдардын суммасы. Өзүнчө жазылгандарды кайталабаңыз."
    "deposit"->"Пополнение в конце каждого месяца. Если пополнений нет, укажите 0.|Deposit at each month end. Enter 0 for none.|Ар айдын аягындагы салым. Жок болсо 0."
    "reinvest"->"Доля дохода, которую снова вкладываете. 100 означает весь доход.|Share of earnings invested again. 100 means all earnings.|Кайра салынган киреше үлүшү. 100 — баары."
    "fx"->"Сколько единиц второй валюты дают за одну единицу первой.|Units of the target currency for one unit of the source currency.|Баштапкы валютанын бирдигине канча экинчи валюта туура келет."
    "deduction"->"Сумма, на которую уменьшается облагаемый доход.|Amount deducted from taxable income.|Салык салынуучу кирешеден алынуучу сумма."
    "paid"->"Уже удержанный налог уменьшает сумму к доплате.|Tax already paid reduces the amount still due.|Төлөнгөн салык калган сумманы азайтат."
    "face"->"Номинальная стоимость одной облигации. На неё начисляется купон.|Bond face value used to calculate its coupon.|Купон эсептелүүчү облигациянын номиналы."
    "parts"->"Введите суммы через точку с запятой, кроме последней. Остаток считается автоматически.|Separate amounts with semicolons. The last is calculated automatically.|Суммаларды үтүрлүү чекит менен бөлүңүз. Акыркысы өзү эсептелет."
    "units"->"Укажите количество для каждого ордера через точку с запятой, кроме последнего.|Enter quantities separated by semicolons, except the final order.|Акыркысынан башка ар ордердин санын үтүрлүү чекит менен бөлүңүз."
    "alert"->"Значение, при котором должен сработать выбранный сигнал.|Value that triggers the selected alert.|Белги иштей турган маани."
    else->"Введите сумму в указанной валюте. Копейки можно отделить точкой или запятой.|Enter an amount in the currency shown. Either decimal separator works.|Көрсөтүлгөн валютада сумманы жазыңыз. Чекит же үтүр колдонсо болот."
}

@Composable
fun HelpIcon(title:String,body:String,tr:(String)->String){
    var visible by remember(title){mutableStateOf(false)}
    val hint=tr("Пояснение|Explanation|Түшүндүрмө")+" · "+title
    IconButton(onClick={visible=true},modifier=Modifier.semantics{contentDescription=hint}){
        Text("ⓘ",color=MaterialTheme.colorScheme.primary,fontSize=20.sp)
    }
    if(visible)AlertDialog(onDismissRequest={visible=false},title={Text(title)},text={Text(body)},
        confirmButton={TextButton(onClick={visible=false}){Text(tr("Понятно|Got it|Түшүнүктүү"))}})
}

@Composable
fun NumberInput(raw:String,label:String,kind:String,currency:String,tr:(String)->String,
    modifier:Modifier=Modifier.fillMaxWidth(),locked:Boolean=false,help:String="",change:(String)->Unit){
    val sequence=kind=="parts" || kind=="units"
    val integer=kind in listOf("orders","periods","months","years")
    val suffix=when{
        kind=="qty" || kind=="sold"->currency.ifBlank{tr("шт.|units|даана")}
        integer || sequence->""
        kind=="percent" || kind=="rate" || kind=="reinvest" || label.contains('%')->"%"
        else->currency
    }
    val title=label.removeSuffix(" %").removeSuffix(",").trim()
    var focused by remember{mutableStateOf(false)}
    var select by remember{mutableStateOf(false)}
    var selection by remember{mutableStateOf(TextRange.Zero)}
    val shown=if(focused || sequence)raw else compactAmount(raw)
    LaunchedEffect(focused){
        if(focused && raw.toBigDecimalOrNull()?.signum()==0){
            selection=TextRange(0,raw.length)
            select=true
        }
    }
    OutlinedTextField(value=TextFieldValue(shown,if(select)TextRange(0,shown.length) else selection),
        onValueChange={input->
            val s=input.text
            val valid=when{
                sequence->s.matches(Regex("[0-9.,; ]{0,512}"))
                integer->s.matches(Regex(if(kind=="orders")"[0-9]{0,3}" else "[0-9]{0,4}"))
                else->s.matches(Regex("[0-9]{0,30}([.,][0-9]{0,30})?"))
            }
            if(valid){
                select=false
                selection=input.selection
                if(s!=shown)change(s)
            }
        },modifier=modifier.padding(vertical=4.dp).onFocusChanged{focused=it.isFocused;if(!focused)select=false},
        readOnly=locked,singleLine=true,shape=RoundedCornerShape(14.dp),
        label={Text(title,style=MaterialTheme.typography.bodySmall)},
        placeholder={Text(when(kind){"qty"->tr("Например, 1 или 0,1|E.g. 1 or 0.1|Мисалы, 1 же 0,1");"parts","units"->"2; 3";else->"0"})},
        suffix={if(suffix.isNotBlank())Text(suffix,style=MaterialTheme.typography.labelMedium)},
        trailingIcon={HelpIcon(title,help.ifBlank{tr(inputHelp(kind))},tr)},
        keyboardOptions=KeyboardOptions(keyboardType=when{integer->KeyboardType.Number;sequence->KeyboardType.Text;else->KeyboardType.Decimal}))
}
