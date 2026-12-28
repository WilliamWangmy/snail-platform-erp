import com.sun.net.httpserver.HttpServer;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.URLEncoder;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class JwtJwksServerAll {
    static final String ISSUER = "http://127.0.0.1:18081";
    static final String KID = "qa-key-1";
    static RSAPrivateKey privateKey;
    static RSAPublicKey publicKey;
    static String jwks;
    static final Map<String, AuthCode> AUTH_CODES = new ConcurrentHashMap<>();

    static class AuthCode {
        String clientId;
        String redirectUri;
        String nonce;
        long expiresAt;
    }

    public static void main(String[] args) throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        KeyPair pair = gen.generateKeyPair();
        publicKey = (RSAPublicKey) pair.getPublic();
        privateKey = (RSAPrivateKey) pair.getPrivate();
        jwks = "{\"keys\":[{\"kty\":\"RSA\",\"kid\":\"" + KID + "\",\"alg\":\"RS256\",\"use\":\"sig\",\"n\":\""
                + b64(publicKey.getModulus().toByteArray()) + "\",\"e\":\""
                + b64(publicKey.getPublicExponent().toByteArray()) + "\"}]}";
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 18081), 0);
        server.createContext("/jwks", ex -> {
            byte[] body = jwks.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "application/json");
            ex.sendResponseHeaders(200, body.length);
            try (var out = ex.getResponseBody()) { out.write(body); }
        });
        server.createContext("/token", ex -> {
            if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
                handleOidcToken(ex);
                return;
            }
            try {
                byte[] body = token(query(ex.getRequestURI().getRawQuery())).getBytes(StandardCharsets.UTF_8);
                ex.getResponseHeaders().set("Content-Type", "text/plain");
                ex.sendResponseHeaders(200, body.length);
                try (var out = ex.getResponseBody()) { out.write(body); }
            } catch (Exception e) {
                byte[] body = e.toString().getBytes(StandardCharsets.UTF_8);
                ex.sendResponseHeaders(500, body.length);
                try (var out = ex.getResponseBody()) { out.write(body); }
            }
        });
        server.createContext("/authorize", ex -> {
            try {
                Map<String, String> q = query(ex.getRequestURI().getRawQuery());
                String redirectUri = q.get("redirect_uri");
                if (redirectUri == null || redirectUri.isBlank()) {
                    sendText(ex, 400, "redirect_uri required");
                    return;
                }
                String code = Base64.getUrlEncoder().withoutPadding()
                        .encodeToString(UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8))
                        + Long.toHexString(System.nanoTime());
                AuthCode authCode = new AuthCode();
                authCode.clientId = q.getOrDefault("client_id", "snail-platform-admin");
                authCode.redirectUri = redirectUri;
                authCode.nonce = q.get("nonce");
                authCode.expiresAt = Instant.now().getEpochSecond() + 300;
                AUTH_CODES.put(code, authCode);
                StringBuilder location = new StringBuilder(redirectUri);
                location.append(redirectUri.contains("?") ? "&" : "?").append("code=")
                        .append(URLEncoder.encode(code, StandardCharsets.UTF_8));
                if (q.containsKey("state")) {
                    location.append("&state=").append(URLEncoder.encode(q.get("state"), StandardCharsets.UTF_8));
                }
                ex.getResponseHeaders().set("Location", location.toString());
                ex.sendResponseHeaders(302, -1);
                ex.close();
            } catch (Exception e) {
                sendText(ex, 500, e.toString());
            }
        });
        server.createContext("/logout", ex -> {
            try {
                String target = query(ex.getRequestURI().getRawQuery()).get("post_logout_redirect_uri");
                if (target != null && !target.isBlank()) {
                    ex.getResponseHeaders().set("Location", target);
                    ex.sendResponseHeaders(302, -1);
                    ex.close();
                } else {
                    sendText(ex, 200, "logged out");
                }
            } catch (Exception e) {
                sendText(ex, 500, e.toString());
            }
        });
        server.createContext("/", ex -> {
            try {
                if (ex.getRequestURI().getPath().equals("/")) {
                    String target = query(ex.getRequestURI().getRawQuery()).get("post_logout_redirect_uri");
                    if (target != null && !target.isBlank()) {
                        ex.getResponseHeaders().set("Location", target);
                        ex.sendResponseHeaders(302, -1);
                        ex.close();
                        return;
                    }
                }
                sendText(ex, 404, "not found");
            } catch (Exception e) {
                sendText(ex, 500, e.toString());
            }
        });
        server.createContext("/health", ex -> {
            byte[] body = "ok".getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(200, body.length);
            try (var out = ex.getResponseBody()) { out.write(body); }
        });
        server.start();
        System.out.println("JWKS_READY " + ISSUER);
    }

    static void handleOidcToken(com.sun.net.httpserver.HttpExchange ex) throws java.io.IOException {
        try {
            String form = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, String> p = query(form);
            if (!"authorization_code".equals(p.get("grant_type"))) {
                sendText(ex, 400, "{\"error\":\"unsupported_grant_type\"}");
                return;
            }
            String code = p.get("code");
            AuthCode authCode = code == null ? null : AUTH_CODES.remove(code);
            if (authCode == null || authCode.expiresAt < Instant.now().getEpochSecond()) {
                sendText(ex, 400, "{\"error\":\"invalid_grant\"}");
                return;
            }
            if (p.containsKey("client_id") && !authCode.clientId.equals(p.get("client_id"))) {
                sendText(ex, 400, "{\"error\":\"invalid_client\"}");
                return;
            }
            if (p.containsKey("redirect_uri") && !authCode.redirectUri.equals(p.get("redirect_uri"))) {
                sendText(ex, 400, "{\"error\":\"invalid_grant\"}");
                return;
            }
            String idToken = oidcIdToken(authCode.clientId, authCode.nonce);
            String body = "{\"access_token\":\"" + idToken + "\",\"token_type\":\"Bearer\",\"expires_in\":3600,"
                    + "\"id_token\":\"" + idToken + "\"}";
            ex.getResponseHeaders().set("Content-Type", "application/json");
            sendText(ex, 200, body);
        } catch (Exception e) {
            sendText(ex, 500, "{\"error\":\"" + e.toString().replace("\"", "'") + "\"}");
        }
    }

    static void sendText(com.sun.net.httpserver.HttpExchange ex, int status, String text) throws java.io.IOException {
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(status, body.length);
        try (var out = ex.getResponseBody()) { out.write(body); }
    }

    static String oidcIdToken(String clientId, String nonce) throws Exception {
        long now = Instant.now().getEpochSecond();
        String header = "{\"alg\":\"RS256\",\"kid\":\"" + KID + "\",\"typ\":\"JWT\"}";
        StringBuilder payload = new StringBuilder();
        payload.append("{\"iss\":\"").append(ISSUER).append("\",\"sub\":\"dev-sso-admin\",\"aud\":\"")
                .append(clientId).append("\",\"iat\":").append(now).append(",\"nbf\":").append(now - 10)
                .append(",\"exp\":").append(now + 600).append(",\"sid\":\"dev-sso-session\",\"preferred_username\":\"admin\"");
        if (nonce != null) {
            payload.append(",\"nonce\":\"").append(nonce.replace("\"", "")).append("\"");
        }
        payload.append("}");
        String signingInput = b64raw(header.getBytes(StandardCharsets.UTF_8)) + "."
                + b64raw(payload.toString().getBytes(StandardCharsets.UTF_8));
        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(privateKey);
        sig.update(signingInput.getBytes(StandardCharsets.US_ASCII));
        return signingInput + "." + b64raw(sig.sign());
    }

    static Map<String, String> query(String raw) throws Exception {
        Map<String, String> m = new HashMap<>();
        if (raw == null) return m;
        for (String p : raw.split("&")) {
            String[] kv = p.split("=", 2);
            m.put(URLDecoder.decode(kv[0], StandardCharsets.UTF_8),
                    kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "");
        }
        return m;
    }

    static String token(Map<String, String> q) throws Exception {
        long now = Instant.now().getEpochSecond();
        String iss = q.getOrDefault("iss", ISSUER);
        String aud = q.getOrDefault("aud", "snail-platform");
        String principalType = q.getOrDefault("principal_type", "user");
        String uidStr = q.getOrDefault("uid", "1");
        String tenantStr = q.getOrDefault("tenant", "1");
        String legalStr = q.getOrDefault("legal", "1");
        String display = q.getOrDefault("display", "QA Admin");
        long exp = q.containsKey("exp") ? Long.parseLong(q.get("exp")) : now + 3600;
        String perms = q.getOrDefault("permissions", "");
        String[] codes = perms.isEmpty() ? new String[0] : perms.split(",");
        StringBuilder permJson = new StringBuilder("[");
        for (int i = 0; i < codes.length; i++) {
            if (i > 0) permJson.append(",");
            permJson.append("\"").append(codes[i].trim()).append("\"");
        }
        permJson.append("]");
        String kid = q.getOrDefault("kid", KID);
        String header = "{\"alg\":\"RS256\",\"kid\":\"" + kid + "\",\"typ\":\"JWT\"}";
        StringBuilder payload = new StringBuilder();
        payload.append("{\"iss\":\"").append(iss).append("\",\"sub\":\"qa-").append(principalType)
                .append("-").append(uidStr).append("\",\"aud\":[\"").append(aud)
                .append("\"],\"iat\":").append(now).append(",\"nbf\":").append(now - 10)
                .append(",\"exp\":").append(exp).append(",\"principal_type\":\"").append(principalType).append("\"");
        if (!"client".equals(principalType)) {
            payload.append(",\"uid\":").append(Long.parseLong(uidStr));
        }
        if (!q.containsKey("notenant")) {
            payload.append(",\"display_name\":\"").append(display).append("\"");
            if (!"client".equals(principalType)) {
                payload.append(",\"tenant_id\":").append(Long.parseLong(tenantStr))
                        .append(",\"legal_entity_id\":").append(Long.parseLong(legalStr));
            }
            payload.append(",\"authorized_tenant_ids\":[").append(tenantStr).append("]");
        }
        payload.append(",\"client_id\":\"qa-client\",\"permissions\":").append(permJson).append("}");
        String signingInput = b64raw(header.getBytes(StandardCharsets.UTF_8)) + "."
                + b64raw(payload.toString().getBytes(StandardCharsets.UTF_8));
        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(privateKey);
        sig.update(signingInput.getBytes(StandardCharsets.US_ASCII));
        String signature = b64raw(sig.sign());
        if (q.containsKey("tamper")) {
            char c = signature.charAt(0) == 'A' ? 'B' : 'A';
            signature = c + signature.substring(1);
        }
        return signingInput + "." + signature;
    }

    static String b64raw(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String b64(byte[] bytes) {
        BigInteger bi = new BigInteger(1, bytes);
        byte[] unsigned = bi.toByteArray();
        if (unsigned.length > 1 && unsigned[0] == 0) {
            byte[] trimmed = new byte[unsigned.length - 1];
            System.arraycopy(unsigned, 1, trimmed, 0, trimmed.length);
            unsigned = trimmed;
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(unsigned);
    }
}
