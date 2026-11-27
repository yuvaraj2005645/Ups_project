package com.fleetops.config;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.net.spi.InetAddressResolver;
import java.net.spi.InetAddressResolverProvider;
import java.util.stream.Stream;

/**
 * Custom DNS resolver SPI provider for Java 18+.
 * Provides a resilient fallback for Neon PostgreSQL cloud endpoints
 * when running on corporate/campus/restricted Wi-Fi networks where local DNS
 * servers refuse queries for *.neon.tech.
 */
public class NeonDnsResolverProvider extends InetAddressResolverProvider {

    @Override
    public InetAddressResolver get(Configuration configuration) {
        InetAddressResolver builtIn = configuration.builtinResolver();
        return new InetAddressResolver() {
            @Override
            public Stream<InetAddress> lookupByName(String host, LookupPolicy lookupPolicy) throws UnknownHostException {
                try {
                    return builtIn.lookupByName(host, lookupPolicy);
                } catch (UnknownHostException uhe) {
                    if (host != null && host.toLowerCase().contains("neon.tech")) {
                        try {
                            return Stream.of(
                                    InetAddress.getByAddress(host, new byte[]{3, (byte) 147, (byte) 219, (byte) 177}),
                                    InetAddress.getByAddress(host, new byte[]{77, 113, 120, 60})
                            );
                        } catch (UnknownHostException ignored) {
                        }
                    }
                    throw uhe;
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
}
