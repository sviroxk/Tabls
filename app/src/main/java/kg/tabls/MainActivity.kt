package kg.tabls

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.RoundingMode.HALF_UP
import java.text.DecimalFormat
import java.util.Locale

private val labels = listOf(R.string.qty, R.string.buy, R.string.sale, R.string.rate,
    R.string.minimum, R.string.unit, R.string.fixed, R.string.tax)
private val sample = arrayOf("5","10","20","0.40","1","0.04","0","0")

class MainActivity : ComponentActivity() {
    private external fun compute(values: Array<String>): String?

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        System.loadLibrary("tabls")
        enableEdgeToEdge()
        setContent {
            var dark by rememberSaveable { mutableStateOf(true) }
            val colors = if (dark) darkColorScheme(background = Color.Black,
                surface = Color(0xFF151515), primary = Color(0xFFA6C69B))
            else lightColorScheme(background = Color(0xFFFAF9F6),
                surface = Color(0xFFEEEDE9), primary = Color(0xFF405E36))
            MaterialTheme(colorScheme = colors) {
                Calculator({ dark = !dark }, ::compute)
            }
        }
    }
}

@Composable
private fun Calculator(theme: () -> Unit, calculate: (Array<String>) -> String?) {
    var data by rememberSaveable { mutableStateOf(sample.copyOf()) }
    var currency by rememberSaveable { mutableStateOf("USD") }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var each by rememberSaveable { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    val result = remember(data, each) {
        val args = data.map { it.replace(',', '.') }.toTypedArray()
        if (each) {
            val q = args[0].toBigDecimalOrNull()
            for (i in 1..2) {
                val price = args[i].toBigDecimalOrNull()
                args[i] = if (q == null || price == null) "" else
                    q.multiply(price).stripTrailingZeros().toPlainString()
            }
        }
        calculate(args)?.split(';')
    }
    val fmt = remember { DecimalFormat("#,##0.00").apply { roundingMode = HALF_UP } }
    fun money(i: Int): String {
        val value = result?.get(i)?.toBigDecimal() ?: return "—"
        val text = if (value.signum()!=0 && value.abs()<BigDecimal("0.005"))
            value.stripTrailingZeros().toPlainString() else fmt.format(value)
        return "$text $currency"
    }
    val profit = result?.get(5)?.toBigDecimal()
    val accent = if ((profit?.signum() ?: 0)<0) c.error else c.primary
    Column(Modifier.fillMaxSize().background(c.background).safeDrawingPadding().imePadding()
        .verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tabls", Modifier.weight(1f), color = c.onBackground, fontSize = 26.sp)
            TextButton(onClick = theme) { Text(stringResource(R.string.theme)) }
        }
        Text(stringResource(R.string.title), color = c.onBackground, fontSize = 22.sp)
        Text(stringResource(R.string.profit), color = c.onSurfaceVariant)
        Text(money(5), color = accent, fontSize = 36.sp, lineHeight = 40.sp)
        if (result != null && profit != null) {
            val percent = profit.movePointRight(2).divide(result[3].toBigDecimal(),2,HALF_UP)
            Text(fmt.format(percent)+" %", color = accent, fontSize = 19.sp)
        } else Text(stringResource(R.string.invalid), color = c.error)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.currency), Modifier.weight(1f), color = c.onBackground)
            OutlinedTextField(currency, {
                if (it.matches(Regex("[a-zA-Z]{0,5}"))) currency = it.uppercase(Locale.ROOT)
            }, Modifier.width(120.dp), singleLine = true)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.each), Modifier.weight(1f), color = c.onBackground)
            Switch(checked = each, onCheckedChange = { each = it })
        }
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                for (i in labels.indices) {
                    if (i == 3) {
                        Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }
                            .padding(vertical = 16.dp)) {
                            Text(stringResource(R.string.fees)+if (expanded) " −" else " +",
                                Modifier.weight(1f), color = c.primary)
                            Text(money(2), color = c.primary)
                        }
                        if (!expanded) break
                    }
                    val name = stringResource(if (each && i==1) R.string.bought
                        else if (each && i==2) R.string.sold else labels[i])
                    Row(Modifier.heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.weight(1.2f))
                        BasicTextField(data[i], { next ->
                            if (next.matches(Regex("[0-9]{0,30}([.,][0-9]{0,30})?")))
                                data = data.copyOf().also { it[i] = next }
                        }, Modifier.weight(1f).semantics { contentDescription = name }.padding(vertical = 14.dp),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = c.onSurface, textAlign = TextAlign.End),
                            singleLine = true, cursorBrush = SolidColor(c.primary),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    }
                    HorizontalDivider(color = c.onSurface.copy(alpha = 0.12f))
                }
                if (expanded) {
                    Text(stringResource(R.string.note), Modifier.padding(vertical = 12.dp))
                    Text(stringResource(R.string.bought)+"  "+money(0))
                    Text(stringResource(R.string.sold)+"  "+money(1), Modifier.padding(vertical = 12.dp))
                }
            }
        }
        Text(stringResource(R.string.cost)+"   "+money(3), color = c.onSurfaceVariant)
        Text(stringResource(R.string.proceeds)+"   "+money(4), color = c.onBackground, fontSize = 21.sp)
        Row {
            TextButton(onClick = { data = sample.copyOf(); each=false; currency="USD" }) {
                Text(stringResource(R.string.example))
            }
            TextButton(onClick = { data = Array(8) { if(it<3) "" else "0" }; expanded=true }) {
                Text(stringResource(R.string.reset))
            }
        }
    }
}
