package com.github.caiheyu.keybook.feature.lan

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class LoginRequestDto(val passcode: String)

@Serializable
internal data class LoginSuccessDto(
    val token: String,
    val sessionId: String,
)

@Serializable
internal data class LoginFailureDto(
    val error: String,
    val remainingAttempts: Int? = null,
    val passcodeRotated: Boolean = false,
)

@Serializable
internal data class HealthDto(
    val status: String,
    val app: String,
    val version: String,
)

@Serializable
internal data class AuthStatusDto(
    val authenticated: Boolean,
    val sessionId: String? = null,
)

internal class LanApiRouter(
    private val authManager: LanAuthManager,
    private val staticAssets: LanStaticAssets,
    private val appVersion: String,
    private val onAuthStateChanged: (securityNotice: String?) -> Unit,
    private val onSessionReplaced: (newSessionId: String) -> Unit,
    private val apiHandler: (suspend (LanHttpRequest) -> LanHttpResponse?)? = null,
) {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    suspend fun handle(request: LanHttpRequest): LanHttpResponse {
        val path = request.path
        if (!path.startsWith("/api/") && path != "/api") {
            return if (request.method == "GET") {
                staticAssets.serve(path)
            } else {
                LanHttpServer.jsonError(405, "Method Not Allowed", "仅支持 GET 访问静态资源")
            }
        }

        // Public endpoints (no auth token required)
        if (request.method == "GET" && path == "/api/health") {
            return okJson(HealthDto(status = "ok", app = "KeyBook", version = appVersion))
        }
        if (request.method == "POST" && path == "/api/auth/login") {
            return handleLogin(request)
        }
        if (request.method == "GET" && path == "/api/auth/status") {
            val token = request.bearerToken()
            val valid = authManager.validateToken(token)
            val client = if (valid) authManager.currentClient() else null
            return okJson(AuthStatusDto(authenticated = valid, sessionId = client?.sessionId))
        }

        // SSE stream uses query param `token` because EventSource cannot send custom headers.
        if (request.method == "GET" && path == "/api/events") {
            val token = request.bearerToken() ?: request.queryParams["token"]
            if (!authManager.validateToken(token)) {
                return LanHttpServer.jsonError(401, "Unauthorized", "未登录或会话已失效")
            }
            val sessionId = authManager.currentClient()?.sessionId ?: return LanHttpServer.jsonError(
                401,
                "Unauthorized",
                "会话已失效",
            )
            onAuthStateChanged(null)
            return LanHttpResponse.Sse(sessionId = sessionId)
        }

        // All other /api/* routes require valid Bearer session token
        val token = request.bearerToken()
        if (!authManager.validateToken(token)) {
            return LanHttpServer.jsonError(401, "Unauthorized", "未登录或会话已失效")
        }
        onAuthStateChanged(null)

        if (request.method == "POST" && path == "/api/auth/logout") {
            authManager.logout(token)
            onSessionReplaced("")
            onAuthStateChanged(null)
            return okJson(mapOf("ok" to true))
        }

        val custom = apiHandler?.invoke(request)
        if (custom != null) return custom

        return LanHttpServer.jsonError(404, "Not Found", "接口不存在")
    }

    private fun handleLogin(request: LanHttpRequest): LanHttpResponse.Bytes {
        val dto = runCatching {
            json.decodeFromString<LoginRequestDto>(request.body.toString(Charsets.UTF_8))
        }.getOrElse {
            return LanHttpServer.jsonError(400, "Bad Request", "登录请求格式无效")
        }
        return when (val result = authManager.login(dto.passcode, request.remoteIp, request.header("user-agent").orEmpty())) {
            is LanLoginResult.Success -> {
                onSessionReplaced(result.client.sessionId)
                onAuthStateChanged(null)
                okJson(LoginSuccessDto(token = result.token, sessionId = result.client.sessionId))
            }
            is LanLoginResult.InvalidPasscode -> {
                onAuthStateChanged(null)
                LanHttpServer.jsonResponse(
                    401,
                    "Unauthorized",
                    json.encodeToString(
                        LoginFailureDto(
                            error = "访问密码错误，还可尝试 ${result.remainingAttempts} 次",
                            remainingAttempts = result.remainingAttempts,
                        ),
                    ),
                )
            }
            is LanLoginResult.LockedAndRotated -> {
                onAuthStateChanged("连续输错 5 次，已自动重置一次性访问密码")
                LanHttpServer.jsonResponse(
                    429,
                    "Too Many Requests",
                    json.encodeToString(
                        LoginFailureDto(
                            error = "连续输错 5 次，手机端已自动刷新访问密码，请查看手机重新输入",
                            remainingAttempts = 0,
                            passcodeRotated = true,
                        ),
                    ),
                )
            }
            LanLoginResult.NotReady ->
                LanHttpServer.jsonError(503, "Service Unavailable", "服务尚未就绪")
        }
    }

    private inline fun <reified T> okJson(value: T): LanHttpResponse.Bytes =
        LanHttpServer.jsonResponse(200, "OK", json.encodeToString(value))
}
