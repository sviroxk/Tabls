package kg.tabls

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.*

@Composable
fun BackupPanel(rows:List<Entry>,plans:String,tr:(String)->String,accept:(List<Entry>,String)->Unit):Pair<()->Unit,()->Unit>{
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var destination by remember{mutableStateOf<android.net.Uri?>(null)}
    var encrypted by remember{mutableStateOf<String?>(null)}
    var prompt by remember{mutableStateOf(false)}
    var password by remember{mutableStateOf("")}
    var repeatPassword by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf(false)}
    fun reset(){
        password=""
        repeatPassword=""
        encrypted=null
        destination=null
        prompt=false
        error=false
    }
    fun message(label:String)=Toast.makeText(ctx,tr(label),Toast.LENGTH_LONG).show()
    fun perform(job:suspend ()->Unit){
        if(busy)return
        busy=true
        scope.launch{
            try{job();reset()}
            catch(cancel:CancellationException){throw cancel}
            catch(_:Exception){
                error=true
                if(destination==null && encrypted==null)message("Ошибка файла|File error|Файл катасы")
            } finally{busy=false}
        }
    }
    fun write(uri:android.net.Uri,secret:CharArray?){
        perform{
            withContext(Dispatchers.IO){
                try{
                    val json=backup(rows,plans)
                    val data=if(secret==null)json else BackupCrypto.encrypt(json,secret)
                    require(data.length<=32000000)
                    requireNotNull(ctx.contentResolver.openOutputStream(uri,"wt")).use{it.write(data.toByteArray())}
                }finally{secret?.fill(0.toChar())}
            }
            message("Копия сохранена|Backup saved|Көчүрмө сакталды")
        }
    }
    suspend fun parse(text:String){
        val pair=withContext(Dispatchers.Default){decode(text) to mergedPlans(text,plans)}
        accept(pair.first,pair.second)
    }
    val plain=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->
        if(uri!=null)write(uri,null)
    }
    val secure=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->
        if(uri!=null){reset();destination=uri}
    }
    val restore=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){
            reset()
            scope.launch{
                busy=true
                try {
                    val text=withContext(Dispatchers.IO){
                        requireNotNull(ctx.contentResolver.openInputStream(uri)).bufferedReader().use{reader->
                            val out=StringBuilder()
                            val buf=CharArray(8192)
                            while(true){
                                val n=reader.read(buf)
                                if(n<0)break
                                out.append(buf,0,n)
                                require(out.length<=32000000)
                            }
                            out.toString()
                        }
                    }
                    if(BackupCrypto.protected(text))encrypted=text else parse(text)
                }catch(_:Exception){message("Проверь файл копии|Check backup file|Файлды текшериңиз")}
                finally{busy=false}
            }
        }
    }
    if(prompt)AlertDialog(onDismissRequest={reset()},title={Text(tr("Резервная копия|Backup|Көчүрмө"))},
        text={Text(tr("Выбери файл, затем задай пароль. Если потеряешь пароль, восстановить данные не получится. Обычный JSON читается без пароля.|Choose a file, then set a password. Lost passwords cannot be recovered. Plain JSON is readable by anyone.|Файл тандап сырсөз коюңуз. Сырсөз калыбына келбейт. JSON ачык сакталат."))},
        confirmButton={Button(onClick={reset();secure.launch("Tabls.tabls")}){Text(tr("С паролем|Password|Сырсөз менен"))}},
        dismissButton={TextButton(onClick={reset();plain.launch("Tabls.json")}){Text(tr("Открытый JSON|Plain JSON|Ачык JSON"))}})
    val saving=destination!=null
    if(saving || encrypted!=null || busy)AlertDialog(onDismissRequest={if(!busy)reset()},
        title={Text(tr(if(busy)"Обработка…|Working…|Иштөө…" else "Пароль копии|Backup password|Көчүрмө сырсөзү"))},
        text={
            Column(Modifier.verticalScroll(rememberScrollState())){
                if(busy)LinearProgressIndicator()
                else{
                    OutlinedTextField(password,{password=it;error=false},singleLine=true,visualTransformation=PasswordVisualTransformation(),label={Text(tr("Не менее 8 знаков|At least 8 characters|8 белгиден кем эмес"))})
                    if(saving)OutlinedTextField(repeatPassword,{repeatPassword=it},singleLine=true,visualTransformation=PasswordVisualTransformation(),label={Text(tr("Повторить пароль|Confirm password|Кайталаңыз"))})
                    if(error)Text(tr("Неверный пароль или ошибка файла|Wrong password or file error|Сырсөз же файл катасы"),color=MaterialTheme.colorScheme.error)
                }
            }
        },confirmButton={
            Button(enabled=!busy && password.length>=8 && (!saving || password==repeatPassword),onClick={
                val chars=password.toCharArray()
                if(saving)write(requireNotNull(destination),chars)
                else perform{
                    val file=requireNotNull(encrypted)
                    val text=withContext(Dispatchers.Default){
                        try{BackupCrypto.decrypt(file,chars)}finally{chars.fill(0.toChar())}
                    }
                    parse(text)
                }
            }){Text("OK")}
        },dismissButton={TextButton(enabled=!busy,onClick={reset()}){Text(tr("Отмена|Cancel|Жокко чыгаруу"))}})
    return Pair({prompt=true},{restore.launch(arrayOf("*/*"))})
}
