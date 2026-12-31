package kg.tabls

import java.math.BigDecimal as D
import java.math.MathContext
import java.math.RoundingMode

val mc = MathContext(90, RoundingMode.HALF_UP)
private val zero = D.ZERO
private val one = D.ONE
private fun D.over(x: D): D { require(x.signum()>0); return divide(x,mc) }
private fun D.pct() = movePointLeft(2)
private fun D.periods(): Int = intValueExact().also { require(it in 0..1200) }
private fun D.rate(): D = also { require(it in zero..D("100")) }.pct()
fun String.decimal(): D {
    val s = replace(',','.')
    require(s.matches(Regex("[0-9]{0,30}([.][0-9]{0,30})?")))
    return s.toBigDecimal()
}
data class Tool(val name:String,val inputs:String,val defaults:String,val output:String,val unit:String="",val compute:(List<D>)->D) {
    val fields = inputs.split(';')
    val initial = defaults.split(' ')
}
private fun price(values:List<D>, goal:D):D {
    val (quantity,purchase,costs,salePercent)=values
    val noFee=OrderFee(zero,zero,zero,zero)
    return TargetPrice(quantity,purchase,costs,goal,noFee,noFee.copy(percent=salePercent)).minimumPrice(90)
}
val tools = listOf(
    Tool("Продажа|Sale|Сатуу","Количество|Quantity|Саны;Покупка|Purchase|Сатып алуу;Продажа|Sale|Сатуу","5 10 20","Прибыль|Profit|Пайда"){it[2]-it[1]},
    Tool("Комиссия|Fees|Комиссия","Количество|Quantity|Саны;Сумма|Amount|Сумма;Ставка %|Rate %|Чен %;Минимум|Minimum|Минимум;За единицу|Per unit|Бир даанага;Фиксированная|Flat fee|Туруктуу төлөм;Равные ордера|Equal orders|Бирдей ордерлер","5 10 0.4 1 0.04 0 1","За все ордера|Total fees|Жалпы комиссия"){
        val n=it[6].periods(); require(n>0)
        maxOf(it[1]*it[2].pct(),it[3]*it[6])+it[0]*it[4]+it[5]*it[6]
    },
    Tool("Дивиденды|Dividends|Дивиденддер","Количество|Quantity|Саны;На акцию|Per share|Бир акцияга;Выплат|Payments|Төлөм саны;Налог %|Tax %|Салык %","100 0.5 4 10","После налога|Net dividends|Салыктан кийин"){
        it[0]*it[1]*it[2].periods().toBigDecimal()*(one-it[3].rate())
    },
    Tool("Усреднение|Average cost|Орточо баа","Количество 1|Quantity 1|Саны 1;Цена 1|Price 1|Баасы 1;Количество 2|Quantity 2|Саны 2;Цена 2|Price 2|Баасы 2;Все комиссии|Total fees|Комиссиялар","5 10 5 6 0","Средняя цена|Average price|Орточо баа"){
        (it[0]*it[1]+it[2]*it[3]+it[4]).over(it[0]+it[2])
    },
    Tool("Безубыточность|Break-even|Чыгымсыз баа","Количество|Quantity|Саны;Сумма покупки|Purchase total|Сатып алуу суммасы;Прочие расходы|Other costs|Башка чыгымдар;С продажи %|Sale fee %|Сатуудан %","5 10 2.4 0","Цена за единицу|Unit price|Бирдик баасы"){price(it,zero)},
    Tool("Цель|Target profit|Максат","Количество|Quantity|Саны;Сумма покупки|Purchase total|Сатып алуу суммасы;Прочие расходы|Other costs|Башка чыгымдар;С продажи %|Sale fee %|Сатуудан %;Цель прибыли|Profit goal|Пайда максаты","5 10 2.4 0 7.6","Цена за единицу|Unit price|Бирдик баасы"){price(it,it[4])},
    Tool("Сложный процент|Compound interest|Татаал пайыз","Капитал|Capital|Капитал;Годовых %|Annual %|Жылдык %;Месяцев|Months|Айлар;Взнос в конце месяца|End of month deposit|Ай аягындагы салым","1000 12 12 10","Итог|Balance|Жыйынтык"){
        val factor=one+it[1].pct().over(D("12"))
        var sum=it[0]
        repeat(it[2].periods()){ _ -> sum=sum.multiply(factor,mc)+it[3] }
        sum
    },
    Tool("Реинвестирование|Reinvestment|Кайра салым","Капитал|Capital|Капитал;За период %|Return per period %|Мөөнөткө %;Периодов|Periods|Мөөнөттөр;Налог %|Tax %|Салык %;Реинвестировать %|Reinvest %|Кайра салуу %","1000 5 5 10 100","Вложенный капитал|Invested balance|Салынган капитал"){
        it[0]*(one+it[1].pct()*(one-it[3].rate())*it[4].rate()).pow(it[2].periods(),mc)
    },
    Tool("Валюты|Currency|Валюта","Исходная сумма|Source amount|Баштапкы сумма;Курс за единицу|Rate per unit|Бирдик курсу;Комиссия %|Fee %|Комиссия %","10 87.45 0","В целевой валюте|Converted amount|Которулган сумма"){
        it[0]*it[1]*(one-it[2].rate())
    },
    Tool("Брокеры|Compare brokers|Брокерлер","Сумма ордера|Order amount|Ордер суммасы;Количество|Quantity|Саны;A %;A min;A / шт.|A / unit|A / даана;B %;B min;B / шт.|B / unit|B / даана","1000 500 0.4 1 0.04 0 0.5 0.04","Комиссия A минус B|Fee A minus B|А менен B айырмасы"){
        maxOf(it[0]*it[2].pct(),it[3])+it[1]*it[4]-maxOf(it[0]*it[5].pct(),it[6])-it[1]*it[7]
    },
    Tool("Сколько купить|Buying power|Канча сатып алса болот","Бюджет|Budget|Бюджет;Цена|Price|Баасы;Комиссия %|Fee %|Комиссия %;Минимум|Minimum|Минимум;За единицу|Per unit|Бир даанага","100 10 0.4 1 0.04","Целых единиц|Whole units|Бүтүн бирдиктер"," "){
        require(it[1]>zero)
        minOf((it[0]-it[3]).divideToIntegralValue(it[1]+it[4]),it[0].divideToIntegralValue(it[1]*(one+it[2].pct())+it[4])).max(zero)
    },
    Tool("Инфляция|Inflation|Инфляция","Будущая сумма|Future value|Келечектеги сумма;Инфляция в год %|Annual inflation %|Жылдык инфляция %;Лет|Years|Жыл","110 10 1","В сегодняшних ценах|Present value|Бүгүнкү баа"){
        it[0].over((one+it[1].pct()).pow(it[2].periods(),mc))
    },
    Tool("Риск|Risk|Тобокелдик","Вложено|Investment|Салым;Падение %|Decline %|Төмөндөө %;Расходы|Costs|Чыгымдар","100 15 2","Возможная потеря|Potential loss|Мүмкүн болгон жоготуу"){
        it[0]*it[1].rate()+it[2]
    },
    Tool("Сценарии|Scenarios|Сценарийлер","Вложено|Investment|Салым;Рост %|Increase %|Өсүш %;Падение %|Decline %|Төмөндөө %;Расходы|Costs|Чыгымдар","100 20 5 2","Итоговая прибыль|Net profit|Таза пайда"){
        it[0]*((one+it[1].pct())*(one-it[2].rate())-one)-it[3]
    },
    Tool("Налог|Tax|Салык","Доход|Income|Киреше;Вычеты|Deductions|Чегерүүлөр;Ставка %|Rate %|Чен %;Уже удержано|Withheld|Кармап калган","100 20 10 3","К доплате|Tax due|Төлөнө турган салык"){
        ((it[0]-it[1]).max(zero)*it[2].rate()-it[3]).max(zero)
    },
    Tool("Облигации|Bonds|Облигациялар","Номинал|Face value|Номинал;Купон в год %|Annual coupon %|Жылдык купон %;Цена покупки|Purchase price|Сатып алуу баасы","1000 8 950","Текущая доходность|Current yield|Учурдагы кирешелүүлүк","%"){
        (it[0]*it[1]).over(it[2])
    }
)

// Enter all but the final order's gross value. The remainder closes the position.
fun orderValues(total:D,parts:String):List<D> {
    if(parts.isBlank()) return listOf(total)
    val values=parts.split(';').map {it.trim().decimal().also{v->require(v>zero)}}
    val rest=total-values.fold(zero,D::add)
    require(rest>zero && values.size<100)
    return values+rest
}
fun adjustOrders(r:List<D>,v:List<D>,buy:String,sell:String):List<D>{
    fun extra(total:D,parts:String):D{
        val orders=orderValues(total,parts)
        if(orders.size==1)return zero
        fun base(amount:D)=maxOf(v[4],amount*v[3].pct())+v[6]
        return orders.sumOf{base(it)}-base(total)
    }
    val a=extra(r[6],buy)
    val b=extra(r[7],sell)
    return listOf(r[0]+a,r[1]+b,r[2]+a+b,r[3]+a,r[4]-b,r[5]-a-b,r[6],r[7])
}
