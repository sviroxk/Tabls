package kg.tabls

import org.json.JSONObject
import org.junit.Test
import java.util.Locale

class ProfileTest {
    private val ru=Locale.forLanguageTag("ru")
    @Test fun fieldCoverage(){
        for(i in tools.indices)for(k in (if(i==0)0..7 else tools[i].fields.indices)){
            val text=inputHelp(fieldKind(i,k))
            check(text.split('|').size==3)
        }
    }
    @Test fun localizedProfile(){
        val j=JSONObject("""{"country":"US","currency":"USD","ipo":"1999-01-22","finnhubIndustry":"Semiconductors","exchange":"NASDAQ NMS - GLOBAL MARKET","weburl":"https://www.nvidia.com"}""")
        val rows=profileRows(j,ru){it.substringBefore('|')}
        check(rows[0].value=="🇺🇸 США")
        check(rows[1].value=="Полупроводники")
        check(rows[2].value=="NASDAQ · Глобальный рынок")
        check(rows[3].value.contains("USD"))
        check(rows[4].value=="22 января 1999 года")
        check(rows[5].value=="nvidia.com")
        check(ipoDate("invalid",ru)=="invalid")
        check(countryName("KG",ru).startsWith("🇰🇬"))
    }
    @Test fun missingData(){
        check(profileRows(JSONObject("""{"weburl":"javascript:bad"}"""),ru){it}.isEmpty())
        check(metricsRows(JSONObject("""{"peTTM":null,"52WeekLow":10}"""),ru).size==1)
        check(annualRows(JSONObject(),ru).isEmpty())
        val row=annualRows(JSONObject("""{"data":[{"year":2025,"report":{"ic":[{"concept":"us-gaap_NetIncomeLoss","unit":"USD","value":-52}]}}]}"""),ru).single()
        check(row.value=="-52 USD")
    }
}
