package androidx.compose.runtime.saveable
class Saver<T, S>(val save: (T) -> S, val restore: (S) -> T?)
fun <T, S> listSaver(save: (T) -> List<S>, restore: (List<S>) -> T?): Saver<T, Any> = Saver({ save(it) }, { @Suppress("UNCHECKED_CAST") restore(it as List<S>) })
