package com.fleetops.config;

import javax.naming.Context;
import javax.naming.NamingEnumeration;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import java.net.InetAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.spi.InetAddressResolver;
import java.net.spi.InetAddressResolverProvider;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Custom DNS resolver SPI provider for Java 18+.
 * Uses OS/system resolver first and, only if that throws UnknownHostException,
 * resolves dynamically via JNDI DNS or DNS-over-HTTPS (no hardcoded target IPs).
 */
public class NeonDnsResolverProvider extends InetAddressResolverProvider {

    private static final String[] FALLBACK_DNS_SERVERS = {"dns://8.8.8.8", "dns://1.1.1.1"};
    private static final String[] DOH_ENDPOINTS = {
            "https://8.8.8.8/resolve?name=%s&type=A",
            "https://1.1.1.1/dns-query?name=%s&type=A"
    };
    private static final Pattern DOH_A_RECORD_PATTERN =
            Pattern.compile("\"type\"\\s*:\\s*1\\b[^}]*?\"data\"\\s*:\\s*\"([0-9.]+)\"");
    private static final ThreadLocal<Boolean> IN_FALLBACK = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final HttpClient DOH_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    @Override
    public InetAddressResolver get(Configuration configuration) {
        InetAddressResolver builtIn = configuration.builtinResolver();
        return new InetAddressResolver() {
            @Override
            public Stream<InetAddress> lookupByName(String host, LookupPolicy lookupPolicy) throws UnknownHostException {
                try {
                    return builtIn.lookupByName(host, lookupPolicy);
                } catch (UnknownHostException primaryEx) {
                    if (Boolean.TRUE.equals(IN_FALLBACK.get()) || host == null || host.isBlank() || isLiteralIp(host)) {
                        throw primaryEx;
                    }
                    IN_FALLBACK.set(Boolean.TRUE);
                    try {
                        List<InetAddress> resolved = resolveViaRecursiveDns(host.trim(), lookupPolicy);
                        if (resolved.isEmpty()) {
                            resolved = resolveViaDoH(host.trim());
                        }
                        if (!resolved.isEmpty()) {
                            return resolved.stream();
                        }
                    } catch (Exception ignored) {
                        // Fall through to rethrow the primary UnknownHostException
                    } finally {
                        IN_FALLBACK.remove();
                    }
                    throw primaryEx;
                }
            }

            @Override
            public String lookupByAddress(byte[] addr) throws UnknownHostException {
                return builtIn.lookupByAddress(addr);
            }
        };
    }

    @Override
    public String name() {
        return "NeonDnsResolverProvider";
    }

    private static boolean isLiteralIp(String host) {
        return host.matches("^\\d{1,3}(\\.\\d{1,3}){3}$") || host.contains(":");
    }

    private static List<InetAddress> resolveViaDoH(String host) {
        String encoded = URLEncoder.encode(host, StandardCharsets.UTF_8);
        for (String template : DOH_ENDPOINTS) {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(String.format(template, encoded)))
                        .header("Accept", "application/dns-json")
                        .timeout(Duration.ofSeconds(4))
                        .GET()
                        .build();
                HttpResponse<String> resp = DOH_CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() >= 200 && resp.statusCode() < 300 && resp.body() != null) {
                    List<InetAddress> ips = new ArrayList<>();
                    Matcher matcher = DOH_A_RECORD_PATTERN.matcher(resp.body());
                    while (matcher.find()) {
                        String ipLiteral = matcher.group(1);
                        InetAddress parsed = InetAddress.getByName(ipLiteral);
                        ips.add(InetAddress.getByAddress(host, parsed.getAddress()));
                    }
                    if (!ips.isEmpty()) {
                        return ips;
                    }
                }
            } catch (Exception ignored) {
                // Try next DoH endpoint
            }
        }
        return List.of();
    }

    private static List<InetAddress> resolveViaRecursiveDns(String host, InetAddressResolver.LookupPolicy policy) {
        for (String dnsUrl : FALLBACK_DNS_SERVERS) {
            try {
                List<InetAddress> addrs = queryDnsServer(dnsUrl, host, policy, 0);
                if (!addrs.isEmpty()) {
                    return addrs;
                }
            } catch (Exception ignored) {
                // Try next recursive DNS server
            }
        }
        return List.of();
    }

    private static List<InetAddress> queryDnsServer(
            String dnsUrl,
            String host,
            InetAddressResolver.LookupPolicy policy,
            int depth) throws NamingException, UnknownHostException {
        if (depth > 5) {
            return List.of();
        }
        Hashtable<String, String> env = new Hashtable<>();
        env.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.dns.DnsContextFactory");
        env.put(Context.PROVIDER_URL, dnsUrl);
        env.put("com.sun.jndi.dns.timeout.initial", "2500");
        env.put("com.sun.jndi.dns.timeout.retries", "1");

        DirContext ctx = new InitialDirContext(env);
        try {
            Attributes attrs = ctx.getAttributes(host, new String[]{"A", "AAAA", "CNAME"});
            List<InetAddress> results = new ArrayList<>();

            boolean wantV4 = (policy.characteristics() & InetAddressResolver.LookupPolicy.IPV4) != 0
                    || (policy.characteristics() & InetAddressResolver.LookupPolicy.IPV6) == 0;
            boolean wantV6 = (policy.characteristics() & InetAddressResolver.LookupPolicy.IPV6) != 0;

            if (wantV4) {
                collectAddresses(attrs.get("A"), host, results);
            }
            if (wantV6) {
                collectAddresses(attrs.get("AAAA"), host, results);
            }
            if (results.isEmpty()) {
                collectAddresses(attrs.get("A"), host, results);
            }
            if (!results.isEmpty()) {
                return results;
            }

            Attribute cname = attrs.get("CNAME");
            if (cname != null && cname.size() > 0) {
                String target = String.valueOf(cname.get(0)).replaceAll("\\.$", "");
                return queryDnsServer(dnsUrl, target, policy, depth + 1);
            }
            return List.of();
        } finally {
            ctx.close();
        }
    }

    private static void collectAddresses(Attribute attr, String originalHost, List<InetAddress> out)
            throws NamingException, UnknownHostException {
        if (attr == null) return;
        NamingEnumeration<?> values = attr.getAll();
        while (values.hasMore()) {
            String ipLiteral = String.valueOf(values.next()).trim();
            InetAddress parsed = InetAddress.getByName(ipLiteral);
            out.add(InetAddress.getByAddress(originalHost, parsed.getAddress()));
        }
    }
}
