package top.egon.cola.component.tianshu.admin.modeling;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import top.egon.cola.platform.tianquan.auth.starter.TianquanClientCredentialsClient;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerificationException;
import top.egon.cola.platform.tianquan.auth.starter.TianquanJwtVerifier;
import top.egon.cola.platform.tianquan.auth.starter.TianquanVerifiedJwtVO;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public interface TianshuModelingActorResolver {
    TianshuModelingActor requireActor(HttpServletRequest request);
}

@Slf4j
@Component("tianshuModelingActorResolver")
class TianquanHttpModelingActorResolver implements TianshuModelingActorResolver {

    private static final long CACHE_TTL_MS = 5_000L;

    private final String tianquanBaseUrl;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final ObjectProvider<TianquanJwtVerifier> jwtVerifierProvider;
    private final ConcurrentHashMap<String, CachedActor> cache = new ConcurrentHashMap<>();

    TianquanHttpModelingActorResolver(
            @Value("${tianshu.modeling.tianquan-base-url:${TIANQUAN_SERVICE_BASE_URL:http://tianquan-service.ziwei-test.svc.cluster.local:18120}}")
            String tianquanBaseUrl,
            ObjectProvider<TianquanJwtVerifier> jwtVerifierProvider) {
        this.tianquanBaseUrl = tianquanBaseUrl == null ? "" : tianquanBaseUrl.replaceAll("/+$", "");
        this.jwtVerifierProvider = jwtVerifierProvider;
        this.objectMapper = new ObjectMapper();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
    }

    @Override
    public TianshuModelingActor requireActor(HttpServletRequest request) {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
            throw TianshuModelingException.unauthorized("请先登录星垣工作台后再访问企业建模基础资料");
        }
        String token = authHeader.substring(7).trim();
        if (token.isEmpty()) {
            throw TianshuModelingException.unauthorized("无效的访问令牌");
        }

        TianquanJwtVerifier verifier = jwtVerifierProvider != null ? jwtVerifierProvider.getIfAvailable() : null;
        if (verifier != null && verifier.isTianquanJwt(token)) {
            try {
                TianquanVerifiedJwtVO verified = verifier.verifyAccessToken(token);
                if (verified.kind() == TianquanVerifiedJwtVO.TokenKind.USER_ACCESS) {
                    return new TianshuModelingActor(
                            verified.tenantId(),
                            verified.tenantCode() == null ? "" : verified.tenantCode(),
                            verified.superAdmin(),
                            verified.userId(),
                            verified.username() == null ? "" : verified.username(),
                            java.util.Set.of("tianshu")
                    );
                }
                if (verified.kind() == TianquanVerifiedJwtVO.TokenKind.SERVICE_ACCESS) {
                    if (!verified.audience().contains("tianshu") && !verified.audience().contains("stellar-internal")) {
                        throw TianshuModelingException.forbidden("服务客户端令牌未获授访问天枢建模资源 (audience=tianshu)");
                    }
                    long tenantId = 1L;
                    String headerTenantId = request.getHeader(TianquanClientCredentialsClient.HEADER_TENANT_ID);
                    if (headerTenantId != null && !headerTenantId.isBlank()) {
                        try {
                            tenantId = Long.parseLong(headerTenantId.trim());
                        } catch (NumberFormatException ignored) {
                        }
                    }
                    String tenantCode = request.getHeader(TianquanClientCredentialsClient.HEADER_TENANT_CODE);
                    Long actingUserId = null;
                    String actingHeader = request.getHeader(TianquanClientCredentialsClient.HEADER_ACTING_USER_ID);
                    if (actingHeader != null && !actingHeader.isBlank()) {
                        try {
                            actingUserId = Long.parseLong(actingHeader.trim());
                        } catch (NumberFormatException ignored) {
                        }
                    }
                    return new TianshuModelingActor(
                            tenantId,
                            tenantCode == null ? "" : tenantCode.trim(),
                            true,
                            actingUserId,
                            "client:" + verified.clientId(),
                            java.util.Set.of("tianshu")
                    );
                }
            } catch (TianquanJwtVerificationException ex) {
                throw TianshuModelingException.unauthorized(ex.getMessage());
            }
        }

        String key = sha256(token);
        CachedActor cached = cache.get(key);
        long now = System.currentTimeMillis();
        if (cached != null && cached.expiresAtMs > now) {
            return cached.actor;
        }

        TianshuModelingActor resolved = fetchFromTianquan(token);
        if (cache.size() > 512) {
            cache.clear();
        }
        cache.put(key, new CachedActor(resolved, now + CACHE_TTL_MS));
        return resolved;
    }

    @SuppressWarnings("unchecked")
    private TianshuModelingActor fetchFromTianquan(String token) {
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(tianquanBaseUrl + "/api/v1/tianquan/me/permissions"))
                    .timeout(Duration.ofSeconds(3))
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .header(HttpHeaders.ACCEPT, "application/json")
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() == 401) {
                throw TianshuModelingException.unauthorized("登录会话已失效，请重新登录");
            }
            if (resp.statusCode() == 403) {
                throw TianshuModelingException.forbidden("当前账号无权访问企业建模基础资料");
            }
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                log.warn("Tianquan token verification returned HTTP {}", resp.statusCode());
                throw TianshuModelingException.unauthorized("天权身份校验失败 (HTTP " + resp.statusCode() + ")");
            }
            Map<String, Object> envelope = objectMapper.readValue(resp.body(), new TypeReference<>() {});
            Object dataObj = envelope.get("data");
            if (!(dataObj instanceof Map<?, ?> rawData)) {
                throw TianshuModelingException.unauthorized("天权身份信息格式无效");
            }
            Map<String, Object> data = (Map<String, Object>) rawData;
            long tenantId = data.get("tenantId") instanceof Number n ? n.longValue() : 0L;
            if (tenantId <= 0) {
                throw TianshuModelingException.unauthorized("未能解析当前租户身份");
            }
            String tenantCode = data.get("tenantCode") == null ? "" : String.valueOf(data.get("tenantCode"));
            boolean superAdmin = Boolean.TRUE.equals(data.get("superAdmin"));
            Long userId = data.get("userId") instanceof Number n ? n.longValue() : null;
            String username = data.get("username") == null ? "" : String.valueOf(data.get("username"));
            java.util.LinkedHashSet<String> apps = new java.util.LinkedHashSet<>();
            if (data.get("subscribedApps") instanceof java.util.Collection<?> rawApps) {
                for (Object item : rawApps) {
                    if (item != null && !String.valueOf(item).isBlank()) {
                        apps.add(String.valueOf(item).trim());
                    }
                }
            }
            return new TianshuModelingActor(tenantId, tenantCode, superAdmin, userId, username, apps);
        } catch (TianshuModelingException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Failed to verify bearer token with Tianquan at {}: {}", tianquanBaseUrl, ex.getMessage());
            throw TianshuModelingException.unauthorized("天权身份校验服务暂不可用");
        }
    }

    private static String sha256(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return Base64.getEncoder().encodeToString(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            return String.valueOf(raw.hashCode());
        }
    }

    private record CachedActor(TianshuModelingActor actor, long expiresAtMs) {}
}
