package app.civilight.pro.core.jvm

/** `java.util.TreeSet` 자리: 늘 차례대로 놓인 묶음. 넣고 빼기는 칸을 밀어서 한다(앱은 작은 묶음에만 쓴다). */
class SortedSet<E> internal constructor(private val order: Comparator<in E>) : AbstractMutableSet<E>() {
    private val list = ArrayList<E>()

    override val size: Int get() = list.size
    override fun contains(element: E): Boolean = list.binarySearch(element, order) >= 0
    override fun add(element: E): Boolean {
        val i = list.binarySearch(element, order)
        if (i < 0) list.add(-i - 1, element)
        return i < 0
    }
    override fun remove(element: E): Boolean = list.binarySearch(element, order).let { if (it >= 0) list.removeAt(it); it >= 0 }
    override fun clear() = list.clear()
    override fun iterator(): MutableIterator<E> = list.iterator()
    fun first(): E = list.first()
    fun last(): E = list.last()
}

fun <T : Comparable<T>> sortedSetOf(vararg elements: T): SortedSet<T> = SortedSet<T>(naturalOrder()).apply { addAll(elements) }
fun <T> sortedSetOf(comparator: Comparator<in T>, vararg elements: T): SortedSet<T> = SortedSet<T>(comparator).apply { addAll(elements) }
fun <T : Comparable<T>> Iterable<T>.toSortedSet(): SortedSet<T> = SortedSet<T>(naturalOrder()).also { it.addAll(this) }
fun <T> Iterable<T>.toSortedSet(comparator: Comparator<in T>): SortedSet<T> = SortedSet<T>(comparator).also { it.addAll(this) }

/** 열쇠 차례로 놓은 새 지도. 실제(`java.util.SortedMap`)와 달리 나중에 넣는 것은 맨 뒤로 간다. */
fun <K : Comparable<K>, V> Map<out K, V>.toSortedMap(): Map<K, V> = toSortedMap(naturalOrder())
fun <K, V> Map<out K, V>.toSortedMap(comparator: Comparator<in K>): Map<K, V> =
    entries.sortedWith { a, b -> comparator.compare(a.key, b.key) }.associateTo(LinkedHashMap()) { it.key to it.value }

// ── java.util.Map · Collection의 기본 함수. 규칙은 실제와 같다: 값이 null인 칸은 없는 칸으로 친다. ──

fun <K, V> MutableMap<K, V>.putIfAbsent(key: K, value: V): V? = this[key] ?: run { put(key, value); null }

inline fun <K, V : Any> MutableMap<K, V>.computeIfAbsent(key: K, make: (K) -> V): V = this[key] ?: make(key).also { put(key, it) }

inline fun <K, V : Any> MutableMap<K, V>.computeIfPresent(key: K, change: (K, V) -> V?): V? = this[key]?.let { old -> keep(key, change(key, old)) }

inline fun <K, V : Any> MutableMap<K, V>.compute(key: K, change: (K, V?) -> V?): V? = keep(key, change(key, this[key]))

inline fun <K, V : Any> MutableMap<K, V>.merge(key: K, value: V, join: (V, V) -> V?): V? = keep(key, this[key]?.let { join(it, value) } ?: if (key in this) null else value)

@PublishedApi
internal fun <K, V : Any> MutableMap<K, V>.keep(key: K, value: V?): V? { if (value == null) remove(key) else put(key, value); return value }

/** 칸이 있으면 값이 null이어도 그것(실제와 같음). */
fun <K, V> Map<K, V>.getOrDefault(key: K, default: V): V = if (containsKey(key)) getValue(key) else default

inline fun <T> MutableCollection<T>.removeIf(test: (T) -> Boolean): Boolean {
    var any = false
    val i = iterator()
    while (i.hasNext()) if (test(i.next())) { i.remove(); any = true }
    return any
}
