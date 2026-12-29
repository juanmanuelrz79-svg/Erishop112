package mx.mandado

import android.content.Context
import androidx.room.*
import androidx.work.*
import kotlinx.coroutines.flow.Flow

/** Precio capturado en tienda. Cada captura es un registro nuevo (UUID): nunca se sobrescribe otra. */
@Entity
data class Producto(
    @PrimaryKey val id: String, val ingrediente: String, val nombre: String,
    val precio: Double, val cantidad: Double, val tienda: String,
    val foto: String?, val fecha: Long, val pendiente: Boolean = true
)

@Dao
interface ProductoDao {
    @Query("SELECT * FROM Producto ORDER BY fecha") fun todos(): Flow<List<Producto>>
    @Query("SELECT * FROM Producto WHERE pendiente = 1") suspend fun pendientes(): List<Producto>
    @Insert suspend fun guardar(p: Producto)
    @Query("UPDATE Producto SET pendiente = 0 WHERE id = :id") suspend fun subido(id: String)
}

@Database(entities = [Producto::class], version = 1, exportSchema = false)
abstract class Base : RoomDatabase() {
    abstract fun productos(): ProductoDao
    companion object {
        @Volatile private var db: Base? = null
        fun de(c: Context) = db ?: synchronized(this) {
            db ?: Room.databaseBuilder(c.applicationContext, Base::class.java, "mandado.db").build().also { db = it }
        }
    }
}

/** Conecta aquí tu API (Retrofit). Debe devolver true solo si el servidor confirmó la recepción. */
suspend fun subirAlServidor(p: Producto): Boolean = false

class SyncWorker(c: Context, w: WorkerParameters) : CoroutineWorker(c, w) {
    override suspend fun doWork(): Result {
        val dao = Base.de(applicationContext).productos()
        dao.pendientes().forEach { if (subirAlServidor(it)) dao.subido(it.id) }
        return Result.success() // sin backend, todo sigue como pendiente
    }
    companion object {
        fun programar(c: Context) = WorkManager.getInstance(c).enqueueUniqueWork(
            "sync", ExistingWorkPolicy.APPEND_OR_REPLACE,
            OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED)).build()
        )
    }
}
