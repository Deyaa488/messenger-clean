package app.getknit.knit.update

import app.getknit.knit.transfer.TransferStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Authenticated, resumable TCP chunk transport used identically over:
 * - Tier 1: Local SoftAP / shared Wi-Fi LAN (endpoints from [LanInterfaceDiscovery])
 * - Tier 2: One-shot Wi-Fi Direct group (endpoints from [DirectWifiLease.leasedTo(UPDATE)])
 *
 * Security properties:
 * - Every session mints a fresh 32-byte random `sessionKey` and unique `sessionId` exchanged over
 *   the peer's authenticated E2E Mesh session (`CTL_P2P_UPDATE`).
 * - Clients must prove knowledge of `(sessionKey, sessionId)` via [TransferStream.clientProof]
 *   before the server reads a chunk list or writes a single APK byte.
 * - Every chunk frame carries a per-chunk `HMAC-SHA256(sessionKey, "chunk" || sessionId || index || bytes)`
 *   tag, and the client ALSO verifies the chunk's SHA-256 against the manifest before committing to disk.
 * - Bounded connection lifetimes and socket timeouts prevent hung sockets or DoS.
 */
object P2pUpdateTcpTransport {
    private const val SOCKET_BUFFER_BYTES = 256 * 1024
    private const val CONNECT_TIMEOUT_MS = 1_500
    private const val IO_TIMEOUT_MS = 12_000
    private const val ACCEPT_TIMEOUT_MS = 20_000
    private const val HMAC_ALGO = "HmacSHA256"
    private const val MAGIC_RESP = 0x4B555044 // "KUPD"

    fun generateSessionKey(rng: SecureRandom = SecureRandom()): ByteArray =
        ByteArray(TransferStream.KEY_BYTES).also { rng.nextBytes(it) }

    fun generateSessionId(rng: SecureRandom = SecureRandom()): String {
        val raw = ByteArray(12).also { rng.nextBytes(it) }
        return "upd_" + P2pUpdateConstants.bytesToHex(raw)
    }

    internal fun computeChunkMac(
        sessionKey: ByteArray,
        sessionId: String,
        chunkIndex: Int,
        chunkBytes: ByteArray,
    ): ByteArray {
        val mac = Mac.getInstance(HMAC_ALGO)
        mac.init(SecretKeySpec(sessionKey, HMAC_ALGO))
        mac.update("chunk|".toByteArray(Charsets.US_ASCII))
        mac.update(sessionId.toByteArray(Charsets.UTF_8))
        mac.update(ByteBuffer.allocate(4).putInt(chunkIndex).array())
        mac.update(chunkBytes)
        return mac.doFinal()
    }

    /**
     * Starts an ephemeral authenticated TCP server bound to [bindAddresses] (port 0 = OS-assigned).
     * Returns the bound [BoundChunkServer] so the caller can advertise its port and serve one session.
     */
    fun bindServer(bindAddresses: List<InetAddress>): BoundChunkServer {
        val sockets = mutableListOf<ServerSocket>()
        // Prefer a single wildcard 0.0.0.0 bind so connections arriving on ANY active LAN,
        // Wi-Fi router, SoftAP Hotspot (ap0/swlan0/wlan1), or Wi-Fi Direct interface succeed.
        val wildcard =
            runCatching {
                ServerSocket().apply {
                    reuseAddress = true
                    receiveBufferSize = SOCKET_BUFFER_BYTES
                    bind(InetSocketAddress(InetAddress.getByName("0.0.0.0"), 0), 4)
                    soTimeout = ACCEPT_TIMEOUT_MS
                }
            }.getOrNull()
        if (wildcard != null) {
            sockets.add(wildcard)
            return BoundChunkServer(sockets, wildcard.localPort)
        }

        var chosenPort = 0
        for (addr in bindAddresses) {
            runCatching {
                val ss =
                    ServerSocket().apply {
                        reuseAddress = true
                        receiveBufferSize = SOCKET_BUFFER_BYTES
                        bind(InetSocketAddress(addr, chosenPort), 2)
                        soTimeout = ACCEPT_TIMEOUT_MS
                    }
                if (chosenPort == 0) chosenPort = ss.localPort
                sockets.add(ss)
            }
        }
        if (sockets.isEmpty()) throw IOException("Failed to bind update server on any address")
        return BoundChunkServer(sockets, chosenPort)
    }

    class BoundChunkServer(
        private val sockets: List<ServerSocket>,
        val port: Int,
    ) : AutoCloseable {
        /**
         * Accepts one authenticated client and streams ONLY the chunk indices requested by the client.
         */
        suspend fun serveOneSession(
            sessionId: String,
            sessionKey: ByteArray,
            apkFile: File,
            manifest: P2pUpdateManifest,
            io: CoroutineDispatcher = Dispatchers.IO,
        ): Int =
            withContext(io) {
                var served = 0
                val primary = sockets.firstOrNull() ?: return@withContext 0
                val client: Socket =
                    try {
                        primary.accept()
                    } catch (_: IOException) {
                        return@withContext 0
                    }

                client.use { sock ->
                    sock.soTimeout = IO_TIMEOUT_MS
                    sock.sendBufferSize = SOCKET_BUFFER_BYTES
                    sock.receiveBufferSize = SOCKET_BUFFER_BYTES
                    val input = DataInputStream(BufferedInputStream(sock.getInputStream(), 32 * 1024))
                    val output = DataOutputStream(BufferedOutputStream(sock.getOutputStream(), 64 * 1024))

                    // Gate 1: Verify HMAC-SHA256 client proof before reading any request or sending any bytes.
                    if (!TransferStream.readProof(input, sessionKey, sessionId)) {
                        return@withContext 0
                    }

                    // Gate 2: Read bounded list of requested chunk indices.
                    val count = input.readInt()
                    if (count <= 0 || count > manifest.chunkCount) return@withContext 0
                    val requested = IntArray(count) { input.readInt() }

                    output.writeInt(MAGIC_RESP)
                    output.writeInt(count)

                    for (idx in requested) {
                        if (!isActive) break
                        if (idx < 0 || idx >= manifest.chunkCount) break
                        val bytes = P2pUpdateChunkManager.readChunk(apkFile, manifest, idx) ?: break
                        val tag = computeChunkMac(sessionKey, sessionId, idx, bytes)
                        output.writeInt(idx)
                        output.writeInt(bytes.size)
                        output.write(bytes)
                        output.write(tag)
                        output.flush()
                        served++
                    }
                }
                served
            }

        override fun close() {
            sockets.forEach { runCatching { it.close() } }
        }
    }

    /**
     * Connects to the first reachable endpoint in [endpoints] on [port], authenticates with
     * `(sessionId, sessionKey)`, requests ONLY [missingIndices], verifies every chunk's HMAC and
     * SHA-256, and writes each verified chunk atomically via [storage].
     *
     * Returns the number of newly verified chunks written to disk during this session.
     */
    suspend fun fetchMissingChunks(
        endpoints: List<String>,
        port: Int,
        sessionId: String,
        sessionKey: ByteArray,
        manifest: P2pUpdateManifest,
        missingIndices: List<Int>,
        storage: P2pUpdateStorage,
        onChunkVerified: suspend (chunkIndex: Int, chunkBytes: Int) -> Unit = { _, _ -> },
        io: CoroutineDispatcher = Dispatchers.IO,
    ): Int =
        withContext(io) {
            if (missingIndices.isEmpty() || endpoints.isEmpty() || port <= 0) return@withContext 0
            val socket = connectFirstReachable(endpoints, port) ?: return@withContext 0
            var written = 0

            socket.use { sock ->
                sock.soTimeout = IO_TIMEOUT_MS
                sock.receiveBufferSize = SOCKET_BUFFER_BYTES
                sock.sendBufferSize = SOCKET_BUFFER_BYTES
                val output = DataOutputStream(BufferedOutputStream(sock.getOutputStream(), 32 * 1024))
                val input = DataInputStream(BufferedInputStream(sock.getInputStream(), 64 * 1024))

                // 1. Send authenticated client proof.
                output.write(TransferStream.clientProof(sessionKey, sessionId))
                // 2. Request ONLY missing/corrupted chunk indices.
                output.writeInt(missingIndices.size)
                for (idx in missingIndices) {
                    output.writeInt(idx)
                }
                output.flush()

                // 3. Receive and verify chunks one by one (bounded 256 KiB in RAM).
                val magic = input.readInt()
                if (magic != MAGIC_RESP) return@withContext 0
                val expectedCount = input.readInt()
                if (expectedCount <= 0 || expectedCount > missingIndices.size) return@withContext 0
                val requestedSet = missingIndices.toHashSet()

                repeat(expectedCount) {
                    if (!isActive) return@withContext written
                    val idx = input.readInt()
                    val len = input.readInt()
                    val expectedLen = manifest.expectedChunkLength(idx)
                    if (idx !in requestedSet || expectedLen <= 0 || len != expectedLen) {
                        return@withContext written
                    }
                    val bytes = ByteArray(len)
                    input.readFully(bytes)
                    val tag = ByteArray(32)
                    input.readFully(tag)

                    val expectedTag = computeChunkMac(sessionKey, sessionId, idx, bytes)
                    if (!MessageDigest.isEqual(expectedTag, tag)) {
                        // Tampered/corrupted on wire — reject without writing to disk.
                        return@withContext written
                    }

                    if (storage.writeVerifiedChunk(manifest, idx, bytes)) {
                        written++
                        onChunkVerified(idx, bytes.size)
                    }
                }
            }
            written
        }

    private fun connectFirstReachable(
        endpoints: List<String>,
        port: Int,
    ): Socket? {
        for (host in endpoints) {
            val clean = host.trim()
            if (clean.isEmpty()) continue
            val sock =
                runCatching {
                    Socket().apply {
                        receiveBufferSize = SOCKET_BUFFER_BYTES
                        sendBufferSize = SOCKET_BUFFER_BYTES
                        connect(InetSocketAddress(clean, port), CONNECT_TIMEOUT_MS)
                    }
                }.getOrNull()
            if (sock != null) return sock
        }
        return null
    }
}
