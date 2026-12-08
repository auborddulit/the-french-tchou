package android.net
abstract class ConnectivityManager {
    abstract val activeNetwork: Any?; abstract val isActiveNetworkMetered: Boolean
    abstract fun getNetworkCapabilities(n: Any?): NetworkCapabilities?
}
abstract class NetworkCapabilities {
    abstract fun hasTransport(t: Int): Boolean
    companion object { const val TRANSPORT_CELLULAR = 0 }
}
