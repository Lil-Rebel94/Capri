package dev.capri.companion

import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyStore
import java.security.Principal
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509KeyManager
import javax.net.ssl.X509TrustManager

/**
 * Mutual-TLS transport for paired Capri endpoints.
 *
 * The server admits only client certificates whose public-key fingerprint belongs
 * to a currently paired peer. Each request is then authorized independently by the
 * capability dispatcher. The client pins the expected server fingerprint.
 */
class CapriEndpointTlsTransport(
    private val identity: CapriAndroidDeviceIdentity,
    private val pairing: CapriEndpointPairingCore,
    private val dispatcher: CapriEndpointCapabilityDispatcher
) : Closeable {
    @Volatile private var serverSocket: SSLServerSocket? = null
    private var acceptExecutor: ExecutorService? = null
    private var connectionExecutor: ExecutorService? = null

    @Synchronized
    fun startServer(port: Int = 0): Int {
        require(port in 0..65535)
        check(serverSocket == null) { "Endpoint transport is already running." }
        val context = createServerContext()
        val socket = context.serverSocketFactory.createServerSocket() as SSLServerSocket
        socket.reuseAddress = true
        socket.enabledProtocols = supportedTlsProtocols(socket.supportedProtocols)
        socket.enabledCipherSuites = supportedCipherSuites(socket.supportedCipherSuites)
        socket.needClientAuth = true
        socket.bind(InetSocketAddress(port), SERVER_BACKLOG)
        serverSocket = socket
        acceptExecutor = Executors.newSingleThreadExecutor()
        connectionExecutor = ThreadPoolExecutor(
            CORE_CONNECTION_THREADS,
            MAX_CONCURRENT_CONNECTIONS,
            CONNECTION_THREAD_IDLE_SECONDS,
            TimeUnit.SECONDS,
            ArrayBlockingQueue(MAX_QUEUED_CONNECTIONS),
            ThreadPoolExecutor.AbortPolicy()
        )
        acceptExecutor?.execute { acceptLoop(socket) }
        return socket.localPort
    }

    fun request(
        host: String,
        port: Int,
        expectedPeerId: String,
        request: CapriEndpointRemoteRequest
    ): CapriEndpointRemoteResult {
        require(host.isNotBlank() && host.length <= 253)
        require(port in 1..65535)
        require(expectedPeerId.matches(PEER_ID_PATTERN))
        val context = createClientContext(expectedPeerId)
        val socket = context.socketFactory.createSocket() as SSLSocket
        socket.use {
            it.soTimeout = SOCKET_TIMEOUT_MILLIS
            it.enabledProtocols = supportedTlsProtocols(it.supportedProtocols)
            it.enabledCipherSuites = supportedCipherSuites(it.supportedCipherSuites)
            it.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MILLIS)
            it.startHandshake()
            val output = DataOutputStream(it.outputStream)
            val input = DataInputStream(it.inputStream)
            val frame = CapriEndpointRemoteProtocol.encodeRequest(request)
            output.writeInt(frame.size)
            output.write(frame)
            output.flush()
            val responseLength = input.readInt()
            require(responseLength in 1..CapriEndpointRemoteProtocol.MAX_FRAME_BYTES) {
                "Remote response frame length is invalid."
            }
            val response = ByteArray(responseLength)
            input.readFully(response)
            val decoded = CapriEndpointRemoteProtocol.decodeResult(response)
            require(decoded.requestId == request.requestId) {
                "Remote response does not match the active request."
            }
            return decoded
        }
    }

    private fun acceptLoop(listener: SSLServerSocket) {
        while (!listener.isClosed) {
            try {
                val socket = listener.accept() as? SSLSocket ?: continue
                try {
                    connectionExecutor?.execute { handleConnection(socket) } ?: socket.close()
                } catch (_: java.util.concurrent.RejectedExecutionException) {
                    runCatching { socket.close() }
                }
            } catch (_: java.net.SocketException) {
                if (!listener.isClosed) continue
                return
            } catch (_: Exception) {
                if (listener.isClosed) return
            }
        }
    }

    private fun handleConnection(socket: SSLSocket) {
        socket.use {
            try {
                it.soTimeout = SOCKET_TIMEOUT_MILLIS
                it.enabledProtocols = supportedTlsProtocols(it.supportedProtocols)
                it.enabledCipherSuites = supportedCipherSuites(it.supportedCipherSuites)
                it.startHandshake()
                val certificate = it.session.peerCertificates.firstOrNull() as? X509Certificate
                    ?: throw CertificateException("Client certificate is missing.")
                val peerId = peerIdFromCertificate(certificate)
                if (!pairing.hasActivePeerGrant(peerId)) {
                    throw CertificateException("Client is no longer a paired peer.")
                }

                val input = DataInputStream(it.inputStream)
                val output = DataOutputStream(it.outputStream)
                val requestLength = input.readInt()
                require(requestLength in 1..CapriEndpointRemoteProtocol.MAX_FRAME_BYTES) {
                    "Remote request frame length is invalid."
                }
                val bytes = ByteArray(requestLength)
                input.readFully(bytes)
                val request = CapriEndpointRemoteProtocol.decodeRequest(bytes)
                val result = dispatcher.dispatch(peerId, request)
                val response = CapriEndpointRemoteProtocol.encodeResult(result)
                output.writeInt(response.size)
                output.write(response)
                output.flush()
            } catch (_: Exception) {
                // A malformed, unauthorized, or interrupted connection is closed without a data response.
            }
        }
    }

    private fun createServerContext(): SSLContext {
        val trust = pinnedTrustManager { chain ->
            val certificate = validateLeaf(chain)
            val peerId = peerIdFromCertificate(certificate)
            if (!pairing.hasActivePeerGrant(peerId)) {
                throw CertificateException("Client certificate does not belong to an active paired peer.")
            }
        }
        return createContext(trust)
    }

    private fun createClientContext(expectedPeerId: String): SSLContext {
        val trust = pinnedTrustManager { chain ->
            val certificate = validateLeaf(chain)
            val actualPeerId = peerIdFromCertificate(certificate)
            if (actualPeerId != expectedPeerId) {
                throw CertificateException("Server fingerprint does not match the selected paired device.")
            }
        }
        return createContext(trust)
    }

    private fun createContext(trustManager: X509TrustManager): SSLContext {
        identity.publicIdentity() // Ensure the Android Keystore signing identity exists.
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val factory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        factory.init(keyStore, null)
        val delegate = factory.keyManagers.filterIsInstance<X509KeyManager>().firstOrNull()
            ?: error("Android Keystore did not provide an X.509 key manager.")
        val keyManager = AliasPinnedKeyManager(delegate, identity.keyAlias)
        return SSLContext.getInstance("TLS").apply {
            init(arrayOf(keyManager), arrayOf(trustManager), SecureRandom())
        }
    }

    private class AliasPinnedKeyManager(
        private val delegate: X509KeyManager,
        private val alias: String
    ) : X509KeyManager {
        override fun getClientAliases(keyType: String, issuers: Array<out Principal>?): Array<String>? =
            if (isCompatible(keyType)) arrayOf(alias) else null

        override fun chooseClientAlias(
            keyType: Array<out String>?,
            issuers: Array<out Principal>?,
            socket: Socket?
        ): String? = keyType?.firstOrNull(::isCompatible)?.let { alias }

        override fun getServerAliases(keyType: String, issuers: Array<out Principal>?): Array<String>? =
            if (isCompatible(keyType)) arrayOf(alias) else null

        override fun chooseServerAlias(
            keyType: String,
            issuers: Array<out Principal>?,
            socket: Socket?
        ): String? = if (isCompatible(keyType)) alias else null

        override fun getCertificateChain(alias: String): Array<X509Certificate>? =
            if (alias == this.alias) delegate.getCertificateChain(alias) else null

        override fun getPrivateKey(alias: String): java.security.PrivateKey? =
            if (alias == this.alias) delegate.getPrivateKey(alias) else null

        private fun isCompatible(keyType: String): Boolean {
            if (!keyType.equals("RSA", ignoreCase = true) &&
                !keyType.startsWith("RSA", ignoreCase = true)
            ) return false
            return delegate.getCertificateChain(alias)?.firstOrNull()
                ?.publicKey?.algorithm?.equals("RSA", ignoreCase = true) == true
        }
    }

    private fun pinnedTrustManager(verify: (Array<out X509Certificate>) -> Unit): X509TrustManager =
        object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) {
                verify(chain)
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) {
                verify(chain)
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }

    private fun validateLeaf(chain: Array<out X509Certificate>): X509Certificate {
        val leaf = chain.firstOrNull()
            ?: throw CertificateException("Peer certificate chain is empty.")
        leaf.checkValidity()
        if (!leaf.publicKey.algorithm.equals("RSA", ignoreCase = true)) {
            throw CertificateException("Peer certificate key algorithm is unsupported.")
        }
        return leaf
    }

    private fun peerIdFromCertificate(certificate: X509Certificate): String =
        CapriPairingProof.peerIdForPublicKey(certificate.publicKey.encoded)

    private fun supportedTlsProtocols(available: Array<String>): Array<String> {
        val enabled = available.filter { it == "TLSv1.2" }.toTypedArray()
        if (enabled.isEmpty()) throw IllegalStateException("TLS 1.2 is unavailable on this device.")
        return enabled
    }

    private fun supportedCipherSuites(available: Array<String>): Array<String> {
        val enabled = available.filter {
            it.contains("ECDHE_RSA") &&
                (it.contains("AES_128_GCM") || it.contains("AES_256_GCM"))
        }.toTypedArray()
        if (enabled.isEmpty()) {
            throw IllegalStateException("No supported ECDHE-RSA AES-GCM TLS cipher suite is available.")
        }
        return enabled
    }

    @Synchronized
    override fun close() {
        val listener = serverSocket
        serverSocket = null
        runCatching { listener?.close() }
        acceptExecutor?.shutdownNow()
        connectionExecutor?.shutdownNow()
        acceptExecutor = null
        connectionExecutor = null
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val SERVER_BACKLOG = 16
        private const val CORE_CONNECTION_THREADS = 2
        private const val MAX_CONCURRENT_CONNECTIONS = 4
        private const val MAX_QUEUED_CONNECTIONS = 8
        private const val CONNECTION_THREAD_IDLE_SECONDS = 30L
        private const val CONNECT_TIMEOUT_MILLIS = 4_000
        private const val SOCKET_TIMEOUT_MILLIS = 6_000
        private val PEER_ID_PATTERN = Regex("sha256:[A-F0-9]{64}")
    }
}
