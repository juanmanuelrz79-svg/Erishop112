package mx.mandado

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(primary = Color(0xFF17695B), secondaryContainer = Color(0xFFFFD966),
                    background = Color(0xFFF3F8F6), surface = Color(0xFFF3F8F6), surfaceVariant = Color.White),
                shapes = Shapes(medium = RoundedCornerShape(24.dp))
            ) { App() }
        }
    }
}

fun mxn(v: Double) = "$%,.2f".format(java.util.Locale.US, v)

@Composable
fun Tarjeta(alTocar: () -> Unit = {}, contenido: @Composable ColumnScope.() -> Unit) =
    ElevatedCard(alTocar, Modifier.fillMaxWidth()) { Column(Modifier.animateContentSize().padding(16.dp), content = contenido) }

@Composable
fun Contador(titulo: String, valor: Int, rango: IntProgression, cambiar: (Int) -> Unit) =
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$titulo: $valor", Modifier.weight(1f).padding(top = 10.dp))
        FilledTonalButton({ cambiar((valor - rango.step).coerceAtLeast(rango.first)) }) { Text("−") }
        FilledTonalButton({ cambiar((valor + rango.step).coerceAtMost(rango.last)) }) { Text("+") }
    }

@Composable
fun App(vm: MainViewModel = viewModel()) {
    var pestana by remember { mutableIntStateOf(0) }
    var escaneando by remember { mutableStateOf(false) }
    val e = vm.estado.collectAsStateWithLifecycle().value
        ?: return Box(Modifier.fillMaxSize().safeDrawingPadding()) { CircularProgressIndicator() }
    if (escaneando) return Escaner(e.tienda, { escaneando = false }) { vm.guardar(it) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                listOf("🏠" to "Inicio", "🍽️" to "Menú", "🛒" to "Súper").forEachIndexed { i, (ico, t) ->
                    NavigationBarItem(pestana == i, { pestana = i }, { Text(ico) }, label = { Text(t) })
                }
            }
        },
        floatingActionButton = { if (pestana == 2) LargeFloatingActionButton({ escaneando = true }) { Text("📷", style = MaterialTheme.typography.headlineLarge) } }
    ) { margen ->
        LazyColumn(Modifier.padding(margen), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 120.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(if (e.enLinea) "🟢 En línea" else "🟠 Modo súper sin conexión")
                if (e.pendientes > 0) Text("Pendientes de subir: ${e.pendientes}")
            }
            when (pestana) {
                0 -> {
                    val resto = e.presupuesto - e.plan.total
                    item {
                        Text(if (resto >= 0) "Te sobran" else "Te faltan", style = MaterialTheme.typography.titleMedium)
                        Text(mxn(kotlin.math.abs(resto)) + " MXN", style = MaterialTheme.typography.displayMedium)
                    }
                    item { Tarjeta {
                        Contador("Presupuesto semanal $", e.presupuesto, 200..10000 step 100) { vm.poner(PRESUPUESTO, it) }
                        Contador("Personas", e.personas, 1..10) { vm.poner(PERSONAS, it) }
                        Contador("Días", e.dias, 1..7) { vm.poner(DIAS, it) }
                    } }
                    item { Text("Mi refri: toca lo que ya tienes suficiente") 
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            catalogo.forEach { FilterChip(it.id in e.refri, { vm.alternar(REFRI, it.id) }, { Text(it.nombre) }) }
                        }
                    }
                    item { Button({ pestana = 1 }, Modifier.fillMaxWidth().height(60.dp)) { Text("Armar mi semana") } }
                    item { Text("Compara tiendas", style = MaterialTheme.typography.titleLarge); Text("Datos de demostración. Precios de referencia, sujetos a cambio en sucursal.") }
                    items(e.comparativa) { (t, total) ->
                        Tarjeta({ vm.poner(TIENDA, t) }) {
                            Text((if (t == e.tienda) "✅ " else "") + t, style = MaterialTheme.typography.titleMedium)
                            Text(mxn(total) + if (t == e.comparativa.first().first) " · Más barata" else "")
                        }
                    }
                }
                1 -> {
                    if (e.plan.cambios) item { Text("Cambiamos algunos platillos para cuidar tu presupuesto.") }
                    if (e.plan.factorPorcion < 1) item { Text("Porciones al ${(e.plan.factorPorcion * 100).toInt()} %.") }
                    items(e.plan.comidas) { c ->
                        Tarjeta {
                            Text("Día ${c.dia + 1}, ${listOf("desayuno", "comida", "cena")[c.receta.momento]}")
                            Text("${c.receta.icono} ${c.receta.nombre}", style = MaterialTheme.typography.titleLarge)
                            Text("${mxn(c.costoPorcion)} por porción")
                        }
                    }
                }
                else -> {
                    item {
                        Text("En el carrito: " + mxn(e.plan.lista.filter { it.ing.id in e.marcados }.sumOf { it.costo }), style = MaterialTheme.typography.headlineSmall)
                        Text("Total estimado en ${e.tienda}: ${mxn(e.plan.total)}. Se calcula por la cantidad usada; en caja pagas empaques completos.")
                    }
                    Pasillo.entries.forEach { pas ->
                        val lineas = e.plan.lista.filter { it.ing.pasillo == pas }
                        if (lineas.isNotEmpty()) item {
                            Tarjeta {
                                Text("${pas.titulo}  ${mxn(lineas.sumOf { it.costo })}", style = MaterialTheme.typography.titleMedium)
                                lineas.forEach { l ->
                                    Row {
                                        Checkbox(l.ing.id in e.marcados, { vm.alternar(MARCADOS, l.ing.id) })
                                        Text("${l.ing.nombre}: %.2f ${l.ing.unidad}, ${mxn(l.costo)}".format(l.cantidad), Modifier.padding(top = 12.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
