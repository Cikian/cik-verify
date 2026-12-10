package cn.cikian.captcha.server.common;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;

/**
 * <p>
 * 可信代理与客户端真实 IP 解析：默认不信任任何代理头，只有 remoteAddr 命中可信 CIDR 时才解析 X-Forwarded-For
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public final class ClientIpResolver {

    private final List<Cidr> trustedProxies;

    public ClientIpResolver(List<String> trustedProxyCidrs) {
        List<Cidr> parsed = new ArrayList<>();
        if (trustedProxyCidrs != null) {
            for (String value : trustedProxyCidrs) {
                if (value != null && !value.isBlank()) {
                    parsed.add(Cidr.parse(value.trim()));
                }
            }
        }
        this.trustedProxies = List.copyOf(parsed);
    }

    public String resolve(String remoteAddr, String forwardedFor) {
        String remote = normalize(remoteAddr);
        if (remote == null) {
            return "";
        }
        if (trustedProxies.isEmpty() || !isTrusted(remote)) {
            return remote;
        }
        if (forwardedFor == null || forwardedFor.isBlank()) {
            return remote;
        }
        String[] parts = forwardedFor.split(",");
        String candidate = remote;
        for (int i = parts.length - 1; i >= 0; i--) {
            String ip = normalize(parts[i].trim());
            if (ip == null) {
                return remote;
            }
            candidate = ip;
            if (!isTrusted(ip)) {
                return ip;
            }
        }
        return candidate;
    }

    public boolean isTrusted(String ip) {
        String normalized = normalize(ip);
        if (normalized == null) {
            return false;
        }
        for (Cidr cidr : trustedProxies) {
            if (cidr.contains(normalized)) {
                return true;
            }
        }
        return false;
    }

    public boolean isEmpty() {
        return trustedProxies.isEmpty();
    }

    static String normalize(String ip) {
        if (ip == null) {
            return null;
        }
        String value = ip.trim();
        if (value.startsWith("[") && value.endsWith("]")) {
            value = value.substring(1, value.length() - 1);
        }
        if (value.isEmpty() || value.length() > 64) {
            return null;
        }
        // 只接受 IP 字面量，避免触发 DNS 解析
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean ok = (c >= '0' && c <= '9') || c == '.' || c == ':' || c == '%'
                    || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
            if (!ok) {
                return null;
            }
        }
        try {
            InetAddress.getByName(value);
            return value;
        } catch (UnknownHostException e) {
            return null;
        }
    }

    /**
     * <p>
     * CIDR 匹配（支持 IPv4 / IPv6，IPv4-mapped IPv6 会转换后比较）
     * </p>
     */
    public static final class Cidr {

        private final byte[] network;
        private final int prefixBits;

        private Cidr(byte[] network, int prefixBits) {
            this.network = network;
            this.prefixBits = prefixBits;
        }

        public static Cidr parse(String value) {
            String[] parts = value.split("/", 2);
            String ipPart = parts[0];
            byte[] bytes = toBytes(ipPart);
            int maxBits = bytes.length * 8;
            int prefix = parts.length == 2 ? Integer.parseInt(parts[1]) : maxBits;
            if (prefix < 0 || prefix > maxBits) {
                throw new IllegalArgumentException("非法的 CIDR 前缀长度: " + value);
            }
            byte[] network = new byte[bytes.length];
            for (int i = 0; i < bytes.length; i++) {
                int bitsLeft = prefix - i * 8;
                if (bitsLeft >= 8) {
                    network[i] = bytes[i];
                } else if (bitsLeft <= 0) {
                    network[i] = 0;
                } else {
                    int mask = 0xFF << (8 - bitsLeft);
                    network[i] = (byte) (bytes[i] & mask);
                }
            }
            return new Cidr(network, prefix);
        }

        public boolean contains(String ip) {
            byte[] bytes;
            try {
                bytes = toBytes(ip);
            } catch (IllegalArgumentException e) {
                return false;
            }
            if (bytes.length != network.length) {
                return false;
            }
            int fullBytes = prefixBits / 8;
            int remainingBits = prefixBits % 8;
            for (int i = 0; i < fullBytes; i++) {
                if (bytes[i] != network[i]) {
                    return false;
                }
            }
            if (remainingBits > 0) {
                int mask = 0xFF << (8 - remainingBits);
                return (bytes[fullBytes] & mask) == (network[fullBytes] & mask);
            }
            return true;
        }

        private static byte[] toBytes(String ip) {
            String normalized = normalize(ip);
            if (normalized == null) {
                throw new IllegalArgumentException("非法 IP: " + ip);
            }
            try {
                byte[] raw = InetAddress.getByName(normalized).getAddress();
                if (raw.length == 16) {
                    // IPv4-mapped: ::ffff:a.b.c.d
                    boolean mapped = true;
                    for (int i = 0; i < 10; i++) {
                        if (raw[i] != 0) {
                            mapped = false;
                            break;
                        }
                    }
                    if (mapped && (raw[10] & 0xFF) == 0xFF && (raw[11] & 0xFF) == 0xFF) {
                        byte[] v4 = new byte[4];
                        System.arraycopy(raw, 12, v4, 0, 4);
                        return v4;
                    }
                }
                return raw;
            } catch (UnknownHostException e) {
                throw new IllegalArgumentException("非法 IP: " + ip);
            }
        }
    }
}
