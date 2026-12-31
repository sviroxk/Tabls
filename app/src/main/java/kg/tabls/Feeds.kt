package kg.tabls

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation

@Composable
fun FeedSetup(tr:(String)->String,finish:()->Unit){
    val ctx=LocalContext.current
    val prefs=remember{ctx.getSharedPreferences("feedSettings",0)}
    val vault=remember{Vault(ctx)}
    val keys=remember{mutableStateMapOf<String,String>()}
    var error by remember{mutableStateOf(false)}
    var auto by remember{mutableStateOf(prefs.getBoolean("live",true))}
    var backup by remember{mutableStateOf(prefs.getBoolean("fallback",true))}
    var stocks by remember{mutableStateOf(prefs.getString("stock","Finnhub")!!)}
    var fx by remember{mutableStateOf(prefs.getString("fx","Twelve FX")!!)}
    fun skip(){prefs.edit().putBoolean("introduced",true).apply();finish()}
    AlertDialog(onDismissRequest={skip()},title={Text(tr("Котировки и API|Quotes and API|Баалар жана API"))},
        text={Column(Modifier.verticalScroll(rememberScrollState())){
            Text(tr("Finnhub — акции США. Twelve Data — акции и валюты. Для Coinbase и справочных курсов ключ не нужен.|Finnhub for US stocks. Twelve Data for stocks and FX. Coinbase and reference rates need no key.|Finnhub АКШ акциялары үчүн. Twelve Data акциялар жана валюталар үчүн. Coinbase жана маалымдама курстарга ачкыч кереги жок."))
            for(name in listOf("Finnhub","Twelve Data")){
                OutlinedTextField(keys[name].orEmpty(),{keys[name]=it.trim().take(256)},Modifier.fillMaxWidth(),
                    label={Text(name)},placeholder={Text(if(prefs.contains(name) && keys[name]==null) "••••••••" else "API")},
                    singleLine=true,visualTransformation=PasswordVisualTransformation())
                if(prefs.contains(name))TextButton(onClick={keys[name]=""}){
                    Text(if(keys[name]=="")tr("Будет удалён|Will be removed|Өчүрүлөт") else tr("Удалить ключ|Remove key|Ачкычты өчүрүү"))
                }
            }
            Text(tr("Ключи шифруются на устройстве. Изменить их можно в «Ещё».|Keys are encrypted locally. Edit in More.|Ачкычтар түзмөктө шифрленет. «Дагы» бөлүмүндө өзгөртүңүз."),style=MaterialTheme.typography.bodySmall)
            TextButton(onClick={stocks=if(stocks=="Finnhub")"Twelve Data" else "Finnhub"}){Text(tr("Акции|Stocks|Акциялар")+" · "+stocks)}
            TextButton(onClick={fx=when(fx){"Twelve FX"->"Frankfurter";"Frankfurter"->"НБКР";else->"Twelve FX"}}){Text(tr("Валюты|FX|Валюталар")+" · "+fx)}
            Row{Text(tr("Резервный источник|Fallback|Кошумча булак"),Modifier.weight(1f));Switch(backup,{backup=it})}
            Row{Text(tr("Автообновление|Auto refresh|Автожаңыртуу"),Modifier.weight(1f));Switch(auto,{auto=it})}
            if(error)Text(tr("Не удалось сохранить|Save failed|Сактоо мүмкүн эмес"),color=MaterialTheme.colorScheme.error)
        }},
        dismissButton={TextButton(onClick={skip()}){Text(tr("Закрыть|Close|Жабуу"))}},
        confirmButton={Button(onClick={
            error=runCatching{
                val edit=prefs.edit()
                for((name,key) in keys)if(key.isBlank())edit.remove(name) else edit.putString(name,vault.seal(key))
                fun has(name:String)=keys[name]?.isNotBlank()?:prefs.contains(name)
                val other=if(stocks=="Finnhub")"Twelve Data" else "Finnhub"
                edit.putString("stock",if(!has(stocks)&&has(other))other else stocks)
                if(fx=="Twelve FX" && !has("Twelve Data"))edit.remove("fx") else edit.putString("fx",fx)
                edit.putBoolean("live",auto).putBoolean("fallback",backup).putBoolean("introduced",true).apply()
                finish()
            }.isFailure
        }){Text(tr("Сохранить|Save|Сактоо"))}})
}
