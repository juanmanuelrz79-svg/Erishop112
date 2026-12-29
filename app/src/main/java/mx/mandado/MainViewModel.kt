package mx.mandado

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

private val Application.ajustes by preferencesDataStore("ajustes")
val PRESUPUESTO = intPreferencesKey("presupuesto")
val PERSONAS = intPreferencesKey("personas")
val DIAS = intPreferencesKey("dias")
val TIENDA = stringPreferencesKey("tienda")
val MARCADOS = stringSetPreferencesKey("marcados")
val REFRI = stringSetPreferencesKey("refri")

data class Estado(
    val presupuesto: Int, val personas: Int, val dias: Int, val tienda: String,
    val marcados: Set<String>, val refri: Set<String>, val plan: Plan,
    val comparativa: List<Pair<String, Double>>, val enLinea: Boolean, val pendientes: Int
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = Base.de(app).productos()

    private val red = callbackFlow {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(n: Network, c: NetworkCapabilities) {
                trySend(c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
            }
            override fun onLost(n: Network) { trySend(false) }
        }
        trySend(false)
        cm.registerDefaultNetworkCallback(cb)
        awaitClose { cm.unregisterNetworkCallback(cb) }
    }

    val estado: StateFlow<Estado?> = combine(app.ajustes.data, dao.todos(), red) { a, capturas, enLinea ->
        val b = a[PRESUPUESTO] ?: 1200; val n = a[PERSONAS] ?: 2; val d = a[DIAS] ?: 7
        val t = a[TIENDA] ?: "Bodega Aurrera"; val r = a[REFRI].orEmpty()
        Estado(b, n, d, t, a[MARCADOS].orEmpty(), r, armar(b, n, d, t, capturas, r),
            tiendas.keys.map { it to armar(b, n, d, it, capturas, r).total }.sortedBy { it.second },
            enLinea, capturas.count { it.pendiente })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun <T> poner(k: Preferences.Key<T>, v: T) = viewModelScope.launch { getApplication<Application>().ajustes.edit { it[k] = v } }

    fun alternar(k: Preferences.Key<Set<String>>, id: String) = viewModelScope.launch {
        getApplication<Application>().ajustes.edit { val s = it[k].orEmpty(); it[k] = if (id in s) s - id else s + id }
    }

    fun guardar(p: Producto) = viewModelScope.launch { dao.guardar(p); SyncWorker.programar(getApplication()) }
}
