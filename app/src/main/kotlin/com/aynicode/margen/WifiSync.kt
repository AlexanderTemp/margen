package com.aynicode.margen

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.aynicode.margen.core.Exchanged
import com.aynicode.margen.core.Shelf
import com.aynicode.margen.core.WrongCode
import com.aynicode.margen.core.exchange
import com.aynicode.margen.core.isLocal
import com.aynicode.margen.core.keyOf
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val SERVICE = "_margen._tcp"

sealed interface SyncEvent {
    data object Searching : SyncEvent

    data class Copying(val book: String) : SyncEvent

    data class Done(val result: Exchanged) : SyncEvent

    data class Failed(val wrongCode: Boolean) : SyncEvent
}

/**
 * Finds the other devices of this Wi-Fi and exchanges with each. The port exists only while this
 * runs: cancelling closes it, along with any conversation. The name others see is a new random one
 * each time, so it does not identify the phone.
 */
suspend fun wifiSync(context: Context, code: String, shelf: Shelf, onEvent: (SyncEvent) -> Unit) =
    withContext(Dispatchers.IO) {
        val key = keyOf(code)
        val nsd = context.getSystemService(NsdManager::class.java)
        val turn = Mutex()
        val sockets = mutableSetOf<Socket>()

        // One conversation at a time; true when the other device needs no more attempts.
        suspend fun talk(client: Boolean, connect: () -> Socket): Boolean = turn.withLock {
            try {
                // The announcement of a device outlives it for a while: keep searching.
                val socket =
                    try {
                        connect()
                    } catch (_: IOException) {
                        return@withLock false
                    }
                synchronized(sockets) { sockets += socket }
                val result = socket.use {
                    exchange(it, key, client, shelf) { book -> onEvent(SyncEvent.Copying(book)) }
                }
                onEvent(SyncEvent.Done(result))
                true
            } catch (e: IOException) {
                if (isActive) onEvent(SyncEvent.Failed(e is WrongCode))
                false
            }
        }

        coroutineScope {
            val server = ServerSocket(0)
            // Inside the scope: it waits for its threads, and only closing the port frees them.
            try {
                val name = "Margen-" + UUID.randomUUID().toString().take(8)
                launch {
                    while (isActive) {
                        val socket =
                            try {
                                server.accept()
                            } catch (_: IOException) {
                                break
                            }
                        if (isLocal(socket.inetAddress)) talk(false) { socket } else socket.close()
                    }
                }
                onEvent(SyncEvent.Searching)
                val met = mutableSetOf<String>()
                nsd.neighbours(name, server.localPort).collect { found ->
                    // The first name in alphabetical order calls, so that only one does.
                    if (found.serviceName <= name || !met.add(found.serviceName)) return@collect
                    val address = nsd.resolve(found) ?: return@collect
                    launch {
                        repeat(3) {
                            val done = talk(true) { connect(address) }
                            if (done) return@launch
                            delay(3_000)
                        }
                    }
                }
            } finally {
                server.close()
                synchronized(sockets) { sockets.forEach(Socket::close) }
            }
        }
    }

private fun connect(address: InetSocketAddress) =
    Socket().apply {
        try {
            connect(address, 5_000)
        } catch (e: IOException) {
            close()
            throw e
        }
    }

/** Announces this device as [name] and tells which others appear. */
private fun NsdManager.neighbours(name: String, port: Int) = callbackFlow {
    val announced =
        object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit

            override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) {
                close(IOException("Cannot announce: $error"))
            }

            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit

            override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) = Unit
        }
    val found =
        object : NsdManager.DiscoveryListener {
            override fun onServiceFound(info: NsdServiceInfo) {
                trySend(info)
            }

            override fun onStartDiscoveryFailed(type: String, error: Int) {
                close(IOException("Cannot search: $error"))
            }

            override fun onServiceLost(info: NsdServiceInfo) = Unit

            override fun onDiscoveryStarted(type: String) = Unit

            override fun onDiscoveryStopped(type: String) = Unit

            override fun onStopDiscoveryFailed(type: String, error: Int) = Unit
        }
    val service =
        NsdServiceInfo().apply {
            serviceName = name
            serviceType = SERVICE
            setPort(port)
        }
    registerService(service, NsdManager.PROTOCOL_DNS_SD, announced)
    discoverServices(SERVICE, NsdManager.PROTOCOL_DNS_SD, found)
    awaitClose {
        // A listener that failed to start is already gone, and Android throws for it.
        runCatching { stopServiceDiscovery(found) }
        runCatching { unregisterService(announced) }
    }
}

@Suppress("DEPRECATION") // Its replacement needs Android 14.
private suspend fun NsdManager.resolve(service: NsdServiceInfo): InetSocketAddress? {
    repeat(3) {
        val info = suspendCancellableCoroutine { waiting ->
            resolveService(
                service,
                object : NsdManager.ResolveListener {
                    override fun onServiceResolved(info: NsdServiceInfo) = waiting.resume(info)

                    override fun onResolveFailed(info: NsdServiceInfo, error: Int) =
                        waiting.resume(null)
                },
            )
        }
        val address = info?.addresses()?.filter(::isLocal)?.minByOrNull { it !is Inet4Address }
        if (address != null) return InetSocketAddress(address, info.port)
        delay(1_000)
    }
    return null
}

@Suppress("DEPRECATION")
private fun NsdServiceInfo.addresses(): List<InetAddress> =
    if (Build.VERSION.SDK_INT >= 34) hostAddresses else listOfNotNull(host)
