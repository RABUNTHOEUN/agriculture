package com.thoeun.agriculture.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.web.context.WebServerApplicationContext;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * On startup, logs the addresses the API is reachable at on the local network, so hardware
 * (ESP32 devices) can be pointed at the right URL. Devices can't use localhost: on the
 * device, that's the device itself.
 */
@Slf4j
@Component
public class NetworkAddressLogger {

    @Value("${api.prefix}")
    private String apiPrefix;

    @EventListener(ApplicationReadyEvent.class)
    public void logAddresses(ApplicationReadyEvent event) {
        if (!(event.getApplicationContext() instanceof WebServerApplicationContext web)) {
            return;
        }
        int port = web.getWebServer().getPort();
        List<String> lines = new ArrayList<>();
        lines.add("API ready. For devices (ESP32), use one of these as API_URL:");
        for (String address : localAddresses()) {
            lines.add("    http://" + address + ":" + port + apiPrefix);
        }
        if (lines.size() == 1) {
            lines.add("    (no network connection found: connect to Wi-Fi to reach the API from devices)");
        }
        lines.add("    On this computer only: http://localhost:" + port + apiPrefix);
        log.info(String.join(System.lineSeparator(), lines));
    }

    /** IPv4 addresses of network interfaces that are up, skipping loopback and virtual ones. */
    private static List<String> localAddresses() {
        List<String> addresses = new ArrayList<>();
        try {
            for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nic.isUp() || nic.isLoopback() || nic.isVirtual() || isVirtualAdapter(nic.getName())) {
                    continue;
                }
                Collections.list(nic.getInetAddresses()).stream()
                        .filter(Inet4Address.class::isInstance)
                        .filter(a -> !a.isLinkLocalAddress())
                        .forEach(a -> addresses.add(a.getHostAddress()));
            }
        } catch (SocketException e) {
            log.debug("Couldn't list network interfaces", e);
        }
        return addresses;
    }

    // Docker, VPN and VM adapters aren't reachable from the farm's Wi-Fi
    private static boolean isVirtualAdapter(String name) {
        return name.startsWith("docker") || name.startsWith("br-") || name.startsWith("veth") || name.startsWith("utun")
                || name.startsWith("vmnet") || name.startsWith("vboxnet") || name.startsWith("bridge") || name.startsWith("awdl")
                || name.startsWith("llw");
    }
}
