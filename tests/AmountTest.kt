package kg.tabls

class AmountTest{
    @org.junit.Test fun roundTrip(){
        val e=Entry(0,"SPCX","USD",listOf("45","10","10","0.4","1","0.04","0","0"))
        val unit=e.changePriceMode(1,true).changePriceMode(2,true)
        check(unit.gross(1).compareTo("10".decimal())==0)
        check(decode(encode(listOf(unit))).single().changePriceMode(1,false).changePriceMode(2,false)==e)
        val changed=unit.copy(fields=unit.fields.toMutableList().also{it[1]="2"})
        check(changed.gross(1).compareTo("90".decimal())==0)
        check(e.copy(soldQty="3").changePriceMode(2,true).gross(2).compareTo("10".decimal())==0)
    }
    @org.junit.Test fun display(){
        check(compactAmount("9.99999999999999999999999999999")=="10")
        check(compactAmount("0.000000000000000000000001")=="0.000000000000000000000001")
        check(compactAmount("0.22222222222222222")=="0.22222222")
    }
}
