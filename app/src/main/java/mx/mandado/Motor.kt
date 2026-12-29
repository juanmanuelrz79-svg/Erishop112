package mx.mandado

enum class Pasillo(val titulo: String) { VERDURAS("🥑 Frutas y verduras"), LACTEOS("🥛 Lácteos y huevo"), DESPENSA("🫘 Despensa"), CARNES("🍗 Carnes") }

data class Ing(val id: String, val nombre: String, val unidad: String, val precio: Double, val pasillo: Pasillo)

/** Catálogo DEMO: precios inventados de referencia, no son de ninguna tienda. */
val catalogo = listOf(
    Ing("huevo", "Huevo", "pza", 3.0, Pasillo.LACTEOS), Ing("leche", "Leche", "L", 28.0, Pasillo.LACTEOS),
    Ing("queso", "Queso fresco", "kg", 140.0, Pasillo.LACTEOS), Ing("tortilla", "Tortilla", "kg", 25.0, Pasillo.DESPENSA),
    Ing("frijol", "Frijol", "kg", 40.0, Pasillo.DESPENSA), Ing("arroz", "Arroz", "kg", 28.0, Pasillo.DESPENSA),
    Ing("avena", "Avena", "kg", 38.0, Pasillo.DESPENSA), Ing("pasta", "Pasta", "kg", 45.0, Pasillo.DESPENSA),
    Ing("jitomate", "Jitomate", "kg", 30.0, Pasillo.VERDURAS), Ing("platano", "Plátano", "kg", 24.0, Pasillo.VERDURAS),
    Ing("calabaza", "Calabacita", "kg", 28.0, Pasillo.VERDURAS), Ing("papa", "Papa", "kg", 32.0, Pasillo.VERDURAS),
    Ing("pollo", "Pollo", "kg", 95.0, Pasillo.CARNES), Ing("res", "Bistec de res", "kg", 220.0, Pasillo.CARNES)
)

/** porciones: ingrediente -> cantidad por persona */
data class Receta(val nombre: String, val icono: String, val momento: Int, val porciones: Map<String, Double>)

val recetas = listOf(
    Receta("Huevos a la mexicana", "🍳", 0, mapOf("huevo" to 2.0, "jitomate" to .08, "tortilla" to .1)),
    Receta("Avena con plátano", "🥣", 0, mapOf("avena" to .05, "leche" to .25, "platano" to .12)),
    Receta("Molletes", "🫓", 0, mapOf("frijol" to .05, "queso" to .04, "jitomate" to .05, "tortilla" to .1)),
    Receta("Pollo con arroz", "🍗", 1, mapOf("pollo" to .18, "arroz" to .08, "jitomate" to .08)),
    Receta("Bistec con papas", "🥩", 1, mapOf("res" to .15, "papa" to .15, "tortilla" to .12)),
    Receta("Calabacitas con queso", "🥒", 1, mapOf("calabaza" to .2, "queso" to .06, "arroz" to .07, "tortilla" to .1)),
    Receta("Enfrijoladas", "🌮", 2, mapOf("frijol" to .06, "tortilla" to .15, "queso" to .03)),
    Receta("Sopa de pasta", "🍜", 2, mapOf("pasta" to .07, "jitomate" to .1)),
    Receta("Tacos de papa", "🥔", 2, mapOf("papa" to .15, "tortilla" to .12, "queso" to .02))
)

/** Factores ficticios para demostrar el comparador. */
val tiendas = mapOf("Bodega Aurrera" to .95, "Walmart" to 1.04, "Soriana" to 1.02, "Chedraui" to 1.0)

data class Comida(val dia: Int, val receta: Receta, val costoPorcion: Double)
data class Linea(val ing: Ing, val cantidad: Double, val costo: Double)
data class Plan(val comidas: List<Comida>, val lista: List<Linea>, val total: Double, val factorPorcion: Double, val cambios: Boolean)

fun armar(presupuesto: Int, personas: Int, dias: Int, tienda: String, capturas: List<Producto>, refri: Set<String>): Plan {
    val reales = capturas.filter { it.tienda == tienda }.associate { it.ingrediente to it.precio / it.cantidad }
    val precios = catalogo.associate { it.id to (reales[it.id] ?: (it.precio * tiendas.getValue(tienda))) }
    fun costo(r: Receta) = r.porciones.entries.sumOf { (id, q) -> if (id in refri) 0.0 else precios.getValue(id) * q }

    val menu = (0 until dias).flatMap { d ->
        (0..2).map { m -> val op = recetas.filter { it.momento == m }; d to op[d % op.size] }
    }.toMutableList()
    fun total(f: Double = 1.0) = menu.sumOf { costo(it.second) } * personas * f

    // 1) Sustituye platillos caros por el más barato del mismo momento
    var cambios = false
    while (total() > presupuesto) {
        val mejor = menu.indices.map { i ->
            val barata = recetas.filter { it.momento == menu[i].second.momento }.minBy(::costo)
            Triple(i, barata, costo(menu[i].second) - costo(barata))
        }.maxBy { it.third }
        if (mejor.third <= 0) break
        menu[mejor.first] = menu[mejor.first].first to mejor.second
        cambios = true
    }
    // 2) Si aún no alcanza, reduce porciones (máximo 15 %)
    val f = if (total() > presupuesto) maxOf(.85, presupuesto / total()) else 1.0

    val lista = menu.flatMap { it.second.porciones.entries }.filter { it.key !in refri }
        .groupBy({ it.key }, { it.value }).map { (id, qs) ->
            val q = qs.sum() * personas * f
            Linea(catalogo.first { it.id == id }, q, q * precios.getValue(id))
        }
    return Plan(menu.map { Comida(it.first, it.second, costo(it.second) * f) }, lista, total(f), f, cambios)
}
