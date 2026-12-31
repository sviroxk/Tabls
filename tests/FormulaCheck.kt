package kg.tabls

import org.junit.Test
import java.math.BigDecimal as D

class FormulaCheck {
    private fun verify(tool:Int,inputs:String,expected:String,fees:String=""){
        val fields=inputs.split(" ")
        val e=Entry(tool,"ABC","USD",fields,flow=fees.split(" ").let{it+List(6-it.size){""}})
        val actual=toolResult(e,fields.map{D(it)})
        check(actual.subtract(D(expected)).abs()<D("0.000000001")){"$tool $actual vs $expected"}
    }
    @Test fun ordersAndIncome(){
        verify(1,"500 1000 0.4 1 0.04 0 5","25")
        verify(2,"8 2 3 25","33","1")
        verify(3,"2 10 2 20 2","16","1")
        verify(4,"2 20 0 0","10")
        verify(5,"2 20 0 0 5","12.5")
    }
    @Test fun growthAndConversion(){
        verify(6,"100 12 2 10","122.11")
        verify(7,"100 10 2 0 100","121")
        verify(8,"20 80 1","1582","2")
        verify(9,"100 2 1 2 0.5 0.5 1 0.25","1.5")
        verify(10,"100 10 0 1 0","9")
        verify(11,"121 10 2","100")
    }
    @Test fun risksAndBonds(){
        verify(12,"200 10 1","24.8","0 1 1")
        verify(13,"200 10 10 3","-5")
        verify(14,"500 100 10 15","25")
        verify(15,"1000 6 990","6","10")
    }
}
