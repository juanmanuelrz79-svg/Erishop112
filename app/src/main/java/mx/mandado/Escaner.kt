package mx.mandado

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.view.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text as Ocr
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.util.UUID

/** El precio suele ser el número más grande de la etiqueta. */
fun sugerir(t: Ocr): Pair<String, String> {
    val lineas = t.textBlocks.flatMap { it.lines }
    val re = Regex("""\$\s*(\d{1,4}(?:\.\d{2})?)|(\d{1,4}\.\d{2})""")
    val precio = lineas.sortedByDescending { it.boundingBox?.height() ?: 0 }
        .firstNotNullOfOrNull { re.find(it.text.replace(",", "")) }
        ?.let { m -> m.groupValues[1].ifEmpty { m.groupValues[2] } }.orEmpty()
    val nombre = lineas.map { it.text }.filter { s -> s.count(Char::isLetter) > 3 && '$' !in s }
        .maxByOrNull { it.length }.orEmpty()
    return nombre to precio
}

@Composable
fun Escaner(tienda: String, cerrar: () -> Unit, guardar: (Producto) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var permiso by remember { mutableStateOf(false) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permiso = it }
    val camara = remember { LifecycleCameraController(ctx) }
    var revisar by remember { mutableStateOf(false) }
    var foto by remember { mutableStateOf<String?>(null) }
    var nombre by remember { mutableStateOf("") }
    var precio by remember { mutableStateOf("") }
    var cantidad by remember { mutableStateOf("1") }
    var editaCantidad by remember { mutableStateOf(false) }
    var ing by remember { mutableStateOf<Ing?>(null) }
    var aviso by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { pedir.launch(Manifest.permission.CAMERA) }
    BackHandler(onBack = cerrar)

    fun tomar() = camara.takePicture(ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageCapturedCallback() {
        override fun onCaptureSuccess(image: ImageProxy) {
            val giro = Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }
            val b = image.toBitmap().let { Bitmap.createBitmap(it, 0, 0, it.width, it.height, giro, true) }
            image.close()
            val archivo = File(ctx.filesDir, "${UUID.randomUUID()}.jpg")
            archivo.outputStream().use {
                Bitmap.createScaledBitmap(b, 320, 320 * b.height / b.width, true).compress(Bitmap.CompressFormat.JPEG, 70, it)
            }
            foto = archivo.path
            val ocr = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            ocr.process(InputImage.fromBitmap(b, 0))
                .addOnSuccessListener { sugerir(it).let { (n, p) -> nombre = n; precio = p } }
                .addOnCompleteListener { revisar = true; ocr.close() }
        }
        override fun onError(e: ImageCaptureException) { aviso = "No se pudo tomar la foto. Captura a mano." }
    })

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(cerrar) { Text("Cerrar") }
            if (!revisar) {
                if (permiso) {
                    AndroidView({ PreviewView(it).apply { camara.bindToLifecycle(owner); controller = camara } }, Modifier.fillMaxWidth().height(420.dp))
                    Button(::tomar, Modifier.fillMaxWidth().height(64.dp)) { Text("📸 Tomar foto") }
                } else Text("La cámara sirve para leer etiquetas. Sin permiso puedes capturar a mano.")
                if (aviso.isNotEmpty()) Text(aviso)
                OutlinedButton({ revisar = true }) { Text("Capturar a mano") }
            } else {
                Text("¿Qué producto es?", style = MaterialTheme.typography.titleLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    catalogo.forEach { FilterChip(ing == it, { ing = it }, { Text(it.nombre) }) }
                }
                OutlinedTextField(nombre, { nombre = it }, Modifier.fillMaxWidth(), label = { Text("Nombre en la etiqueta") })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!editaCantidad, { editaCantidad = false }, { Text("Precio $$precio") })
                    FilterChip(editaCantidad, { editaCantidad = true }, { Text("Trae $cantidad ${ing?.unidad.orEmpty()}") })
                }
                listOf("123", "456", "789", ".0⌫").forEach { fila ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        fila.forEach { c ->
                            FilledTonalButton({
                                val v = if (editaCantidad) cantidad else precio
                                val n = when { c == '⌫' -> v.dropLast(1); c == '.' && '.' in v -> v; else -> (v + c).take(7) }
                                if (editaCantidad) cantidad = n else precio = n
                            }, Modifier.weight(1f).height(60.dp)) { Text("$c", fontSize = 26.sp) }
                        }
                    }
                }
                val p = precio.toDoubleOrNull() ?: 0.0
                val q = cantidad.toDoubleOrNull() ?: 0.0
                Button({
                    val i = ing!!
                    guardar(Producto(UUID.randomUUID().toString(), i.id, nombre.ifBlank { i.nombre }, p, q, tienda, foto, System.currentTimeMillis()))
                    cerrar()
                }, Modifier.fillMaxWidth().height(60.dp), enabled = ing != null && p > 0 && q > 0) { Text("Guardar precio") }
            }
        }
    }
}
