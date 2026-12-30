package kg.tabls

import android.app.Activity
import android.app.KeyguardManager
import android.os.Build
import android.os.SystemClock
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay

@Composable
fun MainActivity.PrivateApp(body:@Composable (()->Unit,@Composable ((String)->String)->Unit)->Unit){
    val prefs=remember{getSharedPreferences("settings",0)}
    var theme by remember{mutableIntStateOf(prefs.getInt("style",2))}
    var accent by remember{mutableIntStateOf(prefs.getInt("accent",0))}
    var secure by remember{mutableStateOf(prefs.getBoolean("secure",false))}
    var protect by remember { mutableStateOf(prefs.getBoolean("protect",false)) }
    var locked by remember {mutableStateOf(protect)}
    var hidden by remember {mutableStateOf(false)}
    var requesting by remember {mutableStateOf(false)}
    var seconds by remember {mutableIntStateOf(prefs.getInt("seconds",60))}
    val kg=remember{getSystemService(KeyguardManager::class.java)}
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){
        requesting=false
        if(it.resultCode==Activity.RESULT_OK){lastTouch=SystemClock.elapsedRealtime();locked=false}
    }
    fun unlock(){
        if(requesting)return
        requesting=true
        if(Build.VERSION.SDK_INT>=30){
            val prompt=android.hardware.biometrics.BiometricPrompt.Builder(this)
                .setTitle("Tabls")
                .setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build()
            prompt.authenticate(android.os.CancellationSignal(),mainExecutor,
                object:android.hardware.biometrics.BiometricPrompt.AuthenticationCallback(){
                    override fun onAuthenticationSucceeded(result:android.hardware.biometrics.BiometricPrompt.AuthenticationResult){
                        lastTouch=SystemClock.elapsedRealtime();requesting=false;locked=false
                    }
                    override fun onAuthenticationError(code:Int,errStr:CharSequence){requesting=false}
                })
        }else{
            @Suppress("DEPRECATION")
            val intent=kg.createConfirmDeviceCredentialIntent("Tabls","")
            if(intent!=null)launcher.launch(intent) else requesting=false
        }
    }
    SideEffect {
        val flag=WindowManager.LayoutParams.FLAG_SECURE
        if(secure || protect)window.addFlags(flag) else window.clearFlags(flag)
    }
    DisposableEffect(protect){
        val observer=LifecycleEventObserver{_,event->
            if(event==Lifecycle.Event.ON_STOP && protect && !requesting)locked=true
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(protect,seconds){
        while(protect){
            delay(1000)
            if(!requesting && SystemClock.elapsedRealtime()-lastTouch>=seconds*1000L)locked=true
        }
    }
    val dark=theme==1 || theme==2 || (theme==3 && isSystemInDarkTheme())
    val palette=if(dark)listOf(0xffa6c69b,0xffa6b9d2,0xffc9b9de,0xffd1ba96) else listOf(0xff405e36,0xff345580,0xff644881,0xff755421)
    val colors=if(dark)darkColorScheme(background=if(theme==2)Color.Black else Color(0xff111315),surface=if(theme==2)Color(0xff181a1c) else Color(0xff212427),primary=Color(palette[accent]))
        else lightColorScheme(background=Color(0xfff2f4f2),surface=Color(0xffffffff),primary=Color(palette[accent]))
    fun style(n:Int){theme=n;prefs.edit().putInt("style",n).apply()}
    val retained=androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val type=Typography()
    MaterialTheme(colorScheme=colors,typography=Typography(
        labelLarge=type.labelLarge.copy(fontSize=16.sp,lineHeight=21.sp),
        bodyLarge=type.bodyLarge.copy(fontSize=17.sp,lineHeight=23.sp),
        bodyMedium=type.bodyMedium.copy(fontSize=16.sp,lineHeight=22.sp)
    )){
        if(locked || hidden){
            Surface(Modifier.fillMaxSize(),color=colors.background){
                Box(contentAlignment=Alignment.Center){
                    Button(onClick={hidden=false;if(locked)unlock()}){Text("Tabls  •••")}
                }
            }
        }else retained.SaveableStateProvider("calculator"){body({style(if(dark)0 else 2)}){tr->
            Text(tr("Оформление|Appearance|Көрүнүш"),style=MaterialTheme.typography.titleLarge)
            val themes=listOf("Светлая|Light|Жарык","Тёмная|Dark|Караңгы","AMOLED","Системная|System|Тутум")
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                themes.forEachIndexed{i,n->
                    TextButton(onClick={style(i)},modifier=Modifier.weight(1f),contentPadding=PaddingValues(0.dp)){
                        Text(tr(n),color=if(theme==i)colors.primary else colors.onSurface)
                    }
                }
            }
            Row{palette.forEachIndexed{i,n->TextButton(onClick={accent=i;prefs.edit().putInt("accent",i).apply()}){Text(if(i==accent)"◉" else "●",color=Color(n),style=MaterialTheme.typography.headlineMedium)}}}
            Text(tr("Защита|Privacy|Коопсуздук"),style=MaterialTheme.typography.titleLarge)
            @Composable fun option(s:String,value:Boolean,action:(Boolean)->Unit){
                Row(verticalAlignment=Alignment.CenterVertically){Text(tr(s),Modifier.weight(1f));Switch(value,action)}
            }
            option("Блокировка устройства|Use device lock|Түзмөк кулпусу",protect){on->
                if(on && !kg.isDeviceSecure)Toast.makeText(this,tr("Сначала настрой PIN Android|Set Android PIN first|Алгач PIN коюңуз"),Toast.LENGTH_LONG).show()
                else {protect=on;prefs.edit().putBoolean("protect",on).apply();if(on){locked=true;unlock()}}
            }
            if(protect){
                Row{for(n in listOf(30,60,300,900))TextButton(onClick={seconds=n;prefs.edit().putInt("seconds",n).apply()}){Text((if(seconds==n)"✓ " else "")+"$n s")}}
            }else option("Запрет скриншотов|Block screenshots|Скриншотторго тыюу",secure){secure=it;prefs.edit().putBoolean("secure",it).apply()}
            TextButton(onClick={hidden=true}){Text(tr("Скрыть экран|Hide screen|Экранды жашыруу"))}
        }}
    }
}
