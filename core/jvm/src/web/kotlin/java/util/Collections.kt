package java.util

/** 줄이 하나뿐인 웹에서는 잠글 것이 없어 받은 것을 그대로 돌려준다. */
object Collections {
    fun <T> synchronizedSet(set: MutableSet<T>): MutableSet<T> = set
    fun <T> synchronizedList(list: MutableList<T>): MutableList<T> = list
    fun <K, V> synchronizedMap(map: MutableMap<K, V>): MutableMap<K, V> = map
}
