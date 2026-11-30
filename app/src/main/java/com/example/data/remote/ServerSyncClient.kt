package com.example.data.remote

import com.example.data.model.ServerCheckStatus
import com.example.data.model.ServerHealthResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.URL
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

object ServerSyncClient {

    private val HOSTNAME_REGEX = Regex(
        "^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)+$"
    )
    private val IPV4_REGEX = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    /**
     * Validates and normalizes a server hostname for strict HTTPS communication.
     * Blocks cleartext http://, userinfo credentials, loopback/private/link-local hosts, and paths.
     */
    fun validateServerHost(rawInput: String): Result<String> {
        val trimmed = rawInput.trim().lowercase(Locale.ROOT)
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Ingresa un dominio de servidor válido."))
        }
        if (trimmed.startsWith("http://")) {
            return Result.failure(IllegalArgumentException("Solo se permiten servidores seguros con HTTPS."))
        }
        val withoutScheme = trimmed.removePrefix("https://")
        val hostOnly = withoutScheme.substringBefore('/').substringBefore('?').substringBefore('#')

        if (hostOnly.contains('@') || hostOnly.contains(':') || hostOnly.any { it.isWhitespace() }) {
            return Result.failure(IllegalArgumentException("Formato de dominio inválido."))
        }
        if (hostOnly == "localhost" || hostOnly.endsWith(".local") || hostOnly.endsWith(".internal")) {
            return Result.failure(IllegalArgumentException("No se permiten direcciones locales o internas."))
        }
        if (IPV4_REGEX.matches(hostOnly) || hostOnly.startsWith("[")) {
            return Result.failure(IllegalArgumentException("Usa un dominio HTTPS válido en lugar de una IP directa."))
        }
        if (hostOnly.length > 253 || !HOSTNAME_REGEX.matches(hostOnly)) {
            return Result.failure(IllegalArgumentException("Dominio inválido (ej. dda.omnidevicelab.google)."))
        }
        return Result.success(hostOnly)
    }

    /**
     * Performs a strict TLS HTTPS reachability check against the validated server host.
     */
    suspend fun checkServerReachability(rawHost: String): ServerHealthResult = withContext(Dispatchers.IO) {
        val validated = validateServerHost(rawHost).getOrElse { err ->
            return@withContext ServerHealthResult(
                host = rawHost,
                status = ServerCheckStatus.UNREACHABLE,
                message = err.message ?: "Servidor inválido"
            )
        }

        try {
            // Defense-in-depth: reject hosts resolving to private, loopback, or link-local ranges
            val resolved = InetAddress.getAllByName(validated)
            if (resolved.any {
                    it.isAnyLocalAddress ||
                        it.isLoopbackAddress ||
                        it.isLinkLocalAddress ||
                        it.isSiteLocalAddress ||
                        it.isMulticastAddress
                }
            ) {
                return@withContext ServerHealthResult(
                    host = validated,
                    status = ServerCheckStatus.UNREACHABLE,
                    message = "Dirección restringida por seguridad de red"
                )
            }

            val startNs = System.nanoTime()
            val url = URL("https://$validated/")
            val conn = (url.openConnection() as HttpsURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 5_000
                readTimeout = 5_000
                instanceFollowRedirects = false
            }
            try {
                val code = conn.responseCode
                val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                ServerHealthResult(
                    host = validated,
                    status = ServerCheckStatus.ONLINE,
                    latencyMs = latencyMs,
                    httpCode = code,
                    message = "HTTPS verificado ($code · ${latencyMs} ms)"
                )
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            ServerHealthResult(
                host = validated,
                status = ServerCheckStatus.UNREACHABLE,
                message = e.localizedMessage?.take(90) ?: "No se pudo establecer enlace TLS"
            )
        }
    }
}
